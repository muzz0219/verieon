package com.mozammil.verieon.ui.orbit

import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.roundToInt

/**
 * Orbit ring math (redesign Stage 3, Direction 1 — ORBIT).
 *
 * Pure JVM math for the orbit player — no Compose runtime, so it is
 * unit-tested directly. Angles are degrees, measured clockwise from
 * the top of the disc (12 o'clock = 0°, 3 o'clock = 90°). The
 * player converts to canvas angles (0° = east) only where it draws:
 * [polarPoint] subtracts 90° itself, and the progress arc hardcodes
 * a -90° start angle. Progress 0..1 maps to a full turn starting
 * at the top.
 *
 * Own code only.
 */

/**
 * Angle of 12 o'clock in the canvas convention (0° = east), for
 * [androidx.compose.foundation.Canvas] drawArc calls, which take
 * canvas angles. The public functions in this file all use
 * clockwise-from-top degrees instead.
 */
const val ORBIT_TOP_ANGLE_DEGREES = -90f

/** Haptic tick interval while scrubbing the inner ring, in seconds. */
const val ORBIT_SCRUB_TICK_SECONDS = 10L

/** Normalise any angle to [0, 360). */
fun normaliseAngle(angleDegrees: Float): Float {
    val mod = angleDegrees % 360f
    return if (mod < 0f) mod + 360f else mod
}

/** Progress 0..1 → angle clockwise from the top. */
fun progressToAngle(progress: Float): Float =
    normaliseAngle(progress.coerceIn(0f, 1f) * 360f)

/** Angle clockwise from the top → progress 0..1. */
fun angleToProgress(angleDegrees: Float): Float =
    (normaliseAngle(angleDegrees) / 360f).coerceIn(0f, 1f)

/**
 * Angle of a touch point relative to a centre, clockwise from the
 * top. [dx]/[dy] are the touch offset from the centre in pixels
 * (y grows downwards, as on screen).
 */
fun angleFromCenter(dx: Float, dy: Float): Float {
    // atan2 gives 0° = east, positive clockwise on screen.
    val eastDegrees = atan2(dy, dx) * 180f / PI.toFloat()
    return normaliseAngle(eastDegrees - ORBIT_TOP_ANGLE_DEGREES)
}

/**
 * Angle of the [index]-th queue dot on the middle ring, evenly
 * spaced starting at the top. The first upcoming song sits at
 * 12 o'clock; the rest follow clockwise in queue order.
 */
fun queueDotAngle(index: Int, count: Int): Float {
    if (count <= 0) return 0f
    return normaliseAngle(
        (index.coerceIn(0, count - 1).toFloat() / count) * 360f,
    )
}

/** Nearest queue-dot index for an angle (wraps around the ring). */
fun dotIndexForAngle(angleDegrees: Float, count: Int): Int {
    if (count <= 0) return 0
    val progress = angleToProgress(angleDegrees)
    return ((progress * count).roundToInt() % count)
}

/**
 * Reorder the queue by dragging a dot around the ring: the item at
 * [fromIndex] moves to the slot nearest [angleDegrees]. Returns the
 * list unchanged when the angle still points at the same slot.
 */
fun <T> reorderByAngle(
    items: List<T>,
    fromIndex: Int,
    angleDegrees: Float,
): List<T> {
    if (items.isEmpty() || fromIndex !in items.indices) return items
    val toIndex = dotIndexForAngle(angleDegrees, items.size)
    if (toIndex == fromIndex) return items
    return moveItem(items, fromIndex, toIndex)
}

/** Move the item at [from] to [to], shifting the items between. */
fun <T> moveItem(items: List<T>, from: Int, to: Int): List<T> {
    if (from !in items.indices || to !in items.indices || from == to) return items
    val mutable = items.toMutableList()
    val item = mutable.removeAt(from)
    mutable.add(to, item)
    return mutable
}

/**
 * The 10-second boundaries crossed while scrubbing from
 * [fromProgress] to [toProgress] of a track of [durationMs].
 * The player ticks haptically once per returned boundary. The
 * direction does not matter — scrubbing backwards over a boundary
 * ticks too. Empty when the duration is unknown.
 */
fun tickSecondsCrossed(
    fromProgress: Float,
    toProgress: Float,
    durationMs: Long,
): List<Long> {
    if (durationMs <= 0L) return emptyList()
    val fromSec = (fromProgress.coerceIn(0f, 1f) * durationMs / 1000f).toLong()
    val toSec = (toProgress.coerceIn(0f, 1f) * durationMs / 1000f).toLong()
    if (fromSec == toSec) return emptyList()
    val lo = minOf(fromSec, toSec)
    val hi = maxOf(fromSec, toSec)
    val ticks = mutableListOf<Long>()
    var boundary = ((lo / ORBIT_SCRUB_TICK_SECONDS) + 1) * ORBIT_SCRUB_TICK_SECONDS
    while (boundary <= hi) {
        ticks += boundary
        boundary += ORBIT_SCRUB_TICK_SECONDS
    }
    return ticks
}

/**
 * Disc rotation: one revolution per track length, pausing with the
 * music — the rotation IS the progress indicator, so it is exactly
 * progress × 360°, never a free-running spin.
 *
 * (Verdict fix, 30 Nov 2026: the player no longer feeds this
 * straight into the disc — position ticks are coarse, so the disc
 * visibly jumped. The player now drives a time-based Animatable at
 * this rate and uses this only to re-sync on track change /
 * pause-resume, so the function stays as the single source of
 * truth for the rate.)
 */
fun discRotationDegrees(progress: Float): Float =
    progress.coerceIn(0f, 1f) * 360f

/**
 * Clamp one coordinate of a dot centre inside its box, so the dot
 * can never paint outside the box — even if the disc box is
 * squeezed shorter than its content on a short screen. The dot
 * slides along the ring instead of overflowing onto the title or
 * transport rows below.
 */
fun clampDotCoordinate(value: Float, boxExtentPx: Float, dotRadiusPx: Float): Float =
    value.coerceIn(dotRadiusPx, (boxExtentPx - dotRadiusPx).coerceAtLeast(dotRadiusPx))
