package com.mozammil.verieon.ui.artist

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mozammil.verieon.data.repository.MusicRepository
import com.mozammil.verieon.domain.player.PlayerManager
import com.mozammil.verieon.model.ArtistDetail
import com.mozammil.verieon.model.Track
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Artist page: header + top songs + albums/singles shelves (§5). */
@HiltViewModel
class ArtistViewModel @Inject constructor(
    private val repo: MusicRepository,
    private val playerManager: PlayerManager,
) : ViewModel() {

    private val _detail = MutableStateFlow<ArtistDetail?>(null)
    val detail: StateFlow<ArtistDetail?> = _detail.asStateFlow()

    private val _isLoading = MutableStateFlow(true)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    fun load(browseId: String) {
        _isLoading.value = true
        _error.value = null
        viewModelScope.launch {
            repo.browseArtist(browseId)
                .onSuccess { _detail.value = it }
                .onFailure { e ->
                    _error.value = e.message ?: "Could not load this artist"
                }
            _isLoading.value = false
        }
    }

    fun playTrack(track: Track) = playerManager.playTrack(track)

    /** Tap a top song → queue the artist's top songs from that song. */
    fun playQueue(tracks: List<Track>, index: Int) = playerManager.playQueue(tracks, index)

    fun playAll(tracks: List<Track>) = playerManager.playQueue(tracks, 0)
}
