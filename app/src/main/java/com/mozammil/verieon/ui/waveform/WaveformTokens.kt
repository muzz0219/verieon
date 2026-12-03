package com.mozammil.verieon.ui.waveform

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * Waveform Live skin tokens (redesign Stage 4 — WAVEFORM LIVE).
 *
 * Dark green, full-screen live waveform bars, bold white titles,
 * green small-caps artist, a glowing green ring play button. The
 * waveform is the skin's whole identity: bars everywhere — hero,
 * player, Up Next rows, shelves — in place of artwork wherever
 * the reference shows them.
 *
 * Own code only.
 */
object WaveformTokens {
    /** Signature live green (registry accent #4ADE80). */
    val Green = Color(0xFF4ADE80)

    /** Deep green for secondary bars / text. */
    val GreenDeep = Color(0xFF22C55E)

    /** Soft green text on dark. */
    val GreenText = Color(0xFF86EFAC)

    /** Dark green-black background (registry bg #0B1210). */
    val Background = Color(0xFF0B1210)

    /** Card / surface colour (registry surface #14201A). */
    val Surface = Color(0xFF14201A)

    /** Slightly lighter panel. */
    val Panel = Color(0xFF1A2B22)

    /** Green hairline. */
    val LineGreen = Green.copy(alpha = 0.5f)

    /** Faint green hairline. */
    val LineFaint = Green.copy(alpha = 0.22f)

    /** Soft card corners. */
    val CardRadius = RoundedCornerShape(16.dp)

    /** Row corners. */
    val RowRadius = RoundedCornerShape(12.dp)

    /** Hero waveform height on Home / player. */
    val HeroWaveHeight = 220.dp

    /** Mini waveform icon size in Up Next rows. */
    val MiniWaveSize = 56.dp

    /** Glowing ring play button diameter on the player. */
    val PlayButtonSize = 88.dp
}
