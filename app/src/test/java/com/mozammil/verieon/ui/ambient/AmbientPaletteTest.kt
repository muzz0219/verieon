package com.mozammil.verieon.ui.ambient

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Redesign Stage 1 — the ambient palette.
 *
 * Pure JVM tests: the derivation is plain ARGB math, so the
 * palette, the plain-dark fallback and the crossfade rule are
 * verified without an emulator.
 */
class AmbientPaletteTest {

    private val redArt = 0xFFE04040L
    private val violetAccent = 0xFF7C4DFFL

    @Test
    fun `blend at zero returns the first colour`() {
        assertEquals(redArt, blendArgb(redArt, violetAccent, 0f))
    }

    @Test
    fun `blend at one returns the second colour`() {
        assertEquals(violetAccent, blendArgb(redArt, violetAccent, 1f))
    }

    @Test
    fun `blend at half averages each channel`() {
        // (0xE0 + 0x7C) / 2 = 0xAE, (0x40 + 0x4D) / 2 = 0x46,
        // (0x40 + 0xFF) / 2 = 0x9F.
        assertEquals(0xFFAE469FL, blendArgb(redArt, violetAccent, 0.5f))
    }

    @Test
    fun `derived palette keeps the artwork as the glow`() {
        val palette = deriveAmbientPalette(redArt, violetAccent)
        assertEquals(redArt, palette.glowArgb)
    }

    @Test
    fun `derived palette tints the primary toward the skin accent`() {
        val palette = deriveAmbientPalette(redArt, violetAccent)
        // Primary is between the artwork and the accent, not equal
        // to either: 35% of the way to violet.
        assertTrue(palette.primaryArgb != redArt)
        assertTrue(palette.primaryArgb != violetAccent)
        assertEquals(blendArgb(redArt, violetAccent, 0.35f), palette.primaryArgb)
    }

    @Test
    fun `derived palette darkens the secondary toward the background`() {
        val palette = deriveAmbientPalette(redArt, violetAccent)
        assertEquals(blendArgb(redArt, 0xFF121016, 0.55f), palette.secondaryArgb)
    }

    @Test
    fun `ambient off falls back to plain dark`() {
        assertEquals(
            AmbientPalette.FALLBACK,
            resolveAmbientPalette(redArt, ambientMode = false, reduceMotion = false, reduceTransparency = false, skinAccentArgb = violetAccent),
        )
    }

    @Test
    fun `no artwork falls back to plain dark`() {
        assertEquals(
            AmbientPalette.FALLBACK,
            resolveAmbientPalette(null, ambientMode = true, reduceMotion = false, reduceTransparency = false, skinAccentArgb = violetAccent),
        )
    }

    @Test
    fun `reduced motion falls back to plain dark`() {
        assertEquals(
            AmbientPalette.FALLBACK,
            resolveAmbientPalette(redArt, ambientMode = true, reduceMotion = true, reduceTransparency = false, skinAccentArgb = violetAccent),
        )
    }

    @Test
    fun `reduced transparency falls back to plain dark`() {
        assertEquals(
            AmbientPalette.FALLBACK,
            resolveAmbientPalette(redArt, ambientMode = true, reduceMotion = false, reduceTransparency = true, skinAccentArgb = violetAccent),
        )
    }

    @Test
    fun `ambient on with artwork derives the palette`() {
        val palette = resolveAmbientPalette(redArt, ambientMode = true, reduceMotion = false, reduceTransparency = false, skinAccentArgb = violetAccent)
        assertEquals(deriveAmbientPalette(redArt, violetAccent), palette)
    }

    @Test
    fun `fallback palette is flat dark`() {
        // Glow IS the background: no visible ambient at all.
        assertEquals(0xFF121016L, AmbientPalette.FALLBACK.glowArgb)
        assertEquals(0xFF121016L, AmbientPalette.FALLBACK.secondaryArgb)
    }

    @Test
    fun `crossfade is 600 ms normally and instant with reduced motion`() {
        assertEquals(600, ambientCrossfadeMs(reduceMotion = false))
        assertEquals(0, ambientCrossfadeMs(reduceMotion = true))
    }

    @Test
    fun `identical palettes do not differ`() {
        val palette = deriveAmbientPalette(redArt, violetAccent)
        assertFalse(paletteDiffers(palette, palette))
    }

    @Test
    fun `small channel changes within tolerance do not differ`() {
        val a = AmbientPalette(0xFF101010, 0xFF101010, 0xFF101010)
        val b = AmbientPalette(0xFF181818, 0xFF101010, 0xFF101010)
        assertFalse(paletteDiffers(a, b, tolerance = 8))
    }

    @Test
    fun `large channel changes do differ`() {
        val a = AmbientPalette(0xFF101010, 0xFF101010, 0xFF101010)
        val b = AmbientPalette(0xFF801010, 0xFF101010, 0xFF101010)
        assertTrue(paletteDiffers(a, b, tolerance = 8))
    }
}
