package com.mozammil.verieon.data.lyrics

import com.mozammil.verieon.model.LrcParser
import com.mozammil.verieon.model.LyricsData
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import org.json.JSONObject

/**
 * SimpMusic lyrics provider (own implementation against the public
 * SimpMusic Lyrics API at `api-lyrics.simpmusic.org`, indexed by
 * YouTube video id: `GET /v1/lyrics/{videoId}`).
 *
 * Honest limitation, verified live 1 Dec 2026: the server answers
 * third-party apps with HTTP 403 `{"reason": "This API is only
 * available to SimpMusic clients"}` — even with a plain Verieon
 * User-Agent. Verieon does NOT spoof another app's identity to get
 * past that check, so this provider currently delivers nothing and
 * reports the restriction as its failure message instead of
 * silently pretending the song has no lyrics. It stays in the
 * chain (enabled, ordered) so it starts working the moment the
 * restriction lifts or SimpMusic opens third-party access.
 *
 * The response parser is deliberately lenient (the success shape
 * could not be observed past the 403): it looks for a lyric string
 * under `syncedLyrics` / `lyrics` / `lrc` / `plainLyrics`, at the
 * top level or inside a `data` object, and treats `[mm:ss]` text
 * as synced LRC, anything else as plain text.
 */
class SimpMusicProvider(
    private val okHttpClient: OkHttpClient,
    private val baseUrl: String = "https://api-lyrics.simpmusic.org",
) : LyricsProvider {
    override val id: String = LyricsProviders.SIMPMUSIC
    override val displayName: String = "SimpMusic"

    override suspend fun fetch(request: LyricsRequest): Result<LyricsData?> {
        val url = baseUrl.toHttpUrl().newBuilder()
            .addPathSegments("v1/lyrics")
            .addPathSegment(request.videoId)
            .build().toString()
        val result = okHttpClient.getText(url)
            .getOrElse { return Result.failure(it) }
        if (result.status == 403) {
            return Result.failure(
                IllegalStateException(
                    "SimpMusic only serves its own app clients (HTTP 403).",
                ),
            )
        }
        if (result.isMiss()) return Result.success(null)
        return Result.success(parseResponse(result.body ?: return Result.success(null)))
    }

    companion object {
        /** Lenient lyric-string extraction (see class doc). Pure. */
        fun parseResponse(body: String): LyricsData? {
            val json = runCatching { JSONObject(body) }.getOrNull() ?: return null
            val text = extractLyricText(json) ?: return null
            val synced = LrcParser.parse(text).takeIf { it.isNotEmpty() }
            return if (synced != null) {
                LyricsData(syncedLines = synced, plainText = null, provider = LyricsProviders.SIMPMUSIC)
            } else if (text.isNotBlank()) {
                LyricsData(syncedLines = null, plainText = text, provider = LyricsProviders.SIMPMUSIC)
            } else {
                null
            }
        }

        private fun extractLyricText(json: JSONObject): String? {
            for (key in listOf("syncedLyrics", "lyrics", "lrc", "plainLyrics")) {
                json.optString(key).takeIf { it.isNotBlank() }?.let { return it }
            }
            val data = json.optJSONObject("data") ?: return null
            for (key in listOf("syncedLyrics", "lyrics", "lrc", "plainLyrics")) {
                data.optString(key).takeIf { it.isNotBlank() }?.let { return it }
            }
            return null
        }
    }
}
