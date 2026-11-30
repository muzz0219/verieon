package com.mozammil.verieon.ui.aurora

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * Aurora skin tokens (redesign Stage 2, Direction 2 — AURORA).
 *
 * The look, in one place, so selecting Aurora applies it everywhere
 * (Home / Player / Search / Library / Settings): the gold accent,
 * the frosted-glass treatment, the serif/sans pairing (the serif is
 * the existing [com.mozammil.verieon.ui.theme.DisplayFont] — Cormorant
 * Garamond Bold — and body text stays system sans), and the radii.
 * These mirror the matching fields on
 * [com.mozammil.verieon.ui.skin.Skin] (the registry holds the same
 * values as ARGB so they stay testable on the JVM).
 */
object AuroraTokens {
    /** Solid gold — the play disc, the active-line glow, the rules. */
    val Gold = Color(AURORA_GOLD_ARGB)

    /** Gold for text on dark (small-caps labels, active pills). */
    val GoldText = Color(0xFFE8C96A)

    /** Frosted glass fill — white at low alpha over the aurora. */
    val GlassFill = Color.White.copy(alpha = 0.10f)

    /** Stronger glass fill for the mini-player pill and hero card. */
    val GlassFillStrong = Color.White.copy(alpha = 0.16f)

    /** Glass border — a hairline of white over the light. */
    val GlassBorder = Color.White.copy(alpha = 0.22f)

    /** Gold hairline border for the active / playing element. */
    val GoldBorder = Gold.copy(alpha = 0.55f)

    /** Shelf artwork radius. */
    val ShelfArtRadius = 16.dp

    /** Player artwork card radius. */
    val PlayerArtRadius = 24.dp

    /** Hero card radius. */
    val HeroRadius = 24.dp

    /** Glass panel radius. */
    val GlassRadius = 20.dp

    /** Quick-pick tile artwork. */
    val QuickPickArtSize = 96.dp

    /** Queue / Up Next row art inside the frosted sheet. */
    val QueueArtRadius = 16.dp
}
