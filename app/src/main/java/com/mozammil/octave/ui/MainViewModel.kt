package com.mozammil.octave.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mozammil.octave.data.local.RecentSearch
import com.mozammil.octave.data.local.RecentSearchDao
import com.mozammil.octave.model.Track
import com.mozammil.octave.domain.player.PlayerManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

/**
 * Activity-scoped ViewModel: owns the shared [PlayerManager] and exposes its
 * state (plus recent searches) to [com.mozammil.octave.MainActivity],
 * the mini player and the library screen.
 */
@HiltViewModel
class MainViewModel @Inject constructor(
    val playerManager: PlayerManager,
    recentSearchDao: RecentSearchDao,
) : ViewModel() {

    val currentTrack: StateFlow<Track?> = playerManager.currentTrack
    val isPlaying: StateFlow<Boolean> = playerManager.isPlaying
    val queue: StateFlow<List<Track>> = playerManager.queue

    val recentSearches: StateFlow<List<RecentSearch>> =
        recentSearchDao.getAll().stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList(),
        )

    fun togglePlayPause() = playerManager.togglePlayPause()
}
