package com.mozammil.verieon.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import com.mozammil.verieon.ui.aurora.AuroraScreenBackground
import com.mozammil.verieon.ui.cassette.CassetteTokens
import com.mozammil.verieon.ui.cleanlight.CleanLightTokens
import com.mozammil.verieon.ui.concert.ConcertTokens
import com.mozammil.verieon.ui.deck.DeckTokens
import com.mozammil.verieon.ui.frost.FrostTokens
import com.mozammil.verieon.ui.neon.NeonTokens
import com.mozammil.verieon.ui.orbit.OrbitTokens
import com.mozammil.verieon.ui.skin.LocalSkin
import com.mozammil.verieon.ui.vinyl.VinylTokens
import com.mozammil.verieon.ui.waveform.WaveformTokens

/**
 * Organisation pass, V4 / A2: the single skin wash for detail and
 * browse screens (playlist detail, artist, album, history, browse,
 * moods, downloads). Aurora gets its living background; every other
 * skin gets exactly one top wash in its own accent colour, running
 * the FULL height of the screen (0f → 1f) so a short list sits on
 * themed background, never flat black. Same wash colours as
 * LibraryScreen (fix L1) — one wash, never stacked.
 *
 * Usage: first child of a `Box(modifier.fillMaxSize())` wrapping the
 * screen content.
 */
@Composable
fun SkinWashBackground(modifier: Modifier = Modifier) {
    val skin = LocalSkin.current
    if (skin.key == "aurora") {
        AuroraScreenBackground(modifier = modifier.fillMaxSize())
        return
    }
    val washColor = when (skin.key) {
        "orbit" -> OrbitTokens.Violet
        "deck" -> DeckTokens.Gold
        "vinyl_flow" -> VinylTokens.Amber
        "retro_cassette" -> CassetteTokens.Orange
        "concert_stage" -> ConcertTokens.Red
        "neon_grid" -> NeonTokens.Cyan
        "waveform_live" -> WaveformTokens.Green
        "clean_light" -> CleanLightTokens.Accent
        "frost" -> FrostTokens.Ice
        else -> Color(skin.accentArgb)
    }
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    0f to washColor.copy(alpha = 0.12f),
                    1f to Color.Transparent,
                ),
            ),
    )
}
