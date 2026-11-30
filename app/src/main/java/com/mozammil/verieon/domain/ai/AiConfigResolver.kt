package com.mozammil.verieon.domain.ai

import com.mozammil.verieon.data.local.PreferencesStore
import kotlinx.coroutines.flow.first

/**
 * Resolves the stored AI Hub choices into one [AiConfig] — the
 * single place that turns "what the user picked" into "what the
 * client calls". Used by the lyrics path and by Test Connection,
 * so both always agree on provider + key + model.
 *
 * Resolution rules (all honest, no guessing):
 * - Empty stored base URL → the provider's default endpoint.
 *   Custom has no default, so an empty base URL stays empty and
 *   the client fails with "enter a base URL".
 * - Empty stored model → the provider's default model.
 * - Stored model "custom" → the user's custom-model text, or the
 *   provider default when that text is empty.
 * - Blank key for the chosen provider → null (no AI route).
 */
object AiConfigResolver {

    suspend fun resolve(
        preferencesStore: PreferencesStore,
        targetLang: String = "en",
    ): AiConfig? {
        val provider = AiProvider.fromId(
            runCatching { preferencesStore.aiProvider.first() }.getOrNull(),
        )
        val apiKey = runCatching {
            preferencesStore.aiApiKey(provider.id).first()
        }.getOrNull().orEmpty()
        if (apiKey.isBlank()) return null
        val storedBaseUrl = runCatching {
            preferencesStore.aiBaseUrl.first()
        }.getOrNull().orEmpty()
        val storedModel = runCatching {
            preferencesStore.aiModel.first()
        }.getOrNull().orEmpty()
        val customModel = runCatching {
            preferencesStore.aiCustomModel.first()
        }.getOrNull().orEmpty()
        val mode = AiTranslationMode.fromId(
            runCatching { preferencesStore.aiTranslationMode.first() }.getOrNull(),
        )
        val model = when {
            storedModel == CUSTOM_MODEL_ID ->
                customModel.ifBlank { provider.defaultModel }
            storedModel.isNotBlank() -> storedModel
            else -> provider.defaultModel
        }
        return AiConfig(
            provider = provider,
            apiKey = apiKey,
            baseUrl = storedBaseUrl.ifBlank { provider.defaultBaseUrl },
            model = model,
            targetLanguage = targetLang,
            translationMode = mode,
        )
    }
}
