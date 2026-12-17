package com.mozammil.verieon.ui.ambient

import com.mozammil.verieon.ui.theme.DesignTokens
import kotlin.math.abs

/**
 * Ambient palette (redesign Stage 1 — directions-spec.md, fix for
 * "Home background too dark").
 *
 * The palette is extracted from the current track's artwork — the
 * SAME dominant-colour extraction Ambient Mode already uses
 * ([com.mozammil.verieon.ui.player.dominantArtworkColor] in
 * ArtworkColors.kt; no second extractor is written anywhere) — and
 * exposed as a StateFlow ([AmbientPaletteStore.palette]). The Home
 * background and the player glow both derive from it, so the whole
 * app is visibly alive with the song's colours instead of flat dark.
 *
 * Pure ARGB math (Longs, no Compose runtime) so the derivation is
 * unit-tested on the JVM. UI converts with `Color(argb)` and
 * animates the change over [DesignTokens.AmbientCrossfadeMs].
 */
data class AmbientPalette(
    /** Main artwork colour, tinted toward the active skin's accent. */
    val primaryArgb: Long,
    /** Darker companion colour for gradients. */
    val secondaryArgb: Long,
    /** Glow colour washed behind Home / the player. */
    val glowArgb: Long,
) {
    companion object {
        /**
         * Plain dark — the fallback when there is no artwork yet,
         * or when the system asks for reduced motion / reduced
         * transparency. The gradient is flat dark, the glow is the
         * background itself: no ambient, no motion. (Ambient Mode
         * is retired, 30 Nov 2026: song colours are always on.)
         */
        val FALLBACK = AmbientPalette(
            primaryArgb = 0xFF1D1A24,
            secondaryArgb = 0xFF121016,
            glowArgb = 0xFF121016,
        )
    }
}

/** Per-channel linear blend of two ARGB colours. Ratio 0 = [a], 1 = [b]. */
fun blendArgb(a: Long, b: Long, ratio: Float): Long {
    val r = ratio.coerceIn(0f, 1f)
    fun channel(shift: Int): Long {
        val ca = (a shr shift) and 0xFF
        val cb = (b shr shift) and 0xFF
        return (ca + ((cb - ca) * r)).toLong().coerceIn(0, 255)
    }
    return (0xFF000000L) or
        (channel(16) shl 16) or
        (channel(8) shl 8) or
        channel(0)
}

/**
 * Derive the palette from one artwork colour. The skin's signature
 * accent tints the primary (35%) so switching skins visibly shifts
 * the light even on the same song; the glow stays the pure artwork
 * colour, the secondary is the artwork darkened toward the app
 * background so gradients never band into grey.
 */
/** Boss order: the default ambient is RED, never grey. */
const val DEFAULT_AMBIENT_RED: Long = 0xFFC62828L

/**
 * Make an extracted artwork colour usable as a background wash.
 *
 * Root cause of the grey home (boss screenshot, 17 Dec): the
 * YouTube Music skin's accent is WHITE, and that white was the
 * publisher's default while art loaded — lerp(black, white) is
 * grey. Averaged poster colours also land muddy grey/brown.
 * So: near-grey / near-white / near-black extractions become the
 * default red, and weak colours get their saturation boosted
 * (channels pushed away from their mean) and brightness lifted
 * so the song colour is actually visible. Already-vivid colours
 * pass through unchanged.
 */
fun vividAmbientArgb(argb: Long): Long {
    val r = ((argb shr 16) and 0xFF).toInt()
    val g = ((argb shr 8) and 0xFF).toInt()
    val b = (argb and 0xFF).toInt()
    val maxC = maxOf(r, g, b)
    val minC = minOf(r, g, b)
    if (maxC - minC < 40) return DEFAULT_AMBIENT_RED
    var nr = r.toFloat(); var ng = g.toFloat(); var nb = b.toFloat()
    if (maxC - minC < 110) {
        val mean = (r + g + b) / 3f
        val factor = 1.7f
        nr = mean + (r - mean) * factor
        ng = mean + (g - mean) * factor
        nb = mean + (b - mean) * factor
    }
    val newMax = maxOf(nr, ng, nb)
    if (newMax in 1f..139f) {
        val scale = 150f / newMax
        nr *= scale; ng *= scale; nb *= scale
    }
    fun clamp(v: Float) = v.toInt().coerceIn(0, 255).toLong()
    return 0xFF000000L or (clamp(nr) shl 16) or (clamp(ng) shl 8) or clamp(nb)
}

/**
 * YouTube Music skin ambient (boss screenshots 17 Dec, second
 * round): the player top was STILL grey and Home had turned
 * Spotify-green. Grey came from the white accent used raw as
 * the player tint (lerp(black, white) = grey); green came from
 * muddy averaged artwork extraction landing green-dominant.
 * Boss rule for this skin: red by default, the song's own
 * vivid colour while playing, and NEVER a green wash — a
 * green-dominant extraction becomes the default red instead.
 */
fun ytmAmbientArgb(argb: Long): Long {
    val vivid = vividAmbientArgb(argb)
    val r = ((vivid shr 16) and 0xFF).toInt()
    val g = ((vivid shr 8) and 0xFF).toInt()
    val b = (vivid and 0xFF).toInt()
    return if (g > r + 20 && g > b + 20) DEFAULT_AMBIENT_RED else vivid
}

/** True for the YouTube Music skin's white accent. */
fun isWhiteAccentArgb(argb: Long): Boolean {
    val r = ((argb shr 16) and 0xFF).toInt()
    val g = ((argb shr 8) and 0xFF).toInt()
    val b = (argb and 0xFF).toInt()
    return r > 240 && g > 240 && b > 240
}

fun deriveAmbientPalette(artworkArgb: Long, skinAccentArgb: Long): AmbientPalette {
    if (isWhiteAccentArgb(skinAccentArgb)) {
        // YouTube Music skin: no accent tint at all (white tint =
        // grey wash, red tint = orange shift) — the primary and
        // glow are the song's vivid colour itself, green mapped
        // to the default red (see ytmAmbientArgb).
        val vivid = ytmAmbientArgb(artworkArgb)
        return AmbientPalette(
            primaryArgb = vivid,
            secondaryArgb = blendArgb(vivid, 0xFF121016, 0.55f),
            glowArgb = vivid,
        )
    }
    val vivid = vividAmbientArgb(artworkArgb)
    // A white/black skin accent must not wash the primary to grey.
    val accent = vividAmbientArgb(skinAccentArgb)
    val primary = blendArgb(vivid, accent, 0.35f)
    val secondary = blendArgb(vivid, 0xFF121016, 0.55f)
    return AmbientPalette(
        primaryArgb = primary,
        secondaryArgb = secondary,
        glowArgb = vivid,
    )
}

/**
 * Resolve the palette for the current state. Falls back to plain
 * dark ([AmbientPalette.FALLBACK]) when there is no artwork colour
 * yet, or when the system asks for reduced motion / reduced
 * transparency — the ambient must never fight an accessibility
 * setting. There is no Ambient Mode gate any more (retired
 * 30 Nov 2026): whenever a song plays, its colours drive Home.
 */
fun resolveAmbientPalette(
    artworkArgb: Long?,
    reduceMotion: Boolean,
    reduceTransparency: Boolean,
    skinAccentArgb: Long,
): AmbientPalette {
    if (reduceMotion || reduceTransparency || artworkArgb == null) {
        return AmbientPalette.FALLBACK
    }
    return deriveAmbientPalette(artworkArgb, skinAccentArgb)
}

/**
 * Crossfade duration for an ambient change: 600 ms normally, 0 ms
 * (an instant switch, no motion) when reduced motion is requested.
 */
fun ambientCrossfadeMs(reduceMotion: Boolean): Int =
    if (reduceMotion) 0 else DesignTokens.AmbientCrossfadeMs

/** True when two palettes differ by more than [tolerance] in any channel. */
fun paletteDiffers(a: AmbientPalette, b: AmbientPalette, tolerance: Int = 8): Boolean {
    fun differs(x: Long, y: Long): Boolean {
        for (shift in intArrayOf(16, 8, 0)) {
            val cx = ((x shr shift) and 0xFF).toInt()
            val cy = ((y shr shift) and 0xFF).toInt()
            if (abs(cx - cy) > tolerance) return true
        }
        return false
    }
    return differs(a.primaryArgb, b.primaryArgb) ||
        differs(a.secondaryArgb, b.secondaryArgb) ||
        differs(a.glowArgb, b.glowArgb)
}
