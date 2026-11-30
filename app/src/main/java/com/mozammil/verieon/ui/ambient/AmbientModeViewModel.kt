package com.mozammil.verieon.ui.ambient

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mozammil.verieon.data.local.PreferencesStore
import com.mozammil.verieon.domain.player.PlayerManager
import com.mozammil.verieon.model.AmbientSettings
import com.mozammil.verieon.model.HapticSettings
import com.mozammil.verieon.model.Track
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

/**
 * Ambient Mode state (Echo §9.5.9 #120–129): the current track and
 * playback position from [PlayerManager], the ten Ambient settings
 * from [PreferencesStore]. No new service — the lyrics come from
 * the shared [com.mozammil.verieon.ui.player.LyricsViewModel].
 */
@HiltViewModel
class AmbientModeViewModel @Inject constructor(
    private val playerManager: PlayerManager,
    private val preferencesStore: PreferencesStore,
) : ViewModel() {

    val track: StateFlow<Track?> = playerManager.currentTrack
    val isPlaying: StateFlow<Boolean> = playerManager.isPlaying
    val positionMs: StateFlow<Long> = playerManager.positionMs

    /** Ambient Mode settings (Echo #120–129). */
    val settings: StateFlow<AmbientSettings> =
        preferencesStore.ambientSettings.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = AmbientSettings(),
        )

    /** Haptics (Echo #101–106) for the ambient controls. */
    val hapticSettings: StateFlow<HapticSettings> =
        preferencesStore.hapticSettings.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = HapticSettings(),
        )

    fun togglePlayPause() = playerManager.togglePlayPause()
    fun next() = playerManager.next()
    fun previous() = playerManager.previous()
    fun seekTo(ms: Long) = playerManager.seekTo(ms)
}
