package com.mozammil.octave.ui.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mozammil.octave.data.repository.DownloadsRepository
import com.mozammil.octave.data.repository.LibraryRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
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
}
