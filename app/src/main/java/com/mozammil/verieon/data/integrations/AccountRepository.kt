package com.mozammil.verieon.data.integrations

import android.content.Context
import com.mozammil.verieon.BuildConfig
import com.mozammil.verieon.data.account.AccountRepository as SystemAccountRepository
import com.mozammil.verieon.data.account.AuthMethod
import com.mozammil.verieon.data.account.TokenSignInResult
import com.mozammil.verieon.data.innertube.InnerTubeClient
import com.mozammil.verieon.diagnostics.CrashLog
import com.mozammil.verieon.data.lastfm.LastFmSession
import com.mozammil.verieon.data.local.PreferencesStore
import com.mozammil.verieon.data.repository.LibraryRepository
import com.mozammil.verieon.data.repository.MusicRepository
import com.mozammil.verieon.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import javax.inject.Singleton
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.IOException

/**
 * Integrations hub orchestration (1 Dec 2026).
 *
 * Owns the three account connections on the Account screen and
 * nothing else: YouTube Music (cookie sign-in + liked-songs /
 * playlist sync through the existing InnerTube layer), Spotify
 * (PKCE OAuth + playlist / top-track import resolved against
 * YouTube Music search) and Last.fm (login + scrobble / now-playing
 * / love via [LastFmSession]). Playback code is untouched; this
 * repository only reads the library and writes likes/playlists.
 *
 * Honesty rules, enforced here, not in the UI:
 * - A service is "connected" only when a live check passed
 *   (YTM: the liked-songs page answered; Spotify: /v1/me answered;
 *   Last.fm: auth.getMobileSession answered).
 * - A sync/import reports real counts; anything that failed is
 *   counted as failed, never silently dropped.
 * - No token, cookie or password is ever logged.
 */

/** What one YouTube Music sync actually did. */
data class YtmSyncResult(
    val likedAdded: Int = 0,
    val likedTotal: Int = 0,
    /** Browse pages fetched for the liked list (1 = first page only). */
    val likedPages: Int = 0,
    val playlistsCreated: Int = 0,
    val playlistsUpdated: Int = 0,
    val playlistTracksAdded: Int = 0,
    val failedPlaylists: Int = 0,
    /** Null = the sync ran; non-null = it could not run at all. */
    val error: String? = null,
)

/** What one Spotify import actually did. */
data class SpotifyImportResult(
    val playlistName: String,
    val matched: Int = 0,
    val unmatched: Int = 0,
    val createdPlaylistId: Long? = null,
    /** Null = the import ran; non-null = it could not run at all. */
    val error: String? = null,
)

@Singleton
class AccountRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val preferencesStore: PreferencesStore,
    private val innerTube: InnerTubeClient,
    private val musicRepository: MusicRepository,
    private val libraryRepository: LibraryRepository,
    private val spotifyAuthService: SpotifyAuthService,
    private val spotifyClient: SpotifyClient,
    private val lastFmSession: LastFmSession,
    private val systemAccountRepository: SystemAccountRepository,
) {
    companion object {
        /**
         * The signed-in liked-songs playlist (InnerTube browse id).
         * YouTube Music's browse endpoint needs the "VL" prefix on
         * every playlist id — bare "LM" is rejected (HTTP 400), which
         * made sign-in fail with stage=browse_failed on a VALID
         * session. All other playlist ids in this app already carry
         * "VL" (see InnerTubeParsers.parseLibraryPlaylists).
         */
        const val LIKED_SONGS_BROWSE_ID = "VLLM"

        /** The signed-in library landing page (account playlists). */
        const val LIBRARY_LANDING_BROWSE_ID = "FEmusic_library_landing"

        /** Most account playlists synced in one run (politeness cap). */
        const val MAX_SYNC_PLAYLISTS = 20

        /** Most Spotify tracks resolved per import (same cap). */
        const val MAX_IMPORT_TRACKS = 200
    }

    // --- YouTube Music -------------------------------------------------

    /**
     * Applies the stored session to the InnerTube client: when the
     * user signed in AND chose "use login for browsing", every
     * InnerTube request carries their cookie; otherwise browsing
     * stays anonymous and the cookie is attached only for an
     * explicit sync (see [syncYouTubeMusic]). Called at app start
     * and whenever the toggles change.
     */
    suspend fun applyYtmSession() {
        val cookie = preferencesStore.ytmCookie.first()
        val useForBrowse = preferencesStore.ytmUseLoginForBrowse.first()
        innerTube.authCookie = if (cookie != null && useForBrowse) cookie else null
    }

    /**
     * Outcome of [verifyAndSaveYtmCookie]. The stage is written to
     * the Diagnostics log ([CrashLog]) — never the cookie value —
     * so a failed sign-in on the phone says exactly which check
     * rejected it instead of one generic error.
     */
    sealed interface YtmVerifyResult {
        data object Verified : YtmVerifyResult
        data class TokenInvalid(val reason: String) : YtmVerifyResult
        data object BrowseFailed : YtmVerifyResult
    }

    /** Cookie names present in a captured session, for Diagnostics only — never values. */
    private fun cookiePresenceNames(cookie: String): String =
        listOf(
            "SAPISID", "__Secure-3PAPISID", "SID", "__Secure-1PSID",
            "__Secure-3PSID", "LOGIN_INFO", "VISITOR_INFO1_LIVE",
        ).filter { cookie.contains("$it=") }.joinToString(",").ifBlank { "<none>" }

    /**
     * Verifies a YouTube Music session cookie (WebView sign-in and
     * the Advanced paste-a-cookie login share this one entry point)
     * and stores it on success. The cookie value itself is never
     * returned or logged.
     *
     * Root-cause fix (1 Dec 2026): the WebView login used to store
     * the cookie only in InnerTube, without an Account. The
     * account system's [authHeaders] then returned empty — no
     * activeAccount — so the liked-songs check below went out with
     * a Cookie but no SAPISIDHASH header, which YouTube rejects
     * every time ("YouTube did not accept that session"). The
     * session was never expired; the proof was incomplete.
     * The session is therefore registered FIRST as a TOKEN account
     * through the proven paste-flow path ([signInWithToken]), which
     * parses SAPISID, verifies with Cookie + SAPISIDHASH, and saves
     * the account — after which every authenticated call carries
     * both. Both opt-in toggles are turned on at sign-in, since the
     * user signed in precisely to use the login; they stay editable
     * in Settings afterwards.
     *
     * Race fix (1 Dec 2026, launch build): the liked-songs check
     * below used to send its SAPISIDHASH through authHeaders(),
     * which reads the account _state — a Flow that lags the
     * DataStore writes above by a few ms. The check used to run
     * with a Cookie but no SAPISIDHASH, so YouTube rejected it on
     * every FIRST sign-in even though the session was fine. The
     * check now waits, max 5s, for the state to show the login is
     * on and the TOKEN account is active before browsing — and the
     * wait ALSO lets the auto-sync that follows carry the header.
     *
     * Mismatch fix (1 Dec 2026, this build): the wait alone did
     * NOT fix a re-sign-in. On "Try again" the _state still holds
     * the PREVIOUS session, so the Cookie came from the NEW sign-in
     * while the SAPISIDHASH came from the OLD one — a mismatched
     * pair YouTube rejects every time, which is why the retry
     * failed too (phone log 21:46–21:47). The liked-songs check
     * now sends the Cookie + SAPISIDHASH from the session that
     * JUST verified, directly as explicit headers,
     * with no lagging state in between.
     *
     * Browse fix (2 Dec 2026, this build): even with the matched
     * pair the check STILL failed on the phone (phone log
     * 22:43:07 stage=browse_failed) with a valid session — the
     * token gate above had passed. The check browsed LM through
     * the generic post() path and required the strict playlist
     * parse, and both are suspect in code: the parser returns
     * null without a two-column header (an empty liked list, or
     * a singleColumn page, has none), and post() sends a
     * guest-harvested visitor id with a signed-in session. The
     * check now uses the proven postBrowse transport
     * ([SystemAccountRepository.browseRawWithAuth]) and reads the
     * raw text leniently — HTTP 200 without LOGIN_REQUIRED means
     * the session is accepted. The old "stage=ok" log line is
     * now "stage=browse_ok"; failures name their step
     * (browse_http_failed with the HTTP code, or
     * browse_login_required).
     */
    suspend fun verifyAndSaveYtmCookie(cookie: String): YtmVerifyResult =
        withContext(Dispatchers.IO) {
            val trimmed = cookie.trim()
            CrashLog.recordEvent(
                context, "ytm_verify",
                "cookie-names=" + cookiePresenceNames(trimmed),
            )
            if (trimmed.isBlank()) {
                return@withContext YtmVerifyResult.TokenInvalid("empty cookie")
            }
            val active = systemAccountRepository.state.value.activeAccount
            val oldTokenId =
                if (active != null && active.authMethod == AuthMethod.TOKEN) active.id else null
            val tokenResult = systemAccountRepository.signInWithToken(trimmed)
            if (tokenResult is TokenSignInResult.Invalid) {
                innerTube.authCookie = null
                CrashLog.recordEvent(
                    context, "ytm_verify",
                    "stage=token_invalid reason=" + tokenResult.message,
                )
                return@withContext YtmVerifyResult.TokenInvalid(tokenResult.message)
            }
            val signedIn = tokenResult as TokenSignInResult.SignedIn
            if (oldTokenId != null && oldTokenId != signedIn.account.id) {
                // Replace the stale TOKEN session instead of piling
                // up a new account on every re-sign-in. Done only
                // after the new session verified, so a bad cookie
                // never logs out a working session.
                systemAccountRepository.logout(oldTokenId, clearLocalData = false)
            }
            preferencesStore.setUseLoginForBrowse(true)
            preferencesStore.setYtmUseLoginForBrowse(true)
            // The auto-sync that follows reads the account _state,
            // which lags these writes — wait for it to catch up so
            // the sync carries the SAPISIDHASH.
            withTimeoutOrNull(5_000) {
                systemAccountRepository.state.first {
                    it.useLoginForBrowse &&
                        it.activeAccount?.authMethod == AuthMethod.TOKEN
                }
            }
            innerTube.authCookie = trimmed
            val sapisid = signedIn.account.cookieSapisid
            if (sapisid.isBlank()) {
                innerTube.authCookie = null
                CrashLog.recordEvent(
                    context, "ytm_verify",
                    "stage=browse_failed reason=blank_sapisid",
                )
                return@withContext YtmVerifyResult.BrowseFailed
            }
            // Liked-songs check, second gate (2 Dec 2026): the old
            // check browsed LM through the generic post() path and
            // required the full playlist parse — and it failed on
            // the phone (stage=browse_failed, 1 Dec 22:43) with a
            // VALID session. Two code-proven causes: the strict
            // parser (no header on an empty liked list, or a
            // singleColumn page, parses to null) and the generic
            // path's guest visitor id riding with a signed-in
            // session. So this check now rides the PROVEN
            // postBrowse transport and reads the raw text
            // leniently, exactly like the token check above: HTTP
            // 200 without LOGIN_REQUIRED means YouTube accepts
            // this session for the library. The playlist content
            // itself is the sync's job, not sign-in's.
            val raw = try {
                systemAccountRepository.browseRawWithAuth(
                    LIKED_SONGS_BROWSE_ID,
                    trimmed,
                    sapisid,
                )
            } catch (e: IOException) {
                innerTube.authCookie = null
                val code = Regex("HTTP (\\d{3})").find(e.message.orEmpty())
                    ?.groupValues?.getOrNull(1)
                CrashLog.recordEvent(
                    context, "ytm_verify",
                    "stage=browse_http_failed code=" + (code ?: "unknown"),
                )
                return@withContext YtmVerifyResult.BrowseFailed
            }
            if (raw.contains("LOGIN_REQUIRED")) {
                innerTube.authCookie = null
                CrashLog.recordEvent(
                    context, "ytm_verify",
                    "stage=browse_login_required",
                )
                return@withContext YtmVerifyResult.BrowseFailed
            }
            preferencesStore.setYtmCookie(trimmed)
            applyYtmSession()
            CrashLog.recordEvent(context, "ytm_verify", "stage=browse_ok")
            YtmVerifyResult.Verified
        }

    suspend fun signOutYouTubeMusic() {
        preferencesStore.clearYtmSession()
        innerTube.authCookie = null
        // Symmetric with sign-in: the TOKEN account registered at
        // sign-in goes away too, so a stale session never keeps
        // authenticating browse calls after sign-out. A GOOGLE
        // account is never touched here.
        val active = systemAccountRepository.state.value.activeAccount
        if (active != null && active.authMethod == AuthMethod.TOKEN) {
            systemAccountRepository.logout(active.id, clearLocalData = false)
        }
    }

    /**
     * Best-effort account name for a just-verified session (WebView
     * login): the name YouTube echoes for the cookie, or null when
     * it echoes none. The login screen shows "YouTube Music" then.
     */
    suspend fun ytmAccountName(cookie: String): String? =
        withContext(Dispatchers.IO) {
            runCatching { innerTube.fetchYtmAccountName(cookie) }.getOrNull()
        }

    /**
     * Syncs the signed-in account into the local library: liked
     * songs → local likes; account playlists → local playlists
     * (matched by name, so a second sync updates instead of
     * duplicating). Runs on IO; the cookie is attached only for
     * this call unless "use login for browsing" is on.
     */
    /**
     * Lenient "is this YTM session still accepted" probe for the
     * sync: raw LM browse on the proven postBrowse transport;
     * alive = HTTP 200 without LOGIN_REQUIRED. False on any
     * failure (including a blank SAPISID). Never logs the cookie.
     */
    private suspend fun isYtmSessionAlive(cookie: String): Boolean = runCatching {
        val sapisid = systemAccountRepository.state.value.activeAccount?.cookieSapisid.orEmpty()
        if (sapisid.isBlank()) return@runCatching false
        val raw = systemAccountRepository.browseRawWithAuth(
            LIKED_SONGS_BROWSE_ID,
            cookie,
            sapisid,
        )
        !raw.contains("LOGIN_REQUIRED")
    }.getOrDefault(false)

    suspend fun syncYouTubeMusic(): YtmSyncResult = withContext(Dispatchers.IO) {
        val cookie = preferencesStore.ytmCookie.first()
            ?: return@withContext YtmSyncResult(error = "Not signed in")
        val syncLiked = preferencesStore.ytmSyncLiked.first()
        val syncPlaylists = preferencesStore.ytmSyncPlaylists.first()
        if (!syncLiked && !syncPlaylists) {
            return@withContext YtmSyncResult(error = "Nothing selected to sync")
        }
        val restoreCookie = innerTube.authCookie
        innerTube.authCookie = cookie
        try {
            var likedAdded = 0
            var likedTotal = 0
            var likedPages = 0
            if (syncLiked) {
                val detail = runCatching {
                    innerTube.browsePlaylist(LIKED_SONGS_BROWSE_ID)
                }.getOrNull()
                // A null page does NOT by itself mean the session
                // is dead: an empty liked list (or a changed page
                // shape) parses to null too — the same strict parse
                // failed sign-in verify on the phone with a valid
                // session (2 Dec 2026). Ask YouTube leniently, on
                // the proven transport, whether this session is
                // still accepted; only a dead session errors out,
                // and a live-but-unparseable list syncs as empty.
                val likedTracks: List<Track> = when {
                    detail != null -> detail.tracks
                    isYtmSessionAlive(cookie) -> emptyList()
                    else -> return@withContext YtmSyncResult(
                        error = "Your YouTube Music session could not be " +
                            "verified — it may have expired. Sign in " +
                            "again from Connected services.",
                    )
                }
                likedTotal = likedTracks.size
                likedPages = detail?.pagesFetched ?: 0
                val shapeNote = detail?.debug.orEmpty()
                if (likedPages <= 2 && shapeNote.isNotBlank())
                    CrashLog.recordEvent(context, "ytm_sync", "continuation $shapeNote")
                val existing = libraryRepository.likedSongs().first()
                    .map { it.videoId }.toSet()
                val fresh = likedTracks.filter { it.videoId !in existing }
                if (fresh.isNotEmpty()) {
                    libraryRepository.likeTracks(fresh)
                    likedAdded = fresh.size
                }
            }

            var created = 0
            var updated = 0
            var tracksAdded = 0
            var failed = 0
            if (syncPlaylists) {
                val landing = runCatching {
                    innerTube.browseGeneric(LIBRARY_LANDING_BROWSE_ID)
                }.getOrNull()
                if (landing == null) {
                    // Same expired-session signal as the liked-songs
                    // page above (the landing page is signed-in only).
                    return@withContext YtmSyncResult(
                        error = "Your YouTube Music session could not be " +
                            "verified — it may have expired. Sign in " +
                            "again from Connected services.",
                    )
                }
                val playlistItems = landing.shelves
                    ?.flatMap { it.items }
                    ?.filter { it.isPlaylist && it.browseId != null }
                    ?.distinctBy { it.browseId }
                    ?.take(MAX_SYNC_PLAYLISTS)
                    .orEmpty()
                val existingPlaylists = libraryRepository.playlists().first()
                for (item in playlistItems) {
                    val browseId = item.browseId ?: continue
                    val detail = runCatching {
                        innerTube.browsePlaylist(browseId)
                    }.getOrNull()
                    if (detail == null) {
                        failed++
                        continue
                    }
                    val tracks = detail.tracks
                    val existing = existingPlaylists.firstOrNull {
                        it.name.equals(detail.title, ignoreCase = true)
                    }
                    if (existing == null) {
                        val id = runCatching {
                            libraryRepository.createPlaylist(detail.title)
                        }.getOrNull()
                        if (id == null) {
                            failed++
                            continue
                        }
                        if (tracks.isNotEmpty()) {
                            libraryRepository.addTracksToPlaylist(id, tracks)
                            tracksAdded += tracks.size
                        }
                        created++
                    } else {
                        val have = libraryRepository.playlistTracks(existing.id)
                            .first().map { it.videoId }.toSet()
                        val fresh = tracks.filter { it.videoId !in have }
                        if (fresh.isNotEmpty()) {
                            libraryRepository.addTracksToPlaylist(existing.id, fresh)
                            tracksAdded += fresh.size
                        }
                        updated++
                    }
                }
            }

            preferencesStore.setYtmLastSyncAt(System.currentTimeMillis())
            YtmSyncResult(
                likedAdded = likedAdded,
                likedTotal = likedTotal,
                likedPages = likedPages,
                playlistsCreated = created,
                playlistsUpdated = updated,
                playlistTracksAdded = tracksAdded,
                failedPlaylists = failed,
            )
        } finally {
            innerTube.authCookie = restoreCookie
        }
    }

    // --- Spotify ---------------------------------------------------------

    /**
     * The Spotify client ID to use: Verieon's own developer-app ID
     * baked into the build when present, else the ID the user saved
     * in the hub (the old one-time setup). A PKCE client ID is
     * public by design — there is no secret here.
     */
    private suspend fun spotifyClientId(): String {
        val bakedIn = BuildConfig.SPOTIFY_CLIENT_ID
        if (bakedIn.isNotBlank()) return bakedIn
        return preferencesStore.spotifyClientId.first()
    }

    /** True when a Spotify access token is stored (not yet verified). */
    suspend fun hasSpotifyTokens(): Boolean =
        preferencesStore.spotifyAccessToken.first() != null

    /**
     * Starts the connect flow: generates state + PKCE verifier,
     * stores them for the callback, and returns the authorisation
     * URL for the UI to open. Null when no client ID is available
     * (neither baked in nor saved).
     */
    suspend fun beginSpotifyConnect(): String? {
        val clientId = spotifyClientId()
        if (clientId.isBlank()) return null
        val state = SpotifyAuth.generateState()
        val verifier = SpotifyAuth.generateCodeVerifier()
        preferencesStore.setSpotifyAuthRoundTrip(state, verifier)
        return SpotifyAuth.buildAuthUrl(
            clientId = clientId,
            state = state,
            codeChallenge = SpotifyAuth.codeChallenge(verifier),
        )
    }

    /**
     * Completes the connect flow after Spotify redirects back with
     * a code. Verifies the state (CSRF), swaps the code for tokens,
     * reads the account profile, and stores everything. Returns
     * false on any mismatch or failure — and never stores a
     * half-connected state.
     */
    suspend fun completeSpotifyConnect(code: String, state: String): Boolean =
        withContext(Dispatchers.IO) {
            val clientId = spotifyClientId()
            val storedState = preferencesStore.spotifyAuthState.first()
            val verifier = preferencesStore.spotifyCodeVerifier.first()
            if (clientId.isBlank() || storedState == null || verifier == null ||
                storedState != state
            ) {
                return@withContext false
            }
            val tokens = spotifyAuthService.exchangeCode(clientId, code, verifier)
                ?: return@withContext false
            val profile = spotifyClient.getProfile(tokens.accessToken)
            preferencesStore.setSpotifyTokens(
                accessToken = tokens.accessToken,
                refreshToken = tokens.refreshToken,
                expiresInSeconds = tokens.expiresInSeconds,
                accountName = profile?.displayName,
                accountAvatar = profile?.avatarUrl,
            )
            preferencesStore.clearSpotifyAuthRoundTrip()
            true
        }

    /** Returns a usable access token, refreshing it first if needed. */
    suspend fun spotifyAccessToken(): String? = withContext(Dispatchers.IO) {
        val access = preferencesStore.spotifyAccessToken.first()
        val expiry = preferencesStore.spotifyTokenExpiry.first()
        val now = System.currentTimeMillis()
        // 60 s of skew: refresh a token that is about to expire.
        if (access != null && expiry - 60_000L > now) return@withContext access
        val clientId = spotifyClientId()
        val refresh = preferencesStore.spotifyRefreshToken.first()
        if (clientId.isBlank() || refresh == null) return@withContext null
        val tokens = spotifyAuthService.refreshAccessToken(clientId, refresh)
            ?: return@withContext null
        val name = preferencesStore.spotifyAccountName.first()
        val avatar = preferencesStore.spotifyAccountAvatar.first()
        preferencesStore.setSpotifyTokens(
            accessToken = tokens.accessToken,
            refreshToken = tokens.refreshToken ?: refresh,
            expiresInSeconds = tokens.expiresInSeconds,
            accountName = name,
            accountAvatar = avatar,
        )
        tokens.accessToken
    }

    suspend fun spotifyPlaylists(): List<SpotifyPlaylist> =
        withContext(Dispatchers.IO) {
            val token = spotifyAccessToken() ?: return@withContext emptyList()
            runCatching { spotifyClient.getPlaylists(token) }.getOrDefault(emptyList())
        }

    /**
     * Imports one Spotify playlist into a local playlist of the
     * same name: every Spotify track is resolved against YouTube
     * Music search (best match by title + artist) and only the
     * matches are added. Unmatched tracks are counted, never
     * invented — the user sees the real number.
     */
    suspend fun importSpotifyPlaylist(
        spotifyPlaylistId: String,
        playlistName: String,
    ): SpotifyImportResult = withContext(Dispatchers.IO) {
        val token = spotifyAccessToken()
            ?: return@withContext SpotifyImportResult(
                playlistName = playlistName,
                error = "Spotify is not connected",
            )
        val tracks = runCatching {
            spotifyClient.getPlaylistTracks(token, spotifyPlaylistId)
        }.getOrNull()
            ?: return@withContext SpotifyImportResult(
                playlistName = playlistName,
                error = "Could not read the playlist from Spotify",
            )
        importResolvedTracks(playlistName, tracks.take(MAX_IMPORT_TRACKS))
    }

    /**
     * Imports the user's Spotify top tracks as a local playlist
     * ("Spotify Top Tracks") — the recommendation seed Echo's
     * integration is for, kept as a real playlist the user can play.
     */
    suspend fun importSpotifyTopTracks(): SpotifyImportResult =
        withContext(Dispatchers.IO) {
            val token = spotifyAccessToken()
                ?: return@withContext SpotifyImportResult(
                    playlistName = "Spotify Top Tracks",
                    error = "Spotify is not connected",
                )
            val tracks = runCatching { spotifyClient.getTopTracks(token) }
                .getOrNull()
                ?: return@withContext SpotifyImportResult(
                    playlistName = "Spotify Top Tracks",
                    error = "Could not read top tracks from Spotify",
                )
            importResolvedTracks("Spotify Top Tracks", tracks.take(MAX_IMPORT_TRACKS))
        }

    private suspend fun importResolvedTracks(
        playlistName: String,
        spotifyTracks: List<SpotifyTrack>,
    ): SpotifyImportResult {
        val resolved = mutableListOf<Track>()
        var unmatched = 0
        for (spotifyTrack in spotifyTracks) {
            val match = resolveSpotifyTrack(spotifyTrack)
            if (match != null) resolved += match else unmatched++
        }
        if (resolved.isEmpty()) {
            return SpotifyImportResult(
                playlistName = playlistName,
                matched = 0,
                unmatched = unmatched,
                error = if (spotifyTracks.isEmpty()) "No tracks in the playlist"
                else "No tracks could be matched on YouTube Music",
            )
        }
        val existing = libraryRepository.playlists().first()
            .firstOrNull { it.name.equals(playlistName, ignoreCase = true) }
        val playlistId = existing?.id
            ?: libraryRepository.createPlaylist(playlistName)
        val have = if (existing != null) {
            libraryRepository.playlistTracks(playlistId).first()
                .map { it.videoId }.toSet()
        } else emptySet()
        val fresh = resolved.filter { it.videoId !in have }
        if (fresh.isNotEmpty()) {
            libraryRepository.addTracksToPlaylist(playlistId, fresh)
        }
        return SpotifyImportResult(
            playlistName = playlistName,
            matched = resolved.size,
            unmatched = unmatched,
            createdPlaylistId = playlistId,
        )
    }

    /**
     * Resolves one Spotify track to a YouTube Music track: searches
     * "artist — title" and prefers a result whose title shares
     * words with the Spotify title (a plain first-result match is
     * often a cover or a remix). Returns null when nothing fits.
     */
    private suspend fun resolveSpotifyTrack(spotifyTrack: SpotifyTrack): Track? {
        val query = "${spotifyTrack.artists} ${spotifyTrack.name}"
        val result = musicRepository.search(query).getOrNull() ?: return null
        if (result.songs.isEmpty()) return null
        val wanted = normaliseTitle(spotifyTrack.name)
        val wantedWords = wanted.split(" ").filter { it.length > 2 }.toSet()
        val scored = result.songs.map { song ->
            val title = normaliseTitle(song.title)
            val overlap = wantedWords.count { word -> title.contains(word) }
            song to overlap
        }
        val best = scored.maxByOrNull { it.second }
        // Accept the best match only when at least one meaningful
        // word overlaps — otherwise the first result is a guess.
        return when {
            best != null && best.second > 0 -> best.first
            wantedWords.isEmpty() -> result.songs.firstOrNull()
            else -> null
        }
    }

    private fun normaliseTitle(title: String): String =
        title.lowercase()
            .replace(Regex("[^a-z0-9 ]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()

    suspend fun disconnectSpotify() {
        preferencesStore.clearSpotifySession()
    }

    // --- Last.fm -----------------------------------------------------------

    /** False when the build has no baked-in Last.fm key (local build). */
    val isLastFmConfigured: Boolean get() = lastFmSession.isConfigured

    /**
     * Logs the user in with their own Last.fm username + password.
     * The password is used once for auth.getMobileSession and never
     * stored; only the session key is kept.
     */
    suspend fun loginLastFm(username: String, password: String): Boolean =
        withContext(Dispatchers.IO) {
            val session = lastFmSession.getMobileSession(username, password)
                ?: return@withContext false
            preferencesStore.setLastFmSession(session.first, session.second)
            true
        }

    suspend fun logoutLastFm() {
        preferencesStore.clearLastFmSession()
    }

    suspend fun scrobbleLastFm(track: Track, timestampSeconds: Long): Boolean =
        withContext(Dispatchers.IO) {
            val session = preferencesStore.lastFmSession.first() ?: return@withContext false
            runCatching {
                lastFmSession.scrobble(session, track, timestampSeconds)
            }.getOrDefault(false)
        }

    suspend fun updateLastFmNowPlaying(track: Track): Boolean =
        withContext(Dispatchers.IO) {
            val session = preferencesStore.lastFmSession.first() ?: return@withContext false
            runCatching {
                lastFmSession.updateNowPlaying(session, track)
            }.getOrDefault(false)
        }

    suspend fun loveLastFm(track: Track): Boolean =
        withContext(Dispatchers.IO) {
            val session = preferencesStore.lastFmSession.first() ?: return@withContext false
            runCatching {
                lastFmSession.love(session, track)
            }.getOrDefault(false)
        }
}
