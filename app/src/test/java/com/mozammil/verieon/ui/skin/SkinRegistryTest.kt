package com.mozammil.verieon.ui.skin

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Redesign Stage 1 — the skin registry.
 *
 * Pure JVM tests: the registry is plain data (ARGB Longs), so the
 * ten skins, the Spotify default and the unknown-key fallback are
 * verified without an emulator.
 */
class SkinRegistryTest {

    @Test
    fun `exactly eleven skins`() {
        assertEquals(11, SkinRegistry.allSkins.size)
    }

    @Test
    fun `skin keys are unique`() {
        val keys = SkinRegistry.allSkins.map { it.key }
        assertEquals(keys.size, keys.toSet().size)
    }

    @Test
    fun `default skin is Spotify`() {
        // v11 (2 Dec 2026, his order): Spotify is the main default
        // for fresh installs; Aurora stays available in the switcher.
        assertEquals("spotify_minimal", SkinRegistry.DEFAULT.key)
        assertEquals("Spotify Minimal", SkinRegistry.DEFAULT.name)
    }

    @Test
    fun `all eleven expected skins are present`() {
        val keys = SkinRegistry.allSkins.map { it.key }.toSet()
        assertEquals(
            setOf(
                "aurora", "orbit", "vinyl_flow", "deck", "neon_grid",
                "clean_light", "waveform_live", "concert_stage",
                "retro_cassette", "frost", "spotify_minimal",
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
    fun `unknown blank and null keys fall back to Spotify`() {
        assertEquals(SkinRegistry.SPOTIFY_MINIMAL, SkinRegistry.forKey("not-a-skin"))
        assertEquals(SkinRegistry.SPOTIFY_MINIMAL, SkinRegistry.forKey(""))
        assertEquals(SkinRegistry.SPOTIFY_MINIMAL, SkinRegistry.forKey("   "))
        assertEquals(SkinRegistry.SPOTIFY_MINIMAL, SkinRegistry.forKey(null))
    }

    @Test
    fun `all eleven skins have their full visuals in Stage 4`() {
        // Stage 4: every skin is real now — the seven TEMPORARY
        // FALLBACK skins from Stage 3 all got their own visuals
        // (see `ui/neon/`, `ui/cleanlight/`, `ui/waveform/`,
        // `ui/concert/`, `ui/frost/`, `ui/vinyl/`, `ui/cassette/`).
        for (skin in SkinRegistry.allSkins) {
            assertTrue("${skin.key} must have its full visuals", skin.visualsReady)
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
