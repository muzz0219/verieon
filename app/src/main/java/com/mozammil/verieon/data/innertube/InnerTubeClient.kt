package com.mozammil.verieon.data.innertube

import com.mozammil.verieon.model.AlbumDetail
import com.mozammil.verieon.model.ArtistDetail
import com.mozammil.verieon.model.BrowseResult
import com.mozammil.verieon.model.ChartsResult
import com.mozammil.verieon.model.MoodCategory
import com.mozammil.verieon.model.MoodsAndGenres
import com.mozammil.verieon.model.PlaylistDetail
import com.mozammil.verieon.model.RadioQueuePage
import com.mozammil.verieon.model.SearchResult
import com.mozammil.verieon.model.SearchSuggestions
import android.util.Log
import com.mozammil.verieon.data.account.AccountAuthHeaders
import com.mozammil.verieon.data.local.PreferencesStore
import com.mozammil.verieon.domain.downloads.NetworkStatus
import com.mozammil.verieon.model.AudioQuality
import com.mozammil.verieon.model.QualityCeiling
import com.mozammil.verieon.model.StreamSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit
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
    private val clientConfigProvider: ClientConfigProvider,
    /** Account auth (fix/account-system): browse/search only, never /player. */
    private val accountAuth: AccountAuthHeaders,
    private val networkStatus: NetworkStatus,
) {

    companion object {
        private const val TAG = "OctaveAudio"
        private const val API_KEY = "AIzaSyC9XL3ZjWddXya6zsFyCO1u3U3B-cw1i"

        // Client name for search/browse (WEB_REMIX). Its version
        // lives in the client config now (bundled clients.json).
        private const val CLIENT_NAME = "WEB_REMIX"

        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        /**
         * Per-attempt whole-call timeout for `/player` (Dec 2026,
         * playback-stall fix): one slow client must fail fast so the
         * chain moves to the next identity instead of burning a
         * minute on one dribbling ~700 KB response. OkHttp's socket
         * timeouts only bound a *fully* blocked read — a few bytes
         * every few seconds resets them forever — while [Call.timeout]
         * bounds the whole call, dribble included. Search/browse
         * calls keep the 30 s socket timeouts (no per-call cap).
         */
        private const val PER_ATTEMPT_TIMEOUT_MS = 10_000L

        // Runs that are separators between names, never names themselves.

        /** A usable radio page needs the seed plus at least one related song. */
        private const val MIN_RADIO_TRACKS = 2

        /** Echo's radio-mix playlist prefix: "RDAMVM" + videoId. */
        private const val RADIO_PLAYLIST_PREFIX = "RDAMVM"

        /**
         * Runaway guard for playlist continuation paging (2 Dec 2026):
         * ~100 tracks per page, so 50 pages is ~5,000 tracks — far
         * beyond any real library. Not a user-visible limit.
         */
        private const val MAX_PLAYLIST_CONTINUATION_PAGES = 50
    }

    // YouTube echoes a visitorData token in every responseContext. WEB
    // clients often refuse /player without one, so every response updates
    // this and every later request sends it.
    @Volatile
    private var visitorData: String? = null

    /**
     * Integrations hub (1 Dec 2026): the user's YouTube Music
     * session cookie, sent as a `Cookie` header so InnerTube
     * answers as their account (liked songs, account playlists).
     * Null = anonymous browsing, as before. Set only by
     * AccountRepository — never by browse/play code — and never
     * logged.
     */
    @Volatile
    var authCookie: String? = null

    @Volatile
    private var lastProtocolValue: String? = null

    /**
     * Hotfix 2.3 — per-track client exclusions (Echo's 10-minute
     * refusal window). A 403 names the URL a client minted; that
     * client is refused for that track until the window ends and
     * the next resolve tries the remaining clients.
     */
    private val clientExclusions = ClientExclusions()

    /** Refuse [clientName] for [videoId] for 10 minutes (Echo's window). */
    fun excludeClient(videoId: String, clientName: String) {
        if (clientName.isBlank()) return
        clientExclusions.exclude(
            videoId,
            clientName,
            System.currentTimeMillis() + ClientExclusions.EXCLUDE_MS,
        )
    }

    /**
     * HTTP protocol negotiated on the last InnerTube call ("h2" for
     * HTTP/2, "http/1.1" otherwise) — shown in Diagnostics (§6.1.1).
     * OkHttp negotiates it automatically; there is no setting for it
     * (the dropped #221 "Enable HTTP/3" has no user-visible result).
     */
    val lastHttpProtocol: String? get() = lastProtocolValue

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
     *
     * Slice F: the chain is DATA now ([ClientIdentity] from
     * [clientConfigProvider] — bundled `clients.json`, or a verified
     * remote copy), not hardcoded constants. The built-in list is
     * identical to the Stage 1 chain, in the same order, so the
     * verified behaviour is unchanged.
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

    private fun ClientIdentity.toClientConfig() = ClientConfig(
        name = name,
        version = version,
        numericId = numericId,
        userAgent = userAgent,
        host = host,
        musicEndpoint = musicEndpoint,
        screen = screen,
        osName = osName,
        deviceModel = deviceModel,
        includeUserAgentInContext = includeUserAgentInContext,
        embedUrl = embedUrl,
    )

    /** The /player chain, in try order, from the config provider. */
    private fun playerChain(): List<ClientConfig> =
        clientConfigProvider.currentClients().map { it.toClientConfig() }

    /** WEB_REMIX, for search/browse — from the chain, else built-in. */
    private val webRemix: ClientConfig
        get() = clientConfigProvider.currentClients()
            .firstOrNull { it.name == CLIENT_NAME }
            ?.toClientConfig()
            ?: BuiltInClients.WEB_REMIX.toClientConfig()

    /** Search YouTube Music. Throws [IOException] on transport/HTTP errors. */
    suspend fun search(query: String): SearchResult = withContext(Dispatchers.IO) {
        val body = JSONObject().apply {
            put("context", contextJson(webRemix))
            put("query", query)
        }
        val json = post("search", body, authenticated = true)
        InnerTubeParsers.parseSearchResponse(json)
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
            InnerTubeParsers.parseBrowseShelves(post("browse", body, authenticated = true))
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
            InnerTubeParsers.parseArtistPage(browseId, post("browse", body, authenticated = true))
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
            InnerTubeParsers.parseAlbumPage(browseId, post("browse", body, authenticated = true))
        }.getOrNull()
    }

    // ------------------------------------------------------------------
    // Slice 2.6 — discovery browse endpoints (ARCHITECTURE.md §7.5).
    // Shapes verified live from this VM on 30 Nov 2026 (curl,
    // WEB_REMIX): FEmusic_charts (Video charts / Genres / Top albums
    // / Top artists / Weekly top podcast shows + a country selector),
    // FEmusic_moods_and_genres (two grids of category buttons),
    // FEmusic_moods_and_genres_category + params (rich shelf pages),
    // FEmusic_new_releases (Albums & singles / Music videos), and
    // `VL…` playlist pages (header + musicPlaylistShelfRenderer).
    // `POST /music/get_search_suggestions` returns text completions
    // plus top-result rows. Every method fails soft (empty result)
    // so a discovery failure never breaks Home or Search.
    //
    // Honest limit (verified 30 Nov 2026): `gl=IN` in the request
    // context does NOT localise these pages from this VM — the
    // server keys off IP geography, so charts still come back for
    // the United States and the moods list is identical. The charts
    // UI therefore shows the country the server actually returned
    // (parsed from the page), and the India shelves are the
    // server's own "Bollywood & Indian" category page — real Indian
    // content, additive only (Rule 0.11). Per-country charts need
    // the charts page's form-binder flow (stateful, unverified);
    // not built in this slice.
    // ------------------------------------------------------------------

    /**
     * Charts page (`FEmusic_charts`) with the country the server
     * actually served them for. Empty shelves + null country on
     * any failure.
     */
    suspend fun browseCharts(gl: String = "US"): ChartsResult = withContext(Dispatchers.IO) {
        runCatching {
            val body = JSONObject().apply {
                put("context", contextJson(webRemix, gl))
                put("browseId", "FEmusic_charts")
            }
            val json = post("browse", body, authenticated = true)
            ChartsResult(
                InnerTubeParsers.parseBrowseShelves(json).shelves,
                InnerTubeParsers.parseChartsCountry(json),
            )
        }.getOrElse { ChartsResult(emptyList(), null) }
    }

    /** Moods & genres page: the two grids of category buttons. */
    suspend fun browseMoodsAndGenres(gl: String = "IN"): MoodsAndGenres =
        withContext(Dispatchers.IO) {
            runCatching {
                val body = JSONObject().apply {
                    put("context", contextJson(webRemix, gl))
                    put("browseId", "FEmusic_moods_and_genres")
                }
                InnerTubeParsers.parseMoodsAndGenres(post("browse", body, authenticated = true))
            }.getOrElse { MoodsAndGenres(emptyList(), emptyList()) }
        }

    /**
     * One mood/genre category page (`FEmusic_moods_and_genres_category`
     * + the server-issued params from the moods page). Empty shelves
     * on any failure.
     */
    suspend fun browseMoodCategory(
        browseId: String,
        params: String,
        gl: String = "IN",
    ): BrowseResult = withContext(Dispatchers.IO) {
        runCatching {
            val body = JSONObject().apply {
                put("context", contextJson(webRemix, gl))
                put("browseId", browseId)
                put("params", params)
            }
            InnerTubeParsers.parseBrowseShelves(post("browse", body, authenticated = true))
        }.getOrElse { BrowseResult(emptyList()) }
    }

    /** New releases page (`FEmusic_new_releases`). */
    suspend fun browseNewReleases(gl: String = "US"): BrowseResult =
        browseGeneric("FEmusic_new_releases", gl = gl)

    /**
     * Any single-column browse page by browseId (+ optional params):
     * charts, new releases, and mood/genre category pages all go
     * through here. Empty shelves on any failure.
     */
    suspend fun browseGeneric(
        browseId: String,
        params: String? = null,
        gl: String = "US",
    ): BrowseResult = withContext(Dispatchers.IO) {
        runCatching {
            val body = JSONObject().apply {
                put("context", contextJson(webRemix, gl))
                put("browseId", browseId)
                params?.let { put("params", it) }
            }
            InnerTubeParsers.parseBrowseShelves(post("browse", body, authenticated = true))
        }.getOrElse { BrowseResult(emptyList()) }
    }

    /**
     * A YouTube Music playlist page (`VL…` browseId). Follows the
     * shelf's continuation tokens until the list is complete, so a
     * liked list (or playlist) with more than YouTube's ~100-track
     * first page syncs in full (2 Dec 2026). Null when the page
     * cannot be parsed (the UI then shows an honest
     * "could not load" state). The page loop is bounded by
     * [MAX_PLAYLIST_CONTINUATION_PAGES] as a runaway guard only —
     * it is not a user-visible limit.
     */
    suspend fun browsePlaylist(browseId: String): PlaylistDetail? =
        withContext(Dispatchers.IO) {
            runCatching {
                val body = JSONObject().apply {
                    put("context", contextJson(webRemix))
                    put("browseId", browseId)
                }
                val first = InnerTubeParsers.parsePlaylistPage(
                    browseId,
                    post("browse", body, authenticated = true),
                ) ?: return@runCatching null
                val allTracks = first.tracks.toMutableList()
                var token = first.continuation
                var pages = 0
                val seenTokens = mutableSetOf<String>()
                val seenIds = first.tracks.map { it.videoId }.toMutableSet()
                var lastShape = ""
                while (!token.isNullOrBlank() && pages < MAX_PLAYLIST_CONTINUATION_PAGES && seenTokens.add(token)) {
                    val contBody = JSONObject().apply {
                        put("context", contextJson(webRemix))
                        put("continuation", token)
                    }
                    val page = runCatching {
                        InnerTubeParsers.parsePlaylistShelfContinuation(
                            post("browse", contBody, authenticated = true),
                        )
                    }.getOrNull() ?: break
                    pages++
                    lastShape = page.shape
                    val fresh = page.tracks.filter { seenIds.add(it.videoId) }
                    allTracks += fresh
                    if (fresh.isEmpty()) break
                    token = page.continuation
                }
                first.copy(tracks = allTracks, continuation = null, pagesFetched = pages + 1, debug = lastShape)
            }.getOrNull()
        }

    /**
     * Best-effort account name for a just-captured session cookie
     * (WebView login, 1 Dec 2026): browses the signed-in home page
     * with [cookie] and reads the `"accountName"` YouTube echoes
     * when the session is recognised. Null when YouTube does not
     * echo a name, the cookie is rejected, or the network fails —
     * the caller falls back to "YouTube Music". Read-only browse
     * call; the playback chain is untouched and the previous
     * [authCookie] is restored afterwards.
     */
    suspend fun fetchYtmAccountName(cookie: String): String? =
        withContext(Dispatchers.IO) {
            val trimmed = cookie.trim()
            if (trimmed.isBlank()) return@withContext null
            val previous = authCookie
            authCookie = trimmed
            try {
                val body = JSONObject().apply {
                    put("context", contextJson(webRemix))
                    put("browseId", "FEmusic_home")
                }
                // Signed-in call (authCookie is set above): no guest
                // visitor id rides with the session (2 Dec 2026).
                body.optJSONObject("context")
                    ?.optJSONObject("client")
                    ?.remove("visitorData")
                val raw = runCatching {
                    postRaw("browse", body, webRemix, sendVisitorId = false)
                }.getOrNull()
                    ?: return@withContext null
                Regex("\"accountName\"\\s*:\\s*\"([^\"]+)\"")
                    .find(raw)?.groupValues?.getOrNull(1)
                    ?.takeIf { it.isNotBlank() }
            } finally {
                authCookie = previous
            }
        }

    /**
     * Search suggestions (`POST /music/get_search_suggestions`):
     * text completions + top-result rows for [query]. Empty on any
     * failure — the search box works without suggestions.
     */
    suspend fun getSearchSuggestions(query: String): SearchSuggestions =
        withContext(Dispatchers.IO) {
            runCatching {
                val body = JSONObject().apply {
                    put("context", contextJson(webRemix))
                    put("input", query)
                }
                InnerTubeParsers.parseSearchSuggestions(
                    post("music/get_search_suggestions", body, authenticated = true),
                )
            }.getOrElse {
                SearchSuggestions(
                    emptyList(),
                    SearchResult(emptyList(), emptyList(), emptyList()),
                )
            }
        }

    /** Find one mood/genre category by name (live, from the server). */
    suspend fun findMoodCategory(name: String): MoodCategory? =
        withContext(Dispatchers.IO) {
            runCatching {
                val moods = browseMoodsAndGenres(gl = "IN")
                (moods.moods + moods.genres)
                    .firstOrNull { it.name.equals(name, ignoreCase = true) }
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
     * Honest ceiling: without login the realistic ceiling is
     * Opus 251 (~130–160 kbps); itag 141 (~256 kbps AAC) is
     * probably Premium-only and unverified — there is no
     * lossless stream.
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
        val streamSource = runCatching { preferencesStore.streamSource.first() }
            .getOrDefault(StreamSource.AUTO)
        getStreamUrl(videoId, quality, dataSaver, streamSource, effectiveCeilingBps())
    }

    /** Explicit-quality overload (used by tests / diagnostics). */
    suspend fun getStreamUrl(
        videoId: String,
        quality: AudioQuality,
        dataSaver: Boolean,
        streamSource: StreamSource = StreamSource.AUTO,
        maxBitrateBps: Long? = null,
    ): Result<String> =
        getResolvedStream(videoId, quality, dataSaver, streamSource, maxBitrateBps)
            .map { it.url }

    /**
     * Resolve a playable audio stream URL for [videoId], keeping the
     * winning format and the client identity that served it
     * (Slice 2.1c). The player needs both: the format for the
     * itag/codec/bitrate line in Now Playing, and the client's
     * User-Agent for the ExoPlayer DataSource (§6.1 — a mismatched
     * UA risks a 403 from the stream host).
     *
     * Chain order and two-pass structure are UNCHANGED from Slice
     * 2.1b (verified) for the default stream source (AUTO): Pass 1
     * loops every client in order and the first direct audio-only
     * URL wins; a client yielding only combined formats is
     * remembered as a fallback while later clients are still tried;
     * Pass 2 takes the best combined URL only if every client
     * failed Pass 1; the legacy first-direct-URL-wins behaviour is
     * the safety net when the new path finds nothing at all. The
     * choice between modes is [StreamSourceSelector] (R-STREAM):
     * BEST_QUALITY takes Opus only and fails honestly, COMPATIBILITY
     * takes combined itag 18 first. The chain itself comes from the
     * config provider (Slice F). Every per-client attempt is
     * recorded in [ResolutionLog] for Playback Diagnostics (§6.1.1).
     */
    suspend fun getResolvedStream(videoId: String): Result<ResolvedStream> =
        withContext(Dispatchers.IO) {
            val quality = runCatching { preferencesStore.audioQuality.first() }
                .getOrDefault(AudioQuality.HIGH)
            val dataSaver = runCatching { preferencesStore.dataSaver.first() }
                .getOrDefault(false)
            val streamSource = runCatching { preferencesStore.streamSource.first() }
                .getOrDefault(StreamSource.AUTO)
            getResolvedStream(videoId, quality, dataSaver, streamSource, effectiveCeilingBps())
        }

    /**
     * The quality ceiling in force right now (fix/player-audio,
     * Echo #131/#132): the Wi-Fi ceiling on Wi-Fi, the cellular
     * ceiling on mobile data. A failed read degrades to no cap —
     * a ceiling must never block playback.
     */
    private suspend fun effectiveCeilingBps(): Long? {
        val onWifi = runCatching { networkStatus.isWifi() }.getOrDefault(true)
        val ceiling = runCatching {
            if (onWifi) preferencesStore.wifiQualityCeiling.first()
            else preferencesStore.cellularQualityCeiling.first()
        }.getOrDefault(QualityCeiling.LOSSLESS)
        return ceiling.maxBitrateBps
    }

    /** Explicit-quality overload (used by tests / diagnostics). */
    suspend fun getResolvedStream(
        videoId: String,
        quality: AudioQuality,
        dataSaver: Boolean,
        streamSource: StreamSource = StreamSource.AUTO,
        maxBitrateBps: Long? = null,
    ): Result<ResolvedStream> = withContext(Dispatchers.IO) {
        val attempts = playerChain()
        val selector = StreamSourceSelector(streamSource, quality, dataSaver, maxBitrateBps)
        val recordStartedAtMs = System.currentTimeMillis()
        val attemptLog = mutableListOf<ResolutionAttempt>()
        val outcomesByClient = mutableMapOf<String, InnerTubeParsers.PlayerResponseOutcome>()
        var lastError: String? = null
        var firstLegacy: StreamFormat? = null
        var firstLegacyClient: ClientConfig? = null
        var firstLegacyOutcome: InnerTubeParsers.PlayerResponseOutcome? = null

        /** Record a win in the log, reset the failure counter, return it. */
        fun win(
            format: StreamFormat,
            pass: String,
            client: ClientConfig,
            outcome: InnerTubeParsers.PlayerResponseOutcome?,
        ): Result<ResolvedStream> {
            Log.d(
                TAG,
                "Stream resolved: client=${client.name} itag=${format.itag} " +
                    "bitrate=${format.bitrate} mime=${format.mimeType} " +
                    "quality=$quality dataSaver=$dataSaver source=$streamSource",
            )
            ResolutionLog.record(
                ResolutionRecord(
                    videoId = videoId,
                    recordedAtMs = recordStartedAtMs,
                    attempts = attemptLog.toList(),
                    winnerClient = client.name,
                    winnerFormat = format,
                    winnerPass = pass,
                ),
            )
            clientConfigProvider.recordPlaybackSuccess()
            // Hotfix 2.3 — the stream carries its real expiry (from
            // the /player response, Echo's 6 h default), so a
            // prefetched URL is never served stale.
            val expiresAtMs = recordStartedAtMs +
                (outcome?.expiresInSeconds
                    ?: InnerTubeParsers.DEFAULT_STREAM_EXPIRES_SECONDS) * 1000L
            return Result.success(
                ResolvedStream(
                    format.url,
                    format,
                    client.name,
                    client.userAgent,
                    expiresAtMs = expiresAtMs,
                ),
            )
        }

        for (config in attempts) {
            val attemptStartedAtMs = System.currentTimeMillis()
            // Hotfix 2.3 — a client refused for this track (403, 10
            // min window) is skipped, and the skip is recorded so
            // Diagnostics shows why the client was not tried.
            if (clientExclusions.isExcluded(videoId, config.name, attemptStartedAtMs)) {
                attemptLog.add(
                    ResolutionAttempt(
                        client = config.name,
                        result = "excluded",
                        httpStatus = 403,
                        error = "Client refused for this track (HTTP 403, 10 min window)",
                        durationMs = 0L,
                        pass = "skipped",
                    ),
                )
                continue
            }
            val fetched = runCatching { fetchFormats(videoId, config) }
                .onFailure {
                    // Dec 2026: cancellation is never an attempt
                    // failure — a cancelled resolve (45 s cap, tap /
                    // skip / retry) must propagate so the chain
                    // stops instead of walking all 7 clients. A
                    // per-attempt socket timeout is an IOException,
                    // not a cancellation, so it still lands here as
                    // a failed attempt and the next client is tried.
                    if (it is CancellationException) throw it
                    lastError = it.message
                }
                .getOrNull()
            if (fetched == null) {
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
            val formats = fetched.formats
            val outcome = fetched.outcome
            outcomesByClient[config.name] = outcome
            val decision = selector.consider(formats, config.name)
            decision.win?.let { resolved ->
                attemptLog.add(
                    ResolutionAttempt(
                        client = config.name,
                        result = decision.attemptResult,
                        httpStatus = null,
                        error = null,
                        durationMs = System.currentTimeMillis() - attemptStartedAtMs,
                        pass = resolved.pass,
                        playabilityStatus = outcome.playabilityStatus,
                        playabilityReason = outcome.playabilityReason,
                        hasStreamingData = outcome.hasStreamingData,
                        audioFormatCount = outcome.audioFormatCount,
                        adaptiveFormatCount = outcome.adaptiveFormatCount,
                        sabrOnly = outcome.sabrOnly,
                    ),
                )
                return@withContext win(resolved.format, resolved.pass, config, outcome)
            }
            attemptLog.add(
                ResolutionAttempt(
                    client = config.name,
                    result = decision.attemptResult,
                    httpStatus = null,
                    error = null,
                    durationMs = System.currentTimeMillis() - attemptStartedAtMs,
                    pass = "pass-1",
                    playabilityStatus = outcome.playabilityStatus,
                    playabilityReason = outcome.playabilityReason,
                    hasStreamingData = outcome.hasStreamingData,
                    audioFormatCount = outcome.audioFormatCount,
                    adaptiveFormatCount = outcome.adaptiveFormatCount,
                    sabrOnly = outcome.sabrOnly,
                ),
            )
            if (selector.allowLegacyFallback && firstLegacy == null) {
                AudioFormatPicker.legacyPick(formats)?.let {
                    firstLegacy = it
                    firstLegacyClient = config
                    firstLegacyOutcome = outcome
                }
            }
        }
        // End-of-chain fallback from the selector (AUTO: best
        // combined, pass-2; COMPATIBILITY: best audio-only, pass-1;
        // BEST_QUALITY: none — it fails honestly below).
        selector.fallback()?.let { fallback ->
            val client = attempts.firstOrNull { it.name == fallback.clientName }
            if (client != null) {
                return@withContext win(
                    fallback.format,
                    fallback.pass,
                    client,
                    outcomesByClient[client.name],
                )
            }
        }
        if (selector.allowLegacyFallback) {
            firstLegacy?.let { legacy ->
                val client = firstLegacyClient
                if (client != null) {
                    Log.d(
                        TAG,
                        "Stream resolved (legacy safety fallback): " +
                            "client=${client.name} itag=${legacy.itag} " +
                            "bitrate=${legacy.bitrate}",
                    )
                    return@withContext win(legacy, "legacy", client, firstLegacyOutcome)
                }
            }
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
        // A total failure counts toward remote-config rollback (§6.1.1):
        // after N consecutive failures the bundled config is restored.
        clientConfigProvider.recordPlaybackFailure()
        val message = if (streamSource == StreamSource.BEST_QUALITY) {
            "No Opus stream available for this song — Best quality " +
                "needs an Opus stream (itag 251). Switch Stream source " +
                "to Auto in Settings."
        } else {
            "Could not load this song (tried ${attempts.size} players; " +
                "last error: $lastError)"
        }
        Result.failure(IllegalStateException(message))
    }

    /**
     * Resolve a playable MUSIC VIDEO stream for [videoId] (Video
     * tab, Dec 2026): the official video's combined video+audio
     * stream, for the video surface in Now Playing.
     *
     * Same /player client chain as the audio path, but the pick is
     * different: only PROGRESSIVE combined formats carry video AND
     * audio in one URL (itag 22 = 720p mp4, itag 18 = 360p mp4).
     * Adaptive video-only formats (itag 133-138 and friends) have a
     * video mimeType too but no audio track, so they are never
     * picked — a silent video is worse than an honest "no video".
     * First client yielding itag 22 wins, else the first yielding
     * itag 18; when no client serves either, the result is a
     * failure and the UI shows the honest no-video state — never a
     * broken player. The audio path is untouched: this never feeds
     * the service player.
     *
     * Hotfix 1 (Dec 2026): the single-stream pick is now the
     * 720p-first pick of [getVideoStreams] — one resolve, both
     * itags, so the quality picker can offer exactly what was
     * served.
     */
    suspend fun getVideoStream(videoId: String): Result<ResolvedStream> =
        getVideoStreams(videoId).mapCatching { streams ->
            streams.video720 ?: streams.video360
                ?: throw IllegalStateException("No video for this song")
        }

    /**
     * Resolve BOTH progressive video streams for [videoId]
     * (Hotfix 1, Dec 2026 — the quality picker): itag 22 (720p)
     * and itag 18 (360p) from the first client yielding either.
     * Same client chain, same logging, same failure as
     * [getVideoStream]; only the return carries both itags so the
     * picker offers exactly what this resolve served — never a
     * quality no client provided.
     */
    suspend fun getVideoStreams(videoId: String): Result<VideoStreams> =
        withContext(Dispatchers.IO) {
            val recordStartedAtMs = System.currentTimeMillis()
            val attemptLog = mutableListOf<ResolutionAttempt>()
            var lastError: String? = null
            val chain = playerChain()
            for (config in chain) {
                val attemptStartedAtMs = System.currentTimeMillis()
                if (clientExclusions.isExcluded(videoId, config.name, attemptStartedAtMs)) {
                    attemptLog.add(
                        ResolutionAttempt(
                            client = config.name,
                            result = "excluded",
                            httpStatus = 403,
                            error = "Client refused for this track (HTTP 403, 10 min window)",
                            durationMs = 0L,
                            pass = "skipped",
                        ),
                    )
                    continue
                }
                val fetched = runCatching { fetchFormats(videoId, config) }
                    .onFailure {
                        // Dec 2026: cancellation is never an attempt
                        // failure — a cancelled resolve (45 s cap, tap /
                        // skip / retry) must propagate so the chain
                        // stops instead of walking all 7 clients. A
                        // per-attempt socket timeout is an IOException,
                        // not a cancellation, so it still lands here as
                        // a failed attempt and the next client is tried.
                        if (it is CancellationException) throw it
                        lastError = it.message
                    }
                    .getOrNull()
                if (fetched == null) {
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
                val formats = fetched.formats
                val outcome = fetched.outcome
                // Progressive only: itag 22 (720p) and itag 18
                // (360p) — both from this client when served.
                val video22 = formats.firstOrNull {
                    it.itag == 22 && it.url.isNotBlank()
                }
                val video18 = formats.firstOrNull {
                    it.itag == 18 && it.url.isNotBlank()
                }
                val video = video22 ?: video18
                if (video != null) {
                    attemptLog.add(
                        ResolutionAttempt(
                            client = config.name,
                            result = "video",
                            httpStatus = null,
                            error = null,
                            durationMs = System.currentTimeMillis() - attemptStartedAtMs,
                            pass = "video",
                            playabilityStatus = outcome.playabilityStatus,
                            playabilityReason = outcome.playabilityReason,
                            hasStreamingData = outcome.hasStreamingData,
                            audioFormatCount = outcome.audioFormatCount,
                            adaptiveFormatCount = outcome.adaptiveFormatCount,
                            sabrOnly = outcome.sabrOnly,
                        ),
                    )
                    ResolutionLog.record(
                        ResolutionRecord(
                            videoId = videoId,
                            recordedAtMs = recordStartedAtMs,
                            attempts = attemptLog.toList(),
                            winnerClient = config.name,
                            winnerFormat = video,
                            winnerPass = "video",
                        ),
                    )
                    val expiresAtMs = recordStartedAtMs +
                        (outcome.expiresInSeconds
                            ?: InnerTubeParsers.DEFAULT_STREAM_EXPIRES_SECONDS) * 1000L
                    fun toResolved(format: StreamFormat): ResolvedStream =
                        ResolvedStream(
                            format.url,
                            format,
                            config.name,
                            config.userAgent,
                            expiresAtMs = expiresAtMs,
                        )
                    return@withContext Result.success(
                        VideoStreams(
                            video720 = video22?.let(::toResolved),
                            video360 = video18?.let(::toResolved),
                        ),
                    )
                }
                attemptLog.add(
                    ResolutionAttempt(
                        client = config.name,
                        result = "no-video-format",
                        httpStatus = null,
                        error = null,
                        durationMs = System.currentTimeMillis() - attemptStartedAtMs,
                        pass = "video",
                        playabilityStatus = outcome.playabilityStatus,
                        playabilityReason = outcome.playabilityReason,
                        hasStreamingData = outcome.hasStreamingData,
                        audioFormatCount = outcome.audioFormatCount,
                        adaptiveFormatCount = outcome.adaptiveFormatCount,
                        sabrOnly = outcome.sabrOnly,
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
                    "No video for this song (tried ${chain.size} players; " +
                        "last error: $lastError)",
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
     * One /player attempt with a single client identity: the direct-URL
     * formats in the response, plus the RAW outcome (playability,
     * streamingData, counts, SABR-only flag) for Diagnostics. Entries
     * that only carry a signatureCipher are skipped — we have no
     * cipher solver, and the clients above normally return direct URLs
     * for ordinary songs. Throws on transport/HTTP errors; a response
     * with no streamingData returns an empty format list instead of
     * throwing, so the attempt is recorded with its raw outcome
     * (playability + SABR-only) rather than folded into an exception.
     */
    private data class FetchedPlayerResponse(
        val formats: List<StreamFormat>,
        val outcome: InnerTubeParsers.PlayerResponseOutcome,
    )

    private suspend fun fetchFormats(
        videoId: String,
        config: ClientConfig,
    ): FetchedPlayerResponse {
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
        val outcome = InnerTubeParsers.describePlayerResponse(json)
        val streamingData = json.optJSONObject("streamingData")
        val formats = if (streamingData == null) {
            emptyList()
        } else {
            InnerTubeParsers.parseStreamingFormats(streamingData)
        }
        return FetchedPlayerResponse(formats, outcome)
    }

    // ------------------------------------------------------------------
    // Queue radio — `/next` (queue-echo-rea.md §3A).
    //
    // Shape verified live from this VM on 30 Nov 2026 (curl,
    // WEB_REMIX): a plain `/next` with only a videoId returns just
    // the seed + an automix-preview row, while `/next` with
    // `playlistId = "RDAMVM" + videoId` returns a 50-item radio
    // panel plus a `nextRadioContinuationData` token; paging that
    // token returns `continuationContents.playlistPanelContinuation`
    // in the same row shape. The client tries WEB_REMIX first, then
    // the remaining /player-chain identities, and retries with the
    // RDAMVM playlist when the first call returns no usable radio
    // (fewer than 2 tracks: the seed alone is not a radio).
    // A page is "usable" when it carries at least the seed plus one
    // related song; anything less falls through to the next attempt
    // and finally to null, so the caller can fall back honestly to
    // just the tapped track — never to the search-results list.
    // ------------------------------------------------------------------

    /**
     * Radio queue for [videoId]: the `/next` playlist panel.
     * Null when no attempt yields a usable radio page (transport,
     * HTTP, or an unrecognised shape) — the caller falls back to
     * just the tapped track.
     */
    suspend fun getNext(videoId: String): RadioQueuePage? = withContext(Dispatchers.IO) {
        if (videoId.isBlank()) return@withContext null
        for (config in nextChain()) {
            // Attempt 1: plain /next for this video.
            fetchNextPage(videoId, playlistId = null, config)
                ?.takeIf { it.tracks.size >= MIN_RADIO_TRACKS }
                ?.let { return@withContext it }
            // Attempt 2 (Echo's retry): the radio mix playlist.
            fetchNextPage(videoId, playlistId = RADIO_PLAYLIST_PREFIX + videoId, config)
                ?.takeIf { it.tracks.size >= MIN_RADIO_TRACKS }
                ?.let { return@withContext it }
        }
        null
    }

    /**
     * The next radio page for a [continuation] token from a previous
     * [RadioQueuePage]. Null when the token is blank or the fetch /
     * parse yields nothing usable.
     */
    suspend fun getNextPage(continuation: String): RadioQueuePage? =
        withContext(Dispatchers.IO) {
            if (continuation.isBlank()) return@withContext null
            for (config in nextChain()) {
                runCatching {
                    val body = JSONObject().apply {
                        put("context", contextJson(config))
                        put("continuation", continuation)
                    }
                    InnerTubeParsers.parseNextPage(post("next", body, config))
                }.getOrNull()
                    ?.takeIf { it.tracks.isNotEmpty() }
                    ?.let { return@withContext it }
            }
            null
        }

    /** One `/next` attempt with a single client identity, or null on any failure. */
    private suspend fun fetchNextPage(
        videoId: String,
        playlistId: String?,
        config: ClientConfig,
    ): RadioQueuePage? =
        runCatching {
            val body = JSONObject().apply {
                put("context", contextJson(config))
                put("videoId", videoId)
                playlistId?.let { put("playlistId", it) }
            }
            InnerTubeParsers.parseNextPage(post("next", body, config), seedVideoId = videoId)
        }.getOrNull()

    /**
     * The /next client chain: WEB_REMIX first (verified live for
     * /next), then the /player-chain identities in order (deduped
     * by name) — the same identities/headers as search/player, so a
     * WEB_REMIX refusal still leaves the radio a chance.
     */
    private fun nextChain(): List<ClientConfig> {
        val chain = mutableListOf(webRemix)
        for (config in playerChain()) {
            if (chain.none { it.name == config.name }) chain.add(config)
        }
        return chain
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

    /**
     * Request context for one client identity. [gl] is the locale
     * the server is asked to serve for — transport only, never a
     * catalogue filter (Rule 0.11): "IN" asks for Indian shelves
     * additively, it never narrows what Verieon shows.
     */
    private fun contextJson(config: ClientConfig, gl: String = "US"): JSONObject =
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
                put("gl", gl)
                visitorData?.let { put("visitorData", it) }
            },
        )

    /**
     * Account auth (fix/account-system): browse/search requests carry
     * the active account's headers when "Use login for browse" is on
     * (Cookie + SAPISIDHASH for token accounts, Bearer for Google).
     * /player is NEVER authenticated here — the playback chain is
     * untouched. [authenticated] is false unless the caller opts in.
     */
    private suspend fun post(
        endpoint: String,
        body: JSONObject,
        config: ClientConfig = webRemix,
        authenticated: Boolean = false,
    ): JSONObject {
        if (authenticated) {
            // A guest-harvested visitor id must never ride with a
            // signed-in session (2 Dec 2026): the LM verify check
            // failed on the phone with a valid session while the
            // minimal postBrowse request (no visitor id at all)
            // succeeded, and a mismatched fingerprint is the
            // code-proven difference. The Cookie + SAPISIDHASH is
            // the auth; visitorData is redundant here. Guest calls
            // are untouched.
            body.optJSONObject("context")
                ?.optJSONObject("client")
                ?.remove("visitorData")
        }
        return JSONObject(
            postRaw(
                endpoint,
                body,
                config,
                extraHeaders = if (authenticated) {
                    runCatching { accountAuth.authHeaders() }.getOrDefault(emptyMap())
                } else {
                    emptyMap()
                },
                sendVisitorId = !authenticated,
            ),
        ).also { json ->
            // Harvest a visitor id only from guest responses: an
            // id harvested from a signed-in response must not leak
            // into later guest calls either.
            if (!authenticated) {
                json.optJSONObject("responseContext")
                    ?.optString("visitorData")
                    ?.takeIf { it.isNotBlank() }
                    ?.let { visitorData = it }
            }
        }
    }

    /**
     * Dec 2026 (playback-stall fix): this used to be a plain
     * blocking `fun` (`execute()` + `body.string()`), so coroutine
     * cancellation — the only way the 45 s resolve cap in
     * [InnerTubeSearchRepository] can fire — could never interrupt
     * a stuck read, and an abandoned resolve (tap / skip / retry)
     * kept downloading its ~700 KB response in the background.
     * It is now a cancellable suspend: the call runs via
     * [Call.enqueue] and cancelling the coroutine cancels the
     * socket call, so `withTimeout` actually bounds the resolve
     * and a superseded resolve dies instead of becoming a zombie.
     */
    private suspend fun postRaw(
        endpoint: String,
        body: JSONObject,
        config: ClientConfig,
        extraHeaders: Map<String, String> = emptyMap(),
        /** False for signed-in calls: no guest visitor id rides with a session (2 Dec 2026). */
        sendVisitorId: Boolean = true,
    ): String = suspendCancellableCoroutine { cont ->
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
            .apply { if (sendVisitorId) visitorData?.let { header("X-Goog-Visitor-Id", it) } }
            // Integrations hub: the account cookie, when the user
            // signed in (Account screen). Sent only to YouTube, and
            // only while [authCookie] is set.
            .apply { authCookie?.takeIf { it.isNotBlank() }?.let { header("Cookie", it) } }
            .apply { extraHeaders.forEach { (k, v) -> header(k, v) } }
            .post(body.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()
        val call = okHttp.newCall(request)
        if (endpoint == "player") {
            call.timeout().timeout(PER_ATTEMPT_TIMEOUT_MS, TimeUnit.MILLISECONDS)
        }
        cont.invokeOnCancellation { call.cancel() }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (cont.isActive) cont.resumeWith(Result.failure(e))
            }

            override fun onResponse(call: Call, response: Response) {
                try {
                    response.use {
                        lastProtocolValue = response.protocol.toString()
                        val text = response.body?.string().orEmpty()
                        if (!response.isSuccessful) {
                            if (cont.isActive) {
                                cont.resumeWith(
                                    Result.failure(
                                        IOException("InnerTube $endpoint failed: HTTP ${response.code}"),
                                    ),
                                )
                            }
                        } else if (cont.isActive) {
                            cont.resumeWith(Result.success(text))
                        }
                    }
                } catch (e: Throwable) {
                    // Never leave the coroutine hanging: any failure
                    // reading the body is a failed attempt.
                    if (cont.isActive) cont.resumeWith(Result.failure(e))
                }
            }
        })
    }

    // Response parsing lives in InnerTubeParsers (Slice F) so it
    // can be unit-tested on the JVM against fixtures; the client
    // only does networking and the /player fallback chain.
}
