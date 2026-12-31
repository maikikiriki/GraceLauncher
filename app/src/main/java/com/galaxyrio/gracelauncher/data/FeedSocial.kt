package com.galaxyrio.gracelauncher.data

import java.net.URI

/**
 * Maximum source compatibility: turn a profile/channel/page address people
 * actually paste into the public feed behind it. Pure and unit-testable;
 * every candidate is still validated by parsing it in the resolver.
 *
 * YouTube uses its official RSS. X/Twitter has no official feed: it only
 * works through a public Nitter/RSSHub-style instance the user configures,
 * and only while that instance answers — never guaranteed.
 */

internal val DefaultXInstances: List<String> = listOf(
    "https://nitter.net",
    "https://rsshub.app/twitter/user/{user}",
)

private fun hostOf(url: String): String =
    runCatching { URI(url).host?.lowercase()?.removePrefix("www.") }.getOrNull().orEmpty()

private fun pathSegments(url: String): List<String> =
    runCatching { URI(url).path.orEmpty() }.getOrDefault("")
        .split('/').filter { it.isNotBlank() }

private fun queryParam(url: String, name: String): String? =
    runCatching { URI(url).rawQuery }.getOrNull()?.split('&')
        ?.firstOrNull { it.substringBefore('=') == name }
        ?.substringAfter('=', "")?.takeIf { it.isNotBlank() }

/** YouTube channel/playlist address -> official RSS; handle needs the page. */
internal fun youtubeFeedCandidates(url: String): List<String> {
    val host = hostOf(url)
    if (host !in listOf("youtube.com", "m.youtube.com", "music.youtube.com")) return emptyList()
    val segments = pathSegments(url)
    val list = queryParam(url, "list")
    return buildList {
        if (segments.size >= 2 && segments[0] == "channel" &&
            segments[1].startsWith("UC")) {
            add("https://www.youtube.com/feeds/videos.xml?channel_id=${segments[1]}")
        }
        if (!list.isNullOrBlank() && list.all { it.isLetterOrDigit() || it in "_-" }) {
            add("https://www.youtube.com/feeds/videos.xml?playlist_id=$list")
        }
    }
}

internal fun isYouTubeHandleUrl(url: String): Boolean {
    val host = hostOf(url)
    if (host !in listOf("youtube.com", "m.youtube.com")) return false
    val segments = pathSegments(url)
    return segments.isNotEmpty() && (segments[0].startsWith("@") ||
        segments[0] in listOf("user", "c"))
}

/** Channel id embedded in a YouTube channel page, for @handle addresses. */
internal fun youtubeChannelIdFromHtml(html: String): String? {
    val patterns = listOf(
        Regex("\"channelId\"\\s*:\\s*\"(UC[\\w-]{10,})\""),
        Regex("\"externalId\"\\s*:\\s*\"(UC[\\w-]{10,})\""),
        Regex("youtube\\.com/channel/(UC[\\w-]{10,})"),
        Regex("feeds/videos\\.xml\\?channel_id=(UC[\\w-]{10,})"),
    )
    for (pattern in patterns) pattern.find(html.take(1_500_000))
        ?.groupValues?.get(1)?.let { return it }
    return null
}

internal fun youtubeVideoId(link: String): String? {
    val host = hostOf(link)
    val segments = pathSegments(link)
    val id = when {
        host == "youtu.be" -> segments.firstOrNull()
        host in listOf("youtube.com", "m.youtube.com", "music.youtube.com") ->
            queryParam(link, "v") ?: segments.takeIf { it.size >= 2 && it[0] in
                listOf("shorts", "embed", "live") }?.get(1)
        else -> null
    }
    return id?.takeIf { it.length in 6..20 && it.all { c -> c.isLetterOrDigit() || c in "_-" } }
}

internal fun isXProfileUrl(url: String): Boolean {
    val host = hostOf(url)
    if (host !in listOf("x.com", "twitter.com", "mobile.twitter.com")) return false
    val segments = pathSegments(url)
    return segments.size == 1 && segments[0].matches(Regex("[A-Za-z0-9_]{1,15}")) &&
        segments[0].lowercase() !in listOf("home", "explore", "search", "notifications",
            "messages", "settings", "login", "signup", "i")
}

internal fun xUsername(url: String): String? =
    if (isXProfileUrl(url)) pathSegments(url)[0] else null

/** Instance templates: `{user}` placeholder, else Nitter-style /user/rss. */
internal fun xFeedCandidates(url: String, instances: List<String>): List<String> {
    val user = xUsername(url) ?: return emptyList()
    return instances.mapNotNull { instance ->
        val base = instance.trim().trimEnd('/')
        if (base.isEmpty()) null
        else if ("{user}" in base) base.replace("{user}", user)
        else "$base/$user/rss"
    }.mapNotNull { webLink(it) }.distinct()
}

/**
 * Feed candidates for Reddit, Mastodon, Bluesky, GitHub and YouTube/X.
 * Blogs and podcasts fall through to the generic resolver (declared feed
 * plus usual paths), which already covers WordPress/Blogger/JSON Feed.
 */
internal fun socialFeedCandidates(url: String, xInstances: List<String>): List<String> {
    val host = hostOf(url)
    val segments = pathSegments(url)
    val candidates = mutableListOf<String>()
    candidates += youtubeFeedCandidates(url)
    candidates += xFeedCandidates(url, xInstances)
    when {
        host in listOf("reddit.com", "old.reddit.com") && segments.size >= 2 &&
            segments[0] in listOf("r", "user", "u") -> {
            val kind = if (segments[0] == "r") "r" else "user"
            candidates += "https://www.reddit.com/$kind/${segments[1]}/.rss"
        }
        host == "bsky.app" && segments.size >= 2 && segments[0] == "profile" -> {
            candidates += "https://bsky.app/profile/${segments[1]}/rss"
        }
        host == "github.com" && segments.size == 1 -> {
            candidates += "https://github.com/${segments[0]}.atom"
        }
        host == "github.com" && segments.size >= 2 -> {
            candidates += "https://github.com/${segments[0]}/${segments[1]}/releases.atom"
            candidates += "https://github.com/${segments[0]}/${segments[1]}/commits.atom"
        }
        // Mastodon and friends: instance/@user publishes @user.rss.
        segments.size == 1 && segments[0].startsWith("@") && host.contains('.') -> {
            candidates += "https://$host/${segments[0]}.rss"
        }
    }
    return candidates.mapNotNull { webLink(it) }.distinct()
}
