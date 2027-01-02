package com.galaxyrio.gracelauncher.data

import java.text.Normalizer
import java.util.Locale

internal fun feedSearchText(value: String): String =
    Normalizer.normalize(value.lowercase(Locale.ROOT), Normalizer.Form.NFD)
        .replace(Regex("\\p{M}+"), "")

internal data class FeedSearchTerm(val field: String?, val value: String, val exclude: Boolean)

internal fun parseFeedSearch(query: String): List<FeedSearchTerm> {
    val pattern = Regex("""(-)?(?:(title|source|tag|is):)?(?:"([^"]+)"|(\S+))""", RegexOption.IGNORE_CASE)
    return pattern.findAll(query.take(240)).mapNotNull { match ->
        val value = feedSearchText(match.groupValues[3].ifEmpty { match.groupValues[4] }.trim())
        if (value.isBlank()) null else FeedSearchTerm(
            match.groupValues[2].lowercase(Locale.ROOT).ifEmpty { null }, value,
            match.groupValues[1].isNotEmpty())
    }.take(24).toList()
}

internal fun advancedFeedSearch(articles: List<FeedArticle>, query: String,
    library: FeedLibraryState): List<FeedArticle> {
    val terms = parseFeedSearch(query)
    if (terms.isEmpty()) return articles
    return articles.filter { article ->
        val state = library.stateOf(article)
        val title = feedSearchText(article.title)
        val source = feedSearchText(article.source)
        val tags = state.tags.map(::feedSearchText)
        val summary = feedSearchText(article.summary)
        terms.all { term ->
            val matches = when (term.field) {
                "title" -> title.contains(term.value)
                "source" -> source.contains(term.value)
                "tag" -> tags.any { it.contains(term.value) }
                "is" -> when (term.value) {
                    "read", "leido" -> state.read
                    "unread", "noleido" -> !state.read
                    "starred", "favorito" -> state.starred
                    "saved", "guardado" -> state.savedPage
                    "later", "pendiente" -> state.readLater
                    else -> false
                }
                else -> title.contains(term.value) || source.contains(term.value) ||
                    summary.contains(term.value) || tags.any { it.contains(term.value) }
            }
            if (term.exclude) !matches else matches
        }
    }
}

/** Conservative local similarity, only suggestions; never delete or merge news. */
internal fun relatedFeedArticles(article: FeedArticle, candidates: List<FeedArticle>): List<FeedArticle> {
    fun tokens(title: String) = feedSearchText(title)
        .split(Regex("[^\\p{L}\\p{N}]+"))
        .filter { it.length >= 4 && it !in setOf("para", "como", "sobre", "with", "from", "this", "that", "esta", "este", "entre") }
        .toSet()
    val anchor = tokens(article.title)
    if (anchor.size < 3) return emptyList()
    return candidates.asSequence()
        .filter { it.libraryKey() != article.libraryKey() && it.source != article.source }
        .filter { it.published <= 0L || article.published <= 0L ||
            kotlin.math.abs(it.published.toDouble() - article.published.toDouble()) <= 3 * 86_400_000.0 }
        .mapNotNull {
            val words = tokens(it.title)
            val common = anchor.intersect(words).size
            val score = common.toDouble() / (anchor + words).size.coerceAtLeast(1)
            if (common >= 3 && score >= .45) it to score else null
        }
        .sortedByDescending { it.second }.map { it.first }
        .distinctBy { it.libraryKey() }.take(8).toList()
}
