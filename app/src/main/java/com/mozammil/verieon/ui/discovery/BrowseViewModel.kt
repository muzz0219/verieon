package com.mozammil.verieon.ui.discovery

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mozammil.verieon.data.repository.MusicRepository
import com.mozammil.verieon.domain.player.PlayerManager
import com.mozammil.verieon.model.Shelf
import com.mozammil.verieon.model.Track
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Generic browse page (Slice 2.6): charts, new releases, and
 * mood/genre category pages all render through this one screen —
 * a title plus the page's real shelves. The [browseId]/[params]
 * come from the server (never hardcoded category params).
 */
@HiltViewModel
class BrowseViewModel @Inject constructor(
    private val repo: MusicRepository,
    private val playerManager: PlayerManager,
) : ViewModel() {

    private val _shelves = MutableStateFlow<List<Shelf>>(emptyList())
    val shelves: StateFlow<List<Shelf>> = _shelves.asStateFlow()

    private val _isLoading = MutableStateFlow(true)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    fun load(browseId: String, params: String?) {
        _isLoading.value = true
        _error.value = null
        viewModelScope.launch {
            repo.browseGeneric(browseId, params)
                .onSuccess { _shelves.value = it.shelves }
                .onFailure { e ->
                    _error.value = e.message ?: "Could not load this page"
                }
            _isLoading.value = false
        }
    }

    fun playTrack(track: Track) = playerManager.playTrack(track)

    /** Tap a shelf song → queue that shelf's songs from the tapped one. */
    fun playQueue(tracks: List<Track>, index: Int) = playerManager.playQueue(tracks, index)
}
