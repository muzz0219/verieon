package com.mozammil.verieon.ui.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.ui.unit.dp

/**
 * Shared design tokens (redesign Stage 1 — directions-spec.md,
 * "Shared design tokens", fix #5: every screen sorted).
 *
 * One spacing scale, one type scale, one easing — every screen
 * draws from here so a direction/skin can never drift the layout.
 *
 * - Spacing scale: 4 / 8 / 12 / 16 / 20 / 24 / 32 dp only.
 * - Screen side padding 20 dp; section gap 24 dp; card inner
 *   padding 16 dp; row vertical padding 12 dp minimum (never 8 dp
 *   on a tappable row); touch targets >= 48 dp.
 * - Type: Display (Cormorant Garamond Bold, see Type.kt) for screen
 *   titles and section headings only; system sans SemiBold for
 *   sub-headings; system sans Regular for body.
 * - Motion: one easing everywhere — cubic-bezier(0.2, 0, 0, 1) —
 *   220-320 ms for UI, 450-600 ms for screen transitions; artwork
 *   crossfades on track change; no motion without a state change
 *   behind it; reduced-motion / reduced-transparency fall back to
 *   plain dark (see AmbientPalette).
 */
object DesignTokens {
    val Space4 = 4.dp
    val Space8 = 8.dp
    val Space12 = 12.dp
    val Space16 = 16.dp
    val Space20 = 20.dp
    val Space24 = 24.dp
    val Space32 = 32.dp

    /** Screen side padding. */
    val ScreenPadding = 20.dp

    /** Gap between sections on a screen. */
    val SectionGap = 24.dp

    /** Inner padding of a card. */
    val CardPadding = 16.dp

    /** Minimum vertical padding of a tappable row. */
    val RowVerticalPadding = 12.dp

    /** Minimum touch-target size. */
    val MinTouchTarget = 48.dp

    /** Up Next row height (fix #4): 64-68 dp tall. */
    val QueueRowMinHeight = 64.dp

    /** Artwork size on a 56-64 dp song row. */
    val RowArtworkSize = 56.dp

    /** Drag grip touch target in Up Next (fix #4). */
    val DragGripSize = 48.dp

    /** The one easing: cubic-bezier(0.2, 0, 0, 1). */
    val StandardEasing = CubicBezierEasing(0.2f, 0f, 0f, 1f)

    /** UI animation window, milliseconds. */
    const val UiAnimationFastMs = 220
    const val UiAnimationMs = 320

    /** Screen-transition window, milliseconds. */
    const val TransitionAnimationMs = 450
    const val TransitionAnimationSlowMs = 600

    /** Artwork / ambient crossfade on track change, milliseconds. */
    const val AmbientCrossfadeMs = 600
}
