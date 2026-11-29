package com.mozammil.octave.data.innertube

import com.mozammil.octave.model.AlbumResult
import com.mozammil.octave.model.ArtistResult
import com.mozammil.octave.model.SearchResult
import com.mozammil.octave.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import javax.inject.Inject

/**
 * Own-code client for YouTube Music's InnerTube API, written from scratch
 * from public knowledge of the protocol (as documented by community
 * projects such as ytmusicapi). No code was copied from any other app.
 *
 * Honest note: this is YouTube Music's unofficial internal API. It is
 * fragile — Google changes it without notice — and using it to build an
 * ad-free client is against YouTube's Terms of Service. Treat every
 * response shape as provisional and parse defensively.
 *
 * Live verification (29 Nov 2026, from this VM, curl):
 * - POST /search with WEB_REMIX works: HTTP 200, ~704 KB of JSON for
 *   query "lofi". The observed shape differs from the commonly
 *   documented one in two ways, and the parser below is adapted to
 *   what was actually returned:
 *   1. There is NO musicShelfRenderer in the response. Results arrive
 *      as a flat mixed list inside itemSectionRenderer.contents[]
 *      (songs, videos, artists, albums, playlists side by side), plus
 *      a musicCardShelfRenderer ("Radio • Lofi") at the top, which is
 *      skipped. Both shelf styles are handled, so the parser also
 *      copes if Google returns musicShelfRenderer for other queries.
 *   2. flexColumns[1] is NOT "Artist • Album • 3:24". It is structured
 *      runs: [type label, " • ", artist run(s), ...]. The type label
 *      ("Song", "Video", "Artist", "Album", "Playlist", "Profile")
 *      is what classifies an item. No duration appears anywhere in
 *      the search results (no fixedColumns, no "m:ss" text in any of
 *      the 28 items), so [Track.durationSeconds] is null for search
 *      results in practice; the parser still recognises an "m:ss"
 *      run if one ever shows up.
 * - POST /player with WEB_REMIX returned HTTP 200 but
 *   playabilityStatus UNPLAYABLE ("The page needs to be reloaded")
 *   and NO streamingData at all; ANDROID_MUSIC returned
 *   LOGIN_REQUIRED. Stream-URL resolution therefore could NOT be
 *   verified live from this VM — [getStreamUrl] is implemented
 *   against the documented streamingData.adaptiveFormats shape, but
 *   it is unverified and may need a different client config
 *   (visitorData, cookies, or signature handling) on a real device.
 *
 * Phone test (29 Nov 2026, 18:37 IST): the app installs and search
 * works end to end (real results + artwork), but tapping a song shows
 * "Could not load this song" — WEB_REMIX /player fails on the phone
 * exactly as it did from this VM. [getStreamUrl] now tries ANDROID,
 * then the embedded TV player, then WEB_REMIX (with visitorData), and
 * accepts combined formats as a last resort.
 */
class InnerTubeClient @Inject constructor(
    private val okHttp: OkHttpClient,
) {

    companion object {
        private const val BASE_URL = "https://music.youtube.com/youtubei/v1/"
        private const val API_KEY = "AIzaSyC9XL3ZjWddXya6zsFyCO1u3U3B-cw1i"

        // Client version verified live on 29 Nov 2026 (the server echoed
        // this version back in its response tracking params).
        private const val CLIENT_NAME = "WEB_REMIX"
        private const val CLIENT_VERSION = "1.20250101.00.00"

        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        // Runs that are separators between names, never names themselves.
        private val SEPARATOR_RUNS = setOf(" • ", ", ", " & ", " · ", " / ")
    }

    // YouTube echoes a visitorData token in every responseContext. WEB
    // clients often refuse /player without one, so every response updates
    // this and every later request sends it.
    @Volatile
    private var visitorData: String? = null

    /** One InnerTube client identity to try for /player, in order. */
    private data class ClientConfig(
        val name: String,
        val version: String,
        val screen: String? = null,
    )

    /** Search YouTube Music. Throws [IOException] on transport/HTTP errors. */
    suspend fun search(query: String): SearchResult = withContext(Dispatchers.IO) {
        val body = JSONObject().apply {
            put("context", contextJson())
            put("query", query)
        }
        val json = post("search", body)
        parseSearchResponse(json)
    }

    /**
     * Resolve a playable audio stream URL for [videoId].
     *
     * One client is not enough: on the real phone (29 Nov 2026) the
     * WEB_REMIX /player call failed outright, and from this VM it
     * returned UNPLAYABLE while ANDROID_MUSIC returned LOGIN_REQUIRED.
     * So each client is tried in turn — ANDROID first (usually hands
     * back direct audio URLs without a login), then the embedded TV
     * player, then WEB_REMIX with the visitorData learned from earlier
     * responses. The first client that yields a direct audio URL wins.
     * Formats that only carry a signatureCipher are skipped: we have
     * no signature decipherer, and the clients above normally return
     * direct URLs for ordinary songs.
     */
    suspend fun getStreamUrl(videoId: String): Result<String> = withContext(Dispatchers.IO) {
        val attempts = listOf(
            ClientConfig("ANDROID", "19.09.37"),
            ClientConfig("TVHTML5_SIMPLY_EMBEDDED_PLAYER", "2.0", "EMBED"),
            ClientConfig(CLIENT_NAME, CLIENT_VERSION),
        )
        var lastError: String? = null
        for (config in attempts) {
            val result = runCatching { resolveStreamUrl(videoId, config) }
            result.getOrNull()?.let { return@withContext Result.success(it) }
            lastError = result.exceptionOrNull()?.message
        }
        Result.failure(
            IllegalStateException(
                "Could not load this song (tried ${attempts.size} players; last error: $lastError)",
            ),
        )
    }

    /** One /player attempt with a single client identity. Throws on failure. */
    private fun resolveStreamUrl(videoId: String, config: ClientConfig): String {
        val body = JSONObject().apply {
            put("context", contextJson(config))
            put("videoId", videoId)
            put("racyCheckOk", true)
            put("contentCheckOk", true)
            put(
                "playbackContext",
                JSONObject().put(
                    "contentPlaybackContext",
                    JSONObject().apply {
                        put("vis", 0)
                        put("splay", false)
                        put("autonavState", "STATE_OFF")
                        put("html5Preference", "HTML5_PREF_WANTS")
                        put("lactMilliseconds", "-1")
                    },
                ),
            )
        }
        val json = post("player", body)
        val playability = json.optJSONObject("playabilityStatus")
        val streamingData = json.optJSONObject("streamingData")
            ?: throw IllegalStateException(
                "No streaming data (${config.name}; playability: " +
                    "${playability?.optString("status")} — ${playability?.optString("reason")})",
            )
        return pickBestAudioUrl(streamingData)
            ?: throw IllegalStateException("No direct audio URL (${config.name})")
    }

    /**
     * Best direct audio URL from streamingData: audio-only formats
     * first (audio/mp4 preferred, highest bitrate), falling back to
     * any combined format with a direct URL (itag 18/22 also carry
     * audio and play fine in ExoPlayer).
     */
    private fun pickBestAudioUrl(streamingData: JSONObject): String? {
        val all = mutableListOf<JSONObject>()
        for (key in listOf("adaptiveFormats", "formats")) {
            val arr = streamingData.optJSONArray(key) ?: continue
            for (i in 0 until arr.length()) {
                arr.optJSONObject(i)?.let { all.add(it) }
            }
        }
        val withUrl = all.filter { it.optString("url").isNotBlank() }
        val audioOnly = withUrl.filter { it.optString("mimeType").startsWith("audio/") }
        val mp4 = audioOnly.filter { it.optString("mimeType").startsWith("audio/mp4") }
        val pool = mp4.ifEmpty { audioOnly }
        pool.maxByOrNull { it.optLong("bitrate", 0L) }?.let { return it.optString("url") }
        // No audio-only direct URL: take the lightest combined format.
        return withUrl.minByOrNull { it.optLong("bitrate", Long.MAX_VALUE) }?.optString("url")
    }

    /** Raw search JSON, for debugging. Returns the response body as a string. */
    suspend fun searchRaw(query: String): String = withContext(Dispatchers.IO) {
        val body = JSONObject().apply {
            put("context", contextJson())
            put("query", query)
        }
        postRaw("search", body)
    }

    // ------------------------------------------------------------------
    // Request plumbing
    // ------------------------------------------------------------------

    private fun contextJson(
        config: ClientConfig = ClientConfig(CLIENT_NAME, CLIENT_VERSION),
    ): JSONObject = JSONObject().put(
        "client",
        JSONObject().apply {
            put("clientName", config.name)
            put("clientVersion", config.version)
            config.screen?.let { put("clientScreen", it) }
            put("hl", "en")
            put("gl", "US")
            visitorData?.let { put("visitorData", it) }
        },
    )

    private fun post(endpoint: String, body: JSONObject): JSONObject =
        JSONObject(postRaw(endpoint, body)).also { json ->
            json.optJSONObject("responseContext")
                ?.optString("visitorData")
                ?.takeIf { it.isNotBlank() }
                ?.let { visitorData = it }
        }

    private fun postRaw(endpoint: String, body: JSONObject): String {
        val request = Request.Builder()
            .url("$BASE_URL$endpoint?key=$API_KEY")
            .header("Content-Type", "application/json")
            .header("Origin", "https://music.youtube.com")
            .header("Referer", "https://music.youtube.com/")
            .header(
                "User-Agent",
                "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
                    "(KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36",
            )
            .post(body.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()
        okHttp.newCall(request).execute().use { response ->
            val text = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw IOException("InnerTube $endpoint failed: HTTP ${response.code}")
            }
            return text
        }
    }

    // ------------------------------------------------------------------
    // Search response parsing (all defensive: opt* everywhere, skip
    // malformed items instead of crashing).
    // ------------------------------------------------------------------

    private fun parseSearchResponse(root: JSONObject): SearchResult {
        val songs = mutableListOf<Track>()
        val artists = mutableListOf<ArtistResult>()
        val albums = mutableListOf<AlbumResult>()

        val sections = root
            .optJSONObject("contents")
            ?.optJSONObject("tabbedSearchResultsRenderer")
            ?.optJSONArray("tabs")
            ?.optJSONObject(0)
            ?.optJSONObject("tabRenderer")
            ?.optJSONObject("content")
            ?.optJSONObject("sectionListRenderer")
            ?.optJSONArray("contents")
            ?: return SearchResult(emptyList(), emptyList(), emptyList())

        for (i in 0 until sections.length()) {
            val section = sections.optJSONObject(i) ?: continue
            // Two shapes observed / documented: a shelf with its own
            // contents, or a flat itemSectionRenderer whose contents
            // are the list items directly. Anything else (e.g. the
            // musicCardShelfRenderer "Radio" card) is skipped.
            val items: JSONArray = section.optJSONObject("musicShelfRenderer")
                ?.optJSONArray("contents")
                ?: section.optJSONObject("itemSectionRenderer")
                    ?.optJSONArray("contents")
                ?: continue
            for (j in 0 until items.length()) {
                val item = items.optJSONObject(j)
                    ?.optJSONObject("musicResponsiveListItemRenderer")
                    ?: continue
                try {
                    parseListItem(item)?.let { parsed ->
                        when (parsed) {
                            is Track -> songs.add(parsed)
                            is ArtistResult -> artists.add(parsed)
                            is AlbumResult -> albums.add(parsed)
                        }
                    }
                } catch (_: Exception) {
                    // Skip this one malformed item; keep the rest.
                }
            }
        }
        return SearchResult(songs, artists, albums)
    }

    /**
     * Parse one musicResponsiveListItemRenderer into a [Track],
     * [ArtistResult] or [AlbumResult]; null when the item is a type we
     * do not model (playlist, profile, ...) or is unusable.
     */
    private fun parseListItem(item: JSONObject): Any? {
        val flexColumns = item.optJSONArray("flexColumns") ?: return null
        if (flexColumns.length() < 1) return null

        val title = flexColumnRuns(flexColumns, 0).firstOrNull()?.text
            ?.takeIf { it.isNotBlank() } ?: return null
        val thumbnailUrl = largestThumbnail(item.optJSONObject("thumbnail"))

        // flexColumns[1] runs: [type label, " • ", name run(s), ...].
        // The type label is the reliable classifier (observed live).
        val secondColumnRuns = flexColumnRuns(flexColumns, 1)
        val typeLabel = secondColumnRuns.firstOrNull()?.text?.trim().orEmpty()
        val nameRuns = if (secondColumnRuns.size > 1) secondColumnRuns.drop(1) else emptyList()

        val navigationEndpoint = item.optJSONObject("navigationEndpoint")
        val browseEndpoint = navigationEndpoint?.optJSONObject("browseEndpoint")
        val browseId = browseEndpoint?.optString("browseId")?.takeIf { it.isNotBlank() }
        val pageType = browseEndpoint
            ?.optJSONObject("browseEndpointContextSupportedConfigs")
            ?.optJSONObject("browseEndpointContextMusicConfig")
            ?.optString("pageType").orEmpty()

        val videoId = extractVideoId(item)

        return when {
            typeLabel.equals("Artist", ignoreCase = true) ||
                (typeLabel.isEmpty() && pageType == "MUSIC_PAGE_TYPE_ARTIST") -> {
                if (browseId == null) null
                else ArtistResult(browseId = browseId, name = title, thumbnailUrl = thumbnailUrl)
            }
            typeLabel.equals("Album", ignoreCase = true) ||
                (typeLabel.isEmpty() && pageType == "MUSIC_PAGE_TYPE_ALBUM") -> {
                if (browseId == null) null
                else AlbumResult(
                    browseId = browseId,
                    title = title,
                    artist = runsToText(nameRuns),
                    thumbnailUrl = thumbnailUrl,
                )
            }
            typeLabel.equals("Song", ignoreCase = true) ||
                typeLabel.equals("Video", ignoreCase = true) ||
                (typeLabel.isEmpty() && videoId != null) -> {
                // "Video" results are playable the same way as songs.
                if (videoId == null) null
                else Track(
                    videoId = videoId,
                    title = title,
                    artist = runsToText(nameRuns),
                    album = albumFromRuns(nameRuns),
                    durationSeconds = durationFromRuns(nameRuns)
                        ?: durationFromFixedColumns(item),
                    thumbnailUrl = thumbnailUrl,
                )
            }
            else -> null // Playlist, Profile, and anything else: not modelled.
        }
    }

    /** videoId from the play overlay, falling back to title/menu endpoints. */
    private fun extractVideoId(item: JSONObject): String? {
        val overlayVideoId = item
            .optJSONObject("overlay")
            ?.optJSONObject("musicItemThumbnailOverlayRenderer")
            ?.optJSONObject("content")
            ?.optJSONObject("musicPlayButtonRenderer")
            ?.optJSONObject("playNavigationEndpoint")
            ?.optJSONObject("watchEndpoint")
            ?.optString("videoId")
            ?.takeIf { it.isNotBlank() }
        if (overlayVideoId != null) return overlayVideoId

        val titleEndpointVideoId = item
            .optJSONArray("flexColumns")
            ?.optJSONObject(0)
            ?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
            ?.optJSONObject("text")
            ?.optJSONArray("runs")
            ?.optJSONObject(0)
            ?.optJSONObject("navigationEndpoint")
            ?.optJSONObject("watchEndpoint")
            ?.optString("videoId")
            ?.takeIf { it.isNotBlank() }
        if (titleEndpointVideoId != null) return titleEndpointVideoId

        return item
            .optJSONObject("navigationEndpoint")
            ?.optJSONObject("watchEndpoint")
            ?.optString("videoId")
            ?.takeIf { it.isNotBlank() }
    }

    /** Largest thumbnail URL, or null. */
    private fun largestThumbnail(thumbnailObj: JSONObject?): String? {
        val thumbnails = thumbnailObj
            ?.optJSONObject("musicThumbnailRenderer")
            ?.optJSONObject("thumbnail")
            ?.optJSONArray("thumbnails")
            ?: return null
        var bestUrl: String? = null
        var bestWidth = -1
        for (i in 0 until thumbnails.length()) {
            val thumb = thumbnails.optJSONObject(i) ?: continue
            val width = thumb.optInt("width", 0)
            val url = thumb.optString("url")
            if (url.isNotBlank() && width >= bestWidth) {
                bestWidth = width
                bestUrl = url
            }
        }
        return bestUrl
    }

    // ------------------------------------------------------------------
    // Small parsing helpers
    // ------------------------------------------------------------------

    private data class TextRun(val text: String, val pageType: String?)

    /** The runs of flexColumns[index], with each run's browse page type. */
    private fun flexColumnRuns(flexColumns: JSONArray, index: Int): List<TextRun> {
        val column = flexColumns.optJSONObject(index)
            ?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
            ?: return emptyList()
        val runs = column.optJSONObject("text")?.optJSONArray("runs") ?: return emptyList()
        return (0 until runs.length()).mapNotNull { i ->
            val run = runs.optJSONObject(i) ?: return@mapNotNull null
            val text = run.optString("text")
            if (text.isEmpty()) return@mapNotNull null
            val pageType = run
                .optJSONObject("navigationEndpoint")
                ?.optJSONObject("browseEndpoint")
                ?.optJSONObject("browseEndpointContextSupportedConfigs")
                ?.optJSONObject("browseEndpointContextMusicConfig")
                ?.optString("pageType")
            TextRun(text, pageType)
        }
    }

    /**
     * Rebuild display text from the runs after the type label, dropping
     * a trailing duration run if present. Separator runs (", ", " & ")
     * are part of the text, so concatenating reproduces
     * "Artist1, Artist2 & Artist3".
     */
    private fun runsToText(runs: List<TextRun>): String {
        val withoutDuration = runs.dropLastWhile { parseDurationSeconds(it.text) != null }
        return withoutDuration
            .filter { it.text !in SEPARATOR_RUNS || it.text == ", " || it.text == " & " }
            .joinToString("") { it.text }
            .trim()
            .trimEnd('•')
            .trim()
    }

    /** Album name, if any run links to an album browse page. */
    private fun albumFromRuns(runs: List<TextRun>): String? =
        runs.firstOrNull { it.pageType == "MUSIC_PAGE_TYPE_ALBUM" }?.text

    /** "m:ss" / "h:mm:ss" run, if any (absent in observed search results). */
    private fun durationFromRuns(runs: List<TextRun>): Long? {
        for (run in runs.asReversed()) {
            parseDurationSeconds(run.text)?.let { return it }
        }
        return null
    }

    /** Duration from fixedColumns, the shelf-style location ("3:24"). */
    private fun durationFromFixedColumns(item: JSONObject): Long? {
        val fixed = item.optJSONArray("fixedColumns") ?: return null
        for (i in 0 until fixed.length()) {
            val runs = fixed.optJSONObject(i)
                ?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
                ?.optJSONObject("text")
                ?.optJSONArray("runs")
                ?: continue
            for (j in 0 until runs.length()) {
                parseDurationSeconds(runs.optJSONObject(j)?.optString("text").orEmpty())
                    ?.let { return it }
            }
        }
        return null
    }

    /** "3:24" -> 204, "1:02:03" -> 3723, anything else -> null. */
    private fun parseDurationSeconds(text: String): Long? {
        val trimmed = text.trim()
        if (!trimmed.matches(Regex("\\d+:\\d{2}(:\\d{2})?"))) return null
        val parts = trimmed.split(":").mapNotNull { it.toLongOrNull() }
        return when (parts.size) {
            2 -> parts[0] * 60 + parts[1]
            3 -> parts[0] * 3600 + parts[1] * 60 + parts[2]
            else -> null
        }
    }
}
