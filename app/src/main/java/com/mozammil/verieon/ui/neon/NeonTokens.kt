package com.mozammil.verieon.ui.neon

import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * Neon Grid skin tokens (redesign Stage 4 — NEON GRID).
 *
 * Cyberpunk: midnight black, cyan / magenta neon, angular
 * clipped-corner frames everywhere, no rounded cards. The
 * reference is the "NOW PLAYING" mockup: perspective grid lines,
 * a double neon frame (cyan + magenta) around the artwork, a
 * glowing cyan ring play button, mono type.
 *
 * Own code only.
 */
object NeonTokens {
    /** Signature neon cyan — play button, grid, titles. */
    val Cyan = Color(0xFF00E5FF)

    /** Hot magenta — second neon, titles, accents. */
    val Magenta = Color(0xFFFF2E9A)

    /** Near-black background (registry bg #0A0A12). */
    val Background = Color(0xFF0A0A12)

    /** Card / surface colour (registry surface #14142A). */
    val Surface = Color(0xFF14142A)

    /** Deeper panel inside a frame. */
    val Panel = Color(0xFF101024)

    /** Cyan text on dark. */
    val CyanText = Color(0xFF7DF3FF)

    /** Magenta text on dark. */
    val MagentaText = Color(0xFFFF7AC0)

    /** Faint cyan grid line. */
    val GridLine = Cyan.copy(alpha = 0.14f)

    /** Strong cyan hairline (frames, rules). */
    val LineCyan = Cyan.copy(alpha = 0.65f)

    /** Strong magenta hairline (second frame). */
    val LineMagenta = Magenta.copy(alpha = 0.65f)

    /** Angular frame cut. */
    val FrameCut = CutCornerShape(16.dp)

    /** Angular card cut. */
    val CardCut = CutCornerShape(12.dp)

    /** Small angular chip cut. */
    val ChipCut = CutCornerShape(8.dp)

    /** Hero artwork size on Home. */
    val HeroArtSize = 160.dp

    /** Artwork in a shelf card. */
    val ShelfArtHeight = 120.dp

    /** Shelf card width. */
    val ShelfCardWidth = 160.dp

    /** Glowing play button diameter on the player. */
    val PlayButtonSize = 72.dp
}
