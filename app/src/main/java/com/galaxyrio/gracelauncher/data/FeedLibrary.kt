package com.galaxyrio.gracelauncher.data

import org.json.JSONArray
import org.json.JSONObject

/**
 * Local, account-free Inoreader-style library state for the built-in feed.
 * Everything lives on the device inside [FeedScreenSettings] (so it rides the
 * launcher backup); nothing here talks to Inoreader or any other service.
 * Pure helpers are kept free of Android APIs so they are unit-testable.
 */

/** Stable identity of an article across refreshes: its link, else its id. */
internal fun FeedArticle.libraryKey(): String =
    link.trim().ifEmpty { "id:$id" }.take(2048)

data class FeedAnnotation(
    val quote: String = "",
    val note: String = "",
    val created: Long = 0L,
)

data class FeedArticleState(
    val read: Boolean = false,
    val readLater: Boolean = false,
    val starred: Boolean = false,
    val savedPage: Boolean = false,
    val hidden: Boolean = false,
    val tags: List<String> = emptyList(),
    val annotations: List<FeedAnnotation> = emptyList(),
    val highlights: List<String> = emptyList(),
    /** When the article was last opened/read; 0 = never (read history). */
    val readAt: Long = 0L,
) {
    val isDefault: Boolean
        get() = !read && !readLater && !starred && !savedPage && !hidden &&
            tags.isEmpty() && annotations.isEmpty() && highlights.isEmpty() && readAt == 0L
}

/** Snapshot kept so library sections survive the 100-article cache rotation. */
data class SavedFeedArticle(
    val key: String,
    val source: String,
    val title: String,
    val summary: String,
    val published: Long,
    val link: String,
    val imageUrl: String = "",
    val iconUrl: String = "",
    val sourceUrl: String = "",
    val articleId: Long? = null,
    val audioUrl: String = "",
) {
    fun toArticle(): FeedArticle = FeedArticle(
        id = articleId ?: key.removePrefix("id:").toLongOrNull() ?: key.hashCode().toLong(), source = source, title = title, summary = summary,
        published = published, link = link, icon = iconUrl.isNotEmpty(),
        image = imageUrl.isNotEmpty(), imageUrl = imageUrl, iconUrl = iconUrl, sourceUrl = sourceUrl, audioUrl = audioUrl,
    )
}

internal fun FeedArticle.snapshot(): SavedFeedArticle = SavedFeedArticle(
    key = libraryKey(), source = source.take(256), title = title.take(1024),
    summary = summary.take(1024), published = published, link = link.take(2048),
    imageUrl = imageUrl.take(2048), iconUrl = iconUrl.take(2048), sourceUrl = sourceUrl.take(4096), articleId = id, audioUrl = audioUrl.take(4096),
)

enum class FeedRuleAction { Tag, MarkRead, Star, Hide, Notify }

data class FeedRule(
    val id: String,
    /** Word/phrase matched in title+summary; empty matches every article. */
    val pattern: String = "",
    /** Source name matched (contains, case-insensitive); empty = any source. */
    val sourcePattern: String = "",
    val action: FeedRuleAction = FeedRuleAction.Tag,
    val tag: String = "",
    val enabled: Boolean = true,
) {
    fun matches(article: FeedArticle): Boolean {
        if (!enabled) return false
        if (sourcePattern.isNotBlank() &&
            !article.source.contains(sourcePattern.trim(), ignoreCase = true)) return false
        if (pattern.isBlank()) return true
        val needle = pattern.trim()
        return article.title.contains(needle, ignoreCase = true) ||
            article.summary.contains(needle, ignoreCase = true)
    }
}

data class FeedLibraryState(
    val states: Map<String, FeedArticleState> = emptyMap(),
    val saved: Map<String, SavedFeedArticle> = emptyMap(),
    val rules: List<FeedRule> = emptyList(),
    /** Focus words highlighted wherever they appear in the list/reader. */
    val focuses: List<String> = emptyList(),
    /** Allow filter: when non-empty, only articles matching a word show. */
    val allowWords: List<String> = emptyList(),
    /** Block filter: articles matching a word never show in the news list. */
    val blockWords: List<String> = emptyList(),
    /** In-app notices raised by Notify rules on the last refresh. */
    val notices: List<String> = emptyList(),
    val dedupe: Boolean = true,
) {
    fun stateOf(article: FeedArticle): FeedArticleState =
        states[article.libraryKey()] ?: FeedArticleState()

    fun stateOfKey(key: String): FeedArticleState = states[key] ?: FeedArticleState()

    /** Sets one article state, keeping a snapshot while it matters. */
    fun withState(article: FeedArticle, change: (FeedArticleState) -> FeedArticleState): FeedLibraryState =
        withStates(listOf(article), change)

    fun withStates(articles: List<FeedArticle>, change: (FeedArticleState) -> FeedArticleState): FeedLibraryState {
        if (articles.isEmpty()) return this
        val updatedStates = states.toMutableMap()
        val updatedSaved = saved.toMutableMap()
        for (article in articles.distinctBy { it.libraryKey() }) {
            val key = article.libraryKey()
            val old = updatedStates[key] ?: FeedArticleState()
            val next = change(old).normalized()
            if (next == old) continue
            updatedStates.remove(key)
            if (!next.isDefault) updatedStates[key] = next
            val keepSnapshot = next.readLater || next.starred || next.savedPage ||
                next.tags.isNotEmpty() || next.annotations.isNotEmpty() ||
                next.highlights.isNotEmpty() || next.readAt > 0L
            val previous = updatedSaved.remove(key)
            if (keepSnapshot) updatedSaved[key] = previous ?: article.snapshot()
        }
        return copy(states = updatedStates, saved = updatedSaved).normalized()
    }

    val allTags: List<String>
        get() = states.values.flatMap { it.tags }.distinct().sorted()

    private fun protected(key: String): Boolean = states[key]?.let {
        it.readLater || it.starred || it.savedPage || it.tags.isNotEmpty() ||
            it.annotations.isNotEmpty() || it.highlights.isNotEmpty()
    } == true

    private fun <T> retain(entries: Map<String, T>, limit: Int): Map<String, T> {
        val pinned = entries.filterKeys(::protected)
        val ordinary = entries.filterKeys { !protected(it) }.entries.toList()
            .takeLast((limit - pinned.size).coerceAtLeast(0))
        // Explicit user saves are not silently evicted by ordinary reading history.
        return (ordinary + pinned.entries).associate { it.key to it.value }
    }

    fun normalized(): FeedLibraryState = copy(
        states = retain(states.filterValues { !it.isDefault }, MaxStates)
            .mapValues { it.value.normalized() },
        saved = retain(saved.filterKeys { it in states }, MaxSaved),
        rules = rules.take(MaxRules).map { it.copy(
            pattern = it.pattern.take(120), sourcePattern = it.sourcePattern.take(120),
            tag = it.tag.trim().take(40)) },
        focuses = cleanWords(focuses), allowWords = cleanWords(allowWords),
        blockWords = cleanWords(blockWords),
        notices = notices.takeLast(20).map { it.take(300) },
    )

    fun encode(): JSONObject = JSONObject().apply {
        put("states", JSONObject().apply {
            states.forEach { (key, state) -> put(key, state.encode()) }
        })
        put("saved", JSONArray().apply {
            saved.values.forEach { item -> put(JSONObject().apply {
                put("key", item.key); put("source", item.source); put("title", item.title)
                put("summary", item.summary); put("published", item.published)
                put("link", item.link); put("imageUrl", item.imageUrl); put("iconUrl", item.iconUrl)
                put("sourceUrl", item.sourceUrl); item.articleId?.let { put("articleId", it) }
                put("audioUrl", item.audioUrl)
            }) }
        })
        put("rules", JSONArray().apply {
            rules.forEach { rule -> put(JSONObject().apply {
                put("id", rule.id); put("pattern", rule.pattern)
                put("sourcePattern", rule.sourcePattern); put("action", rule.action.name)
                put("tag", rule.tag); put("enabled", rule.enabled)
            }) }
        })
        put("focuses", JSONArray(focuses))
        put("allowWords", JSONArray(allowWords))
        put("blockWords", JSONArray(blockWords))
        put("notices", JSONArray(notices))
        put("dedupe", dedupe)
    }

    companion object {
        const val MaxStates = 1000
        const val MaxSaved = 500
        const val MaxRules = 100

        fun cleanWords(words: List<String>): List<String> =
            words.map { it.trim().take(60) }.filter { it.isNotEmpty() }.distinct().take(100)

        fun decode(data: JSONObject?): FeedLibraryState {
            if (data == null) return FeedLibraryState()
            return runCatching {
                val statesJson = data.optJSONObject("states")
                val states = buildMap {
                    statesJson?.keys()?.forEach { key ->
                        statesJson.optJSONObject(key)?.let { put(key, decodeArticleState(it)) }
                    }
                }
                val savedArray = data.optJSONArray("saved")
                val saved = buildMap {
                    if (savedArray != null) for (i in 0 until savedArray.length()) {
                        val item = savedArray.optJSONObject(i) ?: continue
                        val key = item.optString("key").take(2048)
                        if (key.isEmpty()) continue
                        put(key, SavedFeedArticle(
                            key = key, source = item.optString("source").take(256),
                            title = item.optString("title").take(1024),
                            summary = item.optString("summary").take(1024),
                            published = item.optLong("published"),
                            link = item.optString("link").take(2048),
                            imageUrl = item.optString("imageUrl").take(2048),
                            iconUrl = item.optString("iconUrl").take(2048),
                            sourceUrl = item.optString("sourceUrl").take(4096),
                            articleId = if (item.has("articleId")) item.optLong("articleId") else null,
                            audioUrl = safeFeedWebLink(item.optString("audioUrl").take(4096))
                                ?.takeIf { it.startsWith("https://", true) }.orEmpty(),
                        ))
                    }
                }
                val rulesArray = data.optJSONArray("rules")
                val rules = buildList {
                    if (rulesArray != null) for (i in 0 until minOf(rulesArray.length(), MaxRules)) {
                        val item = rulesArray.optJSONObject(i) ?: continue
                        add(FeedRule(
                            id = item.optString("id").take(64).ifEmpty { "rule-$i" },
                            pattern = item.optString("pattern").take(120),
                            sourcePattern = item.optString("sourcePattern").take(120),
                            action = FeedRuleAction.entries.firstOrNull {
                                it.name == item.optString("action") } ?: FeedRuleAction.Tag,
                            tag = item.optString("tag").take(40),
                            enabled = item.optBoolean("enabled", true),
                        ))
                    }
                }
                fun words(name: String): List<String> {
                    val array = data.optJSONArray(name) ?: return emptyList()
                    return cleanWords((0 until minOf(array.length(), 100)).map { array.optString(it) })
                }
                FeedLibraryState(
                    states = states, saved = saved, rules = rules,
                    focuses = words("focuses"), allowWords = words("allowWords"),
                    blockWords = words("blockWords"),
                    notices = data.optJSONArray("notices")?.let { array ->
                        (0 until minOf(array.length(), 20)).map { array.optString(it).take(300) }
                    }.orEmpty(),
                    dedupe = data.optBoolean("dedupe", true),
                ).normalized()
            }.getOrDefault(FeedLibraryState())
        }
    }
}

internal fun FeedArticleState.normalized(): FeedArticleState = copy(
    tags = tags.map { it.trim().take(40) }.filter { it.isNotEmpty() }.distinct().take(30),
    annotations = annotations.takeLast(100).map {
        it.copy(quote = it.quote.take(2000), note = it.note.take(2000)) },
    highlights = highlights.map { it.take(2000) }.filter { it.isNotBlank() }.distinct().take(100),
)

private fun FeedArticleState.encode(): JSONObject = JSONObject().apply {
    put("read", read); put("readLater", readLater); put("starred", starred)
    put("savedPage", savedPage); put("hidden", hidden); put("readAt", readAt)
    put("tags", JSONArray(tags)); put("highlights", JSONArray(highlights))
    put("annotations", JSONArray().apply {
        annotations.forEach { annotation -> put(JSONObject().apply {
            put("quote", annotation.quote); put("note", annotation.note)
            put("created", annotation.created)
        }) }
    })
}

private fun decodeArticleState(data: JSONObject): FeedArticleState {
    fun strings(name: String): List<String> {
        val array = data.optJSONArray(name) ?: return emptyList()
        return (0 until minOf(array.length(), 100)).map { array.optString(it) }
    }
    val annotationsArray = data.optJSONArray("annotations")
    return FeedArticleState(
        read = data.optBoolean("read"), readLater = data.optBoolean("readLater"),
        starred = data.optBoolean("starred"), savedPage = data.optBoolean("savedPage"),
        hidden = data.optBoolean("hidden"), readAt = data.optLong("readAt"),
        tags = strings("tags"), highlights = strings("highlights"),
        annotations = if (annotationsArray == null) emptyList() else
            (0 until minOf(annotationsArray.length(), 100)).mapNotNull { i ->
                annotationsArray.optJSONObject(i)?.let {
                    FeedAnnotation(it.optString("quote"), it.optString("note"), it.optLong("created"))
                }
            },
    ).normalized()
}

/** Applies enabled rules to fresh articles; returns new library + notices. */
internal fun FeedLibraryState.applyRules(articles: List<FeedArticle>): FeedLibraryState {
    if (rules.none { it.enabled }) return this
    var result = this
    val raised = mutableListOf<String>()
    for (article in articles) {
        for (rule in rules) {
            if (!rule.matches(article)) continue
            when (rule.action) {
                FeedRuleAction.Tag -> if (rule.tag.isNotBlank()) result = result.withState(article) {
                    it.copy(tags = it.tags + rule.tag) }
                FeedRuleAction.MarkRead -> result = result.withState(article) { it.copy(read = true) }
                FeedRuleAction.Star -> result = result.withState(article) { it.copy(starred = true) }
                FeedRuleAction.Hide -> result = result.withState(article) { it.copy(hidden = true) }
                FeedRuleAction.Notify -> {
                    val notice = "${article.source}: ${article.title}".take(300)
                    if (notice !in result.notices && notice !in raised) raised += notice
                }
            }
        }
    }
    return if (raised.isEmpty()) result
        else result.copy(notices = (result.notices + raised).takeLast(20))
}

/** Same story from several feeds: same link, or same normalized title. */
internal fun dedupeArticles(articles: List<FeedArticle>): List<FeedArticle> {
    val seen = mutableSetOf<String>()
    return articles.filter { article ->
        val linkKey = article.link.trim().lowercase()
            .substringBefore('?').trimEnd('/')
        val titleKey = article.title.lowercase()
            .replace(Regex("[^\\p{L}\\p{N} ]"), " ").replace(Regex("\\s+"), " ").trim()
        val key = when {
            linkKey.isNotEmpty() -> "l:$linkKey"
            titleKey.length >= 12 -> "t:$titleKey"
            else -> "id:${article.id}"
        }
        // A repeated title under a different link is the same story too.
        val titleSeen = titleKey.length >= 24 && "t:$titleKey" in seen
        if (key in seen || titleSeen) false else {
            seen += key
            if (titleKey.length >= 24) seen += "t:$titleKey"
            true
        }
    }
}

internal fun articleMatchesWords(article: FeedArticle, words: List<String>): Boolean =
    words.any { word ->
        article.title.contains(word, ignoreCase = true) ||
            article.summary.contains(word, ignoreCase = true) ||
            article.source.contains(word, ignoreCase = true)
    }

/** Allow/block word filters for the news list (library sections ignore them). */
internal fun FeedLibraryState.passesFilters(article: FeedArticle): Boolean {
    if (stateOf(article).hidden) return false
    if (allowWords.isNotEmpty() && !articleMatchesWords(article, allowWords)) return false
    if (blockWords.isNotEmpty() && articleMatchesWords(article, blockWords)) return false
    return true
}

internal fun sortArticles(articles: List<FeedArticle>, oldestFirst: Boolean): List<FeedArticle> =
    if (oldestFirst) articles.sortedWith(
        compareBy<FeedArticle> { if (it.published > 0) it.published else Long.MAX_VALUE }
            .thenBy { it.id })
    else articles.sortedWith(
        compareByDescending<FeedArticle> { it.published }.thenByDescending { it.id })

/** Local search over title, summary and source; every word must match. */
internal fun searchArticles(articles: List<FeedArticle>, query: String): List<FeedArticle> {
    val words = query.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    if (words.isEmpty()) return articles
    return articles.filter { article ->
        val haystack = "${article.title}\n${article.summary}\n${article.source}"
        words.all { haystack.contains(it, ignoreCase = true) }
    }
}

/** Ranges of [words] inside [text], merged, for focus highlighting. */
internal fun focusRanges(text: String, words: List<String>): List<IntRange> {
    if (text.isEmpty() || words.isEmpty()) return emptyList()
    val ranges = mutableListOf<IntRange>()
    for (word in words) {
        val needle = word.trim()
        if (needle.isEmpty()) continue
        var from = 0
        while (true) {
            val index = text.indexOf(needle, from, ignoreCase = true)
            if (index < 0) break
            ranges += index until index + needle.length
            from = index + needle.length
            if (ranges.size >= 200) break
        }
    }
    if (ranges.isEmpty()) return emptyList()
    val sorted = ranges.sortedBy { it.first }
    val merged = mutableListOf(sorted.first())
    for (range in sorted.drop(1)) {
        val last = merged.last()
        if (range.first <= last.last + 1) merged[merged.lastIndex] = last.first..maxOf(last.last, range.last)
        else merged += range
    }
    return merged
}

/** Sentences of a text, keeping short ones glued to the previous. */
internal fun splitSentences(text: String): List<String> {
    val clean = text.replace(Regex("\\s+"), " ").trim()
    if (clean.isEmpty()) return emptyList()
    val parts = Regex("[^.!?…]+[.!?…]+[\"»”')]*|[^.!?…]+$").findAll(clean)
        .map { it.value.trim() }.filter { it.isNotEmpty() }.toList()
    val result = mutableListOf<String>()
    for (part in parts) {
        if (part.length < 25 && result.isNotEmpty()) result[result.lastIndex] += " $part"
        else result += part
    }
    return result
}

/**
 * Extractive summary: the sentences sharing most vocabulary with the whole
 * text, in original order. Clearly local; used when no BYOK AI is configured.
 */
internal fun extractiveSummary(text: String, maxSentences: Int = 4): String {
    val sentences = splitSentences(text)
    if (sentences.size <= maxSentences) return sentences.joinToString(" ")
    val stop = setOf("para", "como", "pero", "esta", "este", "esto", "con", "los", "las",
        "una", "unos", "unas", "del", "que", "por", "más", "muy", "sin", "sobre", "también",
        "the", "and", "for", "with", "that", "this", "from", "are", "was", "were")
    fun wordsOf(value: String) = value.lowercase()
        .split(Regex("[^\\p{L}\\p{N}]+")).filter { it.length > 3 && it !in stop }
    val frequency = wordsOf(text).groupingBy { it }.eachCount()
    val scored = sentences.mapIndexed { index, sentence ->
        val words = wordsOf(sentence).distinct()
        val score = if (words.isEmpty()) 0.0
            else words.sumOf { (frequency[it] ?: 0).toDouble() } / words.size
        index to score
    }
    val chosen = scored.sortedByDescending { it.second }.take(maxSentences)
        .map { it.first }.sorted()
    return chosen.joinToString(" ") { sentences[it] }
}

/**
 * Local full-text extraction from an article web page: drop chrome
 * (script/style/nav/header/footer/aside/forms), keep paragraph-like blocks.
 * Heuristic by design; the reader says so and keeps "open original".
 */
internal fun extractArticleText(html: String): String {
    var work = html.take(2_000_000)
    work = work.replace(Regex("(?is)<!--.*?-->"), " ")
    for (tag in listOf("script", "style", "noscript", "nav", "header", "footer",
        "aside", "form", "button", "svg", "iframe", "figure")) {
        work = work.replace(Regex("(?is)<$tag\\b[^>]*>.*?</$tag>"), " ")
    }
    // Prefer the densest <article>/<main> when present.
    val main = Regex("(?is)<(article|main)\\b[^>]*>(.*?)</\\1>").findAll(work)
        .maxByOrNull { it.groupValues[2].length }?.groupValues?.get(2)
    if (!main.isNullOrBlank() && main.length > 400) work = main
    val blocks = Regex("(?is)<(p|h2|h3|li|blockquote)\\b[^>]*>(.*?)</\\1>")
        .findAll(work).map { decodeHtmlText(it.groupValues[2]) }
        .filter { it.length >= 40 }.distinct().toList()
    val text = if (blocks.sumOf { it.length } >= 300) blocks.joinToString("\n\n")
        else decodeHtmlText(work.replace(Regex("(?i)</(p|div|br|li|h[1-6])>"), "\n\n"))
    return text.replace(Regex("\n{3,}"), "\n\n").trim().take(60_000)
}

internal fun decodeHtmlText(html: String): String {
    var text = html.replace(Regex("(?is)<br\\s*/?>"), "\n")
        .replace(Regex("(?s)<[^>]+>"), " ")
    val entities = mapOf(
        "&amp;" to "&", "&lt;" to "<", "&gt;" to ">", "&quot;" to "\"",
        "&#39;" to "'", "&apos;" to "'", "&nbsp;" to " ", "&ntilde;" to "ñ",
        "&Ntilde;" to "Ñ", "&aacute;" to "á", "&eacute;" to "é", "&iacute;" to "í",
        "&oacute;" to "ó", "&uacute;" to "ú", "&uuml;" to "ü", "&iexcl;" to "¡",
        "&iquest;" to "¿", "&hellip;" to "…", "&mdash;" to "—", "&ndash;" to "–",
        "&laquo;" to "«", "&raquo;" to "»", "&ldquo;" to "“", "&rdquo;" to "”",
    )
    for ((entity, value) in entities) text = text.replace(entity, value)
    text = Regex("&#(\\d+);").replace(text) { match ->
        match.groupValues[1].toIntOrNull()?.takeIf { it in 32..0x10FFFF }
            ?.let { String(Character.toChars(it)) } ?: " "
    }
    text = Regex("&#x([0-9a-fA-F]+);").replace(text) { match ->
        match.groupValues[1].toIntOrNull(16)?.takeIf { it in 32..0x10FFFF }
            ?.let { String(Character.toChars(it)) } ?: " "
    }
    return text.replace(Regex("[ \\t]+"), " ").replace(Regex(" *\n *"), "\n").trim()
}
