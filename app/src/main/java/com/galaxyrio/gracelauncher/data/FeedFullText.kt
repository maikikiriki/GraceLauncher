package com.galaxyrio.gracelauncher.data

import android.content.Context
import com.galaxyrio.gracelauncher.platform.voice.VoiceAiClient
import com.galaxyrio.gracelauncher.platform.voice.VoicePrefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext
import kotlinx.coroutines.runInterruptible
import java.io.File
import java.security.MessageDigest

/**
 * Full article text extracted locally from the article's own web page.
 * Cached on disk (no backup), bounded, only ever fetched from the link the
 * feed itself published. No proxy, no third-party reader service.
 */
internal suspend fun Context.fullArticleText(article: FeedArticle): String? =
    withContext(Dispatchers.IO) {
        val link = webLink(article.link) ?: return@withContext null
        val dir = File(noBackupFilesDir, "feed-fulltext").apply { mkdirs() }
        val key = MessageDigest.getInstance("SHA-256")
            .digest(link.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        val file = File(dir, key)
        if (file.isFile && file.length() > 0) {
            return@withContext runCatching { file.readText().take(60_000) }.getOrNull()
        }
        val bytes = runInterruptible {
            downloadBytes(link, "text/html,application/xhtml+xml", 3 * 1024 * 1024,
                connectMs = 5_000, readMs = 8_000, deadlineMs = 20_000)
        } ?: return@withContext null
        val html = runCatching { String(bytes, Charsets.UTF_8) }.getOrNull()
            ?: return@withContext null
        val text = extractArticleText(html)
        if (text.length < 200) return@withContext null
        runCatching {
            file.writeText(text)
            dir.listFiles()?.filter { it.isFile }
                ?.sortedBy { it.lastModified() }?.dropLast(100)?.forEach { it.delete() }
        }
        text
    }

internal data class FeedSummary(val text: String, val fromAi: Boolean, val aiFailed: Boolean = false)

/**
 * Summarize with the user's own BYOK AI when configured in voice settings
 * (same provider/key, article text sent only then, only on this tap);
 * otherwise a clearly-labelled local extractive summary.
 */
internal suspend fun Context.summarizeArticle(title: String, body: String): FeedSummary {
    val local = extractiveSummary(body)
    val config = VoicePrefs.aiConfig(this)
    if (!config.isUsable) return FeedSummary(local, fromAi = false)
    val ai = try {
        VoiceAiClient.summarize(config, title, body.take(12_000))
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        null
    }
    return if (ai.isNullOrBlank()) FeedSummary(local, fromAi = false, aiFailed = true)
        else FeedSummary(ai.trim(), fromAi = true)
}
