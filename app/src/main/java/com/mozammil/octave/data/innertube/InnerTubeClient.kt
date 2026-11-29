package com.mozammil.octave.data.innertube

import com.mozammil.octave.model.AlbumDetail
import com.mozammil.octave.model.AlbumResult
import com.mozammil.octave.model.ArtistDetail
import com.mozammil.octave.model.ArtistResult
import com.mozammil.octave.model.BrowseResult
import com.mozammil.octave.model.SearchResult
import com.mozammil.octave.model.Shelf
import com.mozammil.octave.model.ShelfItem
import com.mozammil.octave.model.Track
import android.util.Log
import com.mozammil.octave.data.local.PreferencesStore
import com.mozammil.octave.model.AudioQuality
import kotlinx.coroutines.flow.first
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
 * exactly as it did from this VM.
 *
 * REA study (29 Nov 2026, Echo Music's own source + its InnerTubeX
 * library): plain ANDROID returns SABR-only metadata, TV embedded is
 * dead server-side, WEB_REMIX needs a cipher solver + poToken. The
 * working identities are VISIONOS, ANDROID_VR, TVHTML5, and the
 * tokenless IOS_PRODUCER (direct itag 18 URL). [getStreamUrl] now
 * tries those in order, each with its own numeric client id, UA,
 * host, and headers. No Echo/InnerTubeX code was copied — technique
 * only, own implementation.
 */
class InnerTubeClient @Inject constructor(
    private val okHttp: OkHttpClient,
    private val preferencesStore: PreferencesStore,
) {

    companion object {
        private const val TAG = "OctaveAudio"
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

    /**
     * One InnerTube client identity to try for /player, in order.
     *
     * REA findings (29 Nov 2026, from Echo Music's own source comments
     * and its InnerTubeX library): the plain ANDROID client returns
     * SABR-only metadata, TV embedded is dead server-side, and
     * WEB_REMIX needs a cipher solver + poToken we do not have. The
     * identities that still serve files are VISIONOS, ANDROID_VR,
     * TVHTML5, and — the tokenless quick win — IOS_PRODUCER, which
     * returns a direct unciphered progressive itag 18 URL.
     */
    private data class ClientConfig(
        val name: String,
        val version: String,
        val numericId: String,
        val userAgent: String,
        val host: String,
        val musicEndpoint: Boolean = false,
        val screen: String? = null,
        val osName: String? = null,
        val deviceModel: String? = null,
        val includeUserAgentInContext: Boolean = false,
        val embedUrl: String? = null,
    )

    private val webRemix = ClientConfig(
        name = CLIENT_NAME,
        version = CLIENT_VERSION,
        numericId = "67",
        userAgent = "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:140.0) " +
            "Gecko/20100101 Firefox/140.0",
        host = "music.youtube.com",
        musicEndpoint = true,
    )
    private val visionOs = ClientConfig(
        name = "VISIONOS",
        version = "1.02",
        numericId = "101",
        userAgent = "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) " +
            "AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.0 Safari/605.1.15",
        host = "music.youtube.com",
        musicEndpoint = true,
        osName = "visionOS",
        deviceModel = "RealityDevice17,1",
    )
    private val androidVr = ClientConfig(
        name = "ANDROID_VR",
        version = "1.65.10",
        numericId = "28",
        userAgent = "Mozilla/5.0 (Linux; Android 12; Quest 3) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) OculusBrowser/25.0.0.0.0",
        host = "music.youtube.com",
        musicEndpoint = true,
        includeUserAgentInContext = true,
    )
    private val iosProducer = ClientConfig(
        name = "IOS_PRODUCER",
        version = "0.10",
        numericId = "92",
        userAgent = "com.google.ios.youtubeproducer/0.10 " +
            "(iPhone16,2; U; CPU iOS 18_6_2 like Mac OS X)",
        host = "www.youtube.com",
    )
    private val tvHtml5 = ClientConfig(
        name = "TVHTML5",
        version = "5.20260707",
        numericId = "7",
        userAgent = "Mozilla/5.0 (ChromiumStylePlatform) Cobalt/Version",
        host = "www.youtube.com",
    )
    private val android = ClientConfig(
        name = "ANDROID",
        version = "19.09.37",
        numericId = "3",
        userAgent = "com.google.android.youtube/19.09.37 " +
            "(Linux; U; Android 14; en_US; Pixel 8)",
        host = "www.youtube.com",
    )
    private val tvEmbed = ClientConfig(
        name = "TVHTML5_SIMPLY_EMBEDDED_PLAYER",
        version = "2.0",
        numericId = "75",
        userAgent = "Mozilla/5.0 (ChromiumStylePlatform) Cobalt/Version",
        host = "music.youtube.com",
        musicEndpoint = true,
        screen = "EMBED",
        embedUrl = "https://www.reddit.com/",
    )

    /** Search YouTube Music. Throws [IOException] on transport/HTTP errors. */
    suspend fun search(query: String): SearchResult = withContext(Dispatchers.IO) {
        val body = JSONObject().apply {
            put("context", contextJson(webRemix))
            put("query", query)
        }
        val json = post("search", body)
        parseSearchResponse(json)
    }

    /**
     * Home shelves from `POST /browse` (`browseId = "FEmusic_home"`).
     * On any failure (transport, HTTP, or an unrecognised shape) returns
     * an empty [BrowseResult] — the UI falls back to the static greeting
     * and quick-pick chips instead of crashing or showing an error.
     */
    suspend fun browseHome(): BrowseResult = withContext(Dispatchers.IO) {
        runCatching {
            val body = JSONObject().apply {
                put("context", contextJson(webRemix))
                put("browseId", "FEmusic_home")
            }
            parseBrowseShelves(post("browse", body))
        }.getOrElse { BrowseResult(emptyList()) }
    }

    /**
     * Artist page from `POST /browse` with the artist's channel browseId.
     * Returns null when the page cannot be parsed (the UI then shows an
     * honest "could not load" state).
     */
    suspend fun browseArtist(browseId: String): ArtistDetail? = withContext(Dispatchers.IO) {
        runCatching {
            val body = JSONObject().apply {
                put("context", contextJson(webRemix))
                put("browseId", browseId)
            }
            parseArtistPage(browseId, post("browse", body))
        }.getOrNull()
    }

    /**
     * Album page from `POST /browse` with the album browseId
     * (`MPREb_…`). Returns null when the page cannot be parsed.
     */
    suspend fun browseAlbum(browseId: String): AlbumDetail? = withContext(Dispatchers.IO) {
        runCatching {
            val body = JSONObject().apply {
                put("context", contextJson(webRemix))
                put("browseId", browseId)
            }
            parseAlbumPage(browseId, post("browse", body))
        }.getOrNull()
    }

    /**
     * Resolve a playable audio stream URL for [videoId].
     *
     * Tries each client identity in turn — VISIONOS first (the only
     * client Echo measured serving complete files), then ANDROID_VR,
     * then IOS_PRODUCER (tokenless, direct itag 18 URL), then
     * TVHTML5, ANDROID, the embedded TV player, and finally WEB_REMIX
     * with the visitorData learned from earlier responses.
     *
     * Format selection (ARCHITECTURE.md §6.1, Slice 2.1b): a client
     * yielding only combined formats (itag 18/22) does NOT stop the
     * chain — it is remembered as a fallback while later clients are
     * still tried for a direct audio-only URL. The first client
     * yielding a direct audio-only URL wins. Quality comes from the
     * `audio_quality` setting (High by default); Auto takes the
     * lowest audio-only format when Data Saver is on.
     *
     * Honest ceiling: YouTube Music tops out around 256 kbps AAC
     * (itag 141) — there is no lossless stream.
     *
     * Safety net: if the new path finds nothing at all, the old
     * first-direct-URL-wins behaviour is used, so playback can never
     * regress because of this change.
     */
    suspend fun getStreamUrl(videoId: String): Result<String> = withContext(Dispatchers.IO) {
        val quality = runCatching { preferencesStore.audioQuality.first() }
            .getOrDefault(AudioQuality.HIGH)
        val dataSaver = runCatching { preferencesStore.dataSaver.first() }
            .getOrDefault(false)
        getStreamUrl(videoId, quality, dataSaver)
    }

    /** Explicit-quality overload (used by tests / diagnostics). */
    suspend fun getStreamUrl(
        videoId: String,
        quality: AudioQuality,
        dataSaver: Boolean,
    ): Result<String> = getResolvedStream(videoId, quality, dataSaver).map { it.url }

    /**
     * Resolve a playable audio stream URL for [videoId], keeping the
     * winning format and the client identity that served it
     * (Slice 2.1c). The player needs both: the format for the
     * itag/codec/bitrate line in Now Playing, and the client's
     * User-Agent for the ExoPlayer DataSource (§6.1 — a mismatched
     * UA risks a 403 from the stream host).
     *
     * Chain order and two-pass structure are UNCHANGED from Slice
     * 2.1b (verified): Pass 1 loops every client in order and the
     * first direct audio-only URL wins; a client yielding only
     * combined formats is remembered as a fallback while later
     * clients are still tried; Pass 2 takes the best combined URL
     * only if every client failed Pass 1; the legacy
     * first-direct-URL-wins behaviour is the safety net when the
     * new path finds nothing at all. Every per-client attempt is
     * recorded in [ResolutionLog] for Playback Diagnostics (§6.1.1).
     */
    suspend fun getResolvedStream(videoId: String): Result<ResolvedStream> =
        withContext(Dispatchers.IO) {
            val quality = runCatching { preferencesStore.audioQuality.first() }
                .getOrDefault(AudioQuality.HIGH)
            val dataSaver = runCatching { preferencesStore.dataSaver.first() }
                .getOrDefault(false)
            getResolvedStream(videoId, quality, dataSaver)
        }

    /** Explicit-quality overload (used by tests / diagnostics). */
    suspend fun getResolvedStream(
        videoId: String,
        quality: AudioQuality,
        dataSaver: Boolean,
    ): Result<ResolvedStream> = withContext(Dispatchers.IO) {
        val attempts = listOf(
            visionOs,
            androidVr,
            iosProducer,
            tvHtml5,
            android,
            tvEmbed,
            webRemix,
        )
        val recordStartedAtMs = System.currentTimeMillis()
        val attemptLog = mutableListOf<ResolutionAttempt>()
        var lastError: String? = null
        var bestCombined: StreamFormat? = null
        var bestCombinedClient: ClientConfig? = null
        var firstLegacy: StreamFormat? = null
        var firstLegacyClient: ClientConfig? = null
        for (config in attempts) {
            val attemptStartedAtMs = System.currentTimeMillis()
            val formats = runCatching { fetchFormats(videoId, config) }
                .onFailure { lastError = it.message }
                .getOrNull()
            if (formats == null) {
                attemptLog.add(
                    ResolutionAttempt(
                        client = config.name,
                        result = "error",
                        httpStatus = parseHttpStatus(lastError),
                        error = lastError,
                        durationMs = System.currentTimeMillis() - attemptStartedAtMs,
                        pass = "failed",
                    ),
                )
                continue
            }
            val pick = AudioFormatPicker.pick(formats, quality, dataSaver)
            pick.audioOnly?.let { audio ->
                Log.d(
                    TAG,
                    "Stream resolved: client=${config.name} itag=${audio.itag} " +
                        "bitrate=${audio.bitrate} mime=${audio.mimeType} " +
                        "quality=$quality dataSaver=$dataSaver",
                )
                attemptLog.add(
                    ResolutionAttempt(
                        client = config.name,
                        result = "audio-only",
                        httpStatus = null,
                        error = null,
                        durationMs = System.currentTimeMillis() - attemptStartedAtMs,
                        pass = "pass-1",
                    ),
                )
                ResolutionLog.record(
                    ResolutionRecord(
                        videoId = videoId,
                        recordedAtMs = recordStartedAtMs,
                        attempts = attemptLog.toList(),
                        winnerClient = config.name,
                        winnerFormat = audio,
                        winnerPass = "pass-1",
                    ),
                )
                return@withContext Result.success(
                    ResolvedStream(audio.url, audio, config.name, config.userAgent),
                )
            }
            // Combined-only client: remember the best combined URL and
            // keep trying later clients for audio-only.
            if (pick.combined != null) {
                val better = AudioFormatPicker.betterCombined(
                    bestCombined, pick.combined, quality, dataSaver,
                )
                if (bestCombined == null || better === pick.combined) {
                    bestCombined = pick.combined
                    bestCombinedClient = config
                }
                attemptLog.add(
                    ResolutionAttempt(
                        client = config.name,
                        result = "combined-only",
                        httpStatus = null,
                        error = null,
                        durationMs = System.currentTimeMillis() - attemptStartedAtMs,
                        pass = "pass-1",
                    ),
                )
            } else {
                attemptLog.add(
                    ResolutionAttempt(
                        client = config.name,
                        result = "no-formats",
                        httpStatus = null,
                        error = null,
                        durationMs = System.currentTimeMillis() - attemptStartedAtMs,
                        pass = "pass-1",
                    ),
                )
            }
            if (firstLegacy == null) {
                AudioFormatPicker.legacyPick(formats)?.let {
                    firstLegacy = it
                    firstLegacyClient = config
                }
            }
        }
        bestCombined?.let { combined ->
            Log.d(
                TAG,
                "Stream resolved (combined fallback, no audio-only found): " +
                    "itag=${combined.itag} bitrate=${combined.bitrate} " +
                    "quality=$quality dataSaver=$dataSaver",
            )
            val client = bestCombinedClient
            ResolutionLog.record(
                ResolutionRecord(
                    videoId = videoId,
                    recordedAtMs = recordStartedAtMs,
                    attempts = attemptLog.toList(),
                    winnerClient = client?.name,
                    winnerFormat = combined,
                    winnerPass = "pass-2",
                ),
            )
            return@withContext Result.success(
                ResolvedStream(
                    url = combined.url,
                    format = combined,
                    clientName = client?.name ?: "unknown",
                    userAgent = client?.userAgent.orEmpty(),
                ),
            )
        }
        firstLegacy?.let { legacy ->
            Log.d(
                TAG,
                "Stream resolved (legacy safety fallback): " +
                    "client=${firstLegacyClient?.name} itag=${legacy.itag} " +
                    "bitrate=${legacy.bitrate}",
            )
            ResolutionLog.record(
                ResolutionRecord(
                    videoId = videoId,
                    recordedAtMs = recordStartedAtMs,
                    attempts = attemptLog.toList(),
                    winnerClient = firstLegacyClient?.name,
                    winnerFormat = legacy,
                    winnerPass = "legacy",
                ),
            )
            return@withContext Result.success(
                ResolvedStream(
                    url = legacy.url,
                    format = legacy,
                    clientName = firstLegacyClient?.name ?: "unknown",
                    userAgent = firstLegacyClient?.userAgent.orEmpty(),
                ),
            )
        }
        ResolutionLog.record(
            ResolutionRecord(
                videoId = videoId,
                recordedAtMs = recordStartedAtMs,
                attempts = attemptLog.toList(),
                winnerClient = null,
                winnerFormat = null,
                winnerPass = "failed",
            ),
        )
        Result.failure(
            IllegalStateException(
                "Could not load this song (tried ${attempts.size} players; last error: $lastError)",
            ),
        )
    }

    /**
     * Last 50 resolutions, for the Playback Diagnostics screen
     * (Slice F reads this; Slice 2.1c only provides the data).
     */
    fun resolutionHistory(): List<ResolutionRecord> = ResolutionLog.snapshot()

    /** "HTTP 403" inside an error message → 403, else null. */
    private fun parseHttpStatus(message: String?): Int? =
        message?.let {
            Regex("HTTP (\\d{3})").find(it)?.groupValues?.getOrNull(1)?.toIntOrNull()
        }

    /**
     * One /player attempt with a single client identity: returns every
     * direct-URL format in the response. Entries that only carry a
     * signatureCipher are skipped — we have no cipher solver, and the
     * clients above normally return direct URLs for ordinary songs.
     * Throws on transport/HTTP errors or when there is no
     * streamingData at all.
     */
    private fun fetchFormats(videoId: String, config: ClientConfig): List<StreamFormat> {
        val context = contextJson(config)
        config.embedUrl?.let { embedUrl ->
            context.put("thirdParty", JSONObject().put("embedUrl", embedUrl))
        }
        val body = JSONObject().apply {
            put("context", context)
            put("videoId", videoId)
            put("racyCheckOk", true)
            put("contentCheckOk", true)
            if (!config.musicEndpoint) put("videoCheckOk", true)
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
        val json = post("player", body, config)
        val playability = json.optJSONObject("playabilityStatus")
        val streamingData = json.optJSONObject("streamingData")
            ?: throw IllegalStateException(
                "No streaming data (${config.name}; playability: " +
                    "${playability?.optString("status")} — ${playability?.optString("reason")})",
            )
        val formats = mutableListOf<StreamFormat>()
        for (key in listOf("adaptiveFormats", "formats")) {
            val arr = streamingData.optJSONArray(key) ?: continue
            for (i in 0 until arr.length()) {
                val format = arr.optJSONObject(i) ?: continue
                val url = format.optString("url")
                if (url.isBlank()) continue // cipher-only: no solver
                formats.add(
                    StreamFormat(
                        itag = format.optInt("itag", 0),
                        mimeType = format.optString("mimeType"),
                        bitrate = format.optLong("bitrate", 0L),
                        url = url,
                    ),
                )
            }
        }
        return formats
    }

    /** Raw search JSON, for debugging. Returns the response body as a string. */
    suspend fun searchRaw(query: String): String = withContext(Dispatchers.IO) {
        val body = JSONObject().apply {
            put("context", contextJson(webRemix))
            put("query", query)
        }
        postRaw("search", body, webRemix)
    }

    // ------------------------------------------------------------------
    // Request plumbing
    // ------------------------------------------------------------------

    private fun contextJson(config: ClientConfig): JSONObject =
        JSONObject().put(
            "client",
            JSONObject().apply {
                put("clientName", config.name)
                put("clientVersion", config.version)
                config.screen?.let { put("clientScreen", it) }
                config.osName?.let { put("osName", it) }
                config.deviceModel?.let { put("deviceModel", it) }
                if (config.includeUserAgentInContext) put("userAgent", config.userAgent)
                put("hl", "en")
                put("gl", "US")
                visitorData?.let { put("visitorData", it) }
            },
        )

    private fun post(
        endpoint: String,
        body: JSONObject,
        config: ClientConfig = webRemix,
    ): JSONObject =
        JSONObject(postRaw(endpoint, body, config)).also { json ->
            json.optJSONObject("responseContext")
                ?.optString("visitorData")
                ?.takeIf { it.isNotBlank() }
                ?.let { visitorData = it }
        }

    private fun postRaw(endpoint: String, body: JSONObject, config: ClientConfig): String {
        val request = Request.Builder()
            .url("https://${config.host}/youtubei/v1/$endpoint?key=$API_KEY&prettyPrint=false")
            .header("Content-Type", "application/json")
            .header("X-Goog-Api-Format-Version", "1")
            .header("X-YouTube-Client-Name", config.numericId)
            .header("X-YouTube-Client-Version", config.version)
            .header("Origin", "https://${config.host}")
            .header("X-Origin", "https://${config.host}")
            .header("Referer", config.embedUrl ?: "https://${config.host}/")
            .header("Accept-Language", "en-US")
            .header("User-Agent", config.userAgent)
            .apply { visitorData?.let { header("X-Goog-Visitor-Id", it) } }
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
    // Browse response parsing (all defensive: opt* everywhere, skip
    // malformed shelves/items instead of crashing; empty result on
    // failure so the UI can fall back gracefully).
    //
    // Shapes verified live from this VM (29 Nov 2026, curl, WEB_REMIX):
    // home shelves, artist page, album page — see model/Browse.kt.
    // ------------------------------------------------------------------

    /** Shelves of a single-column browse page (home, artist sections). */
    private fun parseBrowseShelves(root: JSONObject): BrowseResult {
        val sections = sectionListContents(root) ?: return BrowseResult(emptyList())
        val shelves = mutableListOf<Shelf>()
        for (i in 0 until sections.length()) {
            val section = sections.optJSONObject(i) ?: continue
            try {
                parseShelfSection(section)?.let { shelves.add(it) }
            } catch (_: Exception) {
                // Skip this one malformed shelf; keep the rest.
            }
        }
        return BrowseResult(shelves)
    }

    private fun parseArtistPage(browseId: String, root: JSONObject): ArtistDetail? {
        val header = root.optJSONObject("header")
            ?.optJSONObject("musicImmersiveHeaderRenderer")
        val name = header?.let { runsText(it.optJSONObject("title")) }
            ?.takeIf { it.isNotBlank() } ?: return null
        val thumbnailUrl = largestThumbnail(header.optJSONObject("thumbnail"))
        val monthlyListeners = header.optJSONObject("monthlyListenerCount")
            ?.let { runsText(it) }?.takeIf { it.isNotBlank() }
        val description = header.optJSONObject("description")
            ?.let { runsText(it) }?.takeIf { it.isNotBlank() }

        val sections = sectionListContents(root) ?: JSONArray()
        val topSongs = mutableListOf<Track>()
        val shelves = mutableListOf<Shelf>()
        for (i in 0 until sections.length()) {
            val section = sections.optJSONObject(i) ?: continue
            try {
                val shelfRenderer = section.optJSONObject("musicShelfRenderer")
                if (shelfRenderer != null && topSongs.isEmpty()) {
                    // First list shelf on an artist page is the top songs.
                    val items = shelfRenderer.optJSONArray("contents") ?: continue
                    for (j in 0 until items.length()) {
                        val item = items.optJSONObject(j)
                            ?.optJSONObject("musicResponsiveListItemRenderer")
                            ?: continue
                        parseBrowseTrack(item, defaultArtist = name)?.let { topSongs.add(it) }
                    }
                    continue
                }
                parseShelfSection(section)?.let { shelves.add(it) }
            } catch (_: Exception) {
            }
        }
        return ArtistDetail(
            browseId = browseId,
            name = name,
            thumbnailUrl = thumbnailUrl,
            monthlyListeners = monthlyListeners,
            description = description,
            topSongs = topSongs,
            shelves = shelves,
        )
    }

    private fun parseAlbumPage(browseId: String, root: JSONObject): AlbumDetail? {
        val twoColumn = root.optJSONObject("contents")
            ?.optJSONObject("twoColumnBrowseResultsRenderer")
            ?: return null
        // Header: tabs[0] content sectionListRenderer musicResponsiveHeaderRenderer.
        val tabSections = twoColumn
            .optJSONArray("tabs")
            ?.optJSONObject(0)
            ?.optJSONObject("tabRenderer")
            ?.optJSONObject("content")
            ?.optJSONObject("sectionListRenderer")
            ?.optJSONArray("contents")
        var title: String? = null
        var artist = ""
        var artistBrowseId: String? = null
        var info: String? = null
        var thumbnailUrl: String? = null
        if (tabSections != null) {
            for (i in 0 until tabSections.length()) {
                val header = tabSections.optJSONObject(i)
                    ?.optJSONObject("musicResponsiveHeaderRenderer")
                    ?: continue
                title = runsText(header.optJSONObject("title")).takeIf { it.isNotBlank() }
                info = runsText(header.optJSONObject("subtitle")).takeIf { it.isNotBlank() }
                    ?: runsText(header.optJSONObject("secondSubtitle")).takeIf { it.isNotBlank() }
                val secondSubtitle =
                    runsText(header.optJSONObject("secondSubtitle")).takeIf { it.isNotBlank() }
                if (info != null && secondSubtitle != null && secondSubtitle != info) {
                    info = "$info • $secondSubtitle"
                }
                val strapline = header.optJSONObject("straplineTextOne")
                artist = runsText(strapline).takeIf { it.isNotBlank() }.orEmpty()
                artistBrowseId = strapline
                    ?.optJSONArray("runs")
                    ?.optJSONObject(0)
                    ?.optJSONObject("navigationEndpoint")
                    ?.optJSONObject("browseEndpoint")
                    ?.optString("browseId")
                    ?.takeIf { it.isNotBlank() }
                thumbnailUrl = largestThumbnail(header.optJSONObject("thumbnail"))
                break
            }
        }
        val albumTitle = title ?: return null
        // Track list: secondaryContents sectionListRenderer musicShelfRenderer.
        // (Observed: no thumbnails, no durations, no navigationEndpoint —
        // the videoId lives in playlistItemData.)
        val secondarySections = twoColumn
            .optJSONObject("secondaryContents")
            ?.optJSONObject("sectionListRenderer")
            ?.optJSONArray("contents")
        val tracks = mutableListOf<Track>()
        val shelves = mutableListOf<Shelf>()
        if (secondarySections != null) {
            for (i in 0 until secondarySections.length()) {
                val section = secondarySections.optJSONObject(i) ?: continue
                try {
                    val shelfRenderer = section.optJSONObject("musicShelfRenderer")
                    if (shelfRenderer != null && tracks.isEmpty()) {
                        val items = shelfRenderer.optJSONArray("contents") ?: continue
                        for (j in 0 until items.length()) {
                            val item = items.optJSONObject(j)
                                ?.optJSONObject("musicResponsiveListItemRenderer")
                                ?: continue
                            parseBrowseTrack(
                                item,
                                defaultArtist = artist,
                                defaultAlbum = albumTitle,
                                defaultThumbnail = thumbnailUrl,
                            )?.let { tracks.add(it) }
                        }
                        continue
                    }
                    parseShelfSection(section)?.let { shelves.add(it) }
                } catch (_: Exception) {
                }
            }
        }
        return AlbumDetail(
            browseId = browseId,
            title = albumTitle,
            artist = artist,
            artistBrowseId = artistBrowseId,
            info = info,
            thumbnailUrl = thumbnailUrl,
            tracks = tracks,
            shelves = shelves,
        )
    }

    /** `sectionListRenderer.contents` of a single-column browse page. */
    private fun sectionListContents(root: JSONObject): JSONArray? =
        root.optJSONObject("contents")
            ?.optJSONObject("singleColumnBrowseResultsRenderer")
            ?.optJSONArray("tabs")
            ?.optJSONObject(0)
            ?.optJSONObject("tabRenderer")
            ?.optJSONObject("content")
            ?.optJSONObject("sectionListRenderer")
            ?.optJSONArray("contents")

    /**
     * One section → one [Shelf], or null when the section is a type we
     * skip (e.g. `musicTastebuilderShelfRenderer`) or has no usable items.
     */
    private fun parseShelfSection(section: JSONObject): Shelf? {
        val carousel = section.optJSONObject("musicCarouselShelfRenderer")
        if (carousel != null) {
            val title = carousel.optJSONObject("header")
                ?.optJSONObject("musicCarouselShelfBasicHeaderRenderer")
                ?.optJSONObject("title")
                ?.let { runsText(it) }
                ?.takeIf { it.isNotBlank() } ?: return null
            val items = parseShelfItems(carousel.optJSONArray("contents"))
            return if (items.isEmpty()) null else Shelf(title, items)
        }
        val shelf = section.optJSONObject("musicShelfRenderer")
        if (shelf != null) {
            val title = shelf.optJSONObject("header")
                ?.optJSONObject("musicShelfHeaderRenderer")
                ?.optJSONObject("title")
                ?.let { runsText(it) }
                ?.takeIf { it.isNotBlank() }
                ?: "Songs"
            val items = parseShelfItems(shelf.optJSONArray("contents"))
            return if (items.isEmpty()) null else Shelf(title, items)
        }
        return null
    }

    private fun parseShelfItems(contents: JSONArray?): List<ShelfItem> {
        val items = mutableListOf<ShelfItem>()
        if (contents == null) return items
        for (i in 0 until contents.length()) {
            val item = contents.optJSONObject(i) ?: continue
            try {
                val twoRow = item.optJSONObject("musicTwoRowItemRenderer")
                if (twoRow != null) {
                    parseTwoRowItem(twoRow)?.let { items.add(it) }
                    continue
                }
                val listItem = item.optJSONObject("musicResponsiveListItemRenderer")
                if (listItem != null) {
                    parseListItemAsShelfItem(listItem)?.let { items.add(it) }
                }
            } catch (_: Exception) {
            }
        }
        return items
    }

    /** A carousel card (playlist, album, artist, …). */
    private fun parseTwoRowItem(renderer: JSONObject): ShelfItem? {
        val title = runsText(renderer.optJSONObject("title")).takeIf { it.isNotBlank() }
            ?: return null
        val subtitle = runsText(renderer.optJSONObject("subtitle"))
        val thumbnailUrl = largestThumbnail(renderer.optJSONObject("thumbnailRenderer"))
        val browseEndpoint = renderer.optJSONObject("navigationEndpoint")
            ?.optJSONObject("browseEndpoint")
        val browseId = browseEndpoint?.optString("browseId")?.takeIf { it.isNotBlank() }
        val pageType = browseEndpoint
            ?.optJSONObject("browseEndpointContextSupportedConfigs")
            ?.optJSONObject("browseEndpointContextMusicConfig")
            ?.optString("pageType")
        val videoId = renderer.optJSONObject("navigationEndpoint")
            ?.optJSONObject("watchEndpoint")
            ?.optString("videoId")?.takeIf { it.isNotBlank() }
            ?: extractVideoIdFromOverlay(renderer)
        if (videoId == null && browseId == null) return null
        return ShelfItem(
            title = title,
            subtitle = subtitle,
            thumbnailUrl = thumbnailUrl,
            videoId = videoId,
            browseId = browseId,
            pageType = pageType,
        )
    }

    /** A list-row item as a shelf card (quick-picks style shelves). */
    private fun parseListItemAsShelfItem(item: JSONObject): ShelfItem? {
        val flexColumns = item.optJSONArray("flexColumns") ?: return null
        val title = flexColumnRuns(flexColumns, 0).firstOrNull()?.text
            ?.takeIf { it.isNotBlank() } ?: return null
        val subtitle = runsToText(flexColumnRuns(flexColumns, 1))
        val videoId = extractVideoId(item)
        val browseEndpoint = item.optJSONObject("navigationEndpoint")
            ?.optJSONObject("browseEndpoint")
        val browseId = browseEndpoint?.optString("browseId")?.takeIf { it.isNotBlank() }
        val pageType = browseEndpoint
            ?.optJSONObject("browseEndpointContextSupportedConfigs")
            ?.optJSONObject("browseEndpointContextMusicConfig")
            ?.optString("pageType")
        if (videoId == null && browseId == null) return null
        return ShelfItem(
            title = title,
            subtitle = subtitle,
            thumbnailUrl = largestThumbnail(item.optJSONObject("thumbnail")),
            videoId = videoId,
            browseId = browseId,
            pageType = pageType,
        )
    }

    /**
     * A track row on an artist page (top songs) or an album page.
     * Unlike search results these rows carry no type label: column 0 is
     * the title, column 1 is the artist (artist pages) or empty / play
     * counts (album pages). The videoId comes from `playlistItemData`,
     * the play overlay, or the title run's watch endpoint, in that order.
     */
    private fun parseBrowseTrack(
        item: JSONObject,
        defaultArtist: String,
        defaultAlbum: String? = null,
        defaultThumbnail: String? = null,
    ): Track? {
        val flexColumns = item.optJSONArray("flexColumns") ?: return null
        val title = flexColumnRuns(flexColumns, 0).firstOrNull()?.text
            ?.takeIf { it.isNotBlank() } ?: return null
        val videoId = item.optJSONObject("playlistItemData")
            ?.optString("videoId")?.takeIf { it.isNotBlank() }
            ?: extractVideoId(item)
            ?: return null
        val artist = runsToText(flexColumnRuns(flexColumns, 1))
            .takeIf { it.isNotBlank() } ?: defaultArtist
        return Track(
            videoId = videoId,
            title = title,
            artist = artist,
            album = defaultAlbum ?: albumFromRuns(flexColumnRuns(flexColumns, 1)),
            durationSeconds = durationFromRuns(flexColumnRuns(flexColumns, 1))
                ?: durationFromFixedColumns(item),
            thumbnailUrl = largestThumbnail(item.optJSONObject("thumbnail")) ?: defaultThumbnail,
        )
    }

    /** Concatenated text of a `{"runs": [...]}` object (title, subtitle…). */
    private fun runsText(obj: JSONObject?): String {
        val runs = obj?.optJSONArray("runs") ?: return ""
        val builder = StringBuilder()
        for (i in 0 until runs.length()) {
            builder.append(runs.optJSONObject(i)?.optString("text").orEmpty())
        }
        return builder.toString().trim()
    }

    /** videoId from a two-row item's thumbnail play overlay, if any. */
    private fun extractVideoIdFromOverlay(renderer: JSONObject): String? =
        renderer
            .optJSONObject("thumbnailOverlay")
            ?.optJSONObject("musicItemThumbnailOverlayRenderer")
            ?.optJSONObject("content")
            ?.optJSONObject("musicPlayButtonRenderer")
            ?.optJSONObject("playNavigationEndpoint")
            ?.optJSONObject("watchEndpoint")
            ?.optString("videoId")
            ?.takeIf { it.isNotBlank() }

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
