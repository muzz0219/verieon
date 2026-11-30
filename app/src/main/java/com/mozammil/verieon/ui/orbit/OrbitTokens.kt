package com.mozammil.verieon.ui.orbit

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * Orbit skin tokens (redesign Stage 3, Direction 1 — ORBIT).
 *
 * Deep space black with thin gold orbit rings and a single violet
 * glow. Artwork is always a circle. Gold is the active orbit and
 * the play control; violet is the ambient glow; white text only.
 * Mirrors [com.mozammil.verieon.ui.aurora.AuroraTokens].
 */
object OrbitTokens {
    /** Solid gold — the active orbit, the play button, the rules. */
    val Gold = Color(0xFFD4AF37)

    /** Gold for text on dark. */
    val GoldText = Color(0xFFE8C96A)

    /** Violet — the ambient glow, tinted by the artwork palette. */
    val Violet = Color(0xFF7C4DFF)

    /** Near-black space background. */
    val Background = Color(0xFF0B0910)

    /** Card / surface colour. */
    val Surface = Color(0xFF171320)

    /** Hairline gold ring. */
    val RingGold = Gold.copy(alpha = 0.55f)

    /** Hairline violet ring. */
    val RingViolet = Violet.copy(alpha = 0.45f)

    /** Dim ring for the outer album/playlist ring. */
    val RingDim = Color.White.copy(alpha = 0.18f)

    /** Player disc width as a fraction of screen width. */
    const val DiscWidthFraction = 0.72f

    /** Gap between the disc edge and the inner (progress) ring. */
    val InnerRingGap = 12.dp

    /** Gap between the inner ring and the middle (queue) ring. */
    val MiddleRingGap = 24.dp

    /** Gap between the middle ring and the outer (album/tools) ring. */
    val OuterRingGap = 24.dp

    /** Queue dot on the middle ring. */
    val QueueDotSize = 10.dp

    /** Tool dot on the outer ring. */
    val ToolDotSize = 36.dp

    /** Now-orbiting hero disc on Home. */
    val HeroDiscSize = 160.dp

    /** Circular art in an orbit lane. */
    val LaneArtSize = 96.dp

    /** Circular art in a quick-pick row. */
    val QuickPickArtSize = 56.dp

    /** Track-change spin-out / spin-in, milliseconds. */
    const val DiscSwapMs = 450
}
