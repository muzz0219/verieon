package com.mozammil.verieon.ui.ambient

import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The ambient palette as app-wide state (redesign Stage 1).
 *
 * Single source of truth for "what colour is the music right now":
 * NowPlayingScreen is the only producer — it already extracts the
 * artwork's dominant colour ([com.mozammil.verieon.ui.player
 * .rememberArtworkColor]) and publishes the raw colour here on
 * track change — and Home (background) plus the player glow are
 * consumers of [palette]. Nothing in playback, the resolver or the
 * player service touches this class.
 *
 * Publishing is cheap and de-duplicated: [publish] only emits when
 * the resolved palette differs from the current one by more than a
 * small per-channel tolerance, so the 600 ms colour animation in
 * the player does not spam the flow frame by frame.
 */
@Singleton
class AmbientPaletteStore @Inject constructor() {

    private val _palette = MutableStateFlow(AmbientPalette.FALLBACK)
    val palette: StateFlow<AmbientPalette> = _palette.asStateFlow()

    fun publish(
        artworkArgb: Long?,
        ambientMode: Boolean,
        reduceMotion: Boolean,
        reduceTransparency: Boolean,
        skinAccentArgb: Long,
    ) {
        val next = resolveAmbientPalette(
            artworkArgb = artworkArgb,
            ambientMode = ambientMode,
            reduceMotion = reduceMotion,
            reduceTransparency = reduceTransparency,
            skinAccentArgb = skinAccentArgb,
        )
        if (paletteDiffers(_palette.value, next)) {
            _palette.value = next
        }
    }
}

/**
 * The ambient store, provided at the app root (MainActivity). Null
 * outside the app tree (previews, tests) — consumers fall back to
 * plain dark when it is absent.
 */
val LocalAmbientStore = staticCompositionLocalOf<AmbientPaletteStore?> { null }
