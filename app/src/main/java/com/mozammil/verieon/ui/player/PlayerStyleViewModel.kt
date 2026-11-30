package com.mozammil.verieon.ui.player

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mozammil.verieon.data.local.PreferencesStore
import com.mozammil.verieon.model.ArtworkCornerRadius
import com.mozammil.verieon.model.ArtworkSize
import com.mozammil.verieon.model.CanvasStyle
import com.mozammil.verieon.model.PlayerBackground
import com.mozammil.verieon.model.PlayerButtonsStyle
import com.mozammil.verieon.model.PlayerSliderStyle
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Player presentation settings (ARCHITECTURE.md §9.1 Player).
 * A thin ViewModel over [PreferencesStore] — it owns only the
 * backdrop / artwork keys, so the player-as-bottom-sheet slice
 * (Stage 2) can reuse it without touching [PlayerViewModel].
 *
 * The layout itself is NOT here any more: the active skin picks
 * the Now Playing layout (user order, 30 Nov 2026) — the old
 * `playerStyle` setting was removed, with its Settings row and
 * its in-player palette switch.
 *
 * The style composables in [PlayerStyles] take plain state +
 * callbacks instead of this ViewModel, so they stay reusable from
 * any host; [NowPlayingScreen] assembles the state from
 * [PlayerViewModel] (playback) + this ViewModel (style settings).
 */
@HiltViewModel
class PlayerStyleViewModel @Inject constructor(
    private val preferencesStore: PreferencesStore,
) : ViewModel() {

    /** Backdrop for Material + Apple (default BLURRED_ARTWORK). */
    val playerBackground: StateFlow<PlayerBackground> =
        preferencesStore.playerBackground.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = PlayerBackground.BLURRED_ARTWORK,
        )

    /** Artwork card size on Material + Apple (default LARGE). */
    val artworkSize: StateFlow<ArtworkSize> = preferencesStore.artworkSize.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = ArtworkSize.LARGE,
    )

    /** Hide-thumbnail minimal mode (default OFF). */
    val hideThumbnail: StateFlow<Boolean> = preferencesStore.hideThumbnail.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = false,
    )

    /** Crop the artwork to fill its card (default ON). */
    val cropArtwork: StateFlow<Boolean> = preferencesStore.cropArtwork.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = true,
    )

    /** Artwork card corner radius (default MEDIUM, 20 dp). */
    val artworkCornerRadius: StateFlow<ArtworkCornerRadius> =
        preferencesStore.artworkCornerRadius.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = ArtworkCornerRadius.MEDIUM,
        )

    /** In-player volume slider (default ON; Apple-style never shows one). */
    val showVolumeSlider: StateFlow<Boolean> =
        preferencesStore.showVolumeSlider.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = true,
        )

    // ------------------------------------------------------------------
    // Appearance core — player look (Echo §9.5.4, coordinator track
    // Dec 2026). Same state the Settings screen writes; the player
    // styles read it through NowPlayingScreen.
    // ------------------------------------------------------------------

    private fun <T> lookFlow(
        flow: kotlinx.coroutines.flow.Flow<T>,
        initialValue: T,
    ): StateFlow<T> = flow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = initialValue,
    )

    val playerButtonsStyle: StateFlow<PlayerButtonsStyle> =
        lookFlow(preferencesStore.playerButtonsStyle, PlayerButtonsStyle.DEFAULT)
    val playerSliderStyle: StateFlow<PlayerSliderStyle> =
        lookFlow(preferencesStore.playerSliderStyle, PlayerSliderStyle.DEFAULT)
    val squigglySlider: StateFlow<Boolean> =
        lookFlow(preferencesStore.squigglySlider, false)
    val wavyPlayPause: StateFlow<Boolean> =
        lookFlow(preferencesStore.wavyPlayPause, true)
    val hidePlayerSlider: StateFlow<Boolean> =
        lookFlow(preferencesStore.hidePlayerSlider, false)
    val swipeThumbnail: StateFlow<Boolean> =
        lookFlow(preferencesStore.swipeThumbnail, true)
    val swipeSensitivity: StateFlow<Float> =
        lookFlow(preferencesStore.swipeSensitivity, 0.73f)
    val canvasThumbnail: StateFlow<Boolean> =
        lookFlow(preferencesStore.canvasThumbnail, false)
    val albumCanvas: StateFlow<Boolean> =
        lookFlow(preferencesStore.albumCanvas, false)
    val showCommentButton: StateFlow<Boolean> =
        lookFlow(preferencesStore.showCommentButton, false)
    val playerSwipe: StateFlow<Boolean> =
        lookFlow(preferencesStore.playerSwipe, true)
    /**
     * Canvas animation (fix/features-platform): animated Canvas
     * over the player in every skin, driven by playback state
     * (default ON).
     */
    val canvasAnimation: StateFlow<Boolean> =
        preferencesStore.canvasAnimation.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = true,
        )

    /** Canvas visual style (default WAVES). */
    val canvasStyle: StateFlow<CanvasStyle> =
        preferencesStore.canvasStyle.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = CanvasStyle.WAVES,
        )

    /** Weather overlay on the player (default OFF). */
    val weatherOverlay: StateFlow<Boolean> =
        preferencesStore.weatherOverlay.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = false,
        )
    /**
     * Lyrics entry points (Echo #86–87): when Show lyrics is off,
     * the skins hide their Lyrics buttons entirely; when Show
     * lyrics on player is off, Aurora hides its inline ribbon
     * pill. The player never shows a dead Lyrics button.
     */
    val lyricsDisplay: StateFlow<com.mozammil.verieon.model.LyricsDisplaySettings> =
        preferencesStore.lyricsDisplay.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = com.mozammil.verieon.model.LyricsDisplaySettings(),
        )

    /** Haptics (Echo #101–106) — the player is the main haptics host. */
    val hapticSettings: StateFlow<com.mozammil.verieon.model.HapticSettings> =
        preferencesStore.hapticSettings.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = com.mozammil.verieon.model.HapticSettings(),
        )

    fun setPlayerBackground(background: PlayerBackground) {
        viewModelScope.launch { preferencesStore.setPlayerBackground(background) }
    }

    fun setArtworkSize(size: ArtworkSize) {
        viewModelScope.launch { preferencesStore.setArtworkSize(size) }
    }

    fun setHideThumbnail(hide: Boolean) {
        viewModelScope.launch { preferencesStore.setHideThumbnail(hide) }
    }

    fun setCropArtwork(crop: Boolean) {
        viewModelScope.launch { preferencesStore.setCropArtwork(crop) }
    }

    fun setArtworkCornerRadius(radius: ArtworkCornerRadius) {
        viewModelScope.launch { preferencesStore.setArtworkCornerRadius(radius) }
    }

    fun setShowVolumeSlider(show: Boolean) {
        viewModelScope.launch { preferencesStore.setShowVolumeSlider(show) }
    }
}
