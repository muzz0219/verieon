package com.mozammil.octave.ui.player

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mozammil.octave.data.local.PreferencesStore
import com.mozammil.octave.data.repository.LibraryRepository
import com.mozammil.octave.model.AudioQuality
import com.mozammil.octave.model.LiquidGlassIntensity
import com.mozammil.octave.model.Track
import com.mozammil.octave.domain.player.PlayerManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * ViewModel for the now-playing UI. Thin pass-through over
 * [PlayerManager]: it exposes the player's flows directly and
 * delegates all controls to it. Slice 2.2 adds the like state for
 * the current track (via [LibraryRepository]).
 *
 * [playerManager] is intentionally public: the queue list in
 * NowPlayingScreen taps through to `viewModel.playerManager.playQueue(...)`.
 */
@HiltViewModel
class PlayerViewModel @Inject constructor(
    val playerManager: PlayerManager,
    private val libraryRepository: LibraryRepository,
    preferencesStore: PreferencesStore,
) : ViewModel() {

    val currentTrack = playerManager.currentTrack
    val isPlaying = playerManager.isPlaying
    val positionMs = playerManager.positionMs
    val durationMs = playerManager.durationMs
    val queue = playerManager.queue
    val currentIndex = playerManager.currentIndex
    val error = playerManager.error
    val shuffleEnabled = playerManager.shuffleEnabled
    val repeatMode = playerManager.repeatMode

    /** Resolved stream for the current track (Slice 2.1c). */
    val currentStream = playerManager.currentStream

    /** Ambient Mode (Slice 2.1c): artwork-driven colours, default ON. */
    val ambientMode: StateFlow<Boolean> = preferencesStore.ambientMode.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = true,
    )

    /** Show the itag/codec/bitrate line (Slice 2.1c), default ON. */
    val showCodec: StateFlow<Boolean> = preferencesStore.showCodec.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = true,
    )

    /** Liquid Glass player look (Slice 2.1e), default ON. */
    val liquidGlass: StateFlow<Boolean> = preferencesStore.liquidGlass.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = true,
    )

    /** Liquid Glass intensity (Slice 2.1e), default MEDIUM. */
    val liquidGlassIntensity: StateFlow<LiquidGlassIntensity> =
        preferencesStore.liquidGlassIntensity.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = LiquidGlassIntensity.MEDIUM,
        )

    /** Tint the glass from the artwork (Slice 2.1e), default ON. */
    val liquidGlassTintFromArtwork: StateFlow<Boolean> =
        preferencesStore.liquidGlassTintFromArtwork.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = true,
        )

    /** Stream quality, for the "Best quality" caption (Slice 2.1b). */
    val audioQuality: StateFlow<AudioQuality> = preferencesStore.audioQuality.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = AudioQuality.HIGH,
    )

    /** Whether the currently playing track is liked. */
    val isLiked: StateFlow<Boolean> = playerManager.currentTrack
        .flatMapLatest { track ->
            if (track == null) flowOf(false) else libraryRepository.isLiked(track.videoId)
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = false,
        )

    fun toggleLike() {
        val track = playerManager.currentTrack.value ?: return
        viewModelScope.launch {
            runCatching { libraryRepository.toggleLike(track) }
        }
    }

    fun togglePlayPause() = playerManager.togglePlayPause()

    fun seekTo(ms: Long) = playerManager.seekTo(ms)

    fun next() = playerManager.next()

    fun previous() = playerManager.previous()

    fun toggleShuffle() = playerManager.toggleShuffle()

    fun cycleRepeatMode() = playerManager.cycleRepeatMode()

    fun playQueue(tracks: List<Track>, index: Int) = playerManager.playQueue(tracks, index)

    fun playTrack(track: Track) = playerManager.playTrack(track)
}
