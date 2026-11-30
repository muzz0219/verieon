package com.mozammil.verieon.ui.deck

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * Deck skin tokens (redesign Stage 3, Direction 3 — DECK).
 *
 * Tactile and physical: near-black felt with cards in dark
 * violet-grey. Gold is the "played" stamp; violet is the "queued"
 * edge. Bold sans titles, small mono numerals for times and counts.
 * Mirrors [com.mozammil.verieon.ui.aurora.AuroraTokens]; the spring
 * itself lives in [DeckFlick] ([DECK_SPRING_STIFFNESS] /
 * [DECK_SPRING_DAMPING]).
 */
object DeckTokens {
    /** Solid gold — the "played" stamp, the play chip, the seek line. */
    val Gold = Color(0xFFD4AF37)

    /** Gold for text on dark. */
    val GoldText = Color(0xFFE8C96A)

    /** Violet — the "queued" edge. */
    val Violet = Color(0xFF7C4DFF)

    /** Near-black felt background. */
    val Felt = Color(0xFF101014)

    /** Card surface, dark violet-grey. */
    val CardSurface = Color(0xFF1D1A24)

    /** Lighter card surface for the top card of a fan. */
    val CardSurfaceTop = Color(0xFF262233)

    /** Card border hairline. */
    val CardBorder = Color.White.copy(alpha = 0.14f)

    /** Player top-card radius. */
    val PlayerCardRadius = 20.dp

    /** Shelf / search card radius. */
    val CardRadius = 16.dp

    /** Up Next card height (68 dp) and the real gap between cards. */
    val QueueCardHeight = 68.dp
    val QueueCardGap = 12.dp

    /** 3D card-flip duration, milliseconds. */
    const val FlipMs = 300

    /** Fan peek rotations live in [FAN_PEEK_ROTATIONS_DEGREES]. */
}
