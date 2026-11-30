package com.mozammil.verieon.ui.cassette

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * Retro Cassette skin tokens (redesign Stage 4 — RETRO CASSETTE).
 *
 * 80s mixtape, dark-first: the reference image is cream paper,
 * but every skin stays dark — the paper becomes a dark warm
 * brown-charcoal surface, the orange tape shell and the cream
 * label stay the signature. Warm orange is the accent; cream is
 * the display text; dashed rules are the track-list motif.
 * Mirrors [com.mozammil.verieon.ui.deck.DeckTokens].
 */
object CassetteTokens {
    /** Warm orange — the signature accent: tape shell, transport, ranks. */
    val Orange = Color(0xFFE86A1C)

    /** Lighter orange for text on dark. */
    val OrangeText = Color(0xFFF08A3C)

    /** Deep brown — secondary surfaces, reel hubs. */
    val Brown = Color(0xFF6B4A26)

    /** Dark warm background (registry bg #14100B). */
    val Background = Color(0xFF14100B)

    /** Card surface (registry surface #241C12). */
    val Surface = Color(0xFF241C12)

    /** Lighter card surface for the current track. */
    val SurfaceTop = Color(0xFF322612)

    /** Warm cream — display text and the tape label. */
    val Cream = Color(0xFFF7E8C9)

    /** The tape shell orange, slightly deeper than the accent. */
    val ShellOrange = Color(0xFFD95F16)

    /** Card border hairline. */
    val CardBorder = Color.White.copy(alpha = 0.12f)

    /** Dashed border colour for track-list panels. */
    val DashedBorder = Color.White.copy(alpha = 0.35f)

    /** Shelf / search card radius. */
    val CardRadius = 12.dp

    /** Player card radius. */
    val PlayerCardRadius = 16.dp

    /** Up Next row height (68 dp) and the real gap between rows. */
    val QueueRowHeight = 68.dp
    val QueueRowGap = 12.dp

    /** One full reel revolution while playing, milliseconds. */
    const val ReelSpinMs = 3_000
}
