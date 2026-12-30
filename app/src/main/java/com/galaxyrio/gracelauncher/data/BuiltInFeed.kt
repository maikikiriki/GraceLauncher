package com.galaxyrio.gracelauncher.data

import org.w3c.dom.Element
import org.w3c.dom.Node
import java.io.ByteArrayInputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.time.Instant
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.xml.parsers.DocumentBuilderFactory

/** A subscription edited inside Vista Launcher. No separate feed app is involved. */
data class FeedSource(val name: String, val url: String) {
    fun normalized(): FeedSource? {
        val cleanUrl = webLink(url.trim()) ?: return null
        return FeedSource(name.trim().take(120).ifEmpty { hostOf(cleanUrl) }, cleanUrl)
    }
    companion object {
        fun hostOf(url: String): String =
            runCatching { java.net.URI(url).host }.getOrNull()?.removePrefix("www.").orEmpty().ifEmpty { url }
    }
}

internal data class ParsedArticle(
    val title: String, val summary: String, val body: String, val author: String,
    val published: Long, val link: String,
)

/**
 * Clean-room RSS 2.0 / Atom / OPML parsing for the built-in feed.
 * DOCTYPE is rejected outright, so external entities can never be resolved.
 */
internal object FeedParser {
    private fun document(bytes: ByteArray): Element {
        val factory = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = true
            runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
            runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
            runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
            isExpandEntityReferences = false
            runCatching { isXIncludeAware = false }
        }
        return factory.newDocumentBuilder().parse(ByteArrayInputStream(bytes)).documentElement
    }

    private fun Element.children(name: String): List<Element> = buildList {
        val nodes = childNodes
        for (i in 0 until nodes.length) {
            val node = nodes.item(i)
            if (node.nodeType == Node.ELEMENT_NODE && (node.localName ?: node.nodeName) == name)
                add(node as Element)
        }
    }

    private fun Element.childText(vararg names: String): String {
        for (name in names) children(name).firstOrNull()?.textContent?.trim()
            ?.takeIf { it.isNotEmpty() }?.let { return it }
        return ""
    }

    fun parseFeed(bytes: ByteArray, source: FeedSource): List<FeedRow> {
        val root = document(bytes)
        val items = when (root.localName ?: root.nodeName) {
            "rss" -> root.children("channel").firstOrNull()?.children("item").orEmpty()
            "feed" -> root.children("entry")
            "RDF" -> root.children("item")
            else -> emptyList()
        }
        return items.take(50).mapNotNull { item ->
            val title = stripHtml(item.childText("title")).take(1024)
            val link = webLink(itemLink(item)).orEmpty()
            if (title.isEmpty() && link.isEmpty()) return@mapNotNull null
            val rawBody = item.childText("encoded", "content", "description", "summary")
            val body = stripHtml(rawBody).take(32_000)
            val summary = stripHtml(item.childText("description", "summary")).ifEmpty { body }
                .take(512)
            val published = parseDate(item.childText("pubDate", "published", "updated", "date"))
            val author = stripHtml(item.childText("creator", "author", "name")).take(512)
            val article = FeedArticle(
                id = stableId(source.url, link.ifEmpty { title }),
                source = source.name, title = title.ifEmpty { link }, summary = summary,
                published = published, link = link, icon = false, image = false,
            )
            FeedRow(article, body.ifEmpty { summary }.ifEmpty { null }, author, "")
        }
    }

    private fun itemLink(item: Element): String {
        // Atom links carry the URL in href; RSS/RDF links carry it as text.
        val links = item.children("link")
        val alternate = links.firstOrNull { it.getAttribute("rel").let { rel -> rel.isEmpty() || rel == "alternate" } }
        val href = alternate?.getAttribute("href")?.trim().orEmpty()
        if (href.isNotEmpty()) return href
        return links.firstOrNull()?.textContent?.trim().orEmpty()
    }

    fun parseOpml(bytes: ByteArray): List<FeedSource> {
        val root = document(bytes)
        val outlines = root.getElementsByTagName("outline")
        return buildList {
            for (i in 0 until outlines.length) {
                val outline = outlines.item(i) as? Element ?: continue
                val url = outline.getAttribute("xmlUrl").trim()
                if (url.isEmpty()) continue
                val name = outline.getAttribute("title").ifEmpty { outline.getAttribute("text") }
                FeedSource(name, url).normalized()?.let { add(it) }
                if (size >= 200) break
            }
        }.distinctBy { it.url }
    }

    internal fun stableId(sourceUrl: String, key: String): Long {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("$sourceUrl\n$key".toByteArray(Charsets.UTF_8))
        var value = 0L
        for (i in 0 until 8) value = (value shl 8) or (digest[i].toLong() and 0xFF)
        return (value and Long.MAX_VALUE) or 1L
    }

    internal fun parseDate(value: String): Long {
        val text = value.trim()
        if (text.isEmpty()) return 0L
        runCatching { return Instant.parse(text).toEpochMilli() }
        runCatching { return ZonedDateTime.parse(text, DateTimeFormatter.RFC_1123_DATE_TIME).toInstant().toEpochMilli() }
        for (pattern in listOf("EEE, dd MMM yyyy HH:mm:ss Z", "EEE, dd MMM yyyy HH:mm Z", "yyyy-MM-dd'T'HH:mm:ssZ")) {
            runCatching {
                return ZonedDateTime.parse(text, DateTimeFormatter.ofPattern(pattern, Locale.US))
                    .toInstant().toEpochMilli()
            }
        }
        return 0L
    }

    internal fun stripHtml(value: String): String {
        if (value.isBlank()) return ""
        var text = value
            .replace(Regex("(?is)<(script|style)[^>]*>.*?</\\1>"), " ")
            .replace(Regex("(?i)<br\\s*/?>"), "\n")
            .replace(Regex("(?i)</(p|div|li|h[1-6]|blockquote)>"), "\n\n")
            .replace(Regex("<[^>]+>"), " ")
        text = text.replace("&nbsp;", " ").replace("&amp;", "&").replace("&lt;", "<")
            .replace("&gt;", ">").replace("&quot;", "\"").replace("&#39;", "'").replace("&apos;", "'")
        text = Regex("&#(\\d+);").replace(text) { match ->
            match.groupValues[1].toIntOrNull()?.takeIf { it in 32..0x10FFFF }
                ?.let { String(Character.toChars(it)) } ?: " "
        }
        return text.lines().joinToString("\n") { it.replace(Regex("[ \\t]+"), " ").trim() }
            .replace(Regex("\n{3,}"), "\n\n").trim()
    }
}

/** Bounded download: only http(s), 2 MB cap, short timeouts, no cookies. */
internal fun downloadFeed(url: String): ByteArray? =
    downloadBytes(url, "application/rss+xml, application/atom+xml, application/xml, text/xml")

internal fun downloadBytes(url: String, accept: String): ByteArray? {
    val target = webLink(url) ?: return null
    val connection = runCatching { URL(target).openConnection() as HttpURLConnection }.getOrNull() ?: return null
    return try {
        connection.connectTimeout = 10_000
        connection.readTimeout = 15_000
        connection.instanceFollowRedirects = true
        connection.setRequestProperty("User-Agent", "GraceMaiki/1.0")
        connection.setRequestProperty("Accept", accept)
        if (connection.responseCode !in 200..299) return null
        connection.inputStream.use { stream ->
            val output = java.io.ByteArrayOutputStream()
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            while (true) {
                val count = stream.read(buffer)
                if (count < 0) break
                if (output.size() + count > 2 * 1024 * 1024) return null
                output.write(buffer, 0, count)
            }
            output.toByteArray()
        }
    } catch (_: Exception) {
        null
    } finally {
        connection.disconnect()
    }
}
