package com.galaxyrio.gracelauncher.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.ui.graphics.ImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.net.URI

internal data class FeedArticle(
    val id: Long,
    val source: String,
    val title: String,
    val summary: String,
    val published: Long,
    val link: String,
    val icon: Boolean,
    val image: Boolean,
    val sampleBody: String? = null,
    val mediaVersion: Long = 0L,
    val inlineImages: List<InlineImage>? = null,
)

/** The built-in feed opens originals in the browser; no extension app is needed. */
internal fun Context.openOriginal(article: FeedArticle): Boolean {
    val link = webLink(article.link) ?: return false
    return runCatching {
        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(link))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    }.getOrDefault(false)
}

internal data class FeedRefresh(
    val articles: List<FeedArticle>?,
    val failures: List<FeedSourceFailure> = emptyList(),
    val totalSources: Int = 0,
)

/**
 * Downloads every configured source (at most 4 at once) and replaces the local
 * cache. Articles are null when nothing usable came back, so the caller keeps
 * the previous snapshot; failures always carry the per-source cause.
 */
internal suspend fun Context.refreshBuiltInFeed(sources: List<FeedSource>): FeedRefresh =
    withContext(Dispatchers.IO) {
        val clean = sources.mapNotNull { it.normalized() }.distinctBy { it.url }.take(200)
        if (clean.isEmpty()) {
            runCatching { FeedCache(this@refreshBuiltInFeed).use { it.replace(emptyList()) } }
            return@withContext FeedRefresh(emptyList())
        }
        val gate = Semaphore(4)
        val results = coroutineScope {
            clean.map { source ->
                async {
                    gate.withPermit {
                        val download = downloadFeed(source.url)
                        val bytes = download.bytes
                        if (bytes == null) {
                            null to FeedSourceFailure(source.name,
                                download.reason ?: FeedFailureReason.Network, download.httpCode)
                        } else {
                            val rows = runCatching { FeedParser.parseFeed(bytes, source) }.getOrNull()
                            when {
                                rows == null -> null to FeedSourceFailure(source.name, FeedFailureReason.Parse)
                                rows.isEmpty() -> null to FeedSourceFailure(source.name, FeedFailureReason.Empty)
                                else -> rows to null
                            }
                        }
                    }
                }
            }.awaitAll()
        }
        val failures = results.mapNotNull { it.second }
        val rows = results.mapNotNull { it.first }.flatten()
            .distinctBy { it.article.id }
            .sortedWith(compareByDescending<FeedRow> { it.article.published }.thenByDescending { it.article.id })
            .take(100)
        if (rows.isEmpty()) return@withContext FeedRefresh(null, failures, clean.size)
        runCatching { FeedCache(this@refreshBuiltInFeed).use { it.replace(rows) } }
        FeedRefresh(rows.map { it.article }, failures, clean.size)
    }

internal data class ArticleLink(val start: Int, val end: Int, val url: String)
internal data class ArticleContent(val body: String, val author: String = "", val links: List<ArticleLink> = emptyList())

internal fun webLink(value: String?): String? {
    if (value.isNullOrBlank() || value.length > 4096) return null
    val uri = runCatching { URI(value) }.getOrNull() ?: return null
    if (uri.scheme?.lowercase() !in listOf("https", "http") || uri.host.isNullOrBlank() ||
        uri.rawUserInfo != null || uri.port > 65535) return null
    return value
}

/** Ranges are ordered UTF-16 indices into the original body, including paragraph breaks. */
internal fun articleLinks(json: String?, body: String): List<ArticleLink> {
    if (json.isNullOrBlank() || json.length > 96_000) return emptyList()
    val links = runCatching { JSONArray(json) }.getOrNull() ?: return emptyList()
    return buildList {
        var previousEnd = 0
        repeat(minOf(links.length(), 128)) { i ->
            val item = links.optJSONObject(i) ?: return@repeat
            val start = item.optInt("start", -1)
            val end = item.optInt("end", -1)
            if (start < previousEnd || end <= start || end > body.length) return@repeat
            val url = webLink(item.optString("url")) ?: return@repeat
            add(ArticleLink(start, end, url))
            previousEnd = end
        }
    }
}

internal suspend fun Context.readArticle(article: FeedArticle): ArticleContent? = withContext(Dispatchers.IO) {
    runCatching { FeedCache(this@readArticle).use { it.content(article) } }.getOrNull()
}

internal data class InlineImage(val id: Long, val position: Int)

/** The built-in feed does not download article images yet. */
internal fun Context.inlineImages(article: FeedArticle): Flow<List<InlineImage>> = flowOf(emptyList())

internal suspend fun Context.readFeedImage(
    article: FeedArticle, icon: Boolean, limit: Int, inlineId: Long? = null,
): ImageBitmap? = null
