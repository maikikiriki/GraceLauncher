package com.galaxyrio.gracelauncher.data

import android.content.Context
import com.google.android.gms.tasks.Task
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.nl.languageid.LanguageIdentification
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.Translator
import com.google.mlkit.nl.translate.TranslatorOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

internal data class TranslatedFeedText(val title: String, val summary: String)

/**
 * Which detected language needs translating to Spanish, or null when the text
 * is already Spanish, undetermined, or not a plausible language tag.
 */
internal fun feedTranslationSource(tag: String?): String? {
    val primary = tag?.trim()?.lowercase()?.substringBefore('-')?.substringBefore('_').orEmpty()
    return primary.takeIf { it.length in 2..3 && it != "es" && it != "und" && it.all(Char::isLetter) }
}

/** Stable cache key for one article's shown text; a changed title retranslates. */
internal fun feedTranslationCacheKey(title: String, summary: String): String =
    MessageDigest.getInstance("SHA-256")
        .digest("es\u0000$title\u0000$summary".toByteArray(Charsets.UTF_8))
        .joinToString("") { "%02x".format(it) }

private suspend fun <T> Task<T>.awaitTask(): T = suspendCancellableCoroutine { continuation ->
    addOnSuccessListener { if (continuation.isActive) continuation.resume(it) }
    addOnFailureListener { if (continuation.isActive) continuation.resumeWithException(it) }
    addOnCanceledListener { continuation.cancel() }
}

/**
 * Automatic feed translation to Spanish, entirely on the device with ML Kit:
 * the article text never leaves the phone. Only the per-language model
 * (about 30 MB each) is downloaded, once, and only over Wi-Fi; after that
 * translation works offline. Results are cached per article on disk (no
 * backup) so scrolling or reopening never retranslates, and at most one
 * translation run at a time to stay light on battery.
 */
internal object FeedTranslator {
    private const val MaxMemoryEntries = 200
    private const val MaxDiskEntries = 500
    private const val MaxTranslators = 4
    private const val FailureRetryMs = 10 * 60_000L

    private val gate = Semaphore(1)
    private val memory = LinkedHashMap<String, TranslatedFeedText>()
    private val translators = LinkedHashMap<String, Translator>()
    private val failedUntil = mutableMapOf<String, Long>()
    private val identifier by lazy { LanguageIdentification.getClient() }

    suspend fun translate(context: Context, title: String, summary: String): TranslatedFeedText? {
        if (title.isBlank() && summary.isBlank()) return null
        val key = feedTranslationCacheKey(title, summary)
        synchronized(memory) { memory[key] }?.let { return it }
        return withContext(Dispatchers.IO) {
            gate.withPermit {
                synchronized(memory) { memory[key] }?.let { return@withPermit it }
                val dir = File(context.noBackupFilesDir, "feed-translations").apply { mkdirs() }
                val file = File(dir, key)
                readCache(file)?.let { cached ->
                    remember(key, cached)
                    return@withPermit cached
                }
                val result = try {
                    translateNow(title, summary)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (failure: Exception) {
                    null
                } ?: return@withPermit null
                remember(key, result)
                runCatching {
                    file.writeText(JSONObject()
                        .put("title", result.title).put("summary", result.summary).toString())
                    dir.listFiles()?.filter { it.isFile }?.sortedBy { it.lastModified() }
                        ?.dropLast(MaxDiskEntries)?.forEach { it.delete() }
                }
                result
            }
        }
    }

    /**
     * Translate a whole article body on device, paragraph by paragraph so
     * ML Kit never sees an unbounded input. Returns null when the text is
     * already Spanish or translation is unavailable; the reader then keeps
     * the original. Each chunk reuses the per-article cache above.
     */
    suspend fun translateText(context: Context, body: String): String? {
        if (body.isBlank()) return null
        val paragraphs = body.split(Regex("\\n{2,}")).map { it.trim() }
            .filter { it.isNotEmpty() }
        if (paragraphs.isEmpty()) return null
        val out = mutableListOf<String>()
        var changed = false
        for (paragraph in paragraphs.take(80)) {
            var rest = paragraph
            val pieces = mutableListOf<String>()
            while (rest.length > 1200) {
                val cut = rest.lastIndexOf(' ', 1200).takeIf { it > 400 } ?: 1200
                pieces += rest.substring(0, cut)
                rest = rest.substring(cut).trimStart()
            }
            pieces += rest
            val translatedPieces = pieces.map { piece ->
                translate(context, "", piece)?.summary ?: piece
            }
            val joined = translatedPieces.joinToString(" ")
            if (joined != paragraph) changed = true
            out += joined
        }
        // The work cap must never discard the unread remainder of an article.
        out += paragraphs.drop(80)
        return if (changed) out.joinToString("\n\n") else null
    }

    private fun remember(key: String, value: TranslatedFeedText) {
        synchronized(memory) {
            memory[key] = value
            while (memory.size > MaxMemoryEntries) memory.remove(memory.keys.first())
        }
    }

    private fun readCache(file: File): TranslatedFeedText? {
        if (!file.isFile || file.length() !in 1..64_000) return null
        return runCatching {
            val json = JSONObject(file.readText())
            TranslatedFeedText(json.optString("title"), json.optString("summary"))
        }.getOrNull()
    }

    private suspend fun translateNow(title: String, summary: String): TranslatedFeedText? {
        val sample = listOf(title, summary).filter { it.isNotBlank() }
            .joinToString(". ").take(1000)
        val detected = identifier.identifyLanguage(sample).awaitTask()
        val source = feedTranslationSource(detected)
            // Already Spanish or undetermined: cache the original so the
            // article is not re-detected on every visit.
            ?: return TranslatedFeedText(title, summary)
        val language = TranslateLanguage.fromLanguageTag(source)
            ?: return TranslatedFeedText(title, summary)
        // A model that could not download (e.g. no Wi-Fi yet) is retried
        // later, not on every scroll past the card.
        if (System.currentTimeMillis() < (failedUntil[language] ?: 0L)) return null
        val translator = translatorFor(language)
        try {
            translator.downloadModelIfNeeded(
                DownloadConditions.Builder().requireWifi().build()).awaitTask()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            failedUntil[language] = System.currentTimeMillis() + FailureRetryMs
            throw failure
        }
        val translatedTitle = if (title.isBlank()) title else translator.translate(title).awaitTask()
        val translatedSummary = if (summary.isBlank()) summary
            else translator.translate(summary).awaitTask()
        return TranslatedFeedText(translatedTitle, translatedSummary)
    }

    private fun translatorFor(language: String): Translator = synchronized(translators) {
        translators[language]?.let { return@synchronized it }
        val created = Translation.getClient(TranslatorOptions.Builder()
            .setSourceLanguage(language)
            .setTargetLanguage(TranslateLanguage.SPANISH)
            .build())
        translators[language] = created
        while (translators.size > MaxTranslators) {
            val eldest = translators.keys.first()
            translators.remove(eldest)?.close()
        }
        created
    }
}
