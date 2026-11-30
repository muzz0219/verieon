package com.mozammil.verieon.model

/**
 * Liquid Glass intensity (ARCHITECTURE.md §11, Slice 2.1e).
 * One setting, three levels — the blur radius and gloss strength
 * both scale with it. The blur runs on a downscaled copy of the
 * artwork, so the radii below are in downscaled pixels.
 */
enum class LiquidGlassIntensity(
    val key: String,
    /** Blur radius applied to the downscaled artwork. */
    val blurRadius: Int,
    /** Width of the downscaled artwork copy (height scales). */
    val downscaleWidth: Int,
    /** Alpha of the glossy top-edge light streak. */
    val glossAlpha: Float,
    /** Alpha of the artwork tint wash over the blurred backdrop. */
    val tintAlpha: Float,
) {
    LOW("low", blurRadius = 4, downscaleWidth = 48, glossAlpha = 0.10f, tintAlpha = 0.22f),
    MEDIUM("medium", blurRadius = 8, downscaleWidth = 64, glossAlpha = 0.20f, tintAlpha = 0.32f),
    HIGH("high", blurRadius = 14, downscaleWidth = 96, glossAlpha = 0.32f, tintAlpha = 0.42f);

    companion object {
        fun fromKey(key: String?): LiquidGlassIntensity =
            entries.firstOrNull { it.key == key } ?: MEDIUM
    }
}
