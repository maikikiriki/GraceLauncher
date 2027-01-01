package com.galaxyrio.gracelauncher.platform.voice

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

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
        val url = runCatching { URL(baseUrl) }.getOrNull() ?: return false
        if (url.protocol == "https") return true
        // Plain HTTP only for a self-hosted endpoint on the local network.
        val host = url.host.lowercase()
        return url.protocol == "http" && (host == "localhost" || host.startsWith("192.168.") ||
            host.startsWith("10.") || host.startsWith("172."))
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
        val response = withContext(Dispatchers.IO) {
            val connection = (URL(config.baseUrl.trimEnd('/') + "/chat/completions")
                .openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 10_000
                readTimeout = 20_000
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("Authorization", "Bearer ${config.apiKey}")
            }
            try {
                connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
                val stream = if (connection.responseCode in 200..299) connection.inputStream
                    else connection.errorStream
                stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            } finally {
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
        val response = withContext(Dispatchers.IO) {
            val connection = (URL(config.baseUrl.trimEnd('/') + "/chat/completions")
                .openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 10_000
                readTimeout = 30_000
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("Authorization", "Bearer ${config.apiKey}")
            }
            try {
                connection.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
                val stream = if (connection.responseCode in 200..299) connection.inputStream
                    else connection.errorStream
                stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            } finally {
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
            connectTimeout = 10_000
            readTimeout = 20_000
            setRequestProperty("Authorization", "Bearer $apiKey")
            // Claude's Models API also accepts its native headers.
            if (baseUrl.contains("anthropic.com")) {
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
        val response = withContext(Dispatchers.IO) {
            val connection = open(config.baseUrl, "/models", config.apiKey, "GET")
            try {
                val stream = if (connection.responseCode in 200..299)
                    connection.inputStream else connection.errorStream
                stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            } finally {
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
        return withContext(Dispatchers.IO) {
            val connection = open(config.baseUrl, "/chat/completions",
                config.apiKey, "POST").apply {
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
            }
            try {
                connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
                connection.responseCode in 200..299
            } catch (failure: Exception) {
                false
            } finally {
                connection.disconnect()
            }
        }
    }
}
