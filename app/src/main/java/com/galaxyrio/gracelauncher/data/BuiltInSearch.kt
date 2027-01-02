package com.galaxyrio.gracelauncher.data

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import android.os.Bundle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder

internal data class SearchAccess(
    val network: Boolean = false,
    val files: Boolean = false,
    val cloud: Boolean = false,
)

internal data class SearchFile(
    val source: String, val id: String, val name: String, val folder: String,
    val mime: String, val size: Long, val modified: Long, val directory: Boolean,
)

/** Media permissions requested only when the user turns file search on. */
internal fun mediaSearchPermissions(): Array<String> = if (Build.VERSION.SDK_INT >= 33) arrayOf(
    Manifest.permission.READ_MEDIA_IMAGES,
    Manifest.permission.READ_MEDIA_VIDEO,
    Manifest.permission.READ_MEDIA_AUDIO,
) else arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)

/**
 * Built-in replacement for the external Grace Search app: local files through
 * MediaStore, optional web suggestions and ECB reference rates. Cloud
 * (WebDAV/Nextcloud) search is not implemented and never simulated.
 */
internal class BuiltInSearch(context: Context) {
    private val app = context.applicationContext

    fun hasFileAccess(): Boolean = mediaSearchPermissions().any {
        ContextCompat.checkSelfPermission(app, it) == PackageManager.PERMISSION_GRANTED
    }

    // Network features are built in; each one is still gated by its own
    // setting (web suggestions off by default, currency only on a currency
    // query). File access reflects the media permission actually granted.
    fun access(): Flow<SearchAccess> = flowOf(SearchAccess(network = true, files = hasFileAccess()))

    suspend fun files(query: String): List<SearchFile>? = withContext(Dispatchers.IO) {
        if (!hasFileAccess()) return@withContext null
        val term = query.trim()
        if (term.isEmpty() || term.length > 256) return@withContext emptyList()
        val collections = buildList {
            add(MediaStore.Images.Media.EXTERNAL_CONTENT_URI)
            add(MediaStore.Video.Media.EXTERNAL_CONTENT_URI)
            add(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI)
            if (Build.VERSION.SDK_INT >= 29) add(MediaStore.Downloads.EXTERNAL_CONTENT_URI)
        }
        val escaped = term.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")
        val results = mutableListOf<SearchFile>()
        for (collection in collections) {
            if (results.size >= 10) break
            currentCoroutineContext().ensureActive()
            runCatching {
                val projection = arrayOf(
                    MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DISPLAY_NAME,
                    MediaStore.MediaColumns.MIME_TYPE, MediaStore.MediaColumns.SIZE,
                    MediaStore.MediaColumns.DATE_MODIFIED,
                ) + if (Build.VERSION.SDK_INT >= 29) arrayOf(MediaStore.MediaColumns.RELATIVE_PATH)
                    else arrayOf(MediaStore.MediaColumns.DATA)
                // LIMIT in the provider, not just in the cursor loop: a
                // common term must not scan/sort the whole media library.
                val limit = 10 - results.size
                val cursor = if (Build.VERSION.SDK_INT >= 30) {
                    app.contentResolver.query(collection, projection, Bundle().apply {
                        putString(android.content.ContentResolver.QUERY_ARG_SQL_SELECTION,
                            "${MediaStore.MediaColumns.DISPLAY_NAME} LIKE ? ESCAPE '\\'")
                        putStringArray(android.content.ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS,
                            arrayOf("%$escaped%"))
                        putStringArray(android.content.ContentResolver.QUERY_ARG_SORT_COLUMNS,
                            arrayOf(MediaStore.MediaColumns.DATE_MODIFIED))
                        putInt(android.content.ContentResolver.QUERY_ARG_SORT_DIRECTION,
                            android.content.ContentResolver.QUERY_SORT_DIRECTION_DESCENDING)
                        putInt(android.content.ContentResolver.QUERY_ARG_LIMIT, limit)
                    }, null)
                } else {
                    app.contentResolver.query(
                        collection, projection,
                        "${MediaStore.MediaColumns.DISPLAY_NAME} LIKE ? ESCAPE '\\'",
                        arrayOf("%$escaped%"),
                        "${MediaStore.MediaColumns.DATE_MODIFIED} DESC LIMIT $limit",
                    )
                }
                cursor?.use { cursor ->
                    val id = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
                    val name = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
                    val mime = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.MIME_TYPE)
                    val size = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.SIZE)
                    val modified = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_MODIFIED)
                    val folder = cursor.getColumnIndex(
                        if (Build.VERSION.SDK_INT >= 29) MediaStore.MediaColumns.RELATIVE_PATH
                        else MediaStore.MediaColumns.DATA)
                    while (results.size < 10 && cursor.moveToNext()) {
                        val displayName = cursor.getString(name).orEmpty()
                        if (displayName.isBlank()) continue
                        val uri = Uri.withAppendedPath(collection, cursor.getLong(id).toString())
                        val rawFolder = if (folder >= 0) cursor.getString(folder).orEmpty() else ""
                        results += SearchFile(
                            source = "builtin", id = uri.toString(), name = displayName.take(512),
                            folder = (if (Build.VERSION.SDK_INT >= 29) rawFolder.trim('/')
                                else rawFolder.substringBeforeLast('/').substringAfterLast('/')).take(512),
                            mime = cursor.getString(mime).orEmpty().take(128),
                            size = cursor.getLong(size), modified = cursor.getLong(modified) * 1000,
                            directory = false,
                        )
                    }
                }
            }
        }
        results.distinctBy { it.id }
    }

    suspend fun suggestions(query: String, engine: SearchEngine): List<String>? = withContext(Dispatchers.IO) {
        if (query.isBlank() || query.length > 128) return@withContext null
        val encoded = URLEncoder.encode(query, "UTF-8")
        val url = when (engine) {
            SearchEngine.Google -> "https://suggestqueries.google.com/complete/search?client=firefox&q=$encoded"
            SearchEngine.Bing -> "https://api.bing.com/osjson.aspx?query=$encoded"
            SearchEngine.DuckDuckGo -> "https://duckduckgo.com/ac/?q=$encoded&type=list"
            else -> return@withContext null
        }
        // Suggestions are a few hundred bytes: cap size and time hard so a
        // slow endpoint cannot hold the radio (or the search) hostage.
        val bytes = downloadBytes(url, "application/json", maxBytes = 64 * 1024,
            connectMs = 3_000, readMs = 4_000, deadlineMs = 6_000) ?: return@withContext null
        runCatching {
            val array = JSONArray(String(bytes, Charsets.UTF_8)).optJSONArray(1) ?: JSONArray()
            (0 until minOf(array.length(), 20)).map { array.optString(it).trim().take(256) }
                .filter { it.isNotEmpty() && !it.equals(query, true) && it.none(Char::isISOControl) }
                .distinctBy { it.lowercase() }.take(5)
        }.getOrNull()
    }

    suspend fun rates(): List<CurrencyRate>? = withContext(Dispatchers.IO) {
        // One download at a time, success cached 6 h, failure backed off
        // 30 min instead of retrying on every currency keystroke.
        ratesMutex.withLock {
        val now = System.currentTimeMillis()
        cachedRates?.takeIf { now - it.first < 6 * 60 * 60_000L }?.let { return@withLock it.second }
        if (now - lastRatesFailure < 30 * 60_000L) return@withLock null
        val bytes = downloadBytes("https://api.frankfurter.dev/v1/latest?base=EUR", "application/json",
            maxBytes = 64 * 1024, connectMs = 4_000, readMs = 6_000, deadlineMs = 10_000)
        if (bytes == null) {
            lastRatesFailure = System.currentTimeMillis()
            return@withLock null
        }
        val parsed = runCatching {
            val json = JSONObject(String(bytes, Charsets.UTF_8))
            val date = json.optString("date").take(10)
            val rates = json.optJSONObject("rates") ?: return@runCatching null
            buildList {
                add(CurrencyRate("EUR", 1.0, date))
                rates.keys().forEach { code ->
                    val rate = rates.optDouble(code)
                    if (code.length == 3 && rate.isFinite() && rate > 0) add(CurrencyRate(code, rate, date))
                }
            }.takeIf { it.size > 1 }
        }.getOrNull()
        if (parsed != null) cachedRates = now to parsed
        else lastRatesFailure = System.currentTimeMillis()
        parsed
        }
    }

    fun open(context: Context, file: SearchFile): Boolean = runCatching {
        val uri = Uri.parse(file.id)
        if (uri.scheme != "content") return false
        context.startActivity(Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, file.mime.ifBlank { "*/*" })
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        })
        true
    }.getOrDefault(false)

    private companion object {
        @Volatile var cachedRates: Pair<Long, List<CurrencyRate>>? = null
        @Volatile var lastRatesFailure: Long = 0L
        val ratesMutex = Mutex()
    }
}
