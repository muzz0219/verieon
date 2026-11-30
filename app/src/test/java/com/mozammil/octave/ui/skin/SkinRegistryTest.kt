package com.mozammil.octave.ui.skin

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Redesign Stage 1 — the skin registry.
 *
 * Pure JVM tests: the registry is plain data (ARGB Longs), so the
 * ten skins, the Aurora default and the unknown-key fallback are
 * verified without an emulator.
 */
class SkinRegistryTest {

    @Test
    fun `exactly ten skins`() {
        assertEquals(10, SkinRegistry.allSkins.size)
    }

    @Test
    fun `skin keys are unique`() {
        val keys = SkinRegistry.allSkins.map { it.key }
        assertEquals(keys.size, keys.toSet().size)
    }

    @Test
    fun `default skin is Aurora`() {
        assertEquals("aurora", SkinRegistry.DEFAULT.key)
        assertEquals("Aurora", SkinRegistry.DEFAULT.name)
    }

    @Test
    fun `all ten expected skins are present`() {
        val keys = SkinRegistry.allSkins.map { it.key }.toSet()
        assertEquals(
            setOf(
                "aurora", "orbit", "vinyl_flow", "deck", "neon_grid",
                "clean_light", "waveform_live", "concert_stage",
                "retro_cassette", "frost",
            ),
            keys,
        )
    }

    @Test
    fun `every skin has a name a description and three preview swatches`() {
        for (skin in SkinRegistry.allSkins) {
            assertTrue("name blank for ${skin.key}", skin.name.isNotBlank())
            assertTrue("description blank for ${skin.key}", skin.description.isNotBlank())
            assertEquals("preview swatches for ${skin.key}", 3, skin.previewArgb.size)
        }
    }

    @Test
    fun `forKey resolves every skin by its key`() {
        for (skin in SkinRegistry.allSkins) {
            assertEquals(skin, SkinRegistry.forKey(skin.key))
        }
    }

    @Test
    fun `unknown blank and null keys fall back to Aurora`() {
        assertEquals(SkinRegistry.AURORA, SkinRegistry.forKey("not-a-skin"))
        assertEquals(SkinRegistry.AURORA, SkinRegistry.forKey(""))
        assertEquals(SkinRegistry.AURORA, SkinRegistry.forKey("   "))
        assertEquals(SkinRegistry.AURORA, SkinRegistry.forKey(null))
    }

    @Test
    fun `Aurora, Orbit and Deck have their full visuals in Stage 3`() {
        // Stage 3: Orbit and Deck are real skins now; the other seven
        // stay TEMPORARY FALLBACK — they render with Aurora's layout
        // until their own skin stage lands (Stage 4).
        val ready = setOf("aurora", "orbit", "deck")
        for (skin in SkinRegistry.allSkins) {
            if (skin.key in ready) {
                assertTrue("${skin.key} must have its full visuals", skin.visualsReady)
            } else {
                assertFalse("${skin.key} must be a temporary fallback", skin.visualsReady)
            }
        }
    }

    @Test
    fun `every skin is dark-first`() {
        // All backgrounds are near-black (each channel < 0x30).
        for (skin in SkinRegistry.allSkins) {
            val bg = skin.backgroundArgb
            val r = ((bg shr 16) and 0xFF).toInt()
            val g = ((bg shr 8) and 0xFF).toInt()
            val b = (bg and 0xFF).toInt()
            assertTrue("${skin.key} background too light: $r,$g,$b", r < 0x30 && g < 0x30 && b < 0x30)
        }
    }

    @Test
    fun `aurora skin carries its Stage 2 tokens`() {
        // Redesign Stage 2: gold accent, glass fill, 16 dp shelf
        // cards, 24 dp player + hero cards.
        val aurora = SkinRegistry.AURORA
        assertTrue(aurora.visualsReady)
        assertEquals(0xFFD4AF37L, aurora.goldArgb)
        assertEquals(16, aurora.cardRadiusDp)
        assertEquals(24, aurora.playerRadiusDp)
        assertEquals(24, aurora.heroRadiusDp)
    }
}
