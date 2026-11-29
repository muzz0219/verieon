package com.mozammil.octave.ui.playlist

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mozammil.octave.data.repository.DownloadsRepository
import com.mozammil.octave.data.repository.LibraryRepository
import com.mozammil.octave.domain.player.PlayerManager
import com.mozammil.octave.model.Playlist
import com.mozammil.octave.model.Track
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Playlist detail (Slice 2.2, ARCHITECTURE.md §5/§6.2): real data from
 * [LibraryRepository] — liked songs, history, the user's playlists,
 * and one user playlist's tracks, with play-all, rename and delete.
 *
 * Special ids used by the Library sections: `liked`, `playlists`,
 * `history`. A numeric id is a user playlist (its Room row id). Any
 * other id is a YouTube Music playlist browseId (`VL…`) opened from
 * a Home shelf — those land in Slice 2.6. Downloads has its own
 * screen since Slice 2.3 (the `downloads` id no longer routes here).
 */
@HiltViewModel
class PlaylistViewModel @Inject constructor(
    private val libraryRepository: LibraryRepository,
    private val playerManager: PlayerManager,
    private val downloadsRepository: DownloadsRepository,
) : ViewModel() {

    val likedSongs: StateFlow<List<Track>> = libraryRepository.likedSongs()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList(),
        )

    val history: StateFlow<List<Track>> = libraryRepository.history()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList(),
        )

    val playlists: StateFlow<List<Playlist>> = libraryRepository.playlists()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList(),
        )

    fun titleFor(playlistId: String): String = when (playlistId) {
        "liked" -> "Liked Songs"
        "playlists" -> "Playlists"
        "downloads" -> "Downloads"
        "history" -> "History"
        else -> "Playlist"
    }

    /** Numeric playlistId → its Room row id, or null for special ids. */
    fun userPlaylistId(playlistId: String): Long? = playlistId.toLongOrNull()

    fun playlist(playlistId: Long): Flow<Playlist?> =
        libraryRepository.playlist(playlistId)

    fun playlistTracks(playlistId: Long): Flow<List<Track>> =
        libraryRepository.playlistTracks(playlistId)

    fun createPlaylist(name: String) {
        viewModelScope.launch {
            runCatching { libraryRepository.createPlaylist(name) }
        }
    }

    fun renamePlaylist(playlistId: Long, name: String) {
        viewModelScope.launch {
            runCatching { libraryRepository.renamePlaylist(playlistId, name) }
        }
    }

    fun deletePlaylist(playlistId: Long) {
        viewModelScope.launch {
            runCatching { libraryRepository.deletePlaylist(playlistId) }
        }
    }

    fun removeFromPlaylist(playlistId: Long, videoId: String) {
        viewModelScope.launch {
            runCatching { libraryRepository.removeFromPlaylist(playlistId, videoId) }
        }
    }

    fun playTrack(track: Track) = playerManager.playTrack(track)

    fun playAll(tracks: List<Track>) = playerManager.playQueue(tracks, 0)

    /** Slice 2.3 (D1): one-tap download of the whole playlist. */
    fun downloadAll(tracks: List<Track>) {
        viewModelScope.launch {
            runCatching { downloadsRepository.downloadAll(tracks) }
        }
    }
}
