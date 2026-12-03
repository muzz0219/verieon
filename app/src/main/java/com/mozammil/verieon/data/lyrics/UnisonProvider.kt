package com.mozammil.verieon.data.lyrics

import com.mozammil.verieon.model.LrcParser
import com.mozammil.verieon.model.LyricsData
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import org.json.JSONObject

/**
 * Unison provider (own implementation from the public docs at
 * lyrics-api-docs.boidu.dev/unison — technique only, no code
 * copied). `GET https://unison.betterlyrics.org/lyrics?v=<videoId>`
 * (or `?song=&artist=` when no video id is available) returns
 * `{success, data: {lyrics, format, submitter: {displayName,
 * keyId}}}`. `format` is `ttml` (word-synced) or `lrc`/plain.
 * Reads need no key; rate limit is 600 req/min per IP.
 *
 * Attribution: Unison requires apps to credit Unison and the
 * submitter (deadline 7 Feb 2027), so the provider returns an
 * [LyricsData.attribution] that the UI shows under the lyrics.
 * Verified live 1 Dec 2026 for video `Ugr4KKK_SqY` (Justice,
 * "Explorer"): 200 with a real TTML document.
 */
class UnisonProvider(
    private val okHttpClient: OkHttpClient,
    private val baseUrl: String = "https://unison.betterlyrics.org",
) : LyricsProvider {
    override val id: String = LyricsProviders.UNISON
    override val displayName: String = "Unison"

    override suspend fun fetch(request: LyricsRequest): Result<LyricsData?> {
        val byVideo = okHttpClient.getText(buildVideoUrl(request.videoId))
            .getOrElse { return Result.failure(it) }
        if (byVideo.status == 200 && byVideo.body != null) {
            parseResponse(byVideo.body, request.videoId)?.let { return Result.success(it) }
        }
        val byMeta = okHttpClient.getText(buildMetaUrl(request))
            .getOrElse { return Result.failure(it) }
        if (byMeta.isMiss()) return Result.success(null)
        return Result.success(parseResponse(byMeta.body ?: return Result.success(null), request.videoId))
    }

    private fun buildVideoUrl(videoId: String): String =
        baseUrl.toHttpUrl().newBuilder()
            .addPathSegment("lyrics")
            .addQueryParameter("v", videoId)
            .build().toString()

    private fun buildMetaUrl(request: LyricsRequest): String =
        baseUrl.toHttpUrl().newBuilder()
            .addPathSegment("lyrics")
            .addQueryParameter("song", request.title)
            .addQueryParameter("artist", request.artist)
            .apply {
                request.album?.takeIf { it.isNotBlank() }?.let { addQueryParameter("album", it) }
                request.durationSeconds?.let { addQueryParameter("duration", it.toString()) }
            }
            .build().toString()

    companion object {
        /**
         * `{success, data}` → [LyricsData] with attribution.
         * Null when `success` is false or the data carries no
         * usable lyrics. Pure — unit tested.
         */
        fun parseResponse(body: String, videoId: String): LyricsData? {
            val json = runCatching { JSONObject(body) }.getOrNull() ?: return null
            if (!json.optBoolean("success", false)) return null
            val data = json.optJSONObject("data") ?: return null
            val raw = data.optString("lyrics").takeIf { it.isNotBlank() } ?: return null
            val format = data.optString("format").lowercase()
            val submitter = data.optJSONObject("submitter")
                ?.optString("displayName")?.takeIf { it.isNotBlank() }
            val attribution = "Lyrics from Unison" +
                (submitter?.let { " · submitted by $it" } ?: "") +
                " (unison.betterlyrics.org/song/$videoId)"
            val trimmed = raw.trimStart('\uFEFF').trim()
            if (format == "ttml" || trimmed.startsWith("<tt")) {
                val lines = TtmlParser.parse(trimmed).takeIf { it.isNotEmpty() } ?: return null
                return LyricsData(
                    syncedLines = lines,
                    plainText = null,
                    provider = LyricsProviders.UNISON,
                    attribution = attribution,
                )
            }
            val synced = LrcParser.parse(trimmed).takeIf { it.isNotEmpty() }
            return if (synced != null) {
                LyricsData(
                    syncedLines = synced,
                    plainText = null,
                    provider = LyricsProviders.UNISON,
                    attribution = attribution,
                )
            } else {
                LyricsData(
                    syncedLines = null,
                    plainText = trimmed,
                    provider = LyricsProviders.UNISON,
                    attribution = attribution,
                )
            }
        }
    }
}
