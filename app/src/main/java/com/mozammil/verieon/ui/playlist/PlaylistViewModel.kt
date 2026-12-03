package com.mozammil.verieon.ui.playlist

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mozammil.verieon.data.repository.DownloadsRepository
import com.mozammil.verieon.data.repository.LibraryRepository
import com.mozammil.verieon.data.repository.MusicRepository
import com.mozammil.verieon.domain.player.PlayerManager
import com.mozammil.verieon.model.Playlist
import com.mozammil.verieon.model.PlaylistDetail
import com.mozammil.verieon.model.Track
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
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
    private val musicRepository: MusicRepository,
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

    // --- Slice 2.6: a YouTube Music playlist page (`VL…`) ---------
    private val _ytPlaylist = MutableStateFlow<PlaylistDetail?>(null)
    val ytPlaylist: StateFlow<PlaylistDetail?> = _ytPlaylist.asStateFlow()

    private val _ytPlaylistLoading = MutableStateFlow(false)
    val ytPlaylistLoading: StateFlow<Boolean> = _ytPlaylistLoading.asStateFlow()

    private val _ytPlaylistError = MutableStateFlow(false)
    val ytPlaylistError: StateFlow<Boolean> = _ytPlaylistError.asStateFlow()

    /** Tracks of the loaded YouTube Music playlist (for TrackListScreen). */
    val ytPlaylistTracks: StateFlow<List<Track>> = ytPlaylist
        .map { it?.tracks ?: emptyList() }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList(),
        )

    fun loadYtPlaylist(browseId: String) {
        if (_ytPlaylist.value?.browseId == browseId) return
        _ytPlaylist.value = null
        _ytPlaylistError.value = false
        _ytPlaylistLoading.value = true
        viewModelScope.launch {
            musicRepository.browsePlaylist(browseId)
                .onSuccess { _ytPlaylist.value = it }
                .onFailure { _ytPlaylistError.value = true }
            _ytPlaylistLoading.value = false
        }
    }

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

    /** Tap a playlist row → queue the whole playlist from that song. */
    fun playQueue(tracks: List<Track>, index: Int) = playerManager.playQueue(tracks, index)

    fun playAll(tracks: List<Track>) = playerManager.playQueue(tracks, 0)

    /**
     * v1.2 queue work (Dec 2026): shuffle-play the whole list —
     * the list itself is shuffled, then played from the top, so
     * playback starts at once in a shuffled order.
     */
    fun playShuffled(tracks: List<Track>) {
        if (tracks.isEmpty()) return
        playerManager.playQueue(tracks.shuffled(), 0)
    }

    /** Append the whole list to the bottom of the current queue. No autoplay. */
    fun enqueueAll(tracks: List<Track>) = playerManager.enqueueAll(tracks)

    /** Slice 2.3 (D1): one-tap download of the whole playlist. */
    fun downloadAll(tracks: List<Track>) {
        viewModelScope.launch {
            runCatching { downloadsRepository.downloadAll(tracks) }
        }
    }
}
