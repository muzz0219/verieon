package com.mozammil.verieon.ui.player

import com.mozammil.verieon.model.LiquidGlassIntensity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Contrast guard + intensity tests (Slice 2.1e, beat-echo T10/C4).
 * Pure JVM tests — the guard is plain ARGB math on purpose, so the
 * legibility floor is verified without an emulator.
 */
class LiquidGlassContrastTest {

    @Test
    fun `white on black is 21 to 1`() {
        assertEquals(21.0, contrastRatio(0xFFFFFFFF.toInt(), 0xFF000000.toInt()), 0.01)
    }

    @Test
    fun `same colour is 1 to 1`() {
        assertEquals(1.0, contrastRatio(0xFFFFFFFF.toInt(), 0xFFFFFFFF.toInt()), 0.01)
    }

    @Test
    fun `dark backdrop needs no scrim`() {
        assertEquals(0f, scrimAlphaForContrast(0xFF121212.toInt()))
        assertTrue(passesContrast(0xFFFFFFFF.toInt(), 0xFF121212.toInt()))
    }

    @Test
    fun `bright yellow backdrop needs a scrim and then passes`() {
        val brightYellow = 0xFFFFEB3B.toInt()
        // White on bright yellow fails the 4.5 floor on its own.
        assertTrue(contrastRatio(0xFFFFFFFF.toInt(), brightYellow) < 4.5)
        val alpha = scrimAlphaForContrast(brightYellow)
        assertTrue("scrim should darken a bright backdrop", alpha > 0.2f)
        assertTrue("scrim must stay within the cap", alpha <= LIQUID_GLASS_MAX_SCRIM_ALPHA)
        val darkened = compositeOver(0xFF000000.toInt(), alpha, brightYellow)
        assertTrue(passesContrast(0xFFFFFFFF.toInt(), darkened))
    }

    @Test
    fun `white artwork backdrop needs a scrim and then passes`() {
        val white = 0xFFFFFFFF.toInt()
        val alpha = scrimAlphaForContrast(white)
        assertTrue(alpha > 0.5f)
        val darkened = compositeOver(0xFF000000.toInt(), alpha, white)
        assertTrue(passesContrast(0xFFFFFFFF.toInt(), darkened))
    }

    @Test
    fun `mid-tone artwork tint gets a partial scrim, not the max`() {
        // Light lavender: white text on it fails 4.5:1 on its own
        // (ratio ~2.7), so the guard must add a scrim — but far
        // from the darkest allowed one.
        val midLavender = 0xFFB388FF.toInt()
        assertTrue(contrastRatio(0xFFFFFFFF.toInt(), midLavender) < 4.5)
        val alpha = scrimAlphaForContrast(midLavender)
        assertTrue(alpha > 0f)
        assertTrue(alpha < LIQUID_GLASS_MAX_SCRIM_ALPHA)
        val darkened = compositeOver(0xFF000000.toInt(), alpha, midLavender)
        assertTrue(passesContrast(0xFFFFFFFF.toInt(), darkened))
    }

    @Test
    fun `composite over is opaque and monotonic`() {
        val tint = 0xFFFF0000.toInt()
        val half = compositeOver(tint, 0.5f, 0xFF000000.toInt())
        // 255 * 0.5 truncates to 127, not 128.
        assertEquals(0xFF7F0000.toInt(), half)
        val full = compositeOver(tint, 1f, 0xFF000000.toInt())
        assertEquals(tint, full)
    }

    @Test
    fun `intensity keys round-trip and scale up`() {
        assertEquals(LiquidGlassIntensity.MEDIUM, LiquidGlassIntensity.fromKey("medium"))
        assertEquals(LiquidGlassIntensity.LOW, LiquidGlassIntensity.fromKey("low"))
        assertEquals(LiquidGlassIntensity.HIGH, LiquidGlassIntensity.fromKey("high"))
        // Unknown / missing key falls back to the medium default.
        assertEquals(LiquidGlassIntensity.MEDIUM, LiquidGlassIntensity.fromKey("bogus"))
        assertEquals(LiquidGlassIntensity.MEDIUM, LiquidGlassIntensity.fromKey(null))
        // Blur radius and gloss both grow with intensity.
        assertTrue(LiquidGlassIntensity.LOW.blurRadius < LiquidGlassIntensity.MEDIUM.blurRadius)
        assertTrue(LiquidGlassIntensity.MEDIUM.blurRadius < LiquidGlassIntensity.HIGH.blurRadius)
        assertTrue(LiquidGlassIntensity.LOW.glossAlpha < LiquidGlassIntensity.MEDIUM.glossAlpha)
        assertTrue(LiquidGlassIntensity.MEDIUM.glossAlpha < LiquidGlassIntensity.HIGH.glossAlpha)
    }
}
