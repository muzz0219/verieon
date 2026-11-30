package com.mozammil.verieon.ui.player

import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * Contrast guard for Liquid Glass (ARCHITECTURE.md §11, Slice 2.1e;
 * beat-echo review T10/C4). Pure ARGB math — no Android or Compose
 * dependency, so it is unit-tested on the JVM.
 *
 * Rule: the glass never wins over legibility. Text on Now Playing
 * is white (the app is dark-first); the backdrop behind it is the
 * artwork tint washed over the dark theme background. If white text
 * on that backdrop would fall below the legibility floor
 * (WCAG AA for normal text, 4.5:1), a black scrim is darkened over
 * the glass until the ratio passes. The scrim alpha this returns
 * is the *minimum* that passes — the glass stays as visible as
 * readability allows.
 */

/** WCAG AA contrast floor for normal text. */
const val LIQUID_GLASS_MIN_CONTRAST = 4.5

/** Darkest the guard is allowed to make the scrim (glass still visible). */
const val LIQUID_GLASS_MAX_SCRIM_ALPHA = 0.85f

/** Relative luminance of an ARGB colour (WCAG 2.x definition). */
fun relativeLuminance(argb: Int): Double {
    fun channel(c: Int): Double {
        val s = c / 255.0
        return if (s <= 0.03928) s / 12.92 else ((s + 0.055) / 1.055).pow(2.4)
    }
    val r = channel((argb shr 16) and 0xFF)
    val g = channel((argb shr 8) and 0xFF)
    val b = channel(argb and 0xFF)
    return 0.2126 * r + 0.7152 * g + 0.0722 * b
}

/** WCAG contrast ratio between two ARGB colours (1.0–21.0). */
fun contrastRatio(foregroundArgb: Int, backgroundArgb: Int): Double {
    val l1 = relativeLuminance(foregroundArgb)
    val l2 = relativeLuminance(backgroundArgb)
    val lighter = max(l1, l2)
    val darker = min(l1, l2)
    return (lighter + 0.05) / (darker + 0.05)
}

/**
 * Composite a translucent colour over an opaque background colour.
 * Both ARGB; [foregroundAlpha] is 0..1. Result is opaque.
 */
fun compositeOver(foregroundArgb: Int, foregroundAlpha: Float, backgroundArgb: Int): Int {
    val a = foregroundAlpha.coerceIn(0f, 1f)
    fun mix(fg: Int, bg: Int): Int = (fg * a + bg * (1f - a)).toInt().coerceIn(0, 255)
    val r = mix((foregroundArgb shr 16) and 0xFF, (backgroundArgb shr 16) and 0xFF)
    val g = mix((foregroundArgb shr 8) and 0xFF, (backgroundArgb shr 8) and 0xFF)
    val b = mix(foregroundArgb and 0xFF, backgroundArgb and 0xFF)
    return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
}

/**
 * Smallest black-scrim alpha (0..[LIQUID_GLASS_MAX_SCRIM_ALPHA])
 * over [backdropArgb] that brings white text up to
 * [LIQUID_GLASS_MIN_CONTRAST]. Returns 0 when the backdrop already
 * passes (dark artwork), and the max when even the darkest allowed
 * scrim cannot pass (then the glass is at its darkest and the text
 * is still as readable as the floor allows).
 */
fun scrimAlphaForContrast(
    backdropArgb: Int,
    foregroundArgb: Int = 0xFFFFFFFF.toInt(),
    minRatio: Double = LIQUID_GLASS_MIN_CONTRAST,
    maxAlpha: Float = LIQUID_GLASS_MAX_SCRIM_ALPHA,
): Float {
    if (contrastRatio(foregroundArgb, backdropArgb) >= minRatio) return 0f
    var low = 0f
    var high = maxAlpha
    // Binary search: more scrim always darkens, so the ratio is
    // monotonic in alpha — 14 rounds pin it down to < 0.001.
    repeat(14) {
        val mid = (low + high) / 2f
        val darkened = compositeOver(0xFF000000.toInt(), mid, backdropArgb)
        if (contrastRatio(foregroundArgb, darkened) >= minRatio) high = mid else low = mid
    }
    return high
}

/** True when [foregroundArgb] text on [backdropArgb] meets the floor. */
fun passesContrast(
    foregroundArgb: Int,
    backdropArgb: Int,
    minRatio: Double = LIQUID_GLASS_MIN_CONTRAST,
): Boolean = contrastRatio(foregroundArgb, backdropArgb) >= minRatio
