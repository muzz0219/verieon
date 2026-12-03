package com.mozammil.verieon.ui.aurora

import kotlin.math.PI
import kotlin.math.atan2

/**
 * Mood Dial math (redesign Stage 2, Direction 2 — AURORA,
 * directions-spec.md).
 *
 * The dial is a circular control that shifts the whole app's ambient
 * palette in real time. Its default position is "From artwork" (the
 * palette extracted from the playing song). Dragging clockwise warms
 * the palette toward gold/amber; counter-clockwise cools it toward
 * violet/teal. The artwork stays the same — only the light around it
 * changes.
 *
 * Pure Kotlin, no Android/Compose dependency, so the angle/offset
 * mapping and the 8 named stops are unit-tested on the JVM.
 *
 * Geometry: angles are degrees, 0 = top (12 o'clock), increasing
 * clockwise. The offset is the dial position in [-1, 1]: 0 is
 * Artwork, +1 is Mono reached clockwise, -1 is Mono reached
 * counter-clockwise (the same stop from either side — the dial is a
 * circle, so the two ends meet).
 */
enum class MoodTag(val key: String, val label: String) {
    FOCUS("focus", "Focus"),
    WORKOUT("workout", "Workout"),
    NIGHT("night", "Night");

    companion object {
        fun fromKey(key: String?): MoodTag =
            entries.firstOrNull { it.key == key } ?: FOCUS
    }
}

/** One of the 8 named stops on the dial, with its haptic tick. */
enum class MoodDialStop(val label: String, val offset: Float) {
    ARTWORK("Artwork", 0f),
    EMBER("Ember", 0.25f),
    GOLD("Gold", 0.5f),
    ROSE("Rose", 0.75f),
    MONO("Mono", 1f),
    MIDNIGHT("Midnight", -0.75f),
    TEAL("Teal", -0.5f),
    VIOLET("Violet", -0.25f);

    companion object {
        /** All stops in dial order, clockwise from the top. */
        val inDialOrder: List<MoodDialStop> = listOf(
            ARTWORK, EMBER, GOLD, ROSE, MONO, MIDNIGHT, TEAL, VIOLET,
        )
    }
}

/** Normalise any angle to [0, 360). */
fun normaliseAngle(angleDegrees: Float): Float {
    var angle = angleDegrees % 360f
    if (angle < 0f) angle += 360f
    return angle
}

/**
 * Dial offset for a drag angle. 0° (top) = 0 (Artwork); 90° (right) =
 * +0.5 (Gold); 180° (bottom) = ±1 (Mono); 270° (left) = -0.5 (Teal).
 */
fun offsetForAngle(angleDegrees: Float): Float {
    val angle = normaliseAngle(angleDegrees)
    return if (angle <= 180f) angle / 180f else (angle - 360f) / 180f
}

/** Drag angle for a dial offset in [-1, 1]. Inverse of [offsetForAngle]. */
fun angleForOffset(offset: Float): Float {
    val clamped = offset.coerceIn(-1f, 1f)
    return if (clamped >= 0f) clamped * 180f else 360f + clamped * 180f
}

/**
 * Drag angle for a touch point relative to the dial centre
 * ([dx], [dy] in px, y growing downward). 0° is straight up.
 */
fun angleForPoint(dx: Float, dy: Float): Float {
    val radians = atan2(dx.toDouble(), -dy.toDouble())
    return normaliseAngle((radians * 180.0 / PI).toFloat())
}

/** Circular distance between two offsets on the [-1, 1] dial. */
fun dialDistance(a: Float, b: Float): Float {
    val direct = kotlin.math.abs(a - b)
    return minOf(direct, 2f - direct)
}

/** Nearest named stop to [offset] (Mono is one stop, reached either way). */
fun stopForOffset(offset: Float): MoodDialStop {
    val clamped = offset.coerceIn(-1f, 1f)
    return MoodDialStop.inDialOrder.minByOrNull { dialDistance(clamped, it.offset) }
        ?: MoodDialStop.ARTWORK
}

/** Nearest named stop to a drag angle. */
fun stopForAngle(angleDegrees: Float): MoodDialStop =
    stopForOffset(offsetForAngle(angleDegrees))

/**
 * True when the dial sits on (or next to) Mono — the palette is
 * desaturated there, so the UI can say so instead of naming a hue.
 */
fun isMonoOffset(offset: Float): Boolean =
    kotlin.math.abs(offset.coerceIn(-1f, 1f)) >= 0.9f

/**
 * The offset a mood starts at before the user has ever dragged the
 * dial for it: Artwork for every mood. The app learns the user's
 * light signature from their drags — nothing is presumed ("your
 * Night is deep violet" is learned, not assumed).
 */
fun defaultOffsetForMood(@Suppress("UNUSED_PARAMETER") tag: MoodTag): Float = 0f
