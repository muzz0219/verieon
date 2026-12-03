package com.mozammil.verieon.ui.aurora

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.navigation.compose.hiltViewModel
import com.mozammil.verieon.ui.ambient.AmbientPalette
import com.mozammil.verieon.ui.ambient.LocalAmbientStore
import com.mozammil.verieon.ui.player.reduceMotionRequested
import com.mozammil.verieon.ui.player.reduceTransparencyRequested
import com.mozammil.verieon.ui.theme.DesignTokens
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * The living aurora background (redesign Stage 2, Direction 2).
 *
 * The whole app background is a slow-moving aurora of the current
 * artwork's palette (violet → gold → deep teal), drawn as three
 * drifting radial washes over near-black. It crossfades over
 * 450–600 ms on track change (the palette comes from
 * [AmbientPaletteStore] — the Stage 1 StateFlow — plus the Mood Dial
 * offset) and it is VISIBLE: the washes keep real saturation, they
 * are not a whisper of tint.
 *
 * Reduced motion / reduced transparency fall back to plain dark —
 * the ambient must never fight an accessibility setting. When
 * nothing has played yet the palette is FALLBACK and the skin's own
 * violet → gold → teal is shown, so Aurora screens are never flat
 * dark: the skin is the light.
 */
@Composable
fun AuroraBackground(
    palette: AmbientPalette,
    moodOffset: Float,
    reduceMotion: Boolean,
    reduceTransparency: Boolean,
    modifier: Modifier = Modifier,
) {
    val stops = remember(palette, moodOffset) {
        if (palette == AmbientPalette.FALLBACK) {
            defaultAuroraStops()
        } else {
            auroraGradientStops(palette, moodOffset)
        }
    }
    if (reduceMotion || reduceTransparency) {
        // Accessibility fallback: plain dark, no light, no motion.
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(Color(AURORA_BASE_ARGB)),
        )
        return
    }

    val crossfade = tween<Color>(
        durationMillis = DesignTokens.AmbientCrossfadeMs,
        easing = DesignTokens.StandardEasing,
    )
    val violet by animateColorAsState(
        targetValue = Color(stops.violetArgb),
        animationSpec = crossfade,
        label = "auroraViolet",
    )
    val gold by animateColorAsState(
        targetValue = Color(stops.goldArgb),
        animationSpec = crossfade,
        label = "auroraGold",
    )
    val teal by animateColorAsState(
        targetValue = Color(stops.tealArgb),
        animationSpec = crossfade,
        label = "auroraTeal",
    )

    // Slow drift: the three washes wander across the screen on
    // different periods, so the field breathes instead of sitting
    // still. Reverse loops, no jumps, no state change behind it —
    // the motion is the background, not a control.
    val drift = rememberInfiniteTransition(label = "auroraDrift")
    val driftA by drift.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(28_000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "auroraDriftA",
    )
    val driftB by drift.animateFloat(
        initialValue = 1f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(37_000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "auroraDriftB",
    )

    Canvas(modifier = modifier.fillMaxSize()) {
        drawRect(Color(AURORA_BASE_ARGB))
        val w = size.width
        val h = size.height
        // Violet wash, top-left, drifting right.
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    violet.copy(alpha = 0.55f),
                    violet.copy(alpha = 0.18f),
                    Color.Transparent,
                ),
                center = Offset(w * (0.18f + 0.30f * driftA), h * 0.16f),
                radius = w * 0.75f,
            ),
            radius = w * 0.75f,
            center = Offset(w * (0.18f + 0.30f * driftA), h * 0.16f),
        )
        // Gold wash, middle-right, drifting left.
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    gold.copy(alpha = 0.48f),
                    gold.copy(alpha = 0.15f),
                    Color.Transparent,
                ),
                center = Offset(w * (0.85f - 0.35f * driftB), h * 0.48f),
                radius = w * 0.65f,
            ),
            radius = w * 0.65f,
            center = Offset(w * (0.85f - 0.35f * driftB), h * 0.48f),
        )
        // Deep teal wash, bottom, drifting up.
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    teal.copy(alpha = 0.50f),
                    teal.copy(alpha = 0.16f),
                    Color.Transparent,
                ),
                center = Offset(w * (0.30f + 0.25f * driftB), h * (0.92f - 0.18f * driftA)),
                radius = w * 0.70f,
            ),
            radius = w * 0.70f,
            center = Offset(w * (0.30f + 0.25f * driftB), h * (0.92f - 0.18f * driftA)),
        )
    }
}

/**
 * The screen-level aurora: reads the ambient palette from
 * [LocalAmbientStore] and the Mood Dial offset from
 * [MoodDialViewModel], and renders [AuroraBackground] behind the
 * screen's content. Screens use this as the first child of their
 * root Box — Home, Player, Search, Library and Settings all share
 * it, so the light is one system everywhere.
 *
 * [paletteOverride]: Home passes the hero card's palette while
 * nothing is playing, so swiping the hero crossfades the whole
 * background with it; every other screen leaves it null and the
 * playing track's palette drives the light.
 */
@Composable
fun AuroraScreenBackground(
    moodDialViewModel: MoodDialViewModel = hiltViewModel(),
    paletteOverride: AmbientPalette? = null,
    modifier: Modifier = Modifier,
) {
    val ambientStore = LocalAmbientStore.current
    val fallbackPaletteFlow = remember { MutableStateFlow(AmbientPalette.FALLBACK) }
    val ambientPalette by (ambientStore?.palette ?: fallbackPaletteFlow)
        .collectAsState()
    val moodOffset by moodDialViewModel.offset.collectAsState()
    val context = LocalContext.current
    AuroraBackground(
        palette = paletteOverride ?: ambientPalette,
        moodOffset = moodOffset,
        reduceMotion = reduceMotionRequested(context),
        reduceTransparency = reduceTransparencyRequested(context),
        modifier = modifier,
    )
}
