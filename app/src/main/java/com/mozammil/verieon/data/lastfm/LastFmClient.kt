package com.mozammil.verieon.data.lastfm

import com.mozammil.verieon.BuildConfig
import com.mozammil.verieon.data.lrclib.LrcLibClient
import com.mozammil.verieon.domain.player.QueueDedupe
import com.mozammil.verieon.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Last.fm similar-tracks client — the Brain's external signal
 * (30 Nov 2026).
 *
 * The app ships ONE default API key for every user (BuildConfig
 * field, injected at build time from the LASTFM_API_KEY GitHub
 * Actions secret — see app/build.gradle.kts and
 * .github/workflows/android.yml). No user ever has to enter a
 * key; there is no Settings field for one, no scrobbling, no
 * auth flow.
 *
 * What leaves the phone: only the CURRENT song's artist + title,
 * sent to Last.fm's public similar-tracks endpoint. The library,
 * listening history and skip log never leave the device (the
 * Brain's local signals are computed on-device, as before).
 *
 * Defensive by design, like [LrcLibClient]: a blank key means
 * "no external signals" with NO network call at all; any HTTP
 * error, malformed JSON or empty result yields
 * [SimilarResult.EMPTY]; the caller ([SmartQueueEngine]) scores
 * the batch with the local signals alone. A Last.fm failure can
 * never break the queue or playback.
 *
 * Security: the key is used ONLY as a query parameter on this
 * one HTTPS endpoint. It is never logged, never written to a
 * file, never stored in preferences — and this client never
 * logs the request URL at all.
 *
 * [baseUrl] and [apiKey] are injectable so unit tests can point
 * the client at a local server / a fake key without touching
 * the real service.
 */
class LastFmClient(
    private val okHttpClient: OkHttpClient,
    private val apiKey: String = BuildConfig.LASTFM_API_KEY,
    private val baseUrl: String = "https://ws.audioscrobbler.com",
) {

    /** Tight timeouts on top of the shared client: a slow Last.fm must never stall the queue. */
    private val client: OkHttpClient = okHttpClient.newBuilder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.SECONDS)
        .build()

    /** In-memory cache of recent lookups, keyed by normalized song key. */
    private val cache = object : LinkedHashMap<String, SimilarResult>(CACHE_MAX + 1, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, SimilarResult>): Boolean =
            size > CACHE_MAX
    }

    /**
     * Similar tracks + artists for one song. Empty when there is
     * no key, Last.fm has no match, or anything failed — the
     * caller must treat EMPTY as "no external signal", never as
     * an error.
     */
    suspend fun similarFor(artist: String, title: String): SimilarResult =
        withContext(Dispatchers.IO) {
            if (apiKey.isBlank()) return@withContext SimilarResult.EMPTY
            val cacheKey = QueueDedupe.normalizeSongKey(title, artist)
            synchronized(cache) { cache[cacheKey] }?.let { return@withContext it }
            val result = runCatching { fetchSimilar(artist, title) }
                .getOrDefault(SimilarResult.EMPTY)
            synchronized(cache) { cache[cacheKey] = result }
            result
        }

    /**
     * One lookup: `track.getSimilar` on the candidate pairs
     * (primary artist + bare title first — YouTube titles carry
     * "(From '…')" suffixes Last.fm does not store, same lesson
     * as [LrcLibClient]); when it finds nothing,
     * `artist.getSimilar` on the primary artist, so a track by a
     * similar artist can still earn the artist bonus.
     */
    private fun fetchSimilar(artist: String, title: String): SimilarResult {
        val artistCandidates = LrcLibClient.candidateArtists(artist)
        val titleCandidates = LrcLibClient.candidateTitles(title)
        for (artistName in artistCandidates) {
            for (trackName in titleCandidates) {
                val body = get(
                    buildUrl("track.getSimilar", artistName, trackName),
                ) ?: continue
                val similar = parseTrackSimilarResponse(body)
                if (similar.isNotEmpty()) {
                    return SimilarResult.fromPairs(similar)
                }
            }
        }
        // No similar track found — fall back to similar artists.
        val primaryArtist = artistCandidates.firstOrNull() ?: return SimilarResult.EMPTY
        val body = get(buildUrl("artist.getSimilar", primaryArtist, null))
            ?: return SimilarResult.EMPTY
        val artists = parseArtistSimilarResponse(body)
        return SimilarResult.fromArtists(artists)
    }

    /** One `2.0/?method=…` call. Null on any HTTP error or empty body. */
    private fun get(url: String): String? {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .get()
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            return response.body?.string()?.takeIf { it.isNotBlank() }
        }
    }

    /** One `2.0/?method=…` URL. The key goes in the query — never logged. */
    private fun buildUrl(method: String, artistName: String?, trackName: String?): String {
        val builder = baseUrl.toHttpUrl().newBuilder()
            .addPathSegment("2.0")
            .addQueryParameter("method", method)
            .addQueryParameter("api_key", apiKey)
            .addQueryParameter("format", "json")
            .addQueryParameter("limit", "20")
        if (artistName != null) builder.addQueryParameter("artist", artistName)
        if (trackName != null) builder.addQueryParameter("track", trackName)
        return builder.build().toString()
    }

    companion object {
        const val USER_AGENT = "Verieon/1.0 (https://github.com/muzz0219/octave)"

        /** In-memory lookup cache size (songs, not bytes). */
        const val CACHE_MAX = 32

        /**
         * Parse one `track.getSimilar` body into (title, artist)
         * pairs. Empty on any malformed body, error object
         (`{"error":6,…}`) or empty list. Pure, so tests can feed
         * fixtures directly.
         */
        fun parseTrackSimilarResponse(body: String): List<Pair<String, String>> {
            val json = runCatching { JSONObject(body) }.getOrNull() ?: return emptyList()
            val tracks = json.optJSONObject("similartracks")
                ?.optJSONArray("track") ?: return emptyList()
            val out = mutableListOf<Pair<String, String>>()
            for (i in 0 until tracks.length()) {
                val item = tracks.optJSONObject(i) ?: continue
                val name = item.optString("name").trim()
                val artistObj = item.optJSONObject("artist")
                val artist = (artistObj?.optString("name") ?: item.optString("artist")).trim()
                if (name.isNotBlank() && artist.isNotBlank()) out += name to artist
            }
            return out
        }

        /**
         * Parse one `artist.getSimilar` body into artist names.
         * Empty on any malformed body or empty list. Pure, so
         * tests can feed fixtures directly.
         */
        fun parseArtistSimilarResponse(body: String): List<String> {
            val json = runCatching { JSONObject(body) }.getOrNull() ?: return emptyList()
            val artists = json.optJSONObject("similarartists")
                ?.optJSONArray("artist") ?: return emptyList()
            val out = mutableListOf<String>()
            for (i in 0 until artists.length()) {
                val name = artists.optJSONObject(i)?.optString("name")?.trim().orEmpty()
                if (name.isNotBlank()) out += name
            }
            return out
        }

        /**
         * Primary-artist normalisation: first artist only
         * ("A, B" → "A", "A feat. B" → "A"), lowercase, only
         * letters/digits kept — the same normalisation on both
         * sides, so "Arijit Singh" matches however Last.fm or
         * YouTube Music phrases it.
         */
        fun normalizeArtistName(artist: String): String {
            val primary = artist.split(",", "&")
                .firstOrNull()
                ?.trim()
                .orEmpty()
                .replace(Regex("(?i)\\s+feat\\.?\\s+.*$"), "")
                .replace(Regex("(?i)\\s+ft\\.?\\s+.*$"), "")
                .trim()
            return primary.lowercase().replace(Regex("[^a-z0-9]+"), "")
        }
    }

    /**
     * The Brain's external signal for one song: the set of
     * Last.fm similar tracks (as normalized song keys) and
     * similar artists (normalized names). EMPTY = no key, no
     * match, or a failed lookup — every bonus stays 0.
     */
    data class SimilarResult(
        val similarTracks: Set<String> = emptySet(),
        val similarArtists: Set<String> = emptySet(),
    ) {
        companion object {
            val EMPTY = SimilarResult()

            /** Build from `track.getSimilar` pairs. */
            fun fromPairs(pairs: List<Pair<String, String>>): SimilarResult {
                val tracks = pairs
                    .map { (title, artist) ->
                        QueueDedupe.normalizeSongKey(bareTitle(title), artist)
                    }
                    .filter { it.isNotBlank() }
                    .toSet()
                val artists = pairs
                    .map { (_, artist) -> normalizeArtistName(artist) }
                    .filter { it.isNotBlank() }
                    .toSet()
                return SimilarResult(tracks, artists)
            }

            /** Build from an `artist.getSimilar` name list. */
            fun fromArtists(artists: List<String>): SimilarResult =
                SimilarResult(
                    similarArtists = artists
                        .map { normalizeArtistName(it) }
                        .filter { it.isNotBlank() }
                        .toSet(),
                )

            /**
             * Bare title: trailing "(…)" / "[…]" groups dropped, so
             * a YouTube Music title ("Chuttamalle (From
             * 'Devara')") matches the catalogue name Last.fm
             * stores ("Chuttamalle"). Same cleaning on both sides.
             */
            private fun bareTitle(title: String): String =
                LrcLibClient.candidateTitles(title).firstOrNull() ?: title
        }

        /** True when [track] is one of the similar tracks (same song key — title + artist). */
        fun isSimilarTrack(track: Track): Boolean =
            QueueDedupe.normalizeSongKey(bareTitle(track.title), track.artist) in similarTracks

        /** True when [track]'s primary artist is a similar artist. */
        fun isSimilarArtist(track: Track): Boolean =
            normalizeArtistName(track.artist) in similarArtists
    }
}
