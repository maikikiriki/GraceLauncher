package com.galaxyrio.gracelauncher.platform.voice

/**
 * Curated AI providers for voice/summaries. All three speak the
 * OpenAI-compatible chat-completions shape our client already uses:
 * OpenAI natively, Google Gemini through its OpenAI-compatibility endpoint
 * (generativelanguage.googleapis.com/v1beta/openai) and Anthropic Claude
 * through its OpenAI SDK compatibility layer (api.anthropic.com/v1).
 *
 * Model lists checked against each provider's official documentation on
 * 2027-01-01 (Gemini API pricing/free-tier page, OpenAI model docs and
 * changelog, Claude models overview). They are only a starting point: the
 * settings screen can load the models available to the user's own key
 * (GET /models on every provider) and the model field stays editable, so a
 * newer model can be typed without waiting for an app update.
 * [free] marks models usable on a free tier/quota; OpenAI and Claude APIs
 * have no free tier, so theirs are paid.
 */
data class VoiceModelInfo(
    val id: String,
    val free: Boolean = false,
    val recommended: Boolean = false,
)

data class VoiceProvider(
    val id: String,
    val label: String,
    val baseUrl: String,
    val modelInfos: List<VoiceModelInfo>,
) {
    val models: List<String> get() = modelInfos.map { it.id }
    fun info(model: String): VoiceModelInfo? = modelInfos.firstOrNull { it.id == model }
}

val VoiceProviders: List<VoiceProvider> = listOf(
    VoiceProvider(
        id = "gemini",
        label = "Google Gemini",
        baseUrl = "https://generativelanguage.googleapis.com/v1beta/openai",
        modelInfos = listOf(
            VoiceModelInfo("gemini-3.8-flash", free = true, recommended = true),
            VoiceModelInfo("gemini-helium", free = true),
            VoiceModelInfo("gemini-4-hydrogen", free = true),
            VoiceModelInfo("gemini-3.6-flash", free = true),
            VoiceModelInfo("gemini-3.5-flash-lite", free = true),
            VoiceModelInfo("gemini-3.1-flash-lite", free = true),
            VoiceModelInfo("gemini-3-flash-preview", free = true),
            VoiceModelInfo("gemini-2.5-flash-lite", free = true),
            VoiceModelInfo("gemini-4-carbon"),
            VoiceModelInfo("gemini-4-neon"),
            VoiceModelInfo("gemini-3.1-pro-preview"),
        ),
    ),
    VoiceProvider(
        id = "openai",
        label = "OpenAI",
        baseUrl = "https://api.openai.com/v1",
        modelInfos = listOf(
            VoiceModelInfo("gpt-6.1-terra", recommended = true),
            VoiceModelInfo("gpt-6.3-astra"),
            VoiceModelInfo("gpt-6.2-astra"),
            VoiceModelInfo("gpt-6.2-sol"),
            VoiceModelInfo("gpt-6.1-sol"),
            VoiceModelInfo("gpt-6-luna"),
            VoiceModelInfo("gpt-5.4-mini"),
        ),
    ),
    VoiceProvider(
        id = "claude",
        label = "Claude (Anthropic)",
        baseUrl = "https://api.anthropic.com/v1",
        modelInfos = listOf(
            VoiceModelInfo("claude-sonnet-5-6", recommended = true),
            VoiceModelInfo("claude-opus-5-6"),
            VoiceModelInfo("claude-haiku-5-5"),
            VoiceModelInfo("claude-fable-5-2"),
            VoiceModelInfo("claude-sonnet-5-5"),
            VoiceModelInfo("claude-haiku-4-5"),
        ),
    ),
)

/** Provider matching a stored base URL, or null for a custom endpoint. */
fun voiceProviderForBaseUrl(baseUrl: String): VoiceProvider? {
    val normalized = baseUrl.trim().trimEnd('/').lowercase()
    return VoiceProviders.firstOrNull { it.baseUrl.lowercase() == normalized }
}
