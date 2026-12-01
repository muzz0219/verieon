package com.mozammil.verieon.ui.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Mini-player style picker (1 Dec 2026): resolution + option list.
 * Pure JVM tests.
 */
class MiniPlayerStyleTest {

    @Test
    fun `default is skin`() {
        assertEquals("skin", MiniPlayerStyle.SKIN_DEFAULT)
        assertEquals("mini_player_style", MiniPlayerStyle.PREF_KEY)
    }

    @Test
    fun `skin default resolves to the current skin`() {
        assertEquals("aurora", MiniPlayerStyle.resolve("aurora", "skin"))
        assertEquals("frost", MiniPlayerStyle.resolve("frost", "skin"))
        assertEquals("neon_grid", MiniPlayerStyle.resolve("neon_grid", null))
        assertEquals("orbit", MiniPlayerStyle.resolve("orbit", ""))
    }

    @Test
    fun `a pinned style wins over the current skin`() {
        assertEquals("neon_grid", MiniPlayerStyle.resolve("aurora", "neon_grid"))
        assertEquals("clean_light", MiniPlayerStyle.resolve("frost", "clean_light"))
    }

    @Test
    fun `an unknown stored value falls back to the skin`() {
        assertEquals("aurora", MiniPlayerStyle.resolve("aurora", "not_a_style"))
    }

    @Test
    fun `picker lists skin default plus one entry per skin`() {
        val options = MiniPlayerStyle.allOptions
        assertEquals(12, options.size)
        assertEquals("skin", options.first().key)
        assertEquals("Skin default", options.first().displayName)
        val skinKeys = options.drop(1).map { it.key }
        assertEquals(
            listOf(
                "aurora", "orbit", "vinyl_flow", "deck", "neon_grid",
                "clean_light", "waveform_live", "concert_stage",
                "retro_cassette", "frost", "spotify_minimal",
            ),
            skinKeys,
        )
        assertTrue(MiniPlayerStyle.styleKeys.containsAll(skinKeys))
    }

    @Test
    fun `display names name the skin`() {
        assertEquals("Skin default", MiniPlayerStyle.displayName("skin"))
        assertEquals("Skin default", MiniPlayerStyle.displayName(null))
        assertEquals("Neon Grid", MiniPlayerStyle.displayName("neon_grid"))
        assertEquals("Retro Cassette", MiniPlayerStyle.displayName("retro_cassette"))
    }
}
