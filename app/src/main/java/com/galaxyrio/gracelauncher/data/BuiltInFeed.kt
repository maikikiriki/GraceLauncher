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
data class FeedSource(val name: String, val url: String, val category: String = "") {
    fun normalized(): FeedSource? {
        val cleanUrl = webLink(url.trim()) ?: return null
        return FeedSource(name.trim().take(120).ifEmpty { hostOf(cleanUrl) }, cleanUrl,
            category.trim().take(60))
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
        // Reject DTD declarations before parsing, including UTF-16/32 XML.
        // XML markup is ASCII in the supported encodings. Skipping NULs
        // covers the multi-byte representations without a second full copy.
        val marker = "<!DOCTYPE"
        var matched = 0
        for (byte in bytes) {
            if (byte == 0.toByte()) continue
            matched = if (byte == marker[matched].code.toByte()) matched + 1
                else if (byte == marker[0].code.toByte()) 1 else 0
            require(matched < marker.length) { "DOCTYPE is not allowed" }
        }
        val factory = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = true
            runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
            runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
            runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
            runCatching { setFeature(javax.xml.XMLConstants.FEATURE_SECURE_PROCESSING, true) }
            isExpandEntityReferences = false
            runCatching { isXIncludeAware = false }
        }
        val builder = factory.newDocumentBuilder()
        builder.setEntityResolver { _, _ -> throw org.xml.sax.SAXException("External entities are not allowed") }
        val parsed = builder.parse(ByteArrayInputStream(bytes))
        require(parsed.doctype == null) { "DOCTYPE is not allowed" }
        return parsed.documentElement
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

    fun feedTitle(bytes: ByteArray): String {
        val text = String(bytes, Charsets.UTF_8).trimStart()
        if (text.startsWith("{")) return runCatching {
            org.json.JSONObject(text).optString("title").trim()
        }.getOrDefault("")
        val root = runCatching { document(bytes) }.getOrNull() ?: return ""
        val channel = root.children("channel").firstOrNull()
        return stripHtml(channel?.childText("title") ?: root.childText("title")).take(200)
    }

    fun parseFeed(bytes: ByteArray, source: FeedSource): List<FeedRow> {
        val text = String(bytes, Charsets.UTF_8).trimStart()
        if (text.startsWith("{")) return parseJsonFeed(text, source)
        val root = document(bytes)
        val channel = root.children("channel").firstOrNull()
        val items = when (root.localName ?: root.nodeName) {
            "rss" -> channel?.children("item").orEmpty()
            "feed" -> root.children("entry")
            "RDF" -> root.children("item")
            else -> emptyList()
        }
        val iconUrl = channelIcon(root, channel, source)
        return items.take(50).mapNotNull { item ->
            val title = stripHtml(item.childText("title")).take(1024)
            val link = resolveUrl(itemLink(item), source.url)
            val nativeId = item.childText("guid", "id")
            val audioUrl = articleAudio(item, source.url)
            if (title.isEmpty() && link.isEmpty() && nativeId.isEmpty() && audioUrl.isEmpty()) return@mapNotNull null
            val rawBody = item.childText("encoded", "content", "description", "summary")
            val body = stripHtml(rawBody).take(32_000)
            val summary = stripHtml(item.childText("description", "summary")).ifEmpty { body }
                .take(512)
            val published = parseDate(item.childText("pubDate", "published", "updated", "date"))
            val author = stripHtml(item.childText("creator", "author", "name")).take(512)
            val imageUrl = articleImage(item, rawBody, link.ifEmpty { source.url })
            val article = FeedArticle(
                id = stableId(source.url, link.ifEmpty { nativeId.ifEmpty { audioUrl.ifEmpty { title } } }),
                source = source.name, title = title.ifEmpty { link }, summary = summary,
                published = published, link = link,
                icon = iconUrl.isNotEmpty(), image = imageUrl.isNotEmpty(),
                imageUrl = imageUrl, iconUrl = iconUrl, sourceUrl = source.url, audioUrl = audioUrl,
            )
            FeedRow(article, body.ifEmpty { summary }.ifEmpty { null }, author, "")
        }
    }

    /** JSON Feed 1.x: title, items with url, summary/content and date. */
    private fun parseJsonFeed(text: String, source: FeedSource): List<FeedRow> {
        val root = org.json.JSONObject(text)
        if (!root.optString("version").contains("jsonfeed", ignoreCase = true) &&
            !root.has("items")) return emptyList()
        val items = root.optJSONArray("items") ?: return emptyList()
        val iconUrl = webLink(root.optString("favicon").ifEmpty { root.optString("icon") }).orEmpty()
        return (0 until minOf(items.length(), 50)).mapNotNull { index ->
            val item = items.optJSONObject(index) ?: return@mapNotNull null
            val title = stripHtml(item.optString("title")).take(1024)
            val link = resolveUrl(item.optString("url").ifEmpty { item.optString("external_url") }, source.url)
            val nativeId = item.optString("id").trim()
            val attachments = item.optJSONArray("attachments")
            val audioUrl = (0 until minOf(attachments?.length() ?: 0, 50)).firstNotNullOfOrNull { i ->
                val attachment = attachments?.optJSONObject(i) ?: return@firstNotNullOfOrNull null
                audioEnclosure(attachment.optString("url"), attachment.optString("mime_type"), source.url)
            }.orEmpty()
            if (title.isEmpty() && link.isEmpty() && nativeId.isEmpty() && audioUrl.isEmpty()) return@mapNotNull null
            val body = stripHtml(item.optString("content_text")
                .ifEmpty { item.optString("content_html") }).take(32_000)
            val summary = stripHtml(item.optString("summary")).ifEmpty { body }.take(512)
            val imageUrl = webLink(item.optString("image")).orEmpty()
            val article = FeedArticle(
                id = stableId(source.url, link.ifEmpty { nativeId.ifEmpty { audioUrl.ifEmpty { title } } }),
                source = source.name, title = title.ifEmpty { link }, summary = summary,
                published = parseDate(item.optString("date_published")
                    .ifEmpty { item.optString("date_modified") }),
                link = link, icon = iconUrl.isNotEmpty(), image = imageUrl.isNotEmpty(),
                imageUrl = imageUrl, iconUrl = iconUrl, sourceUrl = source.url, audioUrl = audioUrl,
            )
            FeedRow(article, body.ifEmpty { summary }.ifEmpty { null },
                stripHtml(item.optJSONObject("author")?.optString("name").orEmpty()).take(512), "")
        }
    }

    private fun audioEnclosure(url: String, type: String, base: String): String? {
        // Restrict streaming to explicit audio MIME types and HTTPS.
        if (!type.substringBefore(';').trim().startsWith("audio/", ignoreCase = true)) return null
        return safeFeedWebLink(resolveUrl(url, base))?.takeIf { it.startsWith("https://", ignoreCase = true) }
    }

    private fun articleAudio(item: Element, base: String): String =
        (item.children("enclosure").map { it.getAttribute("url") to it.getAttribute("type") } +
            item.children("link").filter { it.getAttribute("rel") == "enclosure" }
                .map { it.getAttribute("href") to it.getAttribute("type") })
            .firstNotNullOfOrNull { (url, type) -> audioEnclosure(url, type, base) }.orEmpty()

    private fun itemLink(item: Element): String {
        // Atom links carry the URL in href; RSS/RDF links carry it as text.
        val links = item.children("link")
        val alternate = links.firstOrNull { it.getAttribute("rel").let { rel -> rel.isEmpty() || rel == "alternate" } }
        val href = alternate?.getAttribute("href")?.trim().orEmpty()
        if (href.isNotEmpty()) return href
        return links.firstOrNull()?.textContent?.trim().orEmpty()
    }

    private fun Element.descendants(name: String): List<Element> = buildList {
        val nodes = getElementsByTagNameNS("*", name)
        for (i in 0 until nodes.length) (nodes.item(i) as? Element)?.let { add(it) }
        if (isEmpty()) {
            val plain = getElementsByTagName(name)
            for (i in 0 until plain.length) (plain.item(i) as? Element)?.let { add(it) }
        }
    }

    private fun resolveUrl(value: String, base: String): String {
        val clean = value.trim().replace("&amp;", "&")
        if (clean.isEmpty() || clean.startsWith("data:", ignoreCase = true)) return ""
        val absolute = runCatching { URL(URL(base), clean).toString() }.getOrNull() ?: clean
        return webLink(absolute).orEmpty()
    }

    /** Channel image (RSS image/url, Atom icon/logo, iTunes image) or the site favicon. */
    internal fun channelIcon(root: Element, channel: Element?, source: FeedSource): String {
        val candidates = listOfNotNull(
            channel?.children("image")?.firstOrNull()?.childText("url"),
            root.childText("icon"), root.childText("logo"),
            channel?.descendants("image")?.firstOrNull { it.getAttribute("href").isNotBlank() }
                ?.getAttribute("href"),
            root.descendants("image").firstOrNull { it.getAttribute("href").isNotBlank() }
                ?.getAttribute("href"),
        )
        for (candidate in candidates) resolveUrl(candidate, source.url).takeIf { it.isNotEmpty() }
            ?.let { return it }
        val host = runCatching { URL(source.url) }.getOrNull() ?: return ""
        return resolveUrl("/favicon.ico", source.url)
            .ifEmpty { "https://${host.host}/favicon.ico" }
    }

    /**
     * Article image: media:content/thumbnail, image enclosure, Atom enclosure
     * link, then the first real <img> in the content. Tracking pixels skipped.
     */
    internal fun articleImage(item: Element, rawBody: String, base: String): String {
        val media = (item.descendants("content") + item.descendants("thumbnail"))
            .filter { element ->
                val url = element.getAttribute("url")
                val type = element.getAttribute("type").lowercase()
                val medium = element.getAttribute("medium").lowercase()
                url.isNotBlank() && (medium == "image" || type.startsWith("image/") ||
                    (medium.isEmpty() && type.isEmpty() && looksLikeImage(url)))
            }
            .sortedByDescending { it.getAttribute("width").toIntOrNull() ?: 0 }
        for (element in media) {
            val width = element.getAttribute("width").toIntOrNull() ?: 0
            val height = element.getAttribute("height").toIntOrNull() ?: 0
            if (width in 1..2 || height in 1..2) continue
            resolveUrl(element.getAttribute("url"), base).takeIf { it.isNotEmpty() }
                ?.let { return it }
        }
        for (enclosure in item.descendants("enclosure")) {
            if (enclosure.getAttribute("type").lowercase().startsWith("image/"))
                resolveUrl(enclosure.getAttribute("url"), base).takeIf { it.isNotEmpty() }
                    ?.let { return it }
        }
        for (link in item.children("link")) {
            if (link.getAttribute("rel") == "enclosure" &&
                link.getAttribute("type").lowercase().startsWith("image/"))
                resolveUrl(link.getAttribute("href"), base).takeIf { it.isNotEmpty() }
                    ?.let { return it }
        }
        item.childText("image").takeIf { it.isNotBlank() }
            ?.let { resolveUrl(it, base).takeIf { url -> url.isNotEmpty() }?.let { url -> return url } }
        val img = Regex("""<img[^>]+src\s*=\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)
            .findAll(rawBody)
        for (match in img) {
            val url = match.groupValues[1]
            if (url.contains("pixel", ignoreCase = true) ||
                url.contains("tracking", ignoreCase = true)) continue
            resolveUrl(url, base).takeIf { it.isNotEmpty() }?.let { return it }
        }
        return ""
    }

    private fun looksLikeImage(url: String): Boolean =
        url.substringBefore('?').lowercase().let {
            it.endsWith(".jpg") || it.endsWith(".jpeg") || it.endsWith(".png") ||
                it.endsWith(".webp") || it.endsWith(".gif") || it.endsWith(".avif")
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
                // OPML folders become categories, so an imported list keeps
                // the grouping it already had.
                var category = ""
                var parent = outline.parentNode
                while (parent is Element) {
                    if (parent.tagName == "outline" && parent.getAttribute("xmlUrl").isBlank()) {
                        category = parent.getAttribute("title").ifEmpty { parent.getAttribute("text") }
                        break
                    }
                    parent = parent.parentNode
                }
                FeedSource(name, url, category).normalized()?.let { add(it) }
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

/** Why a source failed, so the UI can say the real cause instead of swallowing it. */
internal enum class FeedFailureReason { Http, Timeout, Cleartext, TooLarge, Parse, Empty, Network }
internal data class FeedSourceFailure(val source: String, val reason: FeedFailureReason, val httpCode: Int = 0)
internal class DownloadResult(val bytes: ByteArray?, val reason: FeedFailureReason?, val httpCode: Int = 0,
    val finalUrl: String = "", val etag: String = "", val lastModified: String = "",
    val notModified: Boolean = false)

internal fun monotonicFeedMillis(): Long = java.util.concurrent.TimeUnit.NANOSECONDS.toMillis(System.nanoTime())

/** Bounded download: only http(s), 5 MB cap, short timeouts, no cookies. */
internal fun downloadFeed(url: String, connectMs: Int = 10_000, readMs: Int = 20_000,
    maxBytes: Int = 5 * 1024 * 1024, etag: String = "", lastModified: String = "",
    deadlineMs: Long = 45_000): DownloadResult =
    downloadBytesResult(url, "application/rss+xml, application/atom+xml, application/feed+json, " +
        "application/json, application/xml, text/xml;q=0.9, */*;q=0.5", maxBytes, connectMs, readMs,
        etag = etag, lastModified = lastModified, deadlineMs = deadlineMs)

internal fun downloadBytes(url: String, accept: String, maxBytes: Int = 5 * 1024 * 1024,
    connectMs: Int = 10_000, readMs: Int = 20_000, deadlineMs: Long = 60_000): ByteArray? =
    downloadBytesResult(url, accept, maxBytes, connectMs, readMs, deadlineMs = deadlineMs).bytes

/**
 * Old OPML lists are full of http:// URLs. Android blocks cleartext and
 * HttpURLConnection does not follow http->https redirects, so an http source
 * used to fail silently twice over. Try the https upgrade first, follow
 * redirects by hand across protocols, and report the exact failure.
 */
internal fun downloadBytesResult(url: String, accept: String, maxBytes: Int = 5 * 1024 * 1024,
    connectMs: Int = 10_000, readMs: Int = 20_000,
    etag: String = "", lastModified: String = "", deadlineMs: Long = 60_000): DownloadResult {
    val target = webLink(url) ?: return DownloadResult(null, FeedFailureReason.Network)
    // One total deadline across the https upgrade, the http fallback and
    // every redirect: per-hop timeouts alone could keep a dead source
    // (and the radio) busy for minutes.
    if (deadlineMs <= 0L) return DownloadResult(null, FeedFailureReason.Timeout)
    val deadlineAt = monotonicFeedMillis() + deadlineMs
    val candidates = feedCandidates(target)
    var last = DownloadResult(null, FeedFailureReason.Network)
    for (candidate in candidates) {
        if (Thread.currentThread().isInterrupted || monotonicFeedMillis() >= deadlineAt)
            return DownloadResult(null, FeedFailureReason.Timeout)
        last = downloadOnce(candidate, accept, maxBytes, connectMs, readMs, etag, lastModified, deadlineAt)
        if (last.bytes != null || last.notModified) return last
    }
    return last
}

/** https upgrade first for legacy http sources; the original stays as fallback. */
internal fun feedCandidates(url: String): List<String> =
    if (url.startsWith("http://", ignoreCase = true))
        listOf("https://" + url.substring(7), url) else listOf(url)

private fun downloadOnce(start: String, accept: String, maxBytes: Int,
    connectMs: Int = 10_000, readMs: Int = 20_000,
    etag: String = "", lastModified: String = "", deadlineAt: Long = Long.MAX_VALUE): DownloadResult {
    var current = start
    repeat(6) {
        val remaining = deadlineAt - monotonicFeedMillis()
        if (Thread.currentThread().isInterrupted || remaining <= 0)
            return DownloadResult(null, FeedFailureReason.Timeout)
        val connection = runCatching { URL(current).openConnection() as HttpURLConnection }.getOrNull()
            ?: return DownloadResult(null, FeedFailureReason.Network)
        try {
            ForegroundNetwork.attach(connection)
            connection.connectTimeout = minOf(connectMs.toLong(), remaining).toInt().coerceAtLeast(1)
            connection.readTimeout = minOf(readMs.toLong(), remaining).toInt().coerceAtLeast(1)
            connection.instanceFollowRedirects = false
            // Some publishers reject unknown agents outright (403); identify as a
            // browser-compatible reader, still naming the app.
            connection.setRequestProperty("User-Agent",
                "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) " +
                    "Chrome/120.0 Mobile Safari/537.36 VistaLauncher/1.0")
            connection.setRequestProperty("Accept", accept)
            connection.setRequestProperty("Accept-Language", "es-ES,es;q=0.9,en;q=0.8")
            // Conditional request: an unchanged feed answers 304 with no
            // body, so refresh costs headers instead of the whole feed.
            if (etag.isNotBlank()) connection.setRequestProperty("If-None-Match", etag)
            if (lastModified.isNotBlank()) connection.setRequestProperty("If-Modified-Since", lastModified)
            val code = connection.responseCode
            if (code == 304) return DownloadResult(null, null, code, current,
                etag = connection.getHeaderField("ETag")?.trim().orEmpty().ifEmpty { etag },
                lastModified = connection.getHeaderField("Last-Modified")?.trim().orEmpty()
                    .ifEmpty { lastModified },
                notModified = true)
            if (code in listOf(301, 302, 303, 307, 308)) {
                val location = connection.getHeaderField("Location")?.trim().orEmpty()
                val next = runCatching { URL(URL(current), location).toString() }.getOrNull()
                    ?.let { webLink(it) }
                if (next == null || next == current ||
                    (current.startsWith("https://", ignoreCase = true) && next.startsWith("http://", ignoreCase = true)))
                    return DownloadResult(null, FeedFailureReason.Http, code)
                current = next
                return@repeat
            }
            if (code !in 200..299) return DownloadResult(null, FeedFailureReason.Http, code)
            val raw = connection.inputStream
            val stream = if (connection.contentEncoding?.contains("gzip", ignoreCase = true) == true)
                java.util.zip.GZIPInputStream(raw) else raw
            stream.use {
                val output = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                while (true) {
                    if (Thread.currentThread().isInterrupted || monotonicFeedMillis() >= deadlineAt)
                        return DownloadResult(null, FeedFailureReason.Timeout)
                    val count = it.read(buffer)
                    if (count < 0) break
                    if (output.size() + count > maxBytes)
                        return DownloadResult(null, FeedFailureReason.TooLarge)
                    output.write(buffer, 0, count)
                }
                return DownloadResult(output.toByteArray(), null, finalUrl = current,
                    etag = connection.getHeaderField("ETag")?.trim().orEmpty().take(512),
                    lastModified = connection.getHeaderField("Last-Modified")?.trim().orEmpty().take(128))
            }
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (e: java.net.SocketTimeoutException) {
            return DownloadResult(null, FeedFailureReason.Timeout)
        } catch (e: Exception) {
            val cleartext = e.message?.contains("CLEARTEXT", ignoreCase = true) == true ||
                e.cause?.message?.contains("CLEARTEXT", ignoreCase = true) == true
            return DownloadResult(null,
                if (cleartext) FeedFailureReason.Cleartext else FeedFailureReason.Network)
        } finally {
            ForegroundNetwork.detach(connection)
            connection.disconnect()
        }
    }
    return DownloadResult(null, FeedFailureReason.Network)
}
