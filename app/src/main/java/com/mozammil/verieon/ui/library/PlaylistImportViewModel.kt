package com.mozammil.verieon.ui.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mozammil.verieon.data.repository.LibraryRepository
import com.mozammil.verieon.data.repository.MusicRepository
import com.mozammil.verieon.model.PlaylistDetail
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Playlist import (Library rebuild, 30 Nov 2026): paste a playlist
 * URL → import it for real. A YouTube Music playlist link is
 * resolved through the existing InnerTube `browsePlaylist` (the
 * same call the playlist detail screen uses for `VL…` ids) and
 * saved as a Verieon playlist via [LibraryRepository] — title from
 * the server, tracks added in one call. A Spotify link cannot be
 * imported directly: there is no Spotify API integration, so the
 * screen says so honestly instead of faking an import, and asks
 * for a YouTube Music playlist link. A link with no playlist id,
 * or a playlist the server will not serve, reports the exact
 * failure instead of opening anything.
 */
@HiltViewModel
class PlaylistImportViewModel @Inject constructor(
    private val musicRepository: MusicRepository,
    private val libraryRepository: LibraryRepository,
) : ViewModel() {

    sealed interface ImportState {
        data object Idle : ImportState
        data object Loading : ImportState
        data class Loaded(val detail: PlaylistDetail, val playlistId: Long) : ImportState
        data class Failed(val message: String) : ImportState
    }

    private val _state = MutableStateFlow<ImportState>(ImportState.Idle)
    val state: StateFlow<ImportState> = _state.asStateFlow()

    fun importPlaylist(text: String) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) {
            _state.value = ImportState.Failed(
                "Paste a playlist link first.",
            )
            return
        }
        if (isSpotifyLink(trimmed)) {
            _state.value = ImportState.Failed(
                "Spotify links can't be imported directly — Verieon " +
                    "has no Spotify integration. Paste a YouTube " +
                    "Music playlist link instead (music.youtube.com/" +
                    "playlist?list=…).",
            )
            return
        }
        val browseId = extractYoutubePlaylistId(trimmed)
        if (browseId == null) {
            _state.value = ImportState.Failed(
                "That link has no playlist in it — paste a playlist " +
                    "link (it contains list=…).",
            )
            return
        }
        _state.value = ImportState.Loading
        viewModelScope.launch {
            musicRepository.browsePlaylist(browseId)
                .onSuccess { detail ->
                    runCatching {
                        val id = libraryRepository.createPlaylist(detail.title)
                        if (detail.tracks.isNotEmpty()) {
                            libraryRepository.addTracksToPlaylist(id, detail.tracks)
                        }
                        _state.value = ImportState.Loaded(detail, id)
                    }.onFailure {
                        _state.value = ImportState.Failed(
                            "The playlist loaded, but saving it failed: " +
                                (it.message ?: "unknown error"),
                        )
                    }
                }
                .onFailure {
                    _state.value = ImportState.Failed(
                        "Could not load that playlist: " +
                            (it.message ?: "unknown error"),
                    )
                }
        }
    }

    fun reset() {
        _state.value = ImportState.Idle
    }

    private fun isSpotifyLink(text: String): Boolean {
        val lower = text.lowercase()
        return "spotify.com" in lower || "open.spotify" in lower
    }
}
