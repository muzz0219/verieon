package com.mozammil.verieon.data.lyrics

import com.mozammil.verieon.model.LyricLine
import com.mozammil.verieon.model.LyricWord
import com.mozammil.verieon.model.LyricsData
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import org.json.JSONObject

/**
 * YouLyPlus provider — the LyricsPlus backend
 * (`lyricsplus.binimum.org`, Apache-2.0, docs at
 * `docs/endpoints.md` in ibratabian17/lyricsplus — technique only,
 * no code copied). `GET /v1/lyrics/get?title=&artist=&album=&duration=`
 * returns the flat V1 payload: `lyrics[]` of token segments
 * `{time, duration, text, isLineEnding}` — syllable/word-level
 * timing from Apple Music, QQ Music, Spotify and Musixmatch.
 *
 * Segments are grouped into lines at `isLineEnding == 1` (a
 * segment is a word/syllable, so it also becomes a [LyricWord]).
 * Verified live 1 Dec 2026 for "Never Gonna Give You Up" /
 * Rick Astley: 200 with a syllable-timed payload.
 */
class YouLyPlusProvider(
    private val okHttpClient: OkHttpClient,
    private val baseUrl: String = "https://lyricsplus.binimum.org",
) : LyricsProvider {
    override val id: String = LyricsProviders.YOULYPLUS
    override val displayName: String = "YouLyPlus"

    override suspend fun fetch(request: LyricsRequest): Result<LyricsData?> {
        val url = baseUrl.toHttpUrl().newBuilder()
            .addPathSegments("v1/lyrics/get")
            .addQueryParameter("title", request.title)
            .addQueryParameter("artist", request.artist)
            .apply {
                request.album?.takeIf { it.isNotBlank() }?.let { addQueryParameter("album", it) }
                request.durationSeconds?.let { addQueryParameter("duration", it.toString()) }
            }
            .build().toString()
        val result = okHttpClient.getText(url)
            .getOrElse { return Result.failure(it) }
        if (result.isMiss()) return Result.success(null)
        return Result.success(parseResponse(result.body ?: return Result.success(null)))
    }

    companion object {
        /**
         * V1 payload → lines. Also accepts a `{"ttml": …}` body
         * (the `/v1/ttml/get` shape) and a plain `{"lyrics": "…"}`
         * string. Pure — unit tested.
         */
        fun parseResponse(body: String): LyricsData? {
            val json = runCatching { JSONObject(body) }.getOrNull() ?: return null
            json.optString("ttml").takeIf { it.isNotBlank() }?.let { ttml ->
                val lines = TtmlParser.parse(ttml).takeIf { it.isNotEmpty() } ?: return null
                return LyricsData(syncedLines = lines, plainText = null, provider = LyricsProviders.YOULYPLUS)
            }
            val array = json.optJSONArray("lyrics") ?: run {
                val plain = json.optString("lyrics").takeIf { it.isNotBlank() } ?: return null
                return LyricsData(syncedLines = null, plainText = plain, provider = LyricsProviders.YOULYPLUS)
            }
            if (array.length() == 0) return null
            val lines = mutableListOf<LyricLine>()
            var currentWords = mutableListOf<LyricWord>()
            var currentStartMs: Long? = null
            var currentText = StringBuilder()
            fun flush() {
                val start = currentStartMs ?: return
                val text = currentText.toString().trim()
                if (text.isEmpty()) return
                lines.add(LyricLine(startMs = start, text = text, words = currentWords.toList()))
                currentWords = mutableListOf()
                currentStartMs = null
                currentText = StringBuilder()
            }
            for (i in 0 until array.length()) {
                val segment = array.optJSONObject(i) ?: continue
                val time = segment.optLong("time", -1L).takeIf { it >= 0 } ?: continue
                val duration = segment.optLong("duration", 0L).coerceAtLeast(0L)
                val text = segment.optString("text").takeIf { it.isNotEmpty() } ?: continue
                if (currentStartMs == null) currentStartMs = time
                currentText.append(text)
                currentWords.add(
                    LyricWord(startMs = time, endMs = time + duration, text = text.trim()),
                )
                if (segment.optInt("isLineEnding", 0) == 1) flush()
            }
            flush()
            if (lines.isEmpty()) return null
            return LyricsData(
                syncedLines = lines.sortedBy { it.startMs },
                plainText = null,
                provider = LyricsProviders.YOULYPLUS,
            )
        }
    }
}
