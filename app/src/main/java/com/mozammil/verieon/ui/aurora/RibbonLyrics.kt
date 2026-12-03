package com.mozammil.verieon.ui.aurora

/**
 * Ribbon-lyrics math (redesign Stage 2, Direction 2 — AURORA).
 *
 * Synced lyrics are not a list — each line is a ribbon of text that
 * drifts upward and brightens as it is sung. The active line glows
 * gold at full size while past lines fade into the aurora; tapping a
 * ribbon seeks to that line.
 *
 * The active line itself is still selected by the existing
 * [com.mozammil.verieon.model.LrcParser.activeLineIndex] over the
 * existing synced-lyrics data source — this file only decides how
 * each line *looks* relative to the active one. Pure Kotlin, no
 * Android/Compose dependency, so the ribbon treatment is unit-tested
 * on the JVM.
 */

/**
 * Opacity of a lyric ribbon at [index] when [activeIndex] is the line
 * being sung (-1 = nothing active yet: every line sits at a calm
 * resting opacity). Past lines fade into the aurora the further back
 * they are; upcoming lines are dimmer than the active one but brighter
 * than the past, so the eye reads forward.
 */
fun ribbonAlpha(index: Int, activeIndex: Int): Float {
    if (activeIndex < 0) return 0.7f
    val distance = index - activeIndex
    return when {
        distance == 0 -> 1f
        distance == -1 -> 0.55f
        distance == -2 -> 0.35f
        distance < -2 -> 0.22f
        distance == 1 -> 0.8f
        distance == 2 -> 0.55f
        else -> 0.4f
    }
}

/**
 * Scale of a lyric ribbon: the active line is full size, every other
 * line sits slightly smaller so the sung line reads as the largest
 * thing on screen.
 */
fun ribbonScale(index: Int, activeIndex: Int): Float =
    if (index == activeIndex) 1f else 0.94f

/** True when the ribbon at [index] is the line being sung. */
fun isRibbonActive(index: Int, activeIndex: Int): Boolean =
    activeIndex >= 0 && index == activeIndex

/**
 * Brightness ramp *within* the active line: 0 at the line's start,
 * 1 at the next line's start (or at the line's end when it is the
 * last line). The ribbon brightens as it is sung, instead of
 * flipping on all at once. Returns 0 when the position is before
 * the line.
 */
fun ribbonLineProgress(
    lineStartMs: Long,
    nextStartMs: Long?,
    positionMs: Long,
): Float {
    if (positionMs < lineStartMs) return 0f
    val end = nextStartMs ?: (lineStartMs + 4_000L)
    if (end <= lineStartMs) return 1f
    return ((positionMs - lineStartMs).toFloat() / (end - lineStartMs).toFloat())
        .coerceIn(0f, 1f)
}

/**
 * The list index the ribbon view scrolls to: the active line with
 * one line of look-ahead above it, so the sung line never sits at
 * the very top edge. -1 when nothing is active yet (no scroll).
 */
fun ribbonAutoScrollIndex(activeIndex: Int): Int =
    if (activeIndex < 0) -1 else maxOf(0, activeIndex - 1)

/** The seek target for tapping a ribbon: its own start time. */
fun ribbonSeekTarget(lineStartMs: Long): Long = lineStartMs.coerceAtLeast(0L)
