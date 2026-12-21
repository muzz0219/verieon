package com.mozammil.verieon.ui.common

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import com.mozammil.verieon.ui.ambient.AmbientPalette
import com.mozammil.verieon.ui.ambient.DEFAULT_AMBIENT_RED
import com.mozammil.verieon.ui.ambient.LocalAmbientStore
import com.mozammil.verieon.ui.ambient.ytmAmbientArgb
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
import com.mozammil.verieon.ui.ytmusic.YtMusicTokens
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * Organisation pass, V4 / A2: the single skin wash for detail and
 * browse screens (playlist detail, artist, album, history, browse,
 * moods, downloads). Aurora gets its living background; every other
 * skin gets exactly one top wash in its own accent colour, running
 * the FULL height of the screen (0f → 1f) so a short list sits on
 * themed background, never flat black. Same wash colours as
 * LibraryScreen (fix L1) — one wash, never stacked.
 *
 * YouTube Music skin (boss verdict, 21 Dec 2026): the red/song
 * colour was Home-only — Search/Library/everywhere else washed
 * GREY because this wash used the skin's WHITE accent at 12%
 * (white over black = grey). Boss rule for this skin: red by
 * default, the playing song's own vivid colour while a song is
 * loaded, never grey/green — on EVERY screen, same gradient
 * stops as YTM Home. So this skin reads the ambient palette
 * (published app-wide by AmbientPalettePublisher) instead of a
 * fixed accent.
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
    if (skin.key == "youtube_music") {
        YtMusicAmbientWash(modifier = modifier)
        return
    }
    if (skin.key == "spotify_minimal") {
        // Boss: Spotify green must be visible on EVERY screen, never grey.
        val green = Color(0xFF1DB954)
        Box(modifier = modifier.fillMaxSize().background(Brush.verticalGradient(
            0f to lerp(Color.Black, green, 0.42f),
            0.35f to lerp(Color.Black, green, 0.18f),
            0.62f to Color(0xFF121212), 1f to Color(0xFF121212))))
        return
    }
    val washColor = when (skin.key) {
        "orbit" -> OrbitTokens.Violet
        "deck" -> DeckTokens.Gold
        "vinyl_flow" -> VinylTokens.Amber
        "retro_cassette" -> CassetteTokens.Orange
        "concert_stage" -> ConcertTokens.Red
        "neon_grid" -> NeonTokens.Cyan
        "clean_light" -> CleanLightTokens.Accent
        "frost" -> FrostTokens.Ice
        else -> Color(skin.accentArgb)
    }
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    0f to lerp(Color.Black, washColor, 0.38f),
                    0.4f to lerp(Color.Black, washColor, 0.16f),
                    1f to Color(skin.backgroundArgb),
                ),
            ),
    )
}

/**
 * The YTM ambient wash, identical to Home's: song colour (or the
 * default red when nothing is loaded) at the top, fading into the
 * skin background — crossfading on song change. Grey/green
 * extractions are mapped to red by [ytmAmbientArgb].
 */
@Composable
private fun YtMusicAmbientWash(modifier: Modifier = Modifier) {
    val ambientStore = LocalAmbientStore.current
    val fallbackPaletteFlow = remember { MutableStateFlow(AmbientPalette.FALLBACK) }
    val ambientPalette by (ambientStore?.palette ?: fallbackPaletteFlow)
        .collectAsState()
    val target = if (ambientPalette == AmbientPalette.FALLBACK) {
        Color(DEFAULT_AMBIENT_RED)
    } else {
        Color(ytmAmbientArgb(ambientPalette.glowArgb))
    }
    val ambient by animateColorAsState(
        targetValue = target,
        animationSpec = tween(durationMillis = 600),
        label = "ytmAmbientWash",
    )
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    0f to lerp(Color.Black, ambient, 0.62f),
                    0.35f to lerp(Color.Black, ambient, 0.28f),
                    0.62f to YtMusicTokens.Background,
                    1f to YtMusicTokens.Background,
                ),
            ),
    )
}
