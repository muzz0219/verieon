package com.mozammil.verieon.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mozammil.verieon.BuildConfig
import com.mozammil.verieon.data.integrations.AccountRepository
import com.mozammil.verieon.data.integrations.SpotifyImportResult
import com.mozammil.verieon.data.integrations.SpotifyPlaylist
import com.mozammil.verieon.data.integrations.YtmSyncResult
import com.mozammil.verieon.data.local.PreferencesStore
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Account screen state (Integrations hub, 1 Dec 2026).
 *
 * One plain state object for the whole screen; every action goes
 * through [AccountRepository] and reports a real result back as a
 * one-line status message. Nothing here guesses a connected state
 * — the flows below come straight from stored tokens/session keys.
 */
data class AccountUiState(
    // YouTube Music
    val ytmConnected: Boolean = false,
    val ytmCookieEncrypted: Boolean = true,
    val ytmLastSyncAt: Long = 0L,
    val ytmSyncLiked: Boolean = true,
    val ytmSyncPlaylists: Boolean = true,
    val ytmUseLoginForBrowse: Boolean = false,
    // Spotify
    val spotifyClientId: String = "",
    /** Verieon's own app ID is baked into the build: no user setup. */
    val spotifyClientIdBakedIn: Boolean = false,
    val spotifyConnected: Boolean = false,
    val spotifyName: String? = null,
    val spotifyAvatar: String? = null,
    val recommendationSource: String = "youtube",
    val spotifyPlaylists: List<SpotifyPlaylist> = emptyList(),
    val spotifyPlaylistsLoaded: Boolean = false,
    // Last.fm
    val lastFmConfigured: Boolean = false,
    val lastFmConnected: Boolean = false,
    val lastFmUsername: String? = null,
    val lastFmScrobble: Boolean = true,
    val lastFmNowPlaying: Boolean = true,
    val lastFmSendLikes: Boolean = false,
    // Transient
    val busy: Boolean = false,
    val statusMessage: String? = null,
    val spotifyAuthUrl: String? = null,
)

@HiltViewModel
class AccountViewModel @Inject constructor(
    private val accountRepository: AccountRepository,
    private val preferencesStore: PreferencesStore,
) : ViewModel() {

    private val _state = MutableStateFlow(AccountUiState())
    val state: StateFlow<AccountUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            combine(
                preferencesStore.ytmCookie,
                preferencesStore.ytmLastSyncAt,
                preferencesStore.ytmSyncLiked,
                preferencesStore.ytmSyncPlaylists,
                preferencesStore.ytmUseLoginForBrowse,
                preferencesStore.spotifyClientId,
                preferencesStore.spotifyAccessToken,
                preferencesStore.spotifyAccountName,
                preferencesStore.spotifyAccountAvatar,
                preferencesStore.recommendationSource,
                preferencesStore.lastFmSession,
                preferencesStore.lastFmUsername,
                preferencesStore.lastFmScrobble,
                preferencesStore.lastFmNowPlaying,
                preferencesStore.lastFmSendLikes,
                flowOf(preferencesStore.ytmCookieEncrypted),
            ) { values ->
                @Suppress("UNCHECKED_CAST")
                val ytmCookie = values[0] as String?
                val ytmLastSyncAt = values[1] as Long
                val ytmSyncLiked = values[2] as Boolean
                val ytmSyncPlaylists = values[3] as Boolean
                val ytmUseLoginForBrowse = values[4] as Boolean
                val spotifyClientId = values[5] as String
                val spotifyAccessToken = values[6] as String?
                val spotifyName = values[7] as String?
                val spotifyAvatar = values[8] as String?
                val recommendationSource = values[9] as String
                val lastFmSession = values[10] as String?
                val lastFmUsername = values[11] as String?
                val lastFmScrobble = values[12] as Boolean
                val lastFmNowPlaying = values[13] as Boolean
                val lastFmSendLikes = values[14] as Boolean
                val ytmCookieEncrypted = values[15] as Boolean
                _state.value.copy(
                    ytmConnected = ytmCookie != null,
                    ytmCookieEncrypted = ytmCookieEncrypted,
                    ytmLastSyncAt = ytmLastSyncAt,
                    ytmSyncLiked = ytmSyncLiked,
                    ytmSyncPlaylists = ytmSyncPlaylists,
                    ytmUseLoginForBrowse = ytmUseLoginForBrowse,
                    spotifyClientId = spotifyClientId,
                    spotifyClientIdBakedIn =
                        BuildConfig.SPOTIFY_CLIENT_ID.isNotBlank(),
                    spotifyConnected = spotifyAccessToken != null,
                    spotifyName = spotifyName,
                    spotifyAvatar = spotifyAvatar,
                    recommendationSource = recommendationSource,
                    lastFmConfigured = accountRepository.isLastFmConfigured,
                    lastFmConnected = lastFmSession != null,
                    lastFmUsername = lastFmUsername,
                    lastFmScrobble = lastFmScrobble,
                    lastFmNowPlaying = lastFmNowPlaying,
                    lastFmSendLikes = lastFmSendLikes,
                )
            }.collect { newState ->
                // Keep transient fields (status, auth URL, playlists)
                // across preference updates.
                val current = _state.value
                _state.value = newState.copy(
                    busy = current.busy,
                    statusMessage = current.statusMessage,
                    spotifyAuthUrl = current.spotifyAuthUrl,
                    spotifyPlaylists = current.spotifyPlaylists,
                    spotifyPlaylistsLoaded = current.spotifyPlaylistsLoaded,
                )
            }
        }
    }

    fun clearStatus() {
        _state.value = _state.value.copy(statusMessage = null)
    }

    fun dismissSpotifyAuth() {
        _state.value = _state.value.copy(spotifyAuthUrl = null)
    }

    // --- YouTube Music -------------------------------------------------

    fun connectYtm(cookie: String) {
        viewModelScope.launch {
            _state.value = _state.value.copy(busy = true, statusMessage = null)
            val result = accountRepository.verifyAndSaveYtmCookie(cookie)
            _state.value = _state.value.copy(
                busy = false,
                statusMessage = if (result is AccountRepository.YtmVerifyResult.Verified) {
                    "YouTube Music connected — liked songs and playlists can now sync."
                } else {
                    "Could not verify that cookie. It may be expired — copy a fresh one from your browser and try again."
                },
            )
        }
    }

    fun signOutYtm() {
        viewModelScope.launch {
            accountRepository.signOutYouTubeMusic()
            _state.value = _state.value.copy(
                statusMessage = "Signed out of YouTube Music. Your local library is unchanged.",
            )
        }
    }

    fun syncYtm() {
        viewModelScope.launch {
            _state.value = _state.value.copy(busy = true, statusMessage = null)
            val result: YtmSyncResult = accountRepository.syncYouTubeMusic()
            _state.value = _state.value.copy(
                busy = false,
                statusMessage = result.toMessage(),
            )
        }
    }

    private fun YtmSyncResult.toMessage(): String {
        error?.let { return it }
        val parts = mutableListOf<String>()
        if (likedTotal > 0) {
            parts += "$likedAdded of $likedTotal liked songs added" +
                if (likedPages > 0) " ($likedPages pages)" else ""
        }
        if (playlistsCreated > 0 || playlistsUpdated > 0) {
            parts += "$playlistsCreated playlists created, $playlistsUpdated updated ($playlistTracksAdded songs)"
        }
        if (failedPlaylists > 0) parts += "$failedPlaylists playlists could not be read"
        if (parts.isEmpty()) return "Sync finished — everything was already up to date."
        return "Sync finished: " + parts.joinToString("; ") + "."
    }

    fun setYtmSyncLiked(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setYtmSyncLiked(enabled) }
    }

    fun setYtmSyncPlaylists(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setYtmSyncPlaylists(enabled) }
    }

    fun setYtmUseLoginForBrowse(enabled: Boolean) {
        viewModelScope.launch {
            preferencesStore.setYtmUseLoginForBrowse(enabled)
            accountRepository.applyYtmSession()
        }
    }

    // --- Spotify ---------------------------------------------------------

    fun setSpotifyClientId(clientId: String) {
        viewModelScope.launch { preferencesStore.setSpotifyClientId(clientId) }
    }

    fun beginSpotifyConnect() {
        viewModelScope.launch {
            val url = accountRepository.beginSpotifyConnect()
            _state.value = _state.value.copy(
                spotifyAuthUrl = url,
                statusMessage = if (url == null) {
                    "Save a Spotify Client ID first — see the setup steps below."
                } else {
                    null
                },
            )
        }
    }

    fun completeSpotifyConnect(code: String, state: String) {
        viewModelScope.launch {
            _state.value = _state.value.copy(spotifyAuthUrl = null, busy = true)
            val ok = accountRepository.completeSpotifyConnect(code, state)
            _state.value = _state.value.copy(
                busy = false,
                statusMessage = if (ok) {
                    "Spotify connected."
                } else {
                    "Spotify sign-in failed — please try connecting again."
                },
            )
            if (ok) loadSpotifyPlaylists()
        }
    }

    fun spotifyAuthFailed(message: String) {
        _state.value = _state.value.copy(
            spotifyAuthUrl = null,
            statusMessage = message,
        )
    }

    fun loadSpotifyPlaylists() {
        viewModelScope.launch {
            val playlists = accountRepository.spotifyPlaylists()
            _state.value = _state.value.copy(
                spotifyPlaylists = playlists,
                spotifyPlaylistsLoaded = true,
            )
        }
    }

    fun importSpotifyPlaylist(playlist: SpotifyPlaylist) {
        viewModelScope.launch {
            _state.value = _state.value.copy(busy = true, statusMessage = null)
            val result: SpotifyImportResult =
                accountRepository.importSpotifyPlaylist(playlist.id, playlist.name)
            _state.value = _state.value.copy(
                busy = false,
                statusMessage = result.toMessage(),
            )
        }
    }

    fun importSpotifyTopTracks() {
        viewModelScope.launch {
            _state.value = _state.value.copy(busy = true, statusMessage = null)
            val result: SpotifyImportResult =
                accountRepository.importSpotifyTopTracks()
            _state.value = _state.value.copy(
                busy = false,
                statusMessage = result.toMessage(),
            )
        }
    }

    private fun SpotifyImportResult.toMessage(): String {
        error?.let { return it }
        val extra = if (unmatched > 0) " ($unmatched could not be matched on YouTube Music)" else ""
        return "Imported \"$playlistName\": $matched songs added$extra."
    }

    fun disconnectSpotify() {
        viewModelScope.launch {
            accountRepository.disconnectSpotify()
            _state.value = _state.value.copy(
                spotifyPlaylists = emptyList(),
                spotifyPlaylistsLoaded = false,
                statusMessage = "Spotify disconnected.",
            )
        }
    }

    fun setRecommendationSource(source: String) {
        viewModelScope.launch { preferencesStore.setRecommendationSource(source) }
    }

    // --- Last.fm -----------------------------------------------------------

    fun loginLastFm(username: String, password: String) {
        viewModelScope.launch {
            _state.value = _state.value.copy(busy = true, statusMessage = null)
            val ok = accountRepository.loginLastFm(username, password)
            _state.value = _state.value.copy(
                busy = false,
                statusMessage = if (ok) {
                    "Last.fm connected — scrobbling is on."
                } else {
                    "Last.fm login failed — check the username and password and try again."
                },
            )
        }
    }

    fun logoutLastFm() {
        viewModelScope.launch {
            accountRepository.logoutLastFm()
            _state.value = _state.value.copy(statusMessage = "Last.fm disconnected.")
        }
    }

    fun setLastFmScrobble(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setLastFmScrobble(enabled) }
    }

    fun setLastFmNowPlaying(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setLastFmNowPlaying(enabled) }
    }

    fun setLastFmSendLikes(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setLastFmSendLikes(enabled) }
    }
}
