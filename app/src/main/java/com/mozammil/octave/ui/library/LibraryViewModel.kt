package com.mozammil.octave.ui.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mozammil.octave.data.repository.DownloadsRepository
import com.mozammil.octave.data.repository.LibraryRepository
import com.mozammil.octave.model.HistoryEntry
import com.mozammil.octave.model.Track
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

/**
 * Library sections (Slice 2.2, ARCHITECTURE.md §5/§6.2). Liked songs,
 * playlists and history counts are live from [LibraryRepository]
 * (Room v2). Downloads is live from [DownloadsRepository] (Room v3,
 * Slice 2.3).
 */
@HiltViewModel
class LibraryViewModel @Inject constructor(
    libraryRepository: LibraryRepository,
    downloadsRepository: DownloadsRepository,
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
}
