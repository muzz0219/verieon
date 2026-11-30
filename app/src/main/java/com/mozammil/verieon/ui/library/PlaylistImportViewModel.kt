package com.mozammil.verieon.ui.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mozammil.verieon.data.backend.BackendTrack
import com.mozammil.verieon.data.backend.VerieonBackend
import com.mozammil.verieon.data.repository.LibraryRepository
import com.mozammil.verieon.data.repository.MusicRepository
import com.mozammil.verieon.model.PlaylistDetail
import com.mozammil.verieon.model.Track
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Playlist import (Library rebuild, 30 Nov 2026; extended for the
 * integrations track the same day): paste a playlist URL → import
 * it for real. Three sources, all honest about what they can do:
 *
 * - YouTube Music playlist links import for real (InnerTube
 *   `browsePlaylist` → saved as a Verieon playlist, title +
 *   tracks, duplicates removed).
 * - Verieon share codes/links (`verieon://playlist/<CODE>` or a
 *   bare 8-letter code) import for real — the shared playlist is
 *   fetched from the backend and saved the same way. Anyone with
 *   the link can view the playlist, like an unlisted link.
 * - Spotify links cannot be imported directly — there is no Spotify
 *   API integration — so the screen says so and asks for a YouTube
 *   Music link or a Verieon share code instead. No fake import.
 */
@HiltViewModel
class PlaylistImportViewModel @Inject constructor(
    private val musicRepository: MusicRepository,
    private val libraryRepository: LibraryRepository,
    private val backend: VerieonBackend,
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
        // Verieon share code/link first — a bare 8-letter code is
        // never a YouTube id, so there is no ambiguity.
        val verieonCode = extractVerieonPlaylistCode(trimmed)
        if (verieonCode != null) {
            importVerieonPlaylist(verieonCode)
            return
        }
        if (isSpotifyLink(trimmed)) {
            _state.value = ImportState.Failed(
                "Spotify links can't be imported directly — Verieon " +
                    "has no Spotify integration. Paste a YouTube " +
                    "Music playlist link instead (music.youtube.com/" +
                    "playlist?list=…), or a Verieon share code.",
            )
            return
        }
        val browseId = extractYoutubePlaylistId(trimmed)
        if (browseId == null) {
            _state.value = ImportState.Failed(
                "That link has no playlist in it — paste a YouTube " +
                    "Music playlist link (it contains list=…), or a " +
                    "Verieon share code (8 letters).",
            )
            return
        }
        _state.value = ImportState.Loading
        viewModelScope.launch {
            musicRepository.browsePlaylist(browseId)
                .onSuccess { detail ->
                    runCatching {
                        val tracks = detail.tracks.distinctBy { it.videoId }
                        val id = libraryRepository.createPlaylist(detail.title)
                        if (tracks.isNotEmpty()) {
                            libraryRepository.addTracksToPlaylist(id, tracks)
                        }
                        _state.value = ImportState.Loaded(
                            detail.copy(tracks = tracks),
                            id,
                        )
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

    /** Fetches a Verieon shared playlist and saves it locally. */
    private fun importVerieonPlaylist(code: String) {
        _state.value = ImportState.Loading
        viewModelScope.launch {
            runCatching { backend.getSharedPlaylist(code) }
                .onSuccess { shared ->
                    runCatching {
                        val tracks = shared.tracks
                            .distinctBy { it.videoId }
                            .map { it.toTrack() }
                        val name = shared.name.ifBlank { "Shared playlist" }
                        val id = libraryRepository.createPlaylist(name)
                        if (tracks.isNotEmpty()) {
                            libraryRepository.addTracksToPlaylist(id, tracks)
                        }
                        _state.value = ImportState.Loaded(
                            PlaylistDetail(
                                browseId = "verieon:${shared.code}",
                                title = name,
                                info = "Shared by ${shared.ownerName}",
                                thumbnailUrl = tracks.firstOrNull()?.thumbnailUrl,
                                tracks = tracks,
                            ),
                            id,
                        )
                    }.onFailure {
                        _state.value = ImportState.Failed(
                            "The shared playlist loaded, but saving it failed: " +
                                (it.message ?: "unknown error"),
                        )
                    }
                }
                .onFailure {
                    _state.value = ImportState.Failed(
                        "Could not load that shared playlist — the code " +
                            "may be wrong or the playlist deleted. " +
                            (it.message ?: ""),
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

/**
 * Finds a Verieon shared-playlist code in pasted text: a
 * `verieon://playlist/<CODE>` link, any URL carrying
 * `/playlist/<CODE>`, or a bare 8-character code (A–Z, 2–9 —
 * no look-alike characters). Pure function, unit-tested.
 */
fun extractVerieonPlaylistCode(text: String): String? {
    val trimmed = text.trim()
    if (trimmed.isEmpty()) return null
    Regex("verieon://playlist/([A-Za-z2-9]{8})", RegexOption.IGNORE_CASE)
        .find(trimmed)?.groupValues?.get(1)?.uppercase()
        ?.let { return it }
    Regex("/playlist/([A-Za-z2-9]{8})(?:[/?#]|$)", RegexOption.IGNORE_CASE)
        .find(trimmed)?.groupValues?.get(1)?.uppercase()
        ?.let { return it }
    if (Regex("^[A-Za-z2-9]{8}$").matches(trimmed)) return trimmed.uppercase()
    return null
}

/** A backend track as a playable Verieon track. */
fun BackendTrack.toTrack(): Track = Track(
    videoId = videoId,
    title = title,
    artist = artist,
    album = null,
    durationSeconds = durationMs.takeIf { it > 0 }?.div(1000),
    thumbnailUrl = thumbnailUrl,
    viewCount = null,
)
