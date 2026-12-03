package com.mozammil.verieon.data.lyrics

import com.mozammil.verieon.model.LrcParser
import com.mozammil.verieon.model.LyricsData
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import org.json.JSONObject

/**
 * BetterLyrics provider (own implementation from the public docs
 * at docs.betterlyrics.org — technique only, no code copied).
 *
 * Two endpoints, both on `api.betterlyrics.org`:
 * 1. `/getLyrics?s=&a=&al=&d=` — word-synced TTML in the `ttml`
 *    field. Cached lyrics need no key; a cache miss answers 401
 *    unless the request carries an `X-API-Key` header, so the
 *    user's own key (Settings → Lyrics → BetterLyrics API key,
 *    optional) is sent when set.
 * 2. `/kugou/getLyrics` (same params) — LRC-style text in the
 *    `lyrics` field, line-level, never needs a key. Used when the
 *    TTML call 401s without a key or returns no TTML.
 *
 * Verified live 1 Dec 2026: `/kugou/getLyrics` for "Never Gonna
 * Give You Up" / Rick Astley returns 200 with real LRC text.
 */
class BetterLyricsProvider(
    private val okHttpClient: OkHttpClient,
    private val apiKeyProvider: suspend () -> String? = { null },
    private val baseUrl: String = "https://api.betterlyrics.org",
) : LyricsProvider {
    override val id: String = LyricsProviders.BETTER_LYRICS
    override val displayName: String = "BetterLyrics"

    override suspend fun fetch(request: LyricsRequest): Result<LyricsData?> {
        val apiKey = runCatching { apiKeyProvider() }.getOrNull()?.trim().orEmpty()
        val headers = if (apiKey.isNotBlank()) {
            mapOf("X-API-Key" to apiKey)
        } else {
            emptyMap()
        }
        val ttmlResult = okHttpClient.getText(buildUrl("getLyrics", request), headers)
            .getOrElse { return Result.failure(it) }
        if (ttmlResult.status == 200 && ttmlResult.body != null) {
            parseTtmlResponse(ttmlResult.body)?.let { return Result.success(it) }
        }
        // 401 (cache miss, no key), empty TTML, or any miss: the
        // KuGou-flavoured endpoint needs no key at all.
        val lrcResult = okHttpClient.getText(buildUrl("kugou/getLyrics", request))
            .getOrElse { return Result.failure(it) }
        if (lrcResult.isMiss()) return Result.success(null)
        return Result.success(parseLrcResponse(lrcResult.body ?: return Result.success(null)))
    }

    private fun buildUrl(endpoint: String, request: LyricsRequest): String {
        val builder = baseUrl.toHttpUrl().newBuilder()
        endpoint.split("/").forEach { builder.addPathSegment(it) }
        builder.addQueryParameter("s", request.title)
        builder.addQueryParameter("a", request.artist)
        request.album?.takeIf { it.isNotBlank() }?.let { builder.addQueryParameter("al", it) }
        request.durationSeconds?.let { builder.addQueryParameter("d", it.toString()) }
        return builder.build().toString()
    }

    companion object {
        /** `{"ttml": "<tt …>…"}` → word-synced lines. Pure. */
        fun parseTtmlResponse(body: String): LyricsData? {
            val json = runCatching { JSONObject(body) }.getOrNull() ?: return null
            val ttml = json.optString("ttml").takeIf { it.isNotBlank() } ?: return null
            val lines = TtmlParser.parse(ttml).takeIf { it.isNotEmpty() } ?: return null
            return LyricsData(syncedLines = lines, plainText = null, provider = LyricsProviders.BETTER_LYRICS)
        }

        /** `{"lyrics": "[00:19.31]…"}` → LRC lines. Pure. */
        fun parseLrcResponse(body: String): LyricsData? {
            val json = runCatching { JSONObject(body) }.getOrNull() ?: return null
            val lrc = json.optString("lyrics").takeIf { it.isNotBlank() } ?: return null
            val synced = LrcParser.parse(lrc).takeIf { it.isNotEmpty() }
            return if (synced != null) {
                LyricsData(syncedLines = synced, plainText = null, provider = LyricsProviders.BETTER_LYRICS)
            } else {
                LyricsData(syncedLines = null, plainText = lrc, provider = LyricsProviders.BETTER_LYRICS)
            }
        }
    }
}
