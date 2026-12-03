package com.mozammil.verieon.ui.spotify

import androidx.compose.ui.graphics.Color

/**
 * Spotify Minimal skin tokens (launch, 1 Dec 2026) — the ORIGINAL
 * Spotify look, reimplemented in our own code (REA: the look is
 * studied, the code is ours; no Spotify code exists to copy).
 *
 * The rule for this skin: green #1DB954 is the ONLY accent, the
 * canvas is #121212, cards are #2A2A2A, secondary text is #B3B3B3.
 * Nothing else in the app uses these colours.
 */
object SpotifyTokens {
    /** The only accent in the whole skin. */
    val Green: Color = Color(0xFF1DB954)

    /** App canvas. */
    val Background: Color = Color(0xFF121212)

    /** Elevated surface (mini player, quick tiles' neighbours). */
    val Surface: Color = Color(0xFF181818)

    /** Card fill (quick tiles, shelf cards' text area). */
    val Card: Color = Color(0xFF2A2A2A)

    /** Primary text. */
    val TextWhite: Color = Color.White

    /** Secondary text (artist, subtitle). */
    val TextGrey: Color = Color(0xFFB3B3B3)

    /** Inactive nav tab. */
    val NavInactive: Color = Color(0xFFB3B3B3)
}
