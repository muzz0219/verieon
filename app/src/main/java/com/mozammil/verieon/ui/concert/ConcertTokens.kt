package com.mozammil.verieon.ui.concert

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * Concert Stage skin tokens (redesign Stage 4 — CONCERT STAGE).
 *
 * Front-row energy: near-black warm background, deep red surfaces,
 * a signature stage red, amber stage light and purple beams, and
 * the ornate gold poster frame from the reference mockup. Big
 * condensed white titles, mono numerals, dotted amber progress.
 * Dark-first: every surface stays dark. Mirrors
 * [com.mozammil.verieon.ui.aurora.AuroraTokens].
 */
object ConcertTokens {
    /** Signature stage red — the accent, the LIVE dot, the rules. */
    val Red = Color(0xFFFF5252)

    /** Deep red for text on dark / secondary red. */
    val RedText = Color(0xFFFF8A80)

    /** Amber stage light — the dotted progress, the glowing play ring. */
    val Amber = Color(0xFFFFB300)

    /** Amber for text on dark. */
    val AmberText = Color(0xFFFFD54F)

    /** Purple stage beam. */
    val PurpleBeam = Color(0xFFB388FF)

    /** Ornate gold poster frame. */
    val GoldFrame = Color(0xFFD9B36A)

    /** Warm cream for poster-frame inner lines. */
    val Cream = Color(0xFFF5E6C8)

    /** Near-black warm background (registry bg #120B0B). */
    val Background = Color(0xFF120B0B)

    /** Card / surface colour (registry surface #221414). */
    val Surface = Color(0xFF221414)

    /** Lighter surface for the current / top card. */
    val SurfaceTop = Color(0xFF2E1B1B)

    /** Card border hairline. */
    val CardBorder = Color.White.copy(alpha = 0.14f)

    /** Gold poster-frame border. */
    val FrameBorder = GoldFrame.copy(alpha = 0.9f)

    /** Poster artwork radius (gold-framed poster). */
    val PosterRadius = 12.dp

    /** Shelf / search card radius. */
    val CardRadius = 16.dp

    /** Player poster radius. */
    val PlayerPosterRadius = 12.dp

    /** Up Next row height (68 dp) and the real gap between rows. */
    val QueueRowHeight = 68.dp
    val QueueRowGap = 12.dp

    /** Glowing play-button ring size. */
    val PlayRingSize = 80.dp

    /** Crowd silhouette strip height at the bottom of the player. */
    val CrowdStripHeight = 48.dp
}
