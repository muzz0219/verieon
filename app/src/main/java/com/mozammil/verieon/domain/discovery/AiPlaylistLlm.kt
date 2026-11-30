package com.mozammil.verieon.domain.discovery

import com.mozammil.verieon.domain.ai.AiProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

/**
 * Minimal OpenAI-compatible chat-completions call for AI playlists
 * (Echo REA §1.2 — AI playlist tools need the user's own API key).
 *
 * This is ONLY the transport for Discovery's playlist prompts: it
 * reads the provider + key + model the user already saved in the AI
 * Hub config (same DataStore keys, same provider ids), posts one
 * chat-completions request, and returns the model's raw reply text.
 * It does NOT build a provider picker, a key screen, a model list,
 * or a test-connection flow — that is the AI Hub track's work, and
 * Discovery must not duplicate it. If the Hub's fuller client
 * ([AiLlmClient] on fix/ai-hub-wrapped) lands first, the merge can
 * swap this transport for it; the call shape (system prompt +
 * user prompt → reply text) is the same.
 *
 * The prompt contains the user's taste summary (top artists from
 * real local history) and the playlist prompt they typed — no
 * listening history leaves the phone beyond those artist names.
 * The reply is parsed by [parseLlmTrackList]; pairs that do not
 * resolve to real catalogue tracks are dropped by the caller and
 * counted, never invented.
 */
class AiPlaylistLlm(
    private val okHttpClient: OkHttpClient,
) {
    /** Resolved endpoint + model for the user's saved config (pure, unit-testable). */
    data class ResolvedConfig(val endpoint: String, val model: String)

    fun resolveConfig(
        provider: AiProvider,
        baseUrlOverride: String,
        modelOverride: String,
        customModel: String,
    ): ResolvedConfig {
        val endpoint = baseUrlOverride.trim().ifBlank { provider.defaultBaseUrl }
        val model = when {
            modelOverride.trim() == "custom" -> customModel.trim().ifBlank { provider.defaultModel }
            modelOverride.isNotBlank() -> modelOverride.trim()
            else -> provider.defaultModel
        }
        return ResolvedConfig(endpoint, model)
    }

    /**
     * One chat-completions call. Fails honestly (no key, no
     * endpoint, HTTP error, empty reply) — the caller shows the
     * failure and falls back to Brain-only, never to a fake list.
     */
    suspend fun chatCompletion(
        provider: AiProvider,
        apiKey: String,
        baseUrlOverride: String,
        modelOverride: String,
        customModel: String,
        systemPrompt: String,
        userPrompt: String,
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val config = resolveConfig(provider, baseUrlOverride, modelOverride, customModel)
            if (apiKey.isBlank()) throw IllegalStateException("No API key saved for ${provider.label}.")
            if (config.endpoint.isBlank()) {
                throw IllegalStateException("No endpoint for ${provider.label} — set a base URL for Custom.")
            }
            val body = JSONObject().apply {
                put("model", config.model)
                put("temperature", 0.7)
                put(
                    "messages", JSONArray().apply {
                        put(JSONObject().apply {
                            put("role", "system")
                            put("content", systemPrompt)
                        })
                        put(JSONObject().apply {
                            put("role", "user")
                            put("content", userPrompt)
                        })
                    },
                )
            }
            val requestBuilder = Request.Builder()
                .url(config.endpoint)
                .addHeader("Authorization", "Bearer ${apiKey.trim()}")
                .addHeader("Content-Type", "application/json")
            if (provider == AiProvider.OPENROUTER) {
                requestBuilder.addHeader("HTTP-Referer", "https://github.com/muzz0219/verieon")
                requestBuilder.addHeader("X-Title", "Verieon")
            }
            val request = requestBuilder
                .post(body.toString().toRequestBody("application/json".toMediaType()))
                .build()
            val response = okHttpClient.newCall(request).execute()
            response.use { resp ->
                val text = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    throw IllegalStateException("The AI provider answered HTTP ${resp.code}.")
                }
                val content = JSONObject(text)
                    .optJSONArray("choices")
                    ?.optJSONObject(0)
                    ?.optJSONObject("message")
                    ?.optString("content").orEmpty().trim()
                if (content.isEmpty()) throw IllegalStateException("The AI provider returned an empty reply.")
                content
            }
        }
    }
}
