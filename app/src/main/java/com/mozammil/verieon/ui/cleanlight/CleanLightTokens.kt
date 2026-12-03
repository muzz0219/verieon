package com.mozammil.verieon.ui.cleanlight

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * Clean Light skin tokens (redesign Stage 4, Direction 6 — CLEAN
 * LIGHT).
 *
 * The reference is a white screen — huge bold sans title, small
 * grey artist line, square artwork, a thin pale progress bar, a
 * pale round play button, clean rows with small square art,
 * generous whitespace, small-caps "UP NEXT". The app is
 * dark-first (redesign spec), so this is a DARK-FIRST
 * adaptation: the registry's dark charcoal background and
 * surfaces stay, and the look is translated — airy spacing, huge
 * type, pale accents, minimal chrome. Never a white screen.
 * Mirrors [com.mozammil.verieon.ui.aurora.AuroraTokens].
 */
object CleanLightTokens {
    /** Pale blue — the accent, the play button, the progress line. */
    val Accent = Color(0xFF64B5F6)

    /** Pale blue for text on dark. */
    val AccentText = Color(0xFF90CAF9)

    /** Pale round play button fill (the reference's pale disc). */
    val PlayDisc = Color(0xFFBBDEFB)

    /** Dark icon on the pale play disc. */
    val OnPlayDisc = Color(0xFF0D1B2A)

    /** Dark charcoal background (registry). */
    val Background = Color(0xFF1A1A1E)

    /** Card / surface colour (registry). */
    val Surface = Color(0xFF26262C)

    /** Lighter surface for the current / top card. */
    val SurfaceTop = Color(0xFF2E2E35)

    /** Near-white ink for titles. */
    val Ink = Color(0xFFF5F5F7)

    /** Small grey secondary text (the reference's grey artist line). */
    val Muted = Color(0xFF9E9EA8)

    /** Faint hairline border. */
    val Hairline = Color.White.copy(alpha = 0.08f)

    /** Thin progress track. */
    val Track = Color.White.copy(alpha = 0.15f)

    /** Square artwork corners (reference art is square). */
    val ArtRadius = 4.dp

    /** Card corners — barely rounded, never pill-shaped. */
    val CardRadius = 8.dp

    /** Player artwork corners. */
    val PlayerArtRadius = 8.dp

    /** Up Next / queue row height (64–68 dp) and the real gap. */
    val QueueRowHeight = 68.dp
    val QueueRowGap = 12.dp

    /** Big pale play button diameter. */
    val PlayButtonSize = 72.dp
}
