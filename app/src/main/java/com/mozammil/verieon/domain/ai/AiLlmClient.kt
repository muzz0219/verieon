package com.mozammil.verieon.domain.ai

import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject

/**
 * LLM client for the AI Hub — Verieon backend proxy edition.
 *
 * Every AI call is one POST to the Verieon backend's /v1/ai/chat.
 * The API key lives on the server, never on the phone: this client
 * sends NO Authorization header and holds no key anywhere. The
 * only identity sent is an anonymous random device UUID (stored
 * once in DataStore) so the backend can enforce its per-device
 * daily cap — never a hardware ID, never account data.
 *
 * Two jobs: [testConnection] (the Test Connection row — a tiny
 * "Say OK" call that proves the backend route + model work) and
 * [translateLyrics] (AI lyrics translation, literal or transcribed
 * phrasing). Both report the backend's own errors honestly:
 * 503 means the server key is not set yet, 429 means the daily
 * cap is hit, 502 means the provider refused.
 */
class AiLlmClient(
    private val okHttpClient: OkHttpClient,
    private val deviceIdProvider: suspend () -> String = { UUID.randomUUID().toString() },
) {

    companion object {
        /** Verieon backend base URL — the only AI endpoint the app calls. */
        const val BACKEND_BASE_URL = "https://verieon-backend.mozammilsiddiqui74.workers.dev"

        /** Chat path on the backend. */
        const val CHAT_PATH = "/v1/ai/chat"

        /** Full chat URL. */
        const val CHAT_URL = BACKEND_BASE_URL + CHAT_PATH

        /** Daily cap the backend enforces per device. */
        const val DAILY_LIMIT = 50

        /** Parse a backend success body `{"content": …}` into the text. Null when unusable. */
        fun parseBackendContent(body: String): String? {
            val json = runCatching { JSONObject(body) }.getOrNull() ?: return null
            return json.optString("content").takeIf { it.isNotBlank() }
        }

        /** Parse a backend usage block `{"usage":{"usedToday":n,"limit":n}}`. Nulls when absent. */
        fun parseBackendUsage(body: String): AiUsage? {
            val json = runCatching { JSONObject(body) }.getOrNull() ?: return null
            val usage = json.optJSONObject("usage") ?: return null
            if (!usage.has("usedToday") && !usage.has("limit")) return null
            return AiUsage(
                usedToday = if (usage.has("usedToday")) usage.optInt("usedToday") else null,
                limit = if (usage.has("limit")) usage.optInt("limit") else null,
            )
        }

        /**
         * A short, human error from an error body
         * (`{"error":{"code":…,"message":…}}`, optionally with
         * top-level "limit"/"usedToday" on 429) or `{"message":…}`.
         */
        fun parseErrorMessage(body: String, fallback: String): String {
            val message = runCatching {
                val json = JSONObject(body)
                val error = json.optJSONObject("error")
                error?.optString("message")?.takeIf { it.isNotBlank() }
                    ?: json.optString("message").takeIf { it.isNotBlank() }
            }.getOrNull()
            return message ?: fallback
        }

        /** The backend's error code (`{"error":{"code":…}}`), or null. */
        fun parseErrorCode(body: String): String? {
            val json = runCatching { JSONObject(body) }.getOrNull() ?: return null
            return json.optJSONObject("error")?.optString("code")?.takeIf { it.isNotBlank() }
        }

        /** Top-level "usedToday"/"limit" on a 429 body, or null. */
        fun parseRateLimitUsage(body: String): AiUsage? {
            val json = runCatching { JSONObject(body) }.getOrNull() ?: return null
            if (!json.has("usedToday") && !json.has("limit")) return null
            return AiUsage(
                usedToday = if (json.has("usedToday")) json.optInt("usedToday") else null,
                limit = if (json.has("limit")) json.optInt("limit") else null,
            )
        }
    }

    /**
     * Verify the backend route + model with one tiny call. Returns
     * the model's reply ("OK") plus the day's usage on success, or
     * an [AiError] carrying the backend's own reason — 503 when AI
     * is not configured on the server yet, 429 when the daily cap
     * is hit — so the UI can report it honestly instead of a
     * generic error or a fake success.
     */
    suspend fun testConnection(config: AiConfig): Result<AiChatReply> =
        withContext(Dispatchers.IO) {
            val body = chatBody(
                deviceId = deviceIdProvider(),
                model = config.model,
                systemPrompt = "Reply with exactly: OK",
                userText = "OK?",
                maxTokens = 8,
            )
            val request = buildRequest(body) ?: return@withContext Result.failure(
                AiError.Network("The AI backend URL looks wrong — this is a bug, not your connection."),
            )
            runCatching {
                okHttpClient.newCall(request).execute().use { response ->
                    val raw = response.body?.string().orEmpty()
                    if (!response.isSuccessful) {
                        return@withContext Result.failure(
                            errorFor(response.code, raw),
                        )
                    }
                    val content = parseBackendContent(raw)?.trim()
                        ?: return@withContext Result.failure(
                            AiError.Network("The AI service answered, but not in a form Verieon understands."),
                        )
                    Result.success(AiChatReply(content, parseBackendUsage(raw)))
                }
            }.getOrElse { error ->
                Result.failure(
                    AiError.Network("Could not reach the AI service: ${error.message}"),
                )
            }
        }

    /**
     * One general chat call through the backend (Discovery AI
     * playlists, 1 Dec 2026). Same route and same honest errors as
     * [testConnection]: the model, system prompt and user text go
     * to /v1/ai/chat, the reply text comes back. 503 means the
     * server key is not set yet, 429 the daily cap.
     */
    suspend fun chat(
        systemPrompt: String,
        userText: String,
        config: AiConfig,
        maxTokens: Int = 1500,
    ): Result<String> =
        withContext(Dispatchers.IO) {
            val body = chatBody(
                deviceId = deviceIdProvider(),
                model = config.model,
                systemPrompt = systemPrompt,
                userText = userText,
                maxTokens = maxTokens,
            )
            val request = buildRequest(body) ?: return@withContext Result.failure(
                AiError.Network("The AI backend URL looks wrong — this is a bug, not your connection."),
            )
            runCatching {
                okHttpClient.newCall(request).execute().use { response ->
                    val raw = response.body?.string().orEmpty()
                    if (!response.isSuccessful) {
                        return@withContext Result.failure(errorFor(response.code, raw))
                    }
                    val content = parseBackendContent(raw)?.trim()
                        ?: return@withContext Result.failure(
                            AiError.Network("The AI service answered, but not in a form Verieon understands."),
                        )
                    Result.success(content)
                }
            }.getOrElse { error ->
                Result.failure(
                    AiError.Network("Could not reach the AI service: ${error.message}"),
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
                deviceId = deviceIdProvider(),
                model = config.model,
                systemPrompt = systemPrompt,
                userText = text,
                maxTokens = 1500,
            )
            val request = buildRequest(body) ?: return@withContext Result.failure(
                AiError.Network("The AI backend URL looks wrong — this is a bug, not your connection."),
            )
            runCatching {
                okHttpClient.newCall(request).execute().use { response ->
                    val raw = response.body?.string().orEmpty()
                    if (!response.isSuccessful) {
                        return@withContext Result.failure(
                            errorFor(response.code, raw),
                        )
                    }
                    val content = parseBackendContent(raw)?.trim()
                        ?: return@withContext Result.failure(
                            AiError.Network("The AI service answered, but not in a form Verieon understands."),
                        )
                    if (content.lines().size != lines.size) {
                        return@withContext Result.failure(
                            AiError.Network("Translation came back misaligned — keeping the original lyrics."),
                        )
                    }
                    Result.success(content)
                }
            }.getOrElse { error ->
                Result.failure(
                    AiError.Network("Could not reach the AI service: ${error.message}"),
                )
            }
        }

    /** Backend chat JSON body. Pure — unit-tested. */
    internal fun chatBody(
        deviceId: String,
        model: String,
        systemPrompt: String,
        userText: String,
        maxTokens: Int,
    ): String = JSONObject().apply {
        put("deviceId", deviceId)
        put("model", model)
        put("systemPrompt", systemPrompt)
        put("userText", userText)
        put("maxTokens", maxTokens)
    }.toString()

    /**
     * POST to the Verieon backend. No Authorization header — the
     * key lives on the server. Null when the URL is malformed.
     */
    internal fun buildRequest(jsonBody: String): Request? {
        return runCatching {
            Request.Builder()
                .url(CHAT_URL)
                .header("Content-Type", "application/json")
                .post(jsonBody.toRequestBody("application/json".toMediaType()))
                .build()
        }.getOrNull()
    }

    /** Map a backend HTTP failure to the honest [AiError] for it. */
    internal fun errorFor(httpCode: Int, rawBody: String): AiError {
        val code = parseErrorCode(rawBody)
        val serverMessage = parseErrorMessage(rawBody, "")
        return when {
            httpCode == 503 || code == "ai_not_configured" ->
                AiError.NotConfigured(
                    serverMessage.ifBlank { "AI is not configured yet." },
                )
            httpCode == 429 || code == "rate_limited" -> {
                val usage = parseRateLimitUsage(rawBody)
                    ?: parseBackendUsage(rawBody)
                val used = usage?.usedToday
                val limit = usage?.limit ?: DAILY_LIMIT
                AiError.RateLimited(
                    message = serverMessage.ifBlank {
                        val count = if (used != null) " ($used of $limit used today)" else ""
                        "Daily AI limit reached$count. Try again tomorrow."
                    },
                    usedToday = used,
                    limit = limit,
                )
            }
            httpCode == 400 || code == "bad_request" || code == "unknown_model" ->
                AiError.BadRequest(
                    serverMessage.ifBlank { "The AI service rejected this request (HTTP 400)." },
                )
            httpCode == 502 || code == "provider_error" ->
                AiError.ProviderError(
                    serverMessage.ifBlank { "The AI provider refused the request. Try again later." },
                )
            else ->
                AiError.Network(
                    serverMessage.ifBlank { "AI request failed (HTTP $httpCode)." },
                )
        }
    }
}

/** A successful backend chat reply, with the day's usage when the backend reports it. */
data class AiChatReply(
    val content: String,
    val usage: AiUsage? = null,
)

/** Daily usage the backend reports: calls used today out of the cap. */
data class AiUsage(
    val usedToday: Int? = null,
    val limit: Int? = null,
)

/** Typed backend failures, so the UI can show each one honestly. */
sealed class AiError(message: String) : Exception(message) {
    /** 503 — the server key is not set yet. Never a fake success. */
    class NotConfigured(message: String) : AiError(message)

    /** 429 — the 50-calls/day/device cap is hit. */
    class RateLimited(
        message: String,
        val usedToday: Int? = null,
        val limit: Int? = null,
    ) : AiError(message)

    /** 400 — bad fields or a model the backend does not serve. */
    class BadRequest(message: String) : AiError(message)

    /** 502 — the provider refused. */
    class ProviderError(message: String) : AiError(message)

    /** Network failure, malformed reply, or any other HTTP error. */
    class Network(message: String) : AiError(message)
}
