package com.mozammil.verieon.ui.artist

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mozammil.verieon.data.local.PreferencesStore
import com.mozammil.verieon.data.repository.DownloadsRepository
import com.mozammil.verieon.data.repository.MusicRepository
import com.mozammil.verieon.domain.player.PlayerManager
import com.mozammil.verieon.model.AlbumDetail
import com.mozammil.verieon.model.CanvasStyle
import com.mozammil.verieon.model.Track
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Album page: header + track list + play-all (§5). */
@HiltViewModel
class AlbumViewModel @Inject constructor(
    private val repo: MusicRepository,
    private val playerManager: PlayerManager,
    private val downloadsRepository: DownloadsRepository,
    private val preferencesStore: PreferencesStore,
) : ViewModel() {

    private val _detail = MutableStateFlow<AlbumDetail?>(null)
    val detail: StateFlow<AlbumDetail?> = _detail.asStateFlow()

    private val _isLoading = MutableStateFlow(true)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    /** Album canvas (#219): animated canvas behind the album header. */
    val albumCanvas: StateFlow<Boolean> = preferencesStore.albumCanvas.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = true,
    )

    /** Canvas animation style (#219): waves / orbs / bars. */
    val canvasStyle: StateFlow<CanvasStyle> = preferencesStore.canvasStyle.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = CanvasStyle.WAVES,
    )

    /** Whether something is playing (drives the canvas motion). */
    val isPlaying: StateFlow<Boolean> = playerManager.isPlaying

    fun load(browseId: String) {
        _isLoading.value = true
        _error.value = null
        viewModelScope.launch {
            repo.browseAlbum(browseId)
                .onSuccess { _detail.value = it }
                .onFailure { e ->
                    _error.value = e.message ?: "Could not load this album"
                }
            _isLoading.value = false
        }
    }

    fun playTrack(track: Track) = playerManager.playTrack(track)

    fun playAll(tracks: List<Track>) = playerManager.playQueue(tracks, 0)

    /** Slice 2.3 (D1): one-tap download of the whole album. */
    fun downloadAll(tracks: List<Track>) {
        viewModelScope.launch {
            runCatching { downloadsRepository.downloadAll(tracks) }
        }
    }

    fun playQueue(tracks: List<Track>, index: Int) = playerManager.playQueue(tracks, index)
}
