package com.mozammil.octave.ui.library

import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject

/**
 * Library sections (Slice 2.1 shell, ARCHITECTURE.md §5). Liked songs,
 * playlists, downloads and history get their data in Slice 2.2 (Room v2)
 * and Slice 2.3 (downloads) — until then every count is honestly 0 and
 * each section opens an honest empty state. The queue + recent searches
 * below still come from [com.mozammil.octave.ui.MainViewModel].
 */
@HiltViewModel
class LibraryViewModel @Inject constructor() : ViewModel() {

    private val _likedCount = MutableStateFlow(0)
    val likedCount: StateFlow<Int> = _likedCount.asStateFlow()

    private val _playlistCount = MutableStateFlow(0)
    val playlistCount: StateFlow<Int> = _playlistCount.asStateFlow()

    private val _downloadCount = MutableStateFlow(0)
    val downloadCount: StateFlow<Int> = _downloadCount.asStateFlow()

    private val _historyCount = MutableStateFlow(0)
    val historyCount: StateFlow<Int> = _historyCount.asStateFlow()
}
