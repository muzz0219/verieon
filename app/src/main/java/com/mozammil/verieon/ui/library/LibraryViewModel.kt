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
import kotlinx.coroutines.flow.MutableStateFlow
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

    /**
     * Auto-playlist visibility (Echo #79–85): which auto-playlist
     * shelves the Library shows. The screen filters the built list
     * through [filterAutoPlaylists] and hides the Liked /
     * Downloaded pills + rows when their toggles are off.
     */
    val autoPlaylistVisibility: StateFlow<com.mozammil.verieon.model.AutoPlaylistVisibility> =
        preferencesStore.autoPlaylistVisibility.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = com.mozammil.verieon.model.AutoPlaylistVisibility(),
        )

    /** Haptics (Echo #101–106) — the Library is the long-press host. */
    val hapticSettings: StateFlow<com.mozammil.verieon.model.HapticSettings> =
        preferencesStore.hapticSettings.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = com.mozammil.verieon.model.HapticSettings(),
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

    /** Songs-tab filter (organisation pass, §13.3 item 2). Real filters
     *  over the merged liked ∪ played list — no invented data:
     *  LIKED = likedAt != null, PLAYED = playedAt != null,
     *  DOWNLOADED = videoId in the completed-downloads set (applied
     *  by the screen, which owns that list). In-memory only.
     *
     *  Appearance core (#72, Dec 2026): the tab opens on the user's
     *  default library chip (Settings → Appearance → Default
     *  library chip) instead of always ALL. Tapping a chip still
     *  only changes the session filter — the default is read when
     *  the setting changes or the screen first opens. */
    private val _songFilter = MutableStateFlow(LibrarySongFilter.ALL)
    val songFilter: StateFlow<LibrarySongFilter> = _songFilter

    init {
        viewModelScope.launch {
            preferencesStore.defaultLibraryChip.collect { chip ->
                _songFilter.value = when (chip) {
                    com.mozammil.verieon.model.DefaultLibraryChip.LIKED ->
                        LibrarySongFilter.LIKED
                    com.mozammil.verieon.model.DefaultLibraryChip.DOWNLOADED ->
                        LibrarySongFilter.DOWNLOADED
                    com.mozammil.verieon.model.DefaultLibraryChip.PLAYED ->
                        LibrarySongFilter.PLAYED
                    com.mozammil.verieon.model.DefaultLibraryChip.ALL ->
                        LibrarySongFilter.ALL
                }
            }
        }
    }

    fun setSongFilter(filter: LibrarySongFilter) {
        _songFilter.value = filter
    }

    /** Albums/Artists (+ Songs) grid density (organisation pass,
     *  §13.3 item 3). BIG = 2 columns, SMALL = 3. Persisted in
     *  DataStore; an unknown stored value resolves to BIG. */
    val gridSize: StateFlow<LibraryGridSize> =
        preferencesStore.libraryGridSize
            .map { LibraryGridSize.fromKey(it) }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000),
                initialValue = LibraryGridSize.BIG,
            )

    fun setGridSize(size: LibraryGridSize) {
        viewModelScope.launch {
            runCatching { preferencesStore.setLibraryGridSize(size.key) }
        }
    }

    /**
     * Sort direction, one persisted flag per tab (organisation pass,
     * §13.3 item 2/3). The screen applies the flag by reversing the
     * domain sort when the flag disagrees with that sort's natural
     * direction — the domain sort functions are untouched.
     */
    val songsSortDescending: StateFlow<Boolean> =
        preferencesStore.librarySongsSortDescending
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000),
                initialValue = true,
            )

    fun setSongsSortDescending(descending: Boolean) {
        viewModelScope.launch {
            runCatching { preferencesStore.setLibrarySongsSortDescending(descending) }
        }
    }

    val albumsSortDescending: StateFlow<Boolean> =
        preferencesStore.libraryAlbumsSortDescending
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000),
                initialValue = false,
            )

    fun setAlbumsSortDescending(descending: Boolean) {
        viewModelScope.launch {
            runCatching { preferencesStore.setLibraryAlbumsSortDescending(descending) }
        }
    }

    val artistsSortDescending: StateFlow<Boolean> =
        preferencesStore.libraryArtistsSortDescending
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000),
                initialValue = false,
            )

    fun setArtistsSortDescending(descending: Boolean) {
        viewModelScope.launch {
            runCatching { preferencesStore.setLibraryArtistsSortDescending(descending) }
        }
    }

    val playlistsSortDescending: StateFlow<Boolean> =
        preferencesStore.libraryPlaylistsSortDescending
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000),
                initialValue = true,
            )

    fun setPlaylistsSortDescending(descending: Boolean) {
        viewModelScope.launch {
            runCatching { preferencesStore.setLibraryPlaylistsSortDescending(descending) }
        }
    }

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

    // Library rebuild (30 Nov 2026): a playlist's tracks as a
    // Room flow, so the overview grid can build its 4-art collage
    // tile from the playlist's own first four artworks.
    fun playlistTracks(playlistId: Long): Flow<List<Track>> =
        libraryRepository.playlistTracks(playlistId)

    fun isLiked(videoId: String): Flow<Boolean> =
        libraryRepository.isLiked(videoId)
}

/** Songs-tab filter — see [LibraryViewModel.songFilter]. */
enum class LibrarySongFilter {
    ALL, LIKED, PLAYED, DOWNLOADED,
}

/** Library grid density — BIG = 2 columns, SMALL = 3 columns. */
enum class LibraryGridSize(val key: String) {
    BIG("big"),
    SMALL("small"),
    ;

    companion object {
        fun fromKey(key: String): LibraryGridSize =
            entries.firstOrNull { it.key == key } ?: BIG
    }
}
