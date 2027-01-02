package com.galaxyrio.gracelauncher.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import android.util.LruCache
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI

data class FeedArticle(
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
    val imageUrl: String = "",
    val iconUrl: String = "",
    val sourceUrl: String = "",
    val audioUrl: String = "",
)

/** The built-in feed opens originals in the browser; no extension app is needed. */
internal fun Context.openOriginal(article: FeedArticle): Boolean {
    val link = safeFeedWebLink(article.link) ?: return false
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
    /** Saved sources whose address was repaired: old URL to working URL. */
    val corrections: List<Pair<String, String>> = emptyList(),
)

internal data class FeedValidators(val etag: String = "", val lastModified: String = "")

/** Automatic repair of a dead source at most once a day; manual always may. */
internal fun feedRepairDue(lastAttemptAt: Long, now: Long, manual: Boolean): Boolean =
    manual || lastAttemptAt <= 0L || now - lastAttemptAt >= 24 * 60 * 60_000L

/** After a failed automatic refresh, wait at least 30 minutes to retry it. */
internal fun feedAutoRefreshAllowed(lastFailureAt: Long, now: Long, manual: Boolean): Boolean =
    manual || lastFailureAt <= 0L || now - lastFailureAt >= 30 * 60_000L

/**
 * Small persisted refresh state (no backup): conditional-request validators,
 * last repair attempt per source and last total failure. It holds URLs and
 * timestamps only, never article content.
 */
internal class FeedRefreshStateStore(context: Context) {
    private val file = java.io.File(context.noBackupFilesDir, "feed-refresh-state.json")
    var lastFailureAt: Long = 0L
    val repairs = mutableMapOf<String, Long>()
    val validators = mutableMapOf<String, FeedValidators>()
    val lastAttempted = java.util.concurrent.ConcurrentHashMap<String, Long>()

    init {
        runCatching {
            if (file.isFile && file.length() in 1..256_000) {
                val root = JSONObject(file.readText())
                lastFailureAt = root.optLong("lastFailureAt")
                root.optJSONObject("repairs")?.let { json ->
                    json.keys().forEach { url -> repairs[url] = json.optLong(url) }
                }
                root.optJSONObject("lastAttempted")?.let { json ->
                    json.keys().forEach { url -> lastAttempted[url] = json.optLong(url) }
                }
                // Schema 4 adds episode attachments; old 304 snapshots lack them.
                if (root.optInt("parserRevision") == 4) root.optJSONObject("validators")?.let { json ->
                    json.keys().forEach { url ->
                        val value = json.optJSONObject(url) ?: return@forEach
                        validators[url] = FeedValidators(
                            value.optString("etag").take(512), value.optString("lastModified").take(128))
                    }
                }
            }
        }
    }

    fun save() {
        runCatching {
            file.parentFile?.mkdirs()
            file.writeText(JSONObject()
                .put("parserRevision", 4)
                .put("lastFailureAt", lastFailureAt)
                .put("repairs", JSONObject().apply {
                    repairs.entries.sortedByDescending { it.value }.take(200)
                        .forEach { put(it.key, it.value) }
                })
                .put("lastAttempted", JSONObject().apply {
                    lastAttempted.entries.sortedByDescending { it.value }.take(200)
                        .forEach { put(it.key, it.value) }
                })
                .put("validators", JSONObject().apply {
                    validators.entries.take(200).forEach { (url, value) ->
                        put(url, JSONObject().put("etag", value.etag)
                            .put("lastModified", value.lastModified))
                    }
                }).toString())
        }
    }
}

internal suspend fun Context.feedLastFailureAt(): Long = withContext(Dispatchers.IO) {
    FeedRefreshStateStore(applicationContext).lastFailureAt
}

/**
 * Downloads every configured source (at most 4 at once) and replaces the local
 * cache. Articles are null when nothing usable came back, so the caller keeps
 * the previous snapshot; failures always carry the per-source cause.
 * Unchanged sources answer 304 to a conditional request and reuse their
 * cached rows. Repairing a dead source automatically happens at most once
 * a day per source; a manual refresh may always repair.
 */
internal suspend fun Context.refreshBuiltInFeed(
    sources: List<FeedSource>, manual: Boolean = false,
): FeedRefresh = withContext(Dispatchers.IO) {
    val clean = sources.mapNotNull { it.normalized() }.distinctBy { it.url }.take(200)
    if (clean.isEmpty()) {
        runCatching { FeedCache(this@refreshBuiltInFeed).use { it.replace(emptyList()) } }
        return@withContext FeedRefresh(emptyList())
    }
    val state = FeedRefreshStateStore(applicationContext)
    val job = currentCoroutineContext()[Job]
    val gate = Semaphore(4)
    val deadline = monotonicFeedMillis() + 25_000L
    fun remaining() = (deadline - monotonicFeedMillis()).coerceAtLeast(0L)
    // Rotate large subscription lists: the oldest attempted URLs go first.
    val priority = clean.sortedBy { state.lastAttempted[it.url] ?: 0L }
    val deferredUrls = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
    val nameCounts = clean.groupingBy { it.name }.eachCount()
    val unchangedUrls = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
    fun cachedRows(source: FeedSource): List<FeedRow> = runCatching {
        FeedCache(this@refreshBuiltInFeed).use { cache ->
            val rows = cache.rowsForSubscription(source.url, source.name.takeIf { nameCounts[it] == 1 })
            if (rows.isNotEmpty() && rows.all { it.article.sourceUrl == source.url && it.article.source == source.name })
                unchangedUrls.add(source.url)
            rows.map { row -> row.copy(article = row.article.copy(
                source = source.name, sourceUrl = source.url)) }
        }
    }.getOrDefault(emptyList())
    // Validators learned this round, applied only for sources that parsed.
    val learned = mutableMapOf<String, FeedValidators>()
    val byUrl = coroutineScope {
        priority.map { source ->
            async {
                gate.withPermit {
                    val budget = remaining()
                    if (budget <= 0L) {
                        deferredUrls.add(source.url)
                        return@withPermit null to FeedSourceFailure(source.name, FeedFailureReason.Timeout)
                    }
                    state.lastAttempted[source.url] = System.currentTimeMillis()
                    val known = state.validators[source.url]
                    var download = ForegroundNetwork.run {
                        downloadFeed(source.url,
                            etag = known?.etag.orEmpty(), lastModified = known?.lastModified.orEmpty(),
                            connectMs = 5_000, readMs = 5_000, deadlineMs = minOf(budget, 15_000L))
                    }
                    if (download.notModified) {
                        val cachedRows = cachedRows(source)
                        if (cachedRows.isNotEmpty()) {
                            return@withPermit cachedRows to null
                        }
                        // Nothing cached to reuse (cleared cache, renamed
                        // source): ask again without validators.
                        download = ForegroundNetwork.run {
                            downloadFeed(source.url, connectMs = 5_000, readMs = 5_000,
                                deadlineMs = minOf(remaining(), 15_000L))
                        }
                    }
                    val bytes = download.bytes
                    if (bytes == null) {
                        null to FeedSourceFailure(source.name,
                            download.reason ?: FeedFailureReason.Network, download.httpCode)
                    } else {
                        val rows = runCatching { FeedParser.parseFeed(bytes, source) }.getOrNull()
                        when {
                            rows == null -> null to FeedSourceFailure(source.name, FeedFailureReason.Parse)
                            rows.isEmpty() -> null to FeedSourceFailure(source.name, FeedFailureReason.Empty)
                            else -> {
                                synchronized(learned) {
                                    learned[source.url] = FeedValidators(download.etag, download.lastModified)
                                }
                                rows to null
                            }
                        }
                    }
                }
            }
        }.awaitAll().let { outcomes -> priority.map { it.url }.zip(outcomes).toMap() }
    }
    val results = clean.map { byUrl.getValue(it.url) }
    state.lastAttempted.keys.retainAll(clean.map { it.url }.toSet())
    learned.forEach { (url, value) ->
        if (value.etag.isBlank() && value.lastModified.isBlank()) state.validators.remove(url)
        else state.validators[url] = value
    }
    state.validators.keys.retainAll(clean.map { it.url }.toSet())
    // Repair saved sources that fail: find the feed they mean, use its
    // articles now and report the corrected address so settings can
    // store it. Working sources are never touched; at most five
    // repairs per refresh keep it bounded, and automatic repair of the
    // same dead source waits a day between attempts.
    val corrections = mutableListOf<Pair<String, String>>()
    val repairedRows = mutableListOf<FeedRow>()
    val repairedUrls = mutableSetOf<String>()
    val failedSources = clean.filterIndexed { index, _ -> results[index].second != null }
    val now = System.currentTimeMillis()
    for (source in failedSources.filterNot { it.url in deferredUrls }.take(5)) {
        currentCoroutineContext().ensureActive()
        if (remaining() < 2_000L) break
        if (!feedRepairDue(state.repairs[source.url] ?: 0L, now, manual)) continue
        state.repairs[source.url] = now
        val resolution = try {
            ForegroundNetwork.run {
                resolveFeedUrl(source.url, source.name, deadlineMs = remaining(), shouldContinue = { job?.isActive != false &&
                    !Thread.currentThread().isInterrupted && remaining() > 0L })
            }
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }
        if (resolution is FeedResolution.Found) {
            repairedRows += resolution.rows
            repairedUrls += source.url
            if (resolution.url != source.url) corrections += source.url to resolution.url
        }
    }
    val failures = results.mapIndexedNotNull { index, result ->
        result.second?.takeUnless { clean[index].url in repairedUrls }
    }
    val fetched = results.mapNotNull { it.first }.flatten() + repairedRows
    if (fetched.isEmpty()) {
        state.lastFailureAt = System.currentTimeMillis()
        state.save()
        return@withContext FeedRefresh(null, failures, clean.size, corrections)
    }
    // A partially successful refresh must not erase the last good rows of
    // failed subscriptions. Keep each subscription's bounded snapshot in
    // storage, and apply the existing presentation cap only to the UI.
    val retained = failedSources.filterNot { it.url in repairedUrls }
        .flatMap { cachedRows(it) }
    val rows = (fetched + retained).distinctBy { it.article.id }
        .sortedWith(compareByDescending<FeedRow> { it.article.published }.thenByDescending { it.article.id })
    currentCoroutineContext().ensureActive()
    // A repaired URL might coincide with another subscription; the fresh rows win.
    val keep = unchangedUrls - repairedRows.map { it.article.sourceUrl }.toSet()
    val committed = runCatching { FeedCache(this@refreshBuiltInFeed).use { it.replace(rows, keep) } }.isSuccess
    if (!committed) return@withContext FeedRefresh(null, failures, clean.size)
    state.lastFailureAt = 0L
    state.save()
    FeedRefresh(rows.take(100).map { it.article }, failures, clean.size, corrections)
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

data class InlineImage(val id: Long, val position: Int)

internal fun Context.inlineImages(article: FeedArticle): Flow<List<InlineImage>> = flowOf(emptyList())

/**
 * Decoded feed images in memory (bounded) plus one in-flight load per
 * URL/size: the same source icon on twenty cards used to read and decode
 * the file twenty times, and simultaneous cards downloaded it in parallel.
 */
private object FeedImageMemory {
    val bitmaps = object : LruCache<String, ImageBitmap>(32 * 1024) {
        override fun sizeOf(key: String, value: ImageBitmap): Int =
            (value.width.toLong() * value.height * 4 / 1024).toInt().coerceAtLeast(1)
    }
    data class Flight(val task: Deferred<ImageBitmap?>, var consumers: Int = 0)
    val inFlight = mutableMapOf<String, Flight>()
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    val gate = Semaphore(2)
}

/**
 * Source icon / article image, downloaded only from the source or article
 * domain the feed itself named, capped, cached on disk (no backup), decoded
 * sampled by its larger dimension to the size shown. A failure is
 * remembered for a day so scrolling does not retry it, and the UI keeps
 * its initial-letter placeholder.
 */
internal suspend fun Context.readFeedImage(
    article: FeedArticle, icon: Boolean, limit: Int, inlineId: Long? = null,
): ImageBitmap? {
    val url = webLink(if (icon) article.iconUrl else article.imageUrl) ?: return null
    val key = java.security.MessageDigest.getInstance("SHA-256")
        .digest(url.toByteArray(Charsets.UTF_8))
        .joinToString("") { "%02x".format(it) }
    val cacheKey = "$key|$limit|$icon"
    FeedImageMemory.bitmaps.get(cacheKey)?.let { return it }
    val app = applicationContext
    val flight = synchronized(FeedImageMemory.inFlight) {
        FeedImageMemory.inFlight.getOrPut(cacheKey) {
            FeedImageMemory.Flight(FeedImageMemory.scope.async(start = CoroutineStart.LAZY) {
                FeedImageMemory.gate.withPermit {
                    val bitmap = ForegroundNetwork.run {
                        loadFeedImage(app, url, key, icon, limit)
                    }
                    currentCoroutineContext().ensureActive()
                    bitmap?.also { FeedImageMemory.bitmaps.put(cacheKey, it) }
                }
            })
        }.also { it.consumers++ }
    }
    return try {
        flight.task.await()
    } finally {
        synchronized(FeedImageMemory.inFlight) {
            flight.consumers--
            if (flight.consumers == 0 && FeedImageMemory.inFlight[cacheKey] === flight) {
                FeedImageMemory.inFlight.remove(cacheKey)
                flight.task.cancel()
            }
        }
    }
}

private fun loadFeedImage(
    context: Context, url: String, key: String, icon: Boolean, limit: Int,
): ImageBitmap? {
    val dir = java.io.File(context.noBackupFilesDir, "feed-images").apply { mkdirs() }
    val file = java.io.File(dir, key)
    val failed = java.io.File(dir, "$key.fail")
    val bytes = when {
        file.isFile && file.length() > 0 -> runCatching { file.readBytes() }.getOrNull()
        failed.isFile && System.currentTimeMillis() - failed.lastModified() < 24 * 60 * 60_000L -> null
        else -> downloadBytes(url, "image/*", if (icon) 512 * 1024 else 2 * 1024 * 1024,
            connectMs = 5_000, readMs = 5_000, deadlineMs = 15_000)
            .also { downloaded ->
                if (Thread.currentThread().isInterrupted) return null
                if (downloaded == null) runCatching { failed.writeText("") }
                else runCatching {
                    file.writeBytes(downloaded); failed.delete()
                    // Keep the cache bounded: oldest first past 300 files.
                    dir.listFiles()?.filter { it.isFile && !it.name.endsWith(".fail") }
                        ?.sortedBy { it.lastModified() }
                        ?.dropLast(300)?.forEach { it.delete() }
                }
            }
    } ?: return null
    return runCatching {
        val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
        android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
        // Sample by the larger dimension: a panoramic image must not decode
        // at full width just because its height is already small.
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= limit)
            sample *= 2
        val options = android.graphics.BitmapFactory.Options().apply { inSampleSize = sample }
        android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
            ?.asImageBitmap()
    }.getOrNull()
}
