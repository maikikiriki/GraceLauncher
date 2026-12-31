package com.galaxyrio.gracelauncher.platform.voice

/**
 * Curated AI providers for voice/summaries. All three speak the
 * OpenAI-compatible chat-completions shape our client already uses:
 * OpenAI natively, Google Gemini through its OpenAI-compatibility endpoint
 * (generativelanguage.googleapis.com/v1beta/openai) and Anthropic Claude
 * through its OpenAI SDK compatibility layer (api.anthropic.com/v1).
 * Model lists are the widely used ones; the field stays editable so a
 * newer model can be typed without waiting for an app update.
 */
data class VoiceProvider(
    val id: String,
    val label: String,
    val baseUrl: String,
    val models: List<String>,
)

val VoiceProviders: List<VoiceProvider> = listOf(
    VoiceProvider(
        id = "openai",
        label = "OpenAI",
        baseUrl = "https://api.openai.com/v1",
        models = listOf("gpt-4o-mini", "gpt-4o", "gpt-4.1-mini", "gpt-4.1"),
    ),
    VoiceProvider(
        id = "gemini",
        label = "Google Gemini",
        baseUrl = "https://generativelanguage.googleapis.com/v1beta/openai",
        models = listOf("gemini-2.5-flash", "gemini-2.5-flash-lite", "gemini-2.5-pro"),
    ),
    VoiceProvider(
        id = "claude",
        label = "Claude (Anthropic)",
        baseUrl = "https://api.anthropic.com/v1",
        models = listOf("claude-haiku-4-5", "claude-sonnet-4-5"),
    ),
)

/** Provider matching a stored base URL, or null for a custom endpoint. */
fun voiceProviderForBaseUrl(baseUrl: String): VoiceProvider? {
    val normalized = baseUrl.trim().trimEnd('/').lowercase()
    return VoiceProviders.firstOrNull { it.baseUrl.lowercase() == normalized }
}
