package com.mozammil.octave.ui.aurora

import com.mozammil.octave.ui.ambient.AmbientPalette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Redesign Stage 2 — aurora palette derivation.
 *
 * Pure JVM tests: HSV round-trips, the Mood Dial warming/cooling/
 * Mono shifts, and the violet → gold → teal gradient stops.
 */
class AuroraPaletteTest {

    private fun hueOf(argb: Long): Float = argbToHsv(argb)[0]
    private fun saturationOf(argb: Long): Float = argbToHsv(argb)[1]

    @Test
    fun `hsv round-trips the primary colours`() {
        // Pure red, green, blue survive the round trip.
        assertEquals(0xFFFF0000L, hsvToArgb(0f, 1f, 1f))
        assertEquals(0xFF00FF00L, hsvToArgb(120f, 1f, 1f))
        assertEquals(0xFF0000FFL, hsvToArgb(240f, 1f, 1f))
        assertEquals(0xFFFF0000L, hsvToArgb(360f, 1f, 1f))
    }

    @Test
    fun `hue wraps instead of breaking`() {
        assertEquals(hsvToArgb(0f, 1f, 1f), hsvToArgb(720f, 1f, 1f))
        assertEquals(hsvToArgb(350f, 1f, 1f), hsvToArgb(-10f, 1f, 1f))
    }

    @Test
    fun `zero offset leaves the palette unchanged`() {
        val palette = AmbientPalette(
            primaryArgb = 0xFF3A7BD5,
            secondaryArgb = 0xFF1A2A44,
            glowArgb = 0xFF3A7BD5,
        )
        assertEquals(palette, applyMoodOffset(palette, 0f))
    }

    @Test
    fun `clockwise offset warms the hue toward gold`() {
        // A blue artwork colour (hue ~210) rotates toward gold (45).
        val palette = AmbientPalette(
            primaryArgb = 0xFF3A7BD5,
            secondaryArgb = 0xFF1A2A44,
            glowArgb = 0xFF3A7BD5,
        )
        val warmed = applyMoodOffset(palette, 0.5f)
        assertNotEquals(palette.primaryArgb, warmed.primaryArgb)
        assertTrue(
            "warmed hue ${hueOf(warmed.primaryArgb)} should move from " +
                "${hueOf(palette.primaryArgb)} toward gold",
            hueOf(warmed.primaryArgb) < hueOf(palette.primaryArgb),
        )
    }

    @Test
    fun `counter-clockwise offset cools the hue toward violet`() {
        // A gold artwork colour (hue ~45) rotates away from gold.
        val palette = AmbientPalette(
            primaryArgb = 0xFFD4AF37,
            secondaryArgb = 0xFF3A2A10,
            glowArgb = 0xFFD4AF37,
        )
        val cooled = applyMoodOffset(palette, -0.5f)
        assertNotEquals(palette.primaryArgb, cooled.primaryArgb)
        assertTrue(
            "cooled hue ${hueOf(cooled.primaryArgb)} should move from " +
                "${hueOf(palette.primaryArgb)} toward violet",
            hueOf(cooled.primaryArgb) > hueOf(palette.primaryArgb),
        )
    }

    @Test
    fun `mono offset collapses saturation`() {
        val palette = AmbientPalette(
            primaryArgb = 0xFF3A7BD5,
            secondaryArgb = 0xFF1A2A44,
            glowArgb = 0xFFE5484D,
        )
        val mono = applyMoodOffset(palette, 1f)
        assertTrue(saturationOf(mono.primaryArgb) < 0.15f)
        assertTrue(saturationOf(mono.glowArgb) < 0.15f)
    }

    @Test
    fun `gradient stops are violet gold and teal over near-black`() {
        val palette = AmbientPalette(
            primaryArgb = 0xFF3A7BD5,
            secondaryArgb = 0xFF1A2A44,
            glowArgb = 0xFF3A7BD5,
        )
        val stops = auroraGradientStops(palette, 0f)
        assertEquals(AURORA_BASE_ARGB, stops.baseArgb)
        // Violet band sits in the violet hue range, teal in the teal range.
        assertTrue(hueOf(stops.violetArgb) in 230f..300f)
        assertTrue(hueOf(stops.tealArgb) in 150f..200f)
        // Gold band is warm.
        assertTrue(hueOf(stops.goldArgb) in 30f..60f)
        // The three bands are visibly different colours.
        assertNotEquals(stops.violetArgb, stops.goldArgb)
        assertNotEquals(stops.goldArgb, stops.tealArgb)
        assertNotEquals(stops.violetArgb, stops.tealArgb)
    }

    @Test
    fun `gradient stops follow the dial offset`() {
        val palette = AmbientPalette(
            primaryArgb = 0xFF3A7BD5,
            secondaryArgb = 0xFF1A2A44,
            glowArgb = 0xFF3A7BD5,
        )
        val plain = auroraGradientStops(palette, 0f)
        val warmed = auroraGradientStops(palette, 0.5f)
        assertNotEquals(plain.violetArgb, warmed.violetArgb)
        assertNotEquals(plain.goldArgb, warmed.goldArgb)
    }

    @Test
    fun `fallback palette still yields a visible aurora`() {
        val stops = defaultAuroraStops()
        assertNotEquals(stops.violetArgb, stops.baseArgb)
        assertNotEquals(stops.goldArgb, stops.baseArgb)
        assertNotEquals(stops.tealArgb, stops.baseArgb)
        assertTrue(saturationOf(stops.violetArgb) > 0.3f)
        assertTrue(saturationOf(stops.goldArgb) > 0.3f)
    }
}
