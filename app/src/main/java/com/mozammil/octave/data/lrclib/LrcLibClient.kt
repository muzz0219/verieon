package com.mozammil.octave.data.lrclib

import com.mozammil.octave.model.LrcParser
import com.mozammil.octave.model.LyricsData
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
 * Free, no API key (Rule 0.4). Two calls, in order:
 * 1. `GET /api/get?artist_name=&track_name=` — exact match; carries
 *    `syncedLyrics` (LRC) and/or `plainLyrics`.
 * 2. Fallback `GET /api/search?artist_name=&track_name=` — first
 *    result that has any lyrics (plain-only in practice).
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
     */
    suspend fun fetchLyrics(artist: String, track: String): Result<LyricsData?> =
        withContext(Dispatchers.IO) {
            runCatching {
                val getUrl = baseUrl.toHttpUrl().newBuilder()
                    .addPathSegment("api")
                    .addPathSegment("get")
                    .addQueryParameter("artist_name", artist)
                    .addQueryParameter("track_name", track)
                    .build()
                val getResponse = get(getUrl.toString())
                if (getResponse != null) return@runCatching getResponse
                // Exact lookup missed — try the search fallback.
                val searchUrl = baseUrl.toHttpUrl().newBuilder()
                    .addPathSegment("api")
                    .addPathSegment("search")
                    .addQueryParameter("artist_name", artist)
                    .addQueryParameter("track_name", track)
                    .build()
                search(searchUrl.toString())
            }
        }

    /** One `/api/get` call. Null on 404 / empty / unparsable — the caller falls back to search. */
    private fun get(url: String): LyricsData? {
        val request = Request.Builder().url(url).get().build()
        okHttpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            val body = response.body?.string() ?: return null
            return parseGetResponse(body)
        }
    }

    /** One `/api/search` call. Null when nothing usable comes back. */
    private fun search(url: String): LyricsData? {
        val request = Request.Builder().url(url).get().build()
        okHttpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            val body = response.body?.string() ?: return null
            return parseSearchResponse(body)
        }
    }
}
