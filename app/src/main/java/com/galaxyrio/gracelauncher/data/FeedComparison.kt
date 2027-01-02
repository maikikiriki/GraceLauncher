package com.galaxyrio.gracelauncher.data

/** Extractive comparison of available local snippets. No factual synthesis or invented answers. */
internal data class FeedEvidence(val article: FeedArticle, val excerpt: String)

internal fun compareFeedSnippets(articles: List<FeedArticle>): List<FeedEvidence> =
    articles.distinctBy { it.libraryKey() }.take(9).mapNotNull { article ->
        val text = article.summary.trim()
        if (text.isEmpty()) null else FeedEvidence(article, extractiveSummary(text, maxSentences = 2))
    }

internal fun questionFeedSnippets(articles: List<FeedArticle>, question: String): List<FeedEvidence> {
    val common = setOf("que", "cual", "cuales", "como", "cuando", "donde", "quien", "quienes",
        "para", "sobre", "entre", "del", "las", "los", "una", "uno", "the", "what", "which",
        "when", "where", "who", "how", "with", "does", "about")
    fun words(text: String) = feedSearchText(text).split(Regex("[^\\p{L}\\p{N}]+"))
        .filter { it.length >= 2 && it !in common }.toSet()
    val keywords = words(question.take(240))
    if (keywords.isEmpty()) return emptyList()
    return articles.distinctBy { it.libraryKey() }.take(9).flatMap { article ->
        splitSentences(article.summary.take(4096)).mapNotNull { sentence ->
            val count = keywords.intersect(words(sentence)).size
            if (count > 0) FeedEvidence(article, sentence) to count else null
        }
    }.sortedByDescending { it.second }.distinctBy { it.first.article.libraryKey() }
        .take(5).map { it.first }
}
