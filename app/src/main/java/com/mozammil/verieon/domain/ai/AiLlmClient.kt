package com.mozammil.verieon.domain.ai

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

/**
 * LLM client for the AI Hub (Echo REA §9.4, items 18–23).
 *
 * One OpenAI-compatible chat-completions call serves every
 * provider — OpenRouter, Google (AI Studio), OpenAI, xAI, DeepSeek
 * and Custom all expose the same shape. The key travels only to
 * the provider the user picked, in the Authorization header, and
 * is never logged or stored anywhere except the user's own
 * DataStore (one key per provider).
 *
 * Two jobs: [testConnection] (the Test Connection row — a tiny
 * "Say OK" call that proves provider + model + key work together)
 * and [translateLyrics] (AI lyrics translation in the provider's
 * model, literal or transcribed phrasing).
 */
class AiLlmClient(
    private val okHttpClient: OkHttpClient,
) {

    companion object {
        /** Parse a chat-completions body into the assistant's text. Null when unusable. */
        fun parseChatContent(body: String): String? {
            val json = runCatching { JSONObject(body) }.getOrNull() ?: return null
            val choices = json.optJSONArray("choices") ?: return null
            if (choices.length() == 0) return null
            val message = choices.optJSONObject(0)?.optJSONObject("message") ?: return null
            return message.optString("content").takeIf { it.isNotBlank() }
        }

        /** A short, human error from an error body (`{"error":{"message":…}}` or `{"message":…}`). */
        fun parseErrorMessage(body: String, fallback: String): String {
            val message = runCatching {
                val json = JSONObject(body)
                val error = json.optJSONObject("error")
                error?.optString("message")?.takeIf { it.isNotBlank() }
                    ?: json.optString("message").takeIf { it.isNotBlank() }
            }.getOrNull()
            return message ?: fallback
        }
    }

    /**
     * Verify provider + model + key with one tiny call. Returns the
     * model's reply ("OK") on success, or a failure carrying the
     * provider's own error (wrong key, unknown model, no network)
     * so the UI can report it honestly instead of a generic error.
     */
    suspend fun testConnection(config: AiConfig): Result<String> =
        withContext(Dispatchers.IO) {
            if (config.apiKey.isBlank()) {
                return@withContext Result.failure(
                    IllegalStateException("No API key set for ${config.provider.label}."),
                )
            }
            if (config.baseUrl.isBlank()) {
                return@withContext Result.failure(
                    IllegalStateException("No endpoint set — enter a base URL for Custom."),
                )
            }
            val body = chatBody(
                model = config.model,
                systemPrompt = "Reply with exactly: OK",
                userText = "OK?",
                maxTokens = 8,
            )
            val request = buildRequest(config, body) ?: return@withContext Result.failure(
                IllegalStateException("The endpoint URL looks wrong — check the base URL."),
            )
            runCatching {
                okHttpClient.newCall(request).execute().use { response ->
                    val raw = response.body?.string().orEmpty()
                    if (!response.isSuccessful) {
                        return@withContext Result.failure(
                            IllegalStateException(
                                parseErrorMessage(raw, "Connection failed (HTTP ${response.code})."),
                            ),
                        )
                    }
                    val content = parseChatContent(raw)
                        ?: return@withContext Result.failure(
                            IllegalStateException("The provider answered, but not in a form Verieon understands."),
                        )
                    Result.success(content.trim())
                }
            }.getOrElse { error ->
                Result.failure(
                    IllegalStateException("Could not reach ${config.provider.label}: ${error.message}"),
                )
            }
        }

    /**
     * Translate lyric [text] (`\n`-separated lines) into
     * [config.targetLanguage]. Literal keeps the meaning
     * line-by-line; Transcribed rephrases into natural, singable
     * phrasing. The reply must come back line-aligned with the
     * input — a result that cannot be split back into the same
     * number of lines is discarded, never shown half-right.
     */
    suspend fun translateLyrics(text: String, config: AiConfig): Result<String> =
        withContext(Dispatchers.IO) {
            if (config.apiKey.isBlank() || config.baseUrl.isBlank()) {
                return@withContext Result.failure(
                    IllegalStateException("Set an API key for ${config.provider.label} first."),
                )
            }
            val lines = text.lines()
            val language = AI_TARGET_LANGUAGES.firstOrNull { it.code == config.targetLanguage }
                ?.label ?: config.targetLanguage
            val systemPrompt = when (config.translationMode) {
                AiTranslationMode.LITERAL ->
                    "Translate these song lyrics into $language, line by line, keeping the meaning. " +
                        "Reply with ONLY the translation, one translated line per input line, same line count, no extra text."
                AiTranslationMode.TRANSCRIBED ->
                    "Translate these song lyrics into $language as natural, singable phrasing a singer could perform. " +
                        "Keep the meaning and the feeling, not the word order. " +
                        "Reply with ONLY the translation, one translated line per input line, same line count, no extra text."
            }
            val body = chatBody(
                model = config.model,
                systemPrompt = systemPrompt,
                userText = text,
                maxTokens = 1500,
            )
            val request = buildRequest(config, body) ?: return@withContext Result.failure(
                IllegalStateException("The endpoint URL looks wrong — check the base URL."),
            )
            runCatching {
                okHttpClient.newCall(request).execute().use { response ->
                    val raw = response.body?.string().orEmpty()
                    if (!response.isSuccessful) {
                        return@withContext Result.failure(
                            IllegalStateException(
                                parseErrorMessage(raw, "Translation failed (HTTP ${response.code})."),
                            ),
                        )
                    }
                    val content = parseChatContent(raw)?.trim()
                        ?: return@withContext Result.failure(
                            IllegalStateException("The provider answered, but not in a form Verieon understands."),
                        )
                    if (content.lines().size != lines.size) {
                        return@withContext Result.failure(
                            IllegalStateException("Translation came back misaligned — keeping the original lyrics."),
                        )
                    }
                    Result.success(content)
                }
            }.getOrElse { error ->
                Result.failure(
                    IllegalStateException("Could not reach ${config.provider.label}: ${error.message}"),
                )
            }
        }

    /** Chat-completions JSON body. Pure — unit-tested. */
    internal fun chatBody(
        model: String,
        systemPrompt: String,
        userText: String,
        maxTokens: Int,
    ): String = JSONObject().apply {
        put("model", model)
        put("messages", JSONArray().apply {
            put(JSONObject().apply {
                put("role", "system")
                put("content", systemPrompt)
            })
            put(JSONObject().apply {
                put("role", "user")
                put("content", userText)
            })
        })
        put("max_tokens", maxTokens)
        put("temperature", 0.3)
    }.toString()

    /** POST with the key in the Authorization header. Null when the URL is malformed. */
    internal fun buildRequest(config: AiConfig, jsonBody: String): Request? {
        val request = runCatching {
            Request.Builder()
                .url(config.baseUrl)
                .header("Authorization", "Bearer ${config.apiKey}")
                .header("Content-Type", "application/json")
                .post(jsonBody.toRequestBody("application/json".toMediaType()))
                .build()
        }.getOrNull() ?: return null
        return request
    }
}
