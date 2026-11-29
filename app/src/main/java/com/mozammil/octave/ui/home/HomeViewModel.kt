package com.mozammil.octave.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mozammil.octave.data.repository.MusicRepository
import com.mozammil.octave.domain.player.PlayerManager
import com.mozammil.octave.model.Shelf
import com.mozammil.octave.model.Track
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Home: real shelves from InnerTube `/browse` (ARCHITECTURE.md §5).
 * A failed or empty browse is NOT an error state — the screen falls back
 * to the greeting + quick-pick chips, so Home always shows something.
 */
@HiltViewModel
class HomeViewModel @Inject constructor(
    private val repo: MusicRepository,
    private val playerManager: PlayerManager,
) : ViewModel() {

    private val _shelves = MutableStateFlow<List<Shelf>>(emptyList())
    val shelves: StateFlow<List<Shelf>> = _shelves.asStateFlow()

    private val _isLoading = MutableStateFlow(true)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    init {
        loadHome()
    }

    fun loadHome() {
        _isLoading.value = true
        viewModelScope.launch {
            repo.browseHome()
                .onSuccess { _shelves.value = it.shelves }
                .onFailure { _shelves.value = emptyList() }
            _isLoading.value = false
        }
    }

    fun playTrack(track: Track) = playerManager.playTrack(track)

    fun playQueue(tracks: List<Track>, index: Int) = playerManager.playQueue(tracks, index)
}
