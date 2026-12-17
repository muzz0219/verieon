package com.mozammil.verieon.ui.ytmusic

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * YouTube Music skin tokens (boss order, 17 Dec 2026 — replaces
 * Waveform Live completely). The YT Music look, reimplemented in
 * our own code: pure black canvas, white primary text, #AAAAAA
 * secondary, dark-grey chips/surfaces, red only for the play-mark
 * accent. No YouTube code or assets.
 */
object YtMusicTokens {
    val Red = Color(0xFFFF0000)
    val Background = Color(0xFF030303)
    val Surface = Color(0xFF212121)
    val Panel = Color(0xFF1F1F1F)
    val Chip = Color(0xFF272727)
    val TextWhite = Color.White
    val TextGrey = Color(0xFFAAAAAA)
    val Line = Color.White.copy(alpha = 0.12f)
    val CardRadius = RoundedCornerShape(8.dp)
    val RowRadius = RoundedCornerShape(8.dp)
    val ChipRadius = RoundedCornerShape(8.dp)
}
