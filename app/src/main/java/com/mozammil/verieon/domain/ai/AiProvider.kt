package com.mozammil.verieon.domain.ai

/**
 * AI Hub providers (Echo REA §9.4, items 18–22).
 *
 * Echo's model picker lists models from Google, xAI, DeepSeek and
 * OpenAI — Verieon must not lock the user to OpenRouter. Each
 * provider has its own OpenAI-compatible chat-completions endpoint
 * and takes its own API key, stored locally on the phone (one
 * DataStore key per provider — switching provider never wipes the
 * key typed for another one).
 *
 * OpenRouter stays the default: one free key there covers all the
 * models in its list through routing. The user is never locked to
 * it — picking Google / OpenAI / xAI / DeepSeek talks to that
 * provider directly with that provider's own key.
 *
 * No key is ever baked in, logged, or sent anywhere except the
 * provider the user chose.
 */
enum class AiProvider(
    val id: String,
    val label: String,
    /** Where the key comes from, shown in the setup guide. */
    val keyHint: String,
    val defaultBaseUrl: String,
    val defaultModel: String,
) {
    OPENROUTER(
        id = "openrouter",
        label = "OpenRouter",
        keyHint = "Free key from openrouter.ai — one key covers every model below.",
        defaultBaseUrl = "https://openrouter.ai/api/v1/chat/completions",
        defaultModel = "openrouter/free",
    ),
    GOOGLE(
        id = "google",
        label = "Google",
        keyHint = "AI Studio key from aistudio.google.com — Gemini models, direct.",
        defaultBaseUrl = "https://generativelanguage.googleapis.com/v1beta/openai/chat/completions",
        defaultModel = "gemini-2.5-flash",
    ),
    OPENAI(
        id = "openai",
        label = "OpenAI",
        keyHint = "API key from platform.openai.com — billed by OpenAI.",
        defaultBaseUrl = "https://api.openai.com/v1/chat/completions",
        defaultModel = "gpt-4o-mini",
    ),
    XAI(
        id = "xai",
        label = "xAI",
        keyHint = "API key from console.x.ai — Grok models, direct.",
        defaultBaseUrl = "https://api.x.ai/v1/chat/completions",
        defaultModel = "grok-4.1-fast",
    ),
    DEEPSEEK(
        id = "deepseek",
        label = "DeepSeek",
        keyHint = "API key from platform.deepseek.com — DeepSeek models, direct.",
        defaultBaseUrl = "https://api.deepseek.com/v1/chat/completions",
        defaultModel = "deepseek-chat",
    ),
    CUSTOM(
        id = "custom",
        label = "Custom",
        keyHint = "Your own OpenAI-compatible endpoint and key.",
        defaultBaseUrl = "",
        defaultModel = "custom",
    );

    companion object {
        fun fromId(id: String?): AiProvider =
            entries.firstOrNull { it.id == id } ?: OPENROUTER
    }
}

/** One entry in the Model picker. `CUSTOM_MODEL` opens a free-text field. */
data class AiModelOption(val id: String, val label: String)

/** The "Custom" model row — the user types any exact model ID. */
const val CUSTOM_MODEL_ID = "custom"

/**
 * Model list for [provider] — the exact models Echo's picker shows
 * for OpenRouter, plus the matching native IDs for the direct
 * providers. These are model IDs the user picks; Test Connection
 * is what proves a chosen model actually works with the key.
 */
fun modelsFor(provider: AiProvider): List<AiModelOption> = when (provider) {
    AiProvider.OPENROUTER -> listOf(
        AiModelOption("openrouter/free", "openrouter/free"),
        AiModelOption("google/gemini-2.5-flash", "google/gemini-2.5-flash"),
        AiModelOption("x-ai/grok-4.1-fast", "x-ai/grok-4.1-fast"),
        AiModelOption("deepseek/deepseek-v3.1-terminus:exacto", "deepseek/deepseek-v3.1-terminus:exacto"),
        AiModelOption("openai/gpt-4o-mini", "openai/gpt-4o-mini"),
        AiModelOption("google/gemini-3-flash-preview", "google/gemini-3-flash-preview"),
        AiModelOption(CUSTOM_MODEL_ID, "Custom"),
    )
    AiProvider.GOOGLE -> listOf(
        AiModelOption("gemini-2.5-flash", "gemini-2.5-flash"),
        AiModelOption("gemini-3-flash-preview", "gemini-3-flash-preview"),
        AiModelOption("gemini-2.5-pro", "gemini-2.5-pro"),
        AiModelOption("gemini-2.0-flash", "gemini-2.0-flash"),
        AiModelOption(CUSTOM_MODEL_ID, "Custom"),
    )
    AiProvider.OPENAI -> listOf(
        AiModelOption("gpt-4o-mini", "gpt-4o-mini"),
        AiModelOption("gpt-4o", "gpt-4o"),
        AiModelOption("gpt-4-turbo", "gpt-4-turbo"),
        AiModelOption(CUSTOM_MODEL_ID, "Custom"),
    )
    AiProvider.XAI -> listOf(
        AiModelOption("grok-4.1-fast", "grok-4.1-fast"),
        AiModelOption("grok-4", "grok-4"),
        AiModelOption("grok-3", "grok-3"),
        AiModelOption(CUSTOM_MODEL_ID, "Custom"),
    )
    AiProvider.DEEPSEEK -> listOf(
        AiModelOption("deepseek-chat", "deepseek-chat"),
        AiModelOption("deepseek-reasoner", "deepseek-reasoner"),
        AiModelOption(CUSTOM_MODEL_ID, "Custom"),
    )
    AiProvider.CUSTOM -> listOf(
        AiModelOption(CUSTOM_MODEL_ID, "Custom"),
    )
}

/** Target languages for lyrics translation (Echo item 25). */
data class AiLanguage(val code: String, val label: String)

val AI_TARGET_LANGUAGES: List<AiLanguage> = listOf(
    AiLanguage("en", "English (US)"),
    AiLanguage("hi", "Hindi"),
    AiLanguage("es", "Spanish"),
    AiLanguage("fr", "French"),
    AiLanguage("de", "German"),
    AiLanguage("pt", "Portuguese"),
    AiLanguage("it", "Italian"),
    AiLanguage("ja", "Japanese"),
    AiLanguage("ko", "Korean"),
    AiLanguage("ru", "Russian"),
    AiLanguage("tr", "Turkish"),
    AiLanguage("ar", "Arabic"),
)

/** Translation mode (Echo item 26): literal, or natural singable phrasing. */
enum class AiTranslationMode(val id: String, val label: String) {
    LITERAL("literal", "Literal"),
    TRANSCRIBED("transcribed", "Transcribed");

    companion object {
        fun fromId(id: String?): AiTranslationMode =
            entries.firstOrNull { it.id == id } ?: LITERAL
    }
}

/** The full AI configuration the client needs for one call. */
data class AiConfig(
    val provider: AiProvider,
    val apiKey: String,
    /** Full chat-completions URL (provider default, or the user's own for Custom). */
    val baseUrl: String,
    /** Resolved model ID (custom-model text when the picker is Custom). */
    val model: String,
    val targetLanguage: String = "en",
    val translationMode: AiTranslationMode = AiTranslationMode.LITERAL,
)
