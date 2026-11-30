package com.mozammil.verieon.domain.ai

/**
 * AI Hub providers — MIRROR of the fix/ai-hub-wrapped track's
 * AiProvider (same ids, labels, endpoints, defaults), kept here so
 * this branch compiles standalone. The merge keeps ONE copy of
 * this file (the Hub's) and deletes this one; nothing in Discovery
 * depends on which copy survives, only on the ids and the
 * DataStore keys (`ai_provider`, `ai_key_*`, `ai_base_url`,
 * `ai_model`, `ai_custom_model`), which are identical in both.
 *
 * Every provider speaks OpenAI-compatible chat completions (Google
 * via its OpenAI-compat endpoint), so one small client serves all
 * of them. No key is ever baked in, logged, or sent anywhere
 * except the provider the user chose.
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
