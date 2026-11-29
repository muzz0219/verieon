package com.mozammil.octave.ui.player

import androidx.lifecycle.ViewModel
import com.mozammil.octave.model.Track
import com.mozammil.octave.domain.player.PlayerManager
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

/**
 * ViewModel for the now-playing UI. Thin pass-through over
 * [PlayerManager]: it exposes the player's flows directly and
 * delegates all controls to it.
 *
 * [playerManager] is intentionally public: the queue list in
 * NowPlayingScreen taps through to `viewModel.playerManager.playQueue(...)`.
 */
@HiltViewModel
class PlayerViewModel @Inject constructor(
    val playerManager: PlayerManager,
) : ViewModel() {

    val currentTrack = playerManager.currentTrack
    val isPlaying = playerManager.isPlaying
    val positionMs = playerManager.positionMs
    val durationMs = playerManager.durationMs
    val queue = playerManager.queue
    val currentIndex = playerManager.currentIndex
    val error = playerManager.error

    fun togglePlayPause() = playerManager.togglePlayPause()

    fun seekTo(ms: Long) = playerManager.seekTo(ms)

    fun next() = playerManager.next()

    fun previous() = playerManager.previous()

    fun playQueue(tracks: List<Track>, index: Int) = playerManager.playQueue(tracks, index)

    fun playTrack(track: Track) = playerManager.playTrack(track)
}
