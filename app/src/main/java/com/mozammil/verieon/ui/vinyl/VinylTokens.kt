package com.mozammil.verieon.ui.vinyl

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * Vinyl Flow skin tokens (redesign Stage 4 — VINYL FLOW).
 *
 * Warm retro turntable, dark-first: the reference image is cream
 * paper, but every skin stays dark — the paper becomes a warm
 * brown-charcoal surface, the orange/brown transport and the gold
 * record label stay the signature. Warm amber/orange is the
 * accent; cream is the display text; the vinyl itself is always
 * near-black with a gold label.
 * Mirrors [com.mozammil.verieon.ui.deck.DeckTokens].
 */
object VinylTokens {
    /** Warm amber — the signature accent: play button, seek line, ranks. */
    val Amber = Color(0xFFF08C1E)

    /** Lighter amber for text on dark. */
    val AmberText = Color(0xFFF5A94B)

    /** Gold — the record label, the "played" stamp. */
    val GoldLabel = Color(0xFFD9A441)

    /** Deep brown — transport buttons, secondary surfaces. */
    val Brown = Color(0xFF8A5A2B)

    /** Dark warm background (registry bg #0B0F14). */
    val Background = Color(0xFF0B0F14)

    /** Card surface (registry surface #141B22). */
    val Surface = Color(0xFF141B22)

    /** Lighter card surface for the current track. */
    val SurfaceTop = Color(0xFF1D262F)

    /** Warm cream — display text on dark. */
    val Cream = Color(0xFFF5E9D3)

    /** The vinyl itself: near-black. */
    val VinylBlack = Color(0xFF0A0A0A)

    /** Card border hairline. */
    val CardBorder = Color.White.copy(alpha = 0.12f)

    /** Shelf / search card radius. */
    val CardRadius = 16.dp

    /** Player card radius. */
    val PlayerCardRadius = 20.dp

    /** Up Next card height (68 dp) and the real gap between cards. */
    val QueueCardHeight = 68.dp
    val QueueCardGap = 12.dp

    /** Hero disc size on Home. */
    val HeroDiscSize = 220.dp

    /** Player disc size. */
    val PlayerDiscSize = 280.dp

    /** One full disc revolution while playing, milliseconds. */
    const val DiscSpinMs = 24_000
}
