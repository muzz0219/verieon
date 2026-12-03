package com.mozammil.verieon.domain.ai

import com.mozammil.verieon.data.local.PreferencesStore
import kotlinx.coroutines.flow.first

/**
 * Resolves the stored AI Hub choices into one [AiConfig] — the
 * single place that turns "what the user picked" into "what the
 * client calls". Used by the lyrics path and by Test Connection,
 * so both always agree on the model.
 *
 * Backend-proxy edition: there is no key, provider, or base URL
 * to resolve any more — the backend owns all three. The only
 * stored choice is the model, validated against the backend's
 * allowlist; an unknown stored id falls back to the default
 * instead of ever being sent.
 */
object AiConfigResolver {

    suspend fun resolve(
        preferencesStore: PreferencesStore,
        targetLang: String = "en",
    ): AiConfig {
        val storedModel = runCatching {
            preferencesStore.aiModel.first()
        }.getOrNull().orEmpty()
        val mode = AiTranslationMode.fromId(
            runCatching { preferencesStore.aiTranslationMode.first() }.getOrNull(),
        )
        return AiConfig(
            model = storedModel.ifBlank { DEFAULT_BACKEND_MODEL }
                .takeIf { isBackendModel(it) } ?: DEFAULT_BACKEND_MODEL,
            targetLanguage = targetLang,
            translationMode = mode,
        )
    }
}
