package com.mozammil.verieon.data.lrclib

import com.mozammil.verieon.model.LrcParser
import com.mozammil.verieon.model.LyricsData
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject

/**
 * LRCLib lyrics client (Slice 2.4, ARCHITECTURE.md §7.4 / §6.5).
 *
 * Free, no API key (Rule 0.4). [fetchLyrics] tries candidate
 * (artist, title) pairs in order — primary artist + bare title
 * first, full strings last — exact `GET /api/get` for each pair,
 * then a fuzzy `GET /api/search` on the best pair and a title-only
 * search. Both endpoints carry `syncedLyrics` (LRC) and/or
 * `plainLyrics`; the search fallback takes the first result that
 * has any lyrics (plain-only in practice).
 *
 * Defensive by design: any HTTP error, malformed JSON, empty body
 * or missing field yields `Result.success(null)` ("no lyrics") or a
 * `Result.failure` only for transport errors — never a crash, never
 * a fake lyric. The repository turns null into the honest empty
 * state ("No lyrics found for this song").
 *
 * [baseUrl] is injectable so unit tests can point the client at a
 * local HTTP server instead of the real service. Bound in
 * AppModule (the default `baseUrl` is a plain default argument,
 * which Hilt cannot provide on its own).
 */
class LrcLibClient(
    private val okHttpClient: OkHttpClient,
    private val baseUrl: String = "https://lrclib.net",
) {

    companion object {
        const val PROVIDER = "lrclib"

        /**
         * LRCLib's API docs require clients to identify themselves
         * (User-Agent with app name, version and a contact link),
         * and honour 429 Retry-After. The header keeps the free
         * service usable instead of looking like an anonymous bot.
         */
        const val USER_AGENT = "Verieon/1.0 (https://github.com/muzz0219/octave)"

        /**
         * Parse one `/api/get` response body into [LyricsData].
         * Pure (no I/O) so tests can feed fixtures directly. Returns
         * null when the body is not a usable lyric object.
         */
        fun parseGetResponse(body: String): LyricsData? {
            val json = runCatching { JSONObject(body) }.getOrNull() ?: return null
            return lyricsFromJson(json)
        }

        /**
         * Parse one `/api/search` response body (a JSON array) into
         * the first result that carries any lyrics. Null when the
         * array is empty, malformed, or nothing has lyrics.
         */
        fun parseSearchResponse(body: String): LyricsData? {
            val array = runCatching { JSONArray(body) }.getOrNull() ?: return null
            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                val lyrics = lyricsFromJson(item)
                if (lyrics != null && !lyrics.isEmpty) return lyrics
            }
            return null
        }

        /**
         * Artist candidates, best first: the primary artist, then the
         * full string. LRCLib stores one artist per row — the full
         * search-result string ("Arijit Singh, Sanjay Leela
         * Bhansali…") matches nothing, while the primary artist
         * alone hits (verified live 30 Nov 2026, "Binte Dil").
         * Pure, so tests can call it directly.
         */
        fun candidateArtists(artist: String): List<String> {
            val full = artist.trim()
            if (full.isBlank()) return emptyList()
            val primary = full.split(",", "&")
                .firstOrNull()
                ?.trim()
                .orEmpty()
                .replace(Regex("(?i)\\s+feat\\.?\\s+.*$"), "")
                .replace(Regex("(?i)\\s+ft\\.?\\s+.*$"), "")
                .trim()
            return listOfNotNull(
                primary.takeIf { it.isNotBlank() },
                full.takeIf { it != primary },
            ).distinct()
        }

        /**
         * Title candidates, best first: the bare title, then the raw
         * title. YouTube Music titles often carry a trailing
         * "(From 'Padmaavat')" / "(Official Video)" / "[…]" suffix
         * LRCLib does not store — the bare title is the one in its
         * catalogue (verified live 30 Nov 2026: "Binte Dil (From
         * 'Padmaavat')" 404s, "Binte Dil" hits). Pure, so tests can
         * call it directly.
         */
        fun candidateTitles(title: String): List<String> {
            val raw = title.trim()
            if (raw.isBlank()) return emptyList()
            val cleaned = raw
                .replace(Regex("\\s*\\([^)]*\\)\\s*$"), "")
                .replace(Regex("\\s*\\[[^]]*\\]\\s*$"), "")
                .trim()
            return listOfNotNull(
                cleaned.takeIf { it.isNotBlank() },
                raw.takeIf { it != cleaned },
            ).distinct()
        }

        private fun lyricsFromJson(json: JSONObject): LyricsData? {
            val syncedRaw = json.optString("syncedLyrics").takeIf { it.isNotBlank() }
            val plainRaw = json.optString("plainLyrics").takeIf { it.isNotBlank() }
            val synced = syncedRaw?.let { LrcParser.parse(it) }?.takeIf { it.isNotEmpty() }
            if (synced == null && plainRaw == null) return null
            return LyricsData(syncedLines = synced, plainText = plainRaw, provider = PROVIDER)
        }
    }

    /**
     * Fetch lyrics for one track. Returns `Result.success(null)`
     * when LRCLib has no lyrics for it (404, empty search, or a
     * response with no lyric fields). Returns `Result.failure` only
     * when the network itself failed, so the UI can tell "no lyrics"
     * apart from "could not reach the lyrics service".
     *
     * Query order (verified live 30 Nov 2026 — "Binte Dil"):
     * LRCLib stores ONE artist per row, so the full artist string
     * from a search result ("Arijit Singh, Sanjay Leela
     * Bhansali…") 404s on `/api/get` AND returns [] on `/api/search`,
     * while the primary artist alone hits immediately; likewise a
     * title carrying "(From 'Padmaavat')" 404s while the bare title
     * hits. So each lookup tries the candidate pairs in order —
     * primary artist + bare title first, full strings last — exact
     * `/api/get` for every pair, then the fuzzy fallbacks
     * (`/api/search` on the best pair, then a title-only search).
     * First hit wins; a total miss is at most 4 exact + 2 search
     * calls, and only on a cache miss (hits are cached in Room).
     */
    suspend fun fetchLyrics(
        artist: String,
        track: String,
        durationSeconds: Long? = null,
    ): Result<LyricsData?> =
        withContext(Dispatchers.IO) {
            runCatching {
                val pairs = candidateArtists(artist).flatMap { artistName ->
                    candidateTitles(track).map { trackName -> artistName to trackName }
                }
                for ((artistName, trackName) in pairs) {
                    get(buildUrl("get", artistName, trackName, durationSeconds))?.let {
                        return@runCatching it
                    }
                }
                // Exact lookups all missed — fuzzy search on the best
                // pair, then a title-only search (no artist filter).
                val bestPair = pairs.firstOrNull()
                if (bestPair != null) {
                    search(buildUrl("search", bestPair.first, bestPair.second))?.let {
                        return@runCatching it
                    }
                }
                for (trackName in candidateTitles(track)) {
                    search(buildUrl("search", artistName = null, trackName = trackName))?.let {
                        return@runCatching it
                    }
                }
                null
            }
        }

    /** One `/api/{endpoint}` URL; [artistName] is omitted for a title-only search. */
    private fun buildUrl(
        endpoint: String,
        artistName: String?,
        trackName: String,
        durationSeconds: Long? = null,
    ): String {
        val builder = baseUrl.toHttpUrl().newBuilder()
            .addPathSegment("api")
            .addPathSegment(endpoint)
        if (artistName != null) builder.addQueryParameter("artist_name", artistName)
        builder.addQueryParameter("track_name", trackName)
        // /api/get matches a specific recording by duration
        // (seconds); /api/search takes no duration. A duration
        // miss just falls through to search, as before — but a
        // hit can no longer be the LRC of a wrong version/edit
        // that shares the title.
        if (durationSeconds != null) {
            builder.addQueryParameter("duration", durationSeconds.toString())
        }
        return builder.build().toString()
    }

    /** One `/api/get` call. Null on 404 / empty / unparsable — the caller falls back to search. */
    private fun get(url: String): LyricsData? {
        val request = buildRequest(url)
        okHttpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            val body = response.body?.string() ?: return null
            return parseGetResponse(body)
        }
    }

    /** One `/api/search` call. Null when nothing usable comes back. */
    private fun search(url: String): LyricsData? {
        val request = buildRequest(url)
        okHttpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            val body = response.body?.string() ?: return null
            return parseSearchResponse(body)
        }
    }

    /** GET with the client-identification header LRCLib's docs require. */
    private fun buildRequest(url: String): Request =
        Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .get()
            .build()
}
