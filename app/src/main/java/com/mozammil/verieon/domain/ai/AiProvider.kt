package com.mozammil.verieon.domain.ai

/**
 * Verieon AI backend — the ONLY route the app ever uses for AI.
 *
 * No API key ever lives on the phone or on this screen. The key
 * lives on Verieon's own server; the app POSTs to the backend's
 * /v1/ai/chat endpoint and the server routes to OpenRouter. The
 * backend enforces the daily cap (50 calls/day/device) and
 * answers honestly when the key is not set yet (503).
 *
 * Own code only — the shape below is Verieon's own backend
 * contract, not a copy of any other app's code.
 */

/** The whole model allowlist the backend serves — nothing else. */
val BACKEND_MODELS: List<AiModelOption> = listOf(
    AiModelOption("google/gemini-2.5-flash", "google/gemini-2.5-flash"),
    AiModelOption("x-ai/grok-4.3", "x-ai/grok-4.3"),
    AiModelOption("deepseek/deepseek-chat", "deepseek/deepseek-chat"),
    AiModelOption("openai/gpt-4o-mini", "openai/gpt-4o-mini"),
    AiModelOption("google/gemini-3-flash-preview", "google/gemini-3-flash-preview"),
    AiModelOption("anthropic/claude-sonnet-4.5", "anthropic/claude-sonnet-4.5"),
    AiModelOption("rosh", "rosh"),
    // Free option (1 Dec 2026): the ONLY :free OpenRouter model that
    // answers live — and it is flaky (truncated replies, occasional
    // failures), so it is offered in the picker but NEVER the default.
    AiModelOption(
        "nvidia/nemotron-3-ultra-550b-a55b:free",
        "Nemotron 3 Ultra (Free)",
    ),
)

/** Default model when nothing is stored (or the stored id is not served). */
const val DEFAULT_BACKEND_MODEL = "google/gemini-2.5-flash"

/** One entry in the Model picker. */
data class AiModelOption(val id: String, val label: String)

/** True when the backend serves [modelId]. Unknown ids are never sent. */
fun isBackendModel(modelId: String): Boolean =
    BACKEND_MODELS.any { it.id == modelId }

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

/**
 * The full AI configuration the client needs for one call.
 * No provider, no key, no base URL — the backend owns all three.
 */
data class AiConfig(
    /** Resolved model ID — always one of [BACKEND_MODELS]. */
    val model: String,
    val targetLanguage: String = "en",
    val translationMode: AiTranslationMode = AiTranslationMode.LITERAL,
)
