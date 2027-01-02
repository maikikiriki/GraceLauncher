package com.galaxyrio.gracelauncher.data

import java.net.URI
import java.net.URL

/**
 * Feed URL resolver: people paste a website, an address without scheme, or an
 * old http link, and the feed they mean is usually one step away. Normalize,
 * look for the feed the page declares, then try the usual paths, validating
 * every candidate by really parsing it (a 200 HTML page is not a feed).
 * Bounded: few candidates, short timeouts, capped size, http/https only.
 */

internal sealed interface FeedResolution {
    data class Found(val url: String, val title: String, val rows: List<FeedRow>,
        val corrected: Boolean) : FeedResolution
    data object NotFound : FeedResolution
}

/** Trim, drop stray spaces, add https when no scheme was written. */
internal fun normalizeFeedInput(raw: String): String? {
    val compact = raw.trim().replace(Regex("\\s+"), "")
    if (compact.isEmpty() || compact.length > 2048) return null
    val withScheme = when {
        compact.startsWith("https://", ignoreCase = true) -> compact
        compact.startsWith("http://", ignoreCase = true) -> compact
        compact.contains("://") -> return null
        else -> "https://$compact"
    }
    val uri = runCatching { URI(withScheme) }.getOrNull() ?: return null
    val host = uri.host?.lowercase() ?: return null
    if (host != "localhost" && !host.contains('.')) return null
    return webLink(withScheme)
}

private val LinkTag = Regex("(?is)<link\\b[^>]*>")
private val Attr = Regex("""(?is)(\w[\w-]*)\s*=\s*(?:"([^"]*)"|'([^']*)'|([^\s>]+))""")

/** Feeds a page declares in <link rel="alternate" type="...rss/atom/json...">. */
internal fun declaredFeedLinks(html: String, base: String): List<String> {
    val found = mutableListOf<String>()
    for (tag in LinkTag.findAll(html.take(512_000))) {
        val attrs = Attr.findAll(tag.value).associate { match ->
            match.groupValues[1].lowercase() to
                match.groupValues.drop(2).firstOrNull { it.isNotEmpty() }.orEmpty()
        }
        val rel = attrs["rel"]?.lowercase().orEmpty()
        val type = attrs["type"]?.lowercase().orEmpty()
        val href = attrs["href"]?.replace("&amp;", "&")?.trim().orEmpty()
        if (href.isEmpty() || "alternate" !in rel) continue
        if ("rss" !in type && "atom" !in type && "json" !in type && "xml" !in type) continue
        val absolute = runCatching { URL(URL(base), href).toString() }.getOrNull() ?: continue
        webLink(absolute)?.let { if (it !in found) found.add(it) }
        if (found.size >= 6) break
    }
    return found
}

/** Usual feed locations for a site, including WordPress and Blogger forms. */
internal fun commonFeedPaths(base: String): List<String> {
    val uri = runCatching { URI(base) }.getOrNull() ?: return emptyList()
    val origin = "${uri.scheme}://${uri.host}" +
        if (uri.port > 0) ":${uri.port}" else ""
    val paths = mutableListOf(
        "/feed", "/feed.xml", "/rss", "/rss.xml", "/atom.xml", "/index.xml",
        "/?feed=rss2", "/feeds/posts/default?alt=rss", "/feeds/posts/default",
    )
    val dir = uri.path.orEmpty().substringBeforeLast('/', "")
    if (dir.isNotEmpty() && dir != "/") {
        paths.addAll(0, listOf("$dir/feed", "$dir/feed.xml", "$dir/rss.xml", "$dir/atom.xml"))
    }
    return paths.map { origin + it }.distinct().filter { it != base }
}

internal data class FeedCandidate(val url: String, val title: String, val rows: List<FeedRow>)

/** Among valid candidates prefer one that names itself; keep declared order. */
internal fun chooseFeedCandidate(candidates: List<FeedCandidate>): FeedCandidate? =
    candidates.firstOrNull { it.title.isNotBlank() } ?: candidates.firstOrNull()

private fun tryCandidate(url: String, sourceName: String, deadlineMs: Long = 45_000): FeedCandidate? {
    val download = downloadFeed(url, connectMs = 5_000, readMs = 8_000, maxBytes = 2 * 1024 * 1024,
        deadlineMs = deadlineMs)
    val bytes = download.bytes ?: return null
    val probe = FeedSource(sourceName.ifBlank { FeedSource.hostOf(url) }, download.finalUrl.ifBlank { url })
    val rows = runCatching { FeedParser.parseFeed(bytes, probe) }.getOrNull()
        ?.takeIf { it.isNotEmpty() } ?: return null
    val title = runCatching { FeedParser.feedTitle(bytes) }.getOrDefault("")
    return FeedCandidate(probe.url, title, rows)
}

/**
 * Resolve what the user typed (or a saved source that now fails) to a working
 * feed URL. The typed address itself is tried first, https upgrade included;
 * only when it is not a feed do we look at the page and the usual paths.
 */
internal fun resolveFeedUrl(raw: String, sourceName: String = "",
    xInstances: List<String> = DefaultXInstances,
    deadlineMs: Long = 45_000, shouldContinue: () -> Boolean = { true }): FeedResolution {
    val normalized = normalizeFeedInput(raw) ?: return FeedResolution.NotFound
    if (deadlineMs <= 0L) return FeedResolution.NotFound
    val deadline = monotonicFeedMillis() + deadlineMs
    // Social/video profiles first: YouTube official RSS, Reddit, Mastodon,
    // Bluesky, GitHub, and X through the configured public instances.
    for (candidate in socialFeedCandidates(normalized, xInstances)) {
        if (!shouldContinue() || monotonicFeedMillis() >= deadline) break
        tryCandidate(candidate, sourceName, deadline - monotonicFeedMillis())?.let { found ->
            return FeedResolution.Found(found.url, found.title, found.rows, corrected = true)
        }
    }
    // YouTube @handle/user/custom addresses need the channel id from the page.
    if (isYouTubeHandleUrl(normalized) && shouldContinue()) {
        val page = downloadBytesResult(normalized, "text/html,application/xhtml+xml",
            maxBytes = 1536 * 1024, connectMs = 5_000, readMs = 8_000,
            deadlineMs = deadline - monotonicFeedMillis())
        val channelId = page.bytes?.let {
            youtubeChannelIdFromHtml(String(it, Charsets.UTF_8)) }
        if (channelId != null) {
            tryCandidate("https://www.youtube.com/feeds/videos.xml?channel_id=$channelId",
                sourceName, deadline - monotonicFeedMillis())?.let { found ->
                return FeedResolution.Found(found.url, found.title, found.rows, corrected = true)
            }
        }
    }
    if (!shouldContinue()) return FeedResolution.NotFound
    tryCandidate(normalized, sourceName, deadline - monotonicFeedMillis())?.let { candidate ->
        return FeedResolution.Found(candidate.url, candidate.title, candidate.rows,
            corrected = candidate.url != normalized)
    }
    if (!shouldContinue() || monotonicFeedMillis() >= deadline) return FeedResolution.NotFound
    // Not a feed itself: read the page (bounded) for declared feeds.
    val page = downloadBytesResult(normalized, "text/html,application/xhtml+xml",
        maxBytes = 1024 * 1024, connectMs = 5_000, readMs = 8_000,
        deadlineMs = deadline - monotonicFeedMillis())
    val pageUrl = page.finalUrl.ifBlank { normalized }
    val declared = page.bytes?.let {
        declaredFeedLinks(String(it, Charsets.UTF_8), pageUrl)
    }.orEmpty()
    val valid = mutableListOf<FeedCandidate>()
    for (url in (declared + commonFeedPaths(pageUrl)).distinct().take(16)) {
        // Cancellation is honoured between candidates; one in-flight
        // download is bounded by its own timeouts/deadline.
        if (!shouldContinue() || monotonicFeedMillis() >= deadline) break
        tryCandidate(url, sourceName, deadline - monotonicFeedMillis())?.let { valid.add(it) }
        // A declared feed that validates is the site's own answer; stop there.
        if (valid.isNotEmpty() && url in declared) break
        if (valid.size >= 3) break
    }
    val chosen = chooseFeedCandidate(valid) ?: return FeedResolution.NotFound
    return FeedResolution.Found(chosen.url, chosen.title, chosen.rows, corrected = true)
}
