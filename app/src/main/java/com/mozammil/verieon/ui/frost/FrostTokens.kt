package com.mozammil.verieon.ui.frost

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * Frost skin tokens (redesign Stage 4, Direction 10 — FROST).
 *
 * The reference is an icy glass screen — pale blue frosted
 * panels, snowflake accents, letterspaced serif "NOW PLAYING",
 * ice-framed artwork, a serif title, a thin blue progress
 * line, a frosted circular play button, a frosted Up Next
 * card. The app is dark-first (redesign spec), so this is
 * frosted glass OVER DARK: the registry's near-black blue
 * background stays, and the frost is pale translucent panels
 * with ice-blue edges. Crisp, calm, quietly bright — never a
 * white screen.
 * Mirrors [com.mozammil.verieon.ui.aurora.AuroraTokens].
 */
object FrostTokens {
    /** Ice blue — the accent, the progress line, the play icon. */
    val Ice = Color(0xFF7DD3FC)

    /** Deeper ice for text on dark and the progress fill. */
    val IceText = Color(0xFFBAE6FD)

    /** Deep navy icon on the frosted play disc. */
    val OnFrost = Color(0xFF0C2D48)

    /** Near-black blue background (registry). */
    val Background = Color(0xFF0E1216)

    /** Card / surface colour (registry). */
    val Surface = Color(0xFF18222B)

    /** Frosted glass fill — pale blue-white at low alpha, over dark. */
    val Glass = Color.White.copy(alpha = 0.07f)

    /** Lighter glass for the current / top card. */
    val GlassTop = Color.White.copy(alpha = 0.12f)

    /** Ice-bright text. */
    val Ink = Color(0xFFEAF6FF)

    /** Cool grey-blue secondary text. */
    val Muted = Color(0xFF9DB8CC)

    /** Frost border — pale ice at low alpha. */
    val FrostBorder = Color.White.copy(alpha = 0.22f)

    /** Ice frame for artwork (stronger than the frost border). */
    val IceFrame = Ice.copy(alpha = 0.55f)

    /** Thin progress track. */
    val Track = Color.White.copy(alpha = 0.18f)

    /** Frosted card corners. */
    val CardRadius = 16.dp

    /** Artwork corners inside the ice frame. */
    val ArtRadius = 8.dp

    /** Player artwork corners. */
    val PlayerArtRadius = 12.dp

    /** Up Next / queue row height (64–68 dp) and the real gap. */
    val QueueRowHeight = 68.dp
    val QueueRowGap = 12.dp

    /** Frosted circular play button diameter. */
    val PlayButtonSize = 72.dp
}
