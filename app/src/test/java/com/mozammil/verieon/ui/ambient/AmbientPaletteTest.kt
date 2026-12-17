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
    fun `artwork derives the palette with no toggle to turn it off`() {
        // Ambient Mode is retired (30 Nov 2026): song colours are
        // always on — there is no "off" state any more, only the
        // no-artwork / accessibility fallbacks below.
        val palette = resolveAmbientPalette(redArt, reduceMotion = false, reduceTransparency = false, skinAccentArgb = violetAccent)
        assertEquals(deriveAmbientPalette(redArt, violetAccent), palette)
    }

    @Test
    fun `no artwork falls back to plain dark`() {
        assertEquals(
            AmbientPalette.FALLBACK,
            resolveAmbientPalette(null, reduceMotion = false, reduceTransparency = false, skinAccentArgb = violetAccent),
        )
    }

    @Test
    fun `reduced motion falls back to plain dark`() {
        assertEquals(
            AmbientPalette.FALLBACK,
            resolveAmbientPalette(redArt, reduceMotion = true, reduceTransparency = false, skinAccentArgb = violetAccent),
        )
    }

    @Test
    fun `reduced transparency falls back to plain dark`() {
        assertEquals(
            AmbientPalette.FALLBACK,
            resolveAmbientPalette(redArt, reduceMotion = false, reduceTransparency = true, skinAccentArgb = violetAccent),
        )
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
    fun `white accent default never makes grey - becomes red`() {
        // Boss screenshot 17 Dec: YTM accent is white, published
        // while art loads, lerp(black, white) = grey home.
        assertEquals(DEFAULT_AMBIENT_RED, vividAmbientArgb(0xFFFFFFFFL))
        assertEquals(DEFAULT_AMBIENT_RED, vividAmbientArgb(0xFF808080L))
        assertEquals(DEFAULT_AMBIENT_RED, vividAmbientArgb(0xFF121016L))
        val palette = deriveAmbientPalette(0xFFFFFFFFL, 0xFFFFFFFFL)
        assertEquals(DEFAULT_AMBIENT_RED, palette.glowArgb)
    }

    @Test
    fun `vivid song colour passes through unchanged`() {
        assertEquals(redArt, vividAmbientArgb(redArt))
        assertEquals(0xFF1E88E5L, vividAmbientArgb(0xFF1E88E5L))
    }

    @Test
    fun `muddy weak colour gets saturation boosted`() {
        val muddy = 0xFF8A7A72L
        val vivid = vividAmbientArgb(muddy)
        val r = ((vivid shr 16) and 0xFF).toInt()
        val g = ((vivid shr 8) and 0xFF).toInt()
        val b = (vivid and 0xFF).toInt()
        assertTrue(maxOf(r, g, b) - minOf(r, g, b) > 40)
    }

    @Test
    fun `ytm green extraction becomes red, never Spotify green`() {
        // Boss screenshot 17 Dec: YT skin Home turned green.
        assertEquals(DEFAULT_AMBIENT_RED, ytmAmbientArgb(0xFF1DB954L))
        assertEquals(DEFAULT_AMBIENT_RED, ytmAmbientArgb(0xFF2E7D32L))
        assertEquals(DEFAULT_AMBIENT_RED, ytmAmbientArgb(0xFFFFFFFFL))
    }

    @Test
    fun `ytm vivid song colour passes through`() {
        // Charlie Puth yellow art must stay yellow, not grey.
        assertEquals(0xFFFFEB00L, ytmAmbientArgb(0xFFFFEB00L))
        assertEquals(0xFF1E88E5L, ytmAmbientArgb(0xFF1E88E5L))
        assertEquals(redArt, ytmAmbientArgb(redArt))
    }

    @Test
    fun `ytm white accent palette is pure song colour, no grey tint`() {
        val yellow = deriveAmbientPalette(0xFFFFEB00L, 0xFFFFFFFFL)
        assertEquals(0xFFFFEB00L, yellow.glowArgb)
        assertEquals(0xFFFFEB00L, yellow.primaryArgb)
        val green = deriveAmbientPalette(0xFF1DB954L, 0xFFFFFFFFL)
        assertEquals(DEFAULT_AMBIENT_RED, green.glowArgb)
        assertEquals(DEFAULT_AMBIENT_RED, green.primaryArgb)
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
