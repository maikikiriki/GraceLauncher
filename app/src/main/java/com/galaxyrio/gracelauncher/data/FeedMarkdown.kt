package com.galaxyrio.gracelauncher.data

import java.time.Instant

/** Portable Markdown: no network requests or vault discovery. */
internal fun feedMarkdown(article: FeedArticle, body: String, state: FeedArticleState): String {
    fun clean(value: String) = value.replace("\r", "").replace("\u0000", "")
    fun inline(value: String): String = clean(value).replace('\n', ' ')
        .replace("\\", "\\\\").replace("[", "\\[").replace("]", "\\]")
        .replace("<", "&lt;").replace(">", "&gt;")
    fun plain(value: String) = clean(value).replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
        .replace("![[", "\\!\\[\\[").replace("![", "\\!\\[")
    return buildString {
        appendLine("# " + inline(article.title))
        appendLine()
        appendLine("- Source: " + inline(article.source))
        if (article.published > 0) appendLine("- Published: " + Instant.ofEpochMilli(article.published))
        val link = feedShareLink(article.link)
        if (link.isNotBlank()) appendLine("- Original: " + inline(link))
        if (state.tags.isNotEmpty()) appendLine("- Tags: " + state.tags.joinToString(", ", transform = ::inline))
        appendLine()
        appendLine(plain(body.ifBlank { article.summary }).take(100_000))
        if (state.annotations.isNotEmpty() || state.highlights.isNotEmpty()) {
            appendLine()
            appendLine("## Notes / Notas")
            state.annotations.forEach {
                appendLine()
                if (it.quote.isNotBlank()) plain(it.quote).lineSequence().forEach { line -> appendLine("> " + line) }
                if (it.note.isNotBlank()) appendLine(plain(it.note))
            }
            state.highlights.forEach { appendLine("- " + inline(it)) }
        }
    }
}

internal fun feedMarkdownFilename(article: FeedArticle): String =
    article.title.replace(Regex("""[\\/:*?"<>|\p{Cntrl}]"""), "_")
        .trim().trim('.').take(80).ifBlank { "Vista-article" } + ".md"
