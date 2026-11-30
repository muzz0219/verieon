package com.mozammil.verieon.ui.aurora

import com.mozammil.verieon.ui.ambient.AmbientPalette
import com.mozammil.verieon.ui.ambient.blendArgb
import kotlin.math.abs

/**
 * Aurora palette derivation (redesign Stage 2, Direction 2 — AURORA).
 *
 * The living aurora background is built from the current artwork's
 * palette ([AmbientPalette], the Stage 1 extraction — no second
 * extractor) plus the Mood Dial offset: violet → gold → deep teal.
 * The gradient must be VISIBLE, not subtle to the point of invisible,
 * so the stops keep real saturation; only the base stays near-black.
 *
 * Pure ARGB math (Longs, no Android/Compose dependency) so the
 * derivation is unit-tested on the JVM. UI converts with
 * `Color(argb)`.
 */

/** Warm gold anchor — clockwise on the dial warms toward this. */
const val AURORA_GOLD_ARGB: Long = 0xFFD4AF37

/** Cool violet anchor — counter-clockwise cools toward this. */
const val AURORA_VIOLET_ARGB: Long = 0xFF7C4DFF

/** Deep teal anchor — the third aurora band. */
const val AURORA_TEAL_ARGB: Long = 0xFF0D9488

/** Near-black base the aurora floats over (Aurora skin background). */
const val AURORA_BASE_ARGB: Long = 0xFF121016

/**
 * The three gradient stops of the aurora plus its base, all ARGB.
 * The UI draws them as slow-drifting radial washes over [baseArgb].
 */
data class AuroraStops(
    val violetArgb: Long,
    val goldArgb: Long,
    val tealArgb: Long,
    val baseArgb: Long = AURORA_BASE_ARGB,
)

/** RGB → HSV. Returns [hueDegrees 0..360, saturation 0..1, value 0..1]. */
fun argbToHsv(argb: Long): FloatArray {
    val r = ((argb shr 16) and 0xFF).toInt() / 255f
    val g = ((argb shr 8) and 0xFF).toInt() / 255f
    val b = (argb and 0xFF).toInt() / 255f
    val max = maxOf(r, g, b)
    val min = minOf(r, g, b)
    val delta = max - min
    val hue = when {
        delta == 0f -> 0f
        max == r -> 60f * (((g - b) / delta) % 6f)
        max == g -> 60f * ((b - r) / delta + 2f)
        else -> 60f * ((r - g) / delta + 4f)
    }
    val saturation = if (max == 0f) 0f else delta / max
    return floatArrayOf((hue + 360f) % 360f, saturation, max)
}

/** HSV → opaque ARGB. [hueDegrees] wraps; [saturation]/[value] clamp to 0..1. */
fun hsvToArgb(hueDegrees: Float, saturation: Float, value: Float): Long {
    val h = ((hueDegrees % 360f) + 360f) % 360f
    val s = saturation.coerceIn(0f, 1f)
    val v = value.coerceIn(0f, 1f)
    val c = v * s
    val x = c * (1f - abs((h / 60f) % 2f - 1f))
    val m = v - c
    val (r, g, b) = when {
        h < 60f -> Triple(c, x, 0f)
        h < 120f -> Triple(x, c, 0f)
        h < 180f -> Triple(0f, c, x)
        h < 240f -> Triple(0f, x, c)
        h < 300f -> Triple(x, 0f, c)
        else -> Triple(c, 0f, x)
    }
    fun channel(f: Float): Long = ((f + m) * 255f).toLong().coerceIn(0, 255)
    return (0xFF000000L) or (channel(r) shl 16) or (channel(g) shl 8) or channel(b)
}

/**
 * Move a hue toward a target hue along the shortest arc, by
 * [fraction] (0 = unchanged, 1 = the target). A fixed rotation
 * would move some colours *away* from the anchor (blue rotated
 * +45° heads toward violet, not gold) — moving toward the anchor
 * is what "warms toward gold / cools toward violet" means for any
 * starting artwork colour.
 */
fun moveHueToward(hueDegrees: Float, targetHue: Float, fraction: Float): Float {
    val delta = ((targetHue - hueDegrees + 540f) % 360f) - 180f
    val moved = hueDegrees + delta * fraction.coerceIn(0f, 1f)
    return ((moved % 360f) + 360f) % 360f
}

/** Shortest-arc distance between two hues, in degrees (0..180). */
fun hueDistanceDegrees(a: Float, b: Float): Float {
    val delta = ((a - b + 540f) % 360f) - 180f
    return abs(delta)
}

/**
 * Rotate a colour's hue toward a target hue (see [moveHueToward]),
 * keeping saturation and value.
 */
fun shiftHueToward(argb: Long, targetHue: Float, fraction: Float): Long {
    val (h, s, v) = argbToHsv(argb).let { Triple(it[0], it[1], it[2]) }
    return hsvToArgb(moveHueToward(h, targetHue, fraction), s, v)
}

/** Scale a colour's saturation by [factor] (0 = grey, 1 = unchanged). */
fun scaleSaturation(argb: Long, factor: Float): Long {
    val (h, s, v) = argbToHsv(argb).let { Triple(it[0], it[1], it[2]) }
    return hsvToArgb(h, s * factor.coerceIn(0f, 1f), v)
}

/**
 * Apply the Mood Dial offset to an artwork palette.
 *
 * - 0 (Artwork): the palette is returned unchanged.
 * - Clockwise (positive, toward Gold): the hue moves up to 60% of
 *   the way toward gold (45°) and saturation lifts slightly — the
 *   light warms, whatever the artwork's own hue was.
 * - Counter-clockwise (negative, toward Violet/Teal): the hue moves
 *   up to 60% of the way toward violet (270°) — the light cools.
 * - Mono (|offset| ≥ 0.9): saturation collapses toward grey; the
 *   gradient goes monochrome instead of naming a hue.
 */
fun applyMoodOffset(palette: AmbientPalette, offset: Float): AmbientPalette {
    val clamped = offset.coerceIn(-1f, 1f)
    if (clamped == 0f) return palette
    fun shift(argb: Long): Long {
        val monoBlend = ((abs(clamped) - 0.75f) / 0.25f).coerceIn(0f, 1f)
        val targetHue = if (clamped > 0f) 45f else 270f
        val moved = shiftHueToward(argb, targetHue, abs(clamped) * 0.6f)
        val warmed = scaleSaturation(moved, 1f + 0.15f * abs(clamped))
        return if (monoBlend > 0f) {
            blendArgb(warmed, scaleSaturation(warmed, 0.05f), monoBlend)
        } else {
            warmed
        }
    }
    val primary = shift(palette.primaryArgb)
    val glow = shift(palette.glowArgb)
    return AmbientPalette(
        primaryArgb = primary,
        secondaryArgb = blendArgb(primary, AURORA_BASE_ARGB, 0.55f),
        glowArgb = glow,
    )
}

/**
 * The aurora gradient stops for a palette at a dial offset: the
 * violet band leans on the (shifted) primary, the gold band on the
 * (shifted) glow, the teal band on the (shifted) secondary — so the
 * whole field follows the song AND the dial. The anchors keep the
 * field visibly violet → gold → teal even on a grey-ish artwork.
 */
fun auroraGradientStops(
    palette: AmbientPalette,
    moodOffset: Float = 0f,
): AuroraStops {
    val shifted = applyMoodOffset(palette, moodOffset)
    return AuroraStops(
        violetArgb = blendArgb(shifted.primaryArgb, AURORA_VIOLET_ARGB, 0.45f),
        // The gold band leans hard on its anchor (0.65): a blue
        // artwork must still read as a gold band, not a second blue.
        goldArgb = blendArgb(shifted.glowArgb, AURORA_GOLD_ARGB, 0.65f),
        tealArgb = blendArgb(shifted.secondaryArgb, AURORA_TEAL_ARGB, 0.50f),
    )
}

/**
 * Aurora stops for the plain-dark fallback (nothing playing yet):
 * the skin's own violet → gold → teal, so Aurora screens are never
 * flat dark — the skin is the light, not just a tint.
 */
fun defaultAuroraStops(): AuroraStops = auroraGradientStops(AmbientPalette.FALLBACK)
