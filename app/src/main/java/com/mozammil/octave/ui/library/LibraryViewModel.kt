package com.mozammil.octave.ui.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mozammil.octave.data.repository.LibraryRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

/**
 * Library sections (Slice 2.2, ARCHITECTURE.md §5/§6.2). Liked songs,
 * playlists and history counts are live from [LibraryRepository]
 * (Room v2). Downloads stays 0 until Slice 2.3 fills it — that is
 * expected, not a bug.
 */
@HiltViewModel
class LibraryViewModel @Inject constructor(
    libraryRepository: LibraryRepository,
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

    // Downloads land in Slice 2.3 — honestly 0 until then.
    private val _downloadCount = MutableStateFlow(0)
    val downloadCount: StateFlow<Int> = _downloadCount

    val historyCount: StateFlow<Int> = libraryRepository.historyCount()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = 0,
        )
}
