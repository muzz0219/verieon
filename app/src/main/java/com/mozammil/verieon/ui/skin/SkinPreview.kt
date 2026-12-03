package com.mozammil.verieon.ui.skin

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.mozammil.verieon.ui.aurora.AuroraSkinPreview
import com.mozammil.verieon.ui.cassette.CassetteSkinPreview
import com.mozammil.verieon.ui.cleanlight.CleanLightSkinPreview
import com.mozammil.verieon.ui.concert.ConcertSkinPreview
import com.mozammil.verieon.ui.deck.DeckSkinPreview
import com.mozammil.verieon.ui.frost.FrostSkinPreview
import com.mozammil.verieon.ui.neon.NeonSkinPreview
import com.mozammil.verieon.ui.orbit.OrbitSkinPreview
import com.mozammil.verieon.ui.spotify.SpotifySkinPreview
import com.mozammil.verieon.ui.vinyl.VinylSkinPreview
import com.mozammil.verieon.ui.waveform.WaveformSkinPreview

/**
 * Skin preview contract (redesign Stage 2b, item 7; Orbit/Deck
 * miniatures wired at the Stage 3 merge).
 *
 * The Appearance switcher shows a REAL miniature preview per skin —
 * the three-dot colour swatches are gone. Each skin plugs its
 * preview composable into this slot: [kindFor] says whether a skin
 * has its real miniature yet, and [SkinPreviewHost] renders it.
 *
 * Aurora, Orbit and Deck are REAL today (each its own miniature:
 * hero card + aurora gradient + gold play button; disc + orbit
 * rings + gold play; fanned mini cards + gold play). Every other
 * skin renders a neutral placeholder — its own background → surface
 * gradient with its accent disc — until its skin stage builds its
 * real miniature and flips its branch here. The placeholder is a
 * miniature in its own right, not the old dots: no skin ever
 * renders swatches again.
 */
enum class SkinPreviewKind {
    /** The skin's own miniature preview composable is built. */
    REAL,

    /** Neutral colour-field miniature until the skin's stage lands. */
    PLACEHOLDER,
}

object SkinPreviews {

    /**
     * Preview kind for a skin key. All eleven skins are REAL now —
     * every registered skin has its own miniature. Unknown keys
     * fall back to PLACEHOLDER, never to nothing.
     */
    fun kindFor(key: String): SkinPreviewKind =
        if (
            key == SkinRegistry.AURORA.key ||
            key == SkinRegistry.ORBIT.key ||
            key == SkinRegistry.DECK.key ||
            key == SkinRegistry.NEON_GRID.key ||
            key == SkinRegistry.CLEAN_LIGHT.key ||
            key == SkinRegistry.WAVEFORM_LIVE.key ||
            key == SkinRegistry.CONCERT_STAGE.key ||
            key == SkinRegistry.FROST.key ||
            key == SkinRegistry.VINYL_FLOW.key ||
            key == SkinRegistry.RETRO_CASSETTE.key ||
            key == SkinRegistry.SPOTIFY_MINIMAL.key
        ) {
            SkinPreviewKind.REAL
        } else {
            SkinPreviewKind.PLACEHOLDER
        }

    /**
     * The switcher's preview slot: the skin's real miniature, or
     * its placeholder. Every skin in [SkinRegistry.allSkins] has
     * exactly one of the two — see SkinPreviewTest.
     */
    @Composable
    fun SkinPreviewHost(
        skin: Skin,
        modifier: Modifier = Modifier,
    ) {
        when (skin.key) {
            SkinRegistry.AURORA.key -> AuroraSkinPreview(modifier)
            SkinRegistry.ORBIT.key -> OrbitSkinPreview(modifier)
            SkinRegistry.DECK.key -> DeckSkinPreview(modifier)
            SkinRegistry.NEON_GRID.key -> NeonSkinPreview(modifier)
            SkinRegistry.CLEAN_LIGHT.key -> CleanLightSkinPreview(modifier)
            SkinRegistry.WAVEFORM_LIVE.key -> WaveformSkinPreview(modifier)
            SkinRegistry.CONCERT_STAGE.key -> ConcertSkinPreview(modifier)
            SkinRegistry.FROST.key -> FrostSkinPreview(modifier)
            SkinRegistry.VINYL_FLOW.key -> VinylSkinPreview(modifier)
            SkinRegistry.RETRO_CASSETTE.key -> CassetteSkinPreview(modifier)
            SkinRegistry.SPOTIFY_MINIMAL.key -> SpotifySkinPreview(modifier)
            else -> SkinPreviewPlaceholder(skin, modifier)
        }
    }
}

/**
 * Neutral placeholder miniature: the skin's background → surface
 * gradient with its accent as a disc. A stand-in until the skin's
 * own stage builds its real miniature — it is a miniature preview,
 * not the retired colour dots.
 */
@Composable
private fun SkinPreviewPlaceholder(
    skin: Skin,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        Color(skin.backgroundArgb),
                        Color(skin.surfaceArgb),
                    ),
                ),
                RoundedCornerShape(12.dp),
            )
            .semantics { contentDescription = "Preview for ${skin.name}" },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(20.dp)
                .clip(CircleShape)
                .background(Color(skin.accentArgb), CircleShape),
        )
    }
}
