package com.mozammil.verieon.ui.ytmusic

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * YouTube Music skin tokens (boss screenshots, 17 Dec 2026) —
 * reimplemented in our own code, Verieon branding only, no
 * YouTube assets/logos. Pure black canvas, white primary text,
 * #AAAAAA secondary, dark-grey chips/surfaces. NO fixed red
 * anywhere (boss order): the background tint comes from the
 * current song's artwork palette and crossfades on song change;
 * the only fixed accent is white.
 */
object YtMusicTokens {
    val Accent = Color.White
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
