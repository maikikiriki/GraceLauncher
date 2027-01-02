package com.galaxyrio.gracelauncher.platform.voice

import kotlinx.coroutines.CancellationException
import com.galaxyrio.gracelauncher.data.ForegroundNetwork
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URI
import java.io.InputStream
import java.io.ByteArrayOutputStream

/**
 * BYOK OpenAI-compatible chat completions. Only the transcript and the app
 * label list are sent, only when the user speaks a command, to the provider
 * the user configured. The reply must be one JSON object from the closed
 * action list; it is validated by [parseVoiceActionJson] before anything runs.
 */
object VoiceAiClient {
    private const val SystemPrompt = """You convert a spoken launcher command (Spanish or English) into ONE JSON object, no prose, no markdown.
Allowed actions:
{"action":"set_wallpaper_color","color":"#RRGGBB"}
{"action":"set_wallpaper_gradient","from":"#RRGGBB","to":"#RRGGBB"}
{"action":"wallpaper_lighter"} {"action":"wallpaper_darker"}
{"action":"wallpaper_tint","color":"#RRGGBB"}
{"action":"open_app","app":"<exact app label from the list>"}
{"action":"open_app_freeform","app":"<exact app label>"} for floating/popup/small window requests
{"action":"search","query":"..."}
{"action":"open_settings"}
{"action":"set_theme","mode":"dark|light|system"}
{"action":"set_feed","enabled":true|false,"interval_minutes":0|1|5|15|30|60|120|240|360|720|1440}
{"action":"set_animations","enabled":true|false}
{"action":"shizuku","operation":"force_stop|clear_cache|freeze|unfreeze","app":"<exact app label>"}
{"action":"uninstall","app":"<exact app label>"}
{"action":"send_to_muse","text":"<the request>"} when the command starts by addressing Muse/Maiki
Interpret the INTENT, not the exact words: people say the same thing many ways and dictation may deform words. Examples: "ir a ajustes", "llévame a la configuración" and "quiero entrar en ajustes" are all open_settings; "ponme WhatsApp", "quiero ver WhatsApp" and "entra en WhatsApp" are open_app; "quita TikTok" is uninstall; "cámbiame el fondo a algo más azul" is wallpaper_tint or set_wallpaper_color blue; "que se vea oscuro" is set_theme dark; "el feed cada media hora" is set_feed interval 30. Match app names to the closest label in the list even if dictated imperfectly. Only reply {"action":"unknown"} when no intent is recognisable at all."""

    fun isAllowedBaseUrl(baseUrl: String): Boolean {
        val uri = runCatching { URI(baseUrl) }.getOrNull() ?: return false
        val host = uri.host?.lowercase() ?: return false
        if (uri.rawUserInfo != null || uri.rawQuery != null || uri.rawFragment != null ||
            uri.port !in -1..65535 || uri.port == 0) return false
        if (uri.scheme.equals("https", ignoreCase = true)) return true
        if (!uri.scheme.equals("http", ignoreCase = true)) return false
        // Cleartext is restricted to literal private addresses or loopback.
        // Never resolve an arbitrary hostname merely because it starts with "10.".
        if (host == "localhost" || host == "[::1]" || host == "::1") return true
        val pieces = host.split('.')
        if (pieces.size != 4 || pieces.any { it.isEmpty() || it.length > 3 ||
                it.any { digit -> digit !in '0'..'9' } || (it.length > 1 && it.startsWith("0")) }) return false
        val octets = pieces.map { it.toIntOrNull() ?: return false }
        if (octets.any { it !in 0..255 }) return false
        return octets[0] == 10 || octets[0] == 127 ||
            (octets[0] == 172 && octets[1] in 16..31) ||
            (octets[0] == 192 && octets[1] == 168)
    }

    private const val MaxResponseBytes = 1024 * 1024

    // An untrusted endpoint must not allocate an unbounded response in memory.
    private fun readBounded(stream: InputStream?): String {
        if (stream == null) return ""
        return stream.use { input ->
            val output = ByteArrayOutputStream()
            val buffer = ByteArray(8192)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                if (count > MaxResponseBytes - output.size()) return ""
                output.write(buffer, 0, count)
            }
            output.toByteArray().toString(Charsets.UTF_8)
        }
    }

    suspend fun interpret(config: VoicePrefs.AiConfig, transcript: String, appLabels: List<String>): VoiceAction {
        if (!config.isUsable || !isAllowedBaseUrl(config.baseUrl)) return VoiceAction.Unknown
        val body = JSONObject().apply {
            put("model", config.model)
            put("temperature", 0)
            put("messages", JSONArray().apply {
                put(JSONObject().put("role", "system").put("content", SystemPrompt))
                put(JSONObject().put("role", "user").put("content",
                    "Apps: ${appLabels.take(200).joinToString(", ")}\nCommand: $transcript"))
            })
        }.toString()
        val response = ForegroundNetwork.run {
            val connection = (URL(config.baseUrl.trimEnd('/') + "/chat/completions")
                .openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                instanceFollowRedirects = false
                connectTimeout = 10_000
                readTimeout = 20_000
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("Authorization", "Bearer ${config.apiKey}")
            }
            try {
                ForegroundNetwork.attach(connection)
                connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
                val stream = if (connection.responseCode in 200..299) connection.inputStream
                    else connection.errorStream
                readBounded(stream)
            } finally {
                ForegroundNetwork.detach(connection)
                connection.disconnect()
            }
        }
        val content = runCatching {
            JSONObject(response).getJSONArray("choices").getJSONObject(0)
                .getJSONObject("message").getString("content")
        }.getOrNull() ?: return VoiceAction.Unknown
        return parseVoiceActionJson(content)
    }

    /**
     * BYOK summary for the feed reader, reusing the voice provider/key.
     * Only called on the user's explicit Summarize tap; returns null on any
     * failure so the reader can fall back to its local extractive summary.
     */
    suspend fun summarize(config: VoicePrefs.AiConfig, title: String, body: String): String? {
        if (!config.isUsable || !isAllowedBaseUrl(config.baseUrl) || body.isBlank()) return null
        val payload = JSONObject().apply {
            put("model", config.model)
            put("temperature", 0.2)
            put("messages", JSONArray().apply {
                put(JSONObject().put("role", "system").put("content",
                    "Resume el artículo en español en 4-6 frases claras, sin inventar datos."))
                put(JSONObject().put("role", "user").put("content", "$title\n\n$body"))
            })
        }.toString()
        val response = ForegroundNetwork.run {
            val connection = (URL(config.baseUrl.trimEnd('/') + "/chat/completions")
                .openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                instanceFollowRedirects = false
                connectTimeout = 10_000
                readTimeout = 30_000
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("Authorization", "Bearer ${config.apiKey}")
            }
            try {
                ForegroundNetwork.attach(connection)
                connection.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
                val stream = if (connection.responseCode in 200..299) connection.inputStream
                    else connection.errorStream
                readBounded(stream)
            } finally {
                ForegroundNetwork.detach(connection)
                connection.disconnect()
            }
        }
        return runCatching {
            JSONObject(response).getJSONArray("choices").getJSONObject(0)
                .getJSONObject("message").getString("content")
        }.getOrNull()?.trim()?.takeIf { it.isNotEmpty() }?.take(4000)
    }

    private fun open(baseUrl: String, path: String, apiKey: String,
        method: String): HttpURLConnection =
        (URL(baseUrl.trimEnd('/') + path).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            instanceFollowRedirects = false
            connectTimeout = 10_000
            readTimeout = 20_000
            setRequestProperty("Authorization", "Bearer $apiKey")
            // Claude's Models API also accepts its native headers.
            if (URL(baseUrl).host.equals("api.anthropic.com", ignoreCase = true)) {
                setRequestProperty("x-api-key", apiKey)
                setRequestProperty("anthropic-version", "2023-06-01")
            }
        }

    /**
     * Models available to this key, loaded on demand only (GET /models on
     * OpenAI, Gemini's OpenAI-compatibility endpoint and Claude's Models
     * API). Non-chat models are filtered out; empty on any failure.
     */
    suspend fun listModels(config: VoicePrefs.AiConfig): List<String> {
        if (config.baseUrl.isBlank() || config.apiKey.isBlank() ||
            !isAllowedBaseUrl(config.baseUrl)) return emptyList()
        val response = ForegroundNetwork.run {
            val connection = open(config.baseUrl, "/models", config.apiKey, "GET")
            try {
                ForegroundNetwork.attach(connection)
                val stream = if (connection.responseCode in 200..299)
                    connection.inputStream else connection.errorStream
                readBounded(stream)
            } finally {
                ForegroundNetwork.detach(connection)
                connection.disconnect()
            }
        }
        return runCatching {
            val data = JSONObject(response).optJSONArray("data") ?: return emptyList()
            (0 until data.length()).mapNotNull { index ->
                data.optJSONObject(index)?.optString("id")?.trim()
                    ?.removePrefix("models/")?.takeIf { it.isNotEmpty() }
            }.filter { id ->
                val lower = id.lowercase()
                listOf("embedding", "image", "audio", "tts", "whisper",
                    "moderation", "realtime", "transcribe", "dall-e", "sora",
                    "veo", "imagen").none { it in lower }
            }.distinct().sorted()
        }.getOrDefault(emptyList())
    }

    /** One tiny completion to prove key + model work; user-triggered only. */
    suspend fun testModel(config: VoicePrefs.AiConfig): Boolean {
        if (!config.isUsable || !isAllowedBaseUrl(config.baseUrl)) return false
        val body = JSONObject().apply {
            put("model", config.model)
            put("messages", JSONArray().apply {
                put(JSONObject().put("role", "user").put("content", "Di OK"))
            })
        }.toString()
        return ForegroundNetwork.run {
            val connection = open(config.baseUrl, "/chat/completions",
                config.apiKey, "POST").apply {
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
            }
            try {
                ForegroundNetwork.attach(connection)
                connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
                connection.responseCode in 200..299
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                false
            } finally {
                ForegroundNetwork.detach(connection)
                connection.disconnect()
            }
        }
    }
}
