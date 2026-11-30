package com.mozammil.verieon.data.lyrics

import com.mozammil.verieon.model.LrcParser
import com.mozammil.verieon.model.LyricsData
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import org.json.JSONObject

/**
 * Paxsenix provider (own implementation from the flow used by
 * Stash: iTunes Search resolves title/artist to an Apple track id,
 * then the Paxsenix proxy serves the Apple Music lyrics).
 *
 * 1. `itunes.apple.com/search?term=<artist title>&entity=song` —
 *    pick the best `trackId` (title match, artist match, duration
 *    within 10 s when known).
 * 2. `lyrics.paxsenix.org/apple-music/lyrics?id=<trackId>&ttml=true`
 *    — answers `{"type": "TTML", "content": "<tt …>…"}` (a leading
 *    UTF-8 BOM is stripped), or raw TTML, or an LRC string under
 *    `lyrics`/`content`.
 *
 * No key anywhere. Verified live 1 Dec 2026: iTunes returns
 * trackId 1773293184 for "Never Gonna Give You Up", and Paxsenix
 * returns a real TTML document for it.
 */
class PaxsenixProvider(
    private val okHttpClient: OkHttpClient,
    private val itunesBaseUrl: String = "https://itunes.apple.com",
    private val paxsenixBaseUrl: String = "https://lyrics.paxsenix.org",
) : LyricsProvider {
    override val id: String = LyricsProviders.PAXSENIX
    override val displayName: String = "Paxsenix"

    override suspend fun fetch(request: LyricsRequest): Result<LyricsData?> {
        val search = okHttpClient.getText(buildSearchUrl(request))
            .getOrElse { return Result.failure(it) }
        if (search.isMiss()) return Result.success(null)
        val trackId = parseSearchResponse(search.body ?: return Result.success(null), request)
            ?: return Result.success(null)
        val lyrics = okHttpClient.getText(buildLyricsUrl(trackId))
            .getOrElse { return Result.failure(it) }
        if (lyrics.isMiss()) return Result.success(null)
        return Result.success(parseLyricsResponse(lyrics.body ?: return Result.success(null)))
    }

    private fun buildSearchUrl(request: LyricsRequest): String =
        itunesBaseUrl.toHttpUrl().newBuilder()
            .addPathSegment("search")
            .addQueryParameter("term", "${request.artist} ${request.title}")
            .addQueryParameter("entity", "song")
            .addQueryParameter("limit", "5")
            .build().toString()

    private fun buildLyricsUrl(trackId: Long): String =
        paxsenixBaseUrl.toHttpUrl().newBuilder()
            .addPathSegments("apple-music/lyrics")
            .addQueryParameter("id", trackId.toString())
            .addQueryParameter("ttml", "true")
            .build().toString()

    companion object {
        /** Best iTunes `trackId` for the request. Pure — unit tested. */
        fun parseSearchResponse(body: String, request: LyricsRequest): Long? {
            val json = runCatching { JSONObject(body) }.getOrNull() ?: return null
            val results = json.optJSONArray("results") ?: return null
            val wantedTitle = request.title.normalizedForMatch()
            val wantedArtist = request.artist.normalizedForMatch()
            var firstId: Long? = null
            var titleMatchId: Long? = null
            for (i in 0 until results.length()) {
                val item = results.optJSONObject(i) ?: continue
                val trackId = item.optLong("trackId", -1L).takeIf { it > 0 } ?: continue
                if (firstId == null) firstId = trackId
                val trackName = item.optString("trackName").normalizedForMatch()
                val artistName = item.optString("artistName").normalizedForMatch()
                if (trackName != wantedTitle) continue
                val durationMs = item.optLong("trackTimeMillis", -1L).takeIf { it > 0 }
                val durationOk = request.durationSeconds == null || durationMs == null ||
                    kotlin.math.abs(durationMs / 1_000 - request.durationSeconds) <= 10
                if (!durationOk) continue
                if (artistName.isEmpty() || wantedArtist.isEmpty() ||
                    artistName.contains(wantedArtist) || wantedArtist.contains(artistName)
                ) {
                    return trackId
                }
                if (titleMatchId == null) titleMatchId = trackId
            }
            return titleMatchId ?: firstId
        }

        /**
         * Paxsenix lyrics body → [LyricsData]. Handles the JSON
         * envelope (`content` holding TTML or LRC), a raw TTML
         * document, and a plain LRC string. Pure — unit tested.
         */
        fun parseLyricsResponse(body: String): LyricsData? {
            val clean = body.trimStart('\uFEFF').trim()
            if (clean.startsWith("<tt") || clean.startsWith("<?xml")) {
                val lines = TtmlParser.parse(clean).takeIf { it.isNotEmpty() } ?: return null
                return LyricsData(syncedLines = lines, plainText = null, provider = LyricsProviders.PAXSENIX)
            }
            val json = runCatching { JSONObject(clean) }.getOrNull()
            val content = json?.let {
                it.optString("content").ifBlank { it.optString("lyrics") }
            }?.takeIf { it.isNotBlank() } ?: return null
            val trimmed = content.trimStart('\uFEFF').trim()
            if (trimmed.startsWith("<tt")) {
                val lines = TtmlParser.parse(trimmed).takeIf { it.isNotEmpty() } ?: return null
                return LyricsData(syncedLines = lines, plainText = null, provider = LyricsProviders.PAXSENIX)
            }
            val synced = LrcParser.parse(trimmed).takeIf { it.isNotEmpty() }
            return if (synced != null) {
                LyricsData(syncedLines = synced, plainText = null, provider = LyricsProviders.PAXSENIX)
            } else {
                LyricsData(syncedLines = null, plainText = trimmed, provider = LyricsProviders.PAXSENIX)
            }
        }
    }
}
