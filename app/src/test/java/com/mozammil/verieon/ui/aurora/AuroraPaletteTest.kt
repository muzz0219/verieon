package com.mozammil.verieon.ui.aurora

import com.mozammil.verieon.ui.ambient.AmbientPalette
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
    fun `hue moves toward its anchor along the shortest arc`() {
        // Blue (210) to gold (45): the short way is -165, not +195.
        assertEquals(160.5f, moveHueToward(210f, 45f, 0.3f), 0.01f)
        assertEquals(45f, moveHueToward(210f, 45f, 1f), 0.01f)
        // Across the 0/360 seam: 350 to 10 goes forward through 0.
        assertEquals(0f, moveHueToward(350f, 10f, 0.5f), 0.01f)
        assertEquals(180f, hueDistanceDegrees(0f, 180f), 0.001f)
        assertEquals(20f, hueDistanceDegrees(350f, 10f), 0.001f)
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
        // A blue artwork colour (hue ~210) moves toward gold (45):
        // its distance to gold shrinks. A fixed rotation would move
        // blue the wrong way, so the assertion is on the distance.
        val palette = AmbientPalette(
            primaryArgb = 0xFF3A7BD5,
            secondaryArgb = 0xFF1A2A44,
            glowArgb = 0xFF3A7BD5,
        )
        val warmed = applyMoodOffset(palette, 0.5f)
        assertNotEquals(palette.primaryArgb, warmed.primaryArgb)
        assertTrue(
            "warmed hue ${hueOf(warmed.primaryArgb)} should be closer to gold " +
                "than ${hueOf(palette.primaryArgb)}",
            hueDistanceDegrees(hueOf(warmed.primaryArgb), 45f) <
                hueDistanceDegrees(hueOf(palette.primaryArgb), 45f),
        )
    }

    @Test
    fun `counter-clockwise offset cools the hue toward violet`() {
        // A gold artwork colour (hue ~45) moves toward violet (270):
        // its distance to violet shrinks.
        val palette = AmbientPalette(
            primaryArgb = 0xFFD4AF37,
            secondaryArgb = 0xFF3A2A10,
            glowArgb = 0xFFD4AF37,
        )
        val cooled = applyMoodOffset(palette, -0.5f)
        assertNotEquals(palette.primaryArgb, cooled.primaryArgb)
        assertTrue(
            "cooled hue ${hueOf(cooled.primaryArgb)} should be closer to violet " +
                "than ${hueOf(palette.primaryArgb)}",
            hueDistanceDegrees(hueOf(cooled.primaryArgb), 270f) <
                hueDistanceDegrees(hueOf(palette.primaryArgb), 270f),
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
