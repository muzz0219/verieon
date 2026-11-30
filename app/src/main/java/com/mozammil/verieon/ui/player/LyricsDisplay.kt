package com.mozammil.verieon.ui.player

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.mozammil.verieon.model.LyricsAnimationStyle
import com.mozammil.verieon.model.LyricsPosition
import com.mozammil.verieon.ui.theme.DesignTokens

/**
 * Shared lyrics-display rendering (Echo #88–94, #97 — the animation
 * styles, glow, blurs and swipe gesture are Verieon's own
 * implementation; only the *idea* of each control comes from Echo's
 * inventory).
 *
 * One visual model drives both surfaces that render synced lines —
 * the standard lyrics sheet ([LyricsSheetContent]) and the
 * fullscreen karaoke view ([KaraokeDialog]) — plus Ambient Mode,
 * so one setting changes all three the same way.
 */

/** Animated visuals for one lyric line. */
data class LyricsLineVisuals(
    /** Line opacity (FADE dims inactive lines). */
    val alpha: Float,
    /** Horizontal slide-in offset, dp (SLIDE). */
    val offsetXDps: Float,
    /** Font-size multiplier for the active line (SCALE). */
    val fontScale: Float,
)

/**
 * Animated line visuals for [isActive] under [animation]. NONE is
 * static (today's look); FADE dims inactive lines; SLIDE offsets
 * the incoming line; SCALE grows the active line 12%.
 */
@Composable
fun rememberLyricsLineVisuals(
    isActive: Boolean,
    animation: LyricsAnimationStyle,
): LyricsLineVisuals {
    val alpha by animateFloatAsState(
        targetValue = when (animation) {
            LyricsAnimationStyle.FADE -> if (isActive) 1f else 0.55f
            else -> 1f
        },
        animationSpec = tween(DesignTokens.TransitionAnimationMs),
        label = "lyricsLineAlpha",
    )
    val offsetX by animateDpAsState(
        targetValue = when (animation) {
            LyricsAnimationStyle.SLIDE -> if (isActive) 0.dp else 12.dp
            else -> 0.dp
        },
        animationSpec = tween(DesignTokens.TransitionAnimationMs),
        label = "lyricsLineSlide",
    )
    val fontScale by animateFloatAsState(
        targetValue = when (animation) {
            LyricsAnimationStyle.SCALE -> if (isActive) 1.12f else 1f
            else -> 1f
        },
        animationSpec = tween(DesignTokens.TransitionAnimationMs),
        label = "lyricsLineScale",
    )
    return LyricsLineVisuals(alpha = alpha, offsetXDps = offsetX.value, fontScale = fontScale)
}

/** Text alignment for a lyrics position (Echo #89). */
fun lyricsTextAlign(position: LyricsPosition): androidx.compose.ui.text.style.TextAlign =
    when (position) {
        LyricsPosition.LEFT -> androidx.compose.ui.text.style.TextAlign.Left
        LyricsPosition.CENTER -> androidx.compose.ui.text.style.TextAlign.Center
        LyricsPosition.RIGHT -> androidx.compose.ui.text.style.TextAlign.Right
    }

/** Row alignment for a lyrics position (Echo #89). */
fun lyricsHorizontalAlignment(position: LyricsPosition): Alignment.Horizontal =
    when (position) {
        LyricsPosition.LEFT -> Alignment.Start
        LyricsPosition.CENTER -> Alignment.CenterHorizontally
        LyricsPosition.RIGHT -> Alignment.End
    }

/**
 * Swipe lyrics to change song (Echo #97): a horizontal fling over
 * the lyrics view skips tracks — swipe left for next, right for
 * previous. A short drag does nothing, so normal vertical scrolling
 * is never hijacked. The threshold is 96 dp of horizontal travel.
 */
@Composable
fun Modifier.lyricsSwipeToChange(
    enabled: Boolean,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
): Modifier {
    if (!enabled) return this
    val thresholdPx = with(LocalDensity.current) { 96.dp.toPx() }
    return this.then(
        Modifier.pointerInput(onNext, onPrevious) {
            var totalX = 0f
            detectHorizontalDragGestures(
                onDragEnd = {
                    if (totalX < -thresholdPx) onNext()
                    else if (totalX > thresholdPx) onPrevious()
                    totalX = 0f
                },
                onDragCancel = { totalX = 0f },
                onHorizontalDrag = { _, dragAmount -> totalX += dragAmount },
            )
        },
    )
}

/**
 * Blurred artwork backdrop for a lyrics surface (Echo #93/#94):
 * the same downscaled-blur cache the player backdrop already uses
 * ([rememberBlurredArtwork]), drawn full-bleed behind the lyrics.
 * Returns the backdrop box content — callers place their lyrics
 * column on top. When the bitmap is still loading, nothing draws
 * (the surface keeps its own background).
 */
@Composable
fun BlurredLyricsBackdrop(
    artworkUrl: String?,
    intensity: com.mozammil.verieon.model.LiquidGlassIntensity,
    scrimAlpha: Float,
    modifier: Modifier = Modifier,
) {
    val blurred = rememberBlurredArtwork(artworkUrl, intensity)
    Box(modifier = modifier.fillMaxSize()) {
        if (blurred != null) {
            androidx.compose.foundation.Image(
                bitmap = blurred.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    androidx.compose.ui.graphics.Color.Black.copy(alpha = scrimAlpha),
                ),
        )
    }
}
