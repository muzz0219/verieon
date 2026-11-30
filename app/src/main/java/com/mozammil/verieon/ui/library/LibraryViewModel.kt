package com.mozammil.verieon.ui.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mozammil.verieon.data.local.PreferencesStore
import com.mozammil.verieon.data.repository.DownloadsRepository
import com.mozammil.verieon.data.repository.LibraryRepository
import com.mozammil.verieon.model.DownloadStatus
import com.mozammil.verieon.model.HistoryEntry
import com.mozammil.verieon.model.LikedEntry
import com.mozammil.verieon.model.Playlist
import com.mozammil.verieon.model.Track
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Library sections (Slice 2.2, ARCHITECTURE.md §5/§6.2). Liked songs,
 * playlists and history counts are live from [LibraryRepository]
 * (Room v2). Downloads is live from [DownloadsRepository] (Room v3,
 * Slice 2.3).
 *
 * Library slice (after 2.6): the tabs read the merged library here —
 * [likedEntries] + [historyEntries] for Songs/Albums/Artists,
 * [playlists] for the Playlists tab, [downloadedTracks] for the
 * Cached auto-playlist — plus the batch actions (like / add to
 * playlist / download / remove / delete playlists) and the History
 * screen's pause + clear, wired to the same `pause_listen_history`
 * setting the Settings screen already owns. Recording already
 * respects the pause flag in [LibraryRepository.recordPlay]; this
 * ViewModel only flips the same flag.
 */
@HiltViewModel
class LibraryViewModel @Inject constructor(
    private val libraryRepository: LibraryRepository,
    private val downloadsRepository: DownloadsRepository,
    private val preferencesStore: PreferencesStore,
) : ViewModel() {

    val likedCount: StateFlow<Int> = libraryRepository.likedCount()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = 0,
        )

    val playlistCount: StateFlow<Int> = libraryRepository.playlistCount()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = 0,
        )

    // Downloads (Slice 2.3): completed downloads, live from Room v3.
    val downloadCount: StateFlow<Int> = downloadsRepository.downloadCount()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = 0,
        )

    val historyCount: StateFlow<Int> = libraryRepository.historyCount()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = 0,
        )

    // Slice 2.3b: artwork previews for the section rows + the
    // "Recently played" strip — the first few tracks, most recent
    // first (the repository orders history by playedAt desc).
    val recentLiked: StateFlow<List<Track>> = libraryRepository.likedSongs()
        .map { it.take(4) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList(),
        )

    val recentHistory: StateFlow<List<Track>> = libraryRepository.history()
        .map { it.take(8) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList(),
        )

    // Slice 2.3e: full history with play counts, most recent first
    // (DAO order). The History screen lists it; the Stats screen
    // ranks it by playCount. One flow, two screens, no new query.
    val historyEntries: StateFlow<List<HistoryEntry>> =
        libraryRepository.historyEntries()
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000),
                initialValue = emptyList(),
            )

    // --- Library slice ------------------------------------------------

    /** Liked songs with their likedAt date — Songs tab "date added". */
    val likedEntries: StateFlow<List<LikedEntry>> =
        libraryRepository.likedEntries()
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000),
                initialValue = emptyList(),
            )

    /** User playlists (with live track counts) — Playlists tab. */
    val playlists: StateFlow<List<Playlist>> =
        libraryRepository.playlists()
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000),
                initialValue = emptyList(),
            )

    /** Completed downloads as tracks — the Cached auto-playlist. */
    val downloadedTracks: StateFlow<List<Track>> =
        downloadsRepository.downloads()
            .map { items ->
                items.filter { it.status == DownloadStatus.COMPLETED }
                    .map { it.track }
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000),
                initialValue = emptyList(),
            )

    /** History pause flag — the same setting the Settings screen owns. */
    val pauseListenHistory: StateFlow<Boolean> =
        preferencesStore.pauseListenHistory
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000),
                initialValue = false,
            )

    fun setPauseListenHistory(paused: Boolean) {
        viewModelScope.launch {
            runCatching { preferencesStore.setPauseListenHistory(paused) }
        }
    }

    /** Deletes every history row (History screen, confirmed first). */
    fun clearHistory() {
        viewModelScope.launch {
            runCatching { libraryRepository.clearHistory() }
        }
    }

    // --- Multi-select batch actions -----------------------------------

    fun likeTracks(tracks: List<Track>) {
        viewModelScope.launch {
            runCatching { libraryRepository.likeTracks(tracks) }
        }
    }

    fun addTracksToPlaylist(playlistId: Long, tracks: List<Track>) {
        viewModelScope.launch {
            runCatching { libraryRepository.addTracksToPlaylist(playlistId, tracks) }
        }
    }

    fun downloadTracks(tracks: List<Track>) {
        viewModelScope.launch {
            runCatching { downloadsRepository.downloadAll(tracks) }
        }
    }

    /** Removes songs from the library entirely (unlike + un-history). */
    fun removeFromLibrary(videoIds: List<String>) {
        viewModelScope.launch {
            runCatching { libraryRepository.removeFromLibrary(videoIds) }
        }
    }

    fun createPlaylist(name: String, onCreated: (Long) -> Unit = {}) {
        viewModelScope.launch {
            runCatching { libraryRepository.createPlaylist(name) }
                .onSuccess { onCreated(it) }
        }
    }

    fun deletePlaylists(playlistIds: List<Long>) {
        viewModelScope.launch {
            runCatching {
                for (id in playlistIds) libraryRepository.deletePlaylist(id)
            }
        }
    }

    fun isLiked(videoId: String): Flow<Boolean> =
        libraryRepository.isLiked(videoId)
}
