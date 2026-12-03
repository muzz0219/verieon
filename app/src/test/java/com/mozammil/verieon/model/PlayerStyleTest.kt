package com.mozammil.verieon.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Player styles (ARCHITECTURE.md §9.1 Player, user-ordered 30 Nov
 * 2026). Pure-Kotlin mapping tests — no Android dependency, so they
 * run on the JVM in CI. The Compose layouts themselves are verified
 * by the green build + the user's phone check on the Stage 2 APK.
 */
class PlayerStyleTest {

    // --- Key mapping: unknown / missing keys fall back to the default,
    // so a bad stored value can never break the player. ---------------

    @Test
    fun `player_style defaults to material`() {
        assertEquals(PlayerStyle.MATERIAL, PlayerStyle.fromKey(null))
        assertEquals(PlayerStyle.MATERIAL, PlayerStyle.fromKey("bogus"))
        assertEquals(PlayerStyle.FULL_ART, PlayerStyle.fromKey("full_art"))
        assertEquals(PlayerStyle.APPLE, PlayerStyle.fromKey("apple"))
    }

    @Test
    fun `player_background defaults to blurred artwork`() {
        assertEquals(PlayerBackground.BLURRED_ARTWORK, PlayerBackground.fromKey(null))
        assertEquals(PlayerBackground.BLURRED_ARTWORK, PlayerBackground.fromKey("bogus"))
        assertEquals(PlayerBackground.GRADIENT, PlayerBackground.fromKey("gradient"))
        assertEquals(PlayerBackground.MINIMAL, PlayerBackground.fromKey("minimal"))
    }

    @Test
    fun `artwork size and corner radius default to large and medium`() {
        assertEquals(ArtworkSize.LARGE, ArtworkSize.fromKey(null))
        assertEquals(ArtworkSize.SMALL, ArtworkSize.fromKey("small"))
        assertEquals(ArtworkCornerRadius.MEDIUM, ArtworkCornerRadius.fromKey(null))
        assertEquals(20, ArtworkCornerRadius.MEDIUM.dp)
        assertEquals(8, ArtworkCornerRadius.SMALL.dp)
        assertEquals(28, ArtworkCornerRadius.LARGE.dp)
    }

    // --- Backdrop resolution: Full-art always uses the artwork. -----

    @Test
    fun `full-art always renders the artwork whatever the background says`() {
        PlayerBackground.entries.forEach { background ->
            assertEquals(
                PlayerBackdrop.ARTWORK_FULLSCREEN,
                resolvePlayerBackdrop(PlayerStyle.FULL_ART, background),
            )
        }
    }

    @Test
    fun `material and apple follow the background setting`() {
        assertEquals(
            PlayerBackdrop.BLURRED_ARTWORK,
            resolvePlayerBackdrop(PlayerStyle.MATERIAL, PlayerBackground.BLURRED_ARTWORK),
        )
        assertEquals(
            PlayerBackdrop.GRADIENT,
            resolvePlayerBackdrop(PlayerStyle.MATERIAL, PlayerBackground.GRADIENT),
        )
        assertEquals(
            PlayerBackdrop.PLAIN,
            resolvePlayerBackdrop(PlayerStyle.APPLE, PlayerBackground.MINIMAL),
        )
        assertEquals(
            PlayerBackdrop.BLURRED_ARTWORK,
            resolvePlayerBackdrop(PlayerStyle.APPLE, PlayerBackground.BLURRED_ARTWORK),
        )
    }

    // --- Liquid Glass: Material only, never on minimal. -------------

    @Test
    fun `glass applies only to material on a non-minimal backdrop`() {
        assertTrue(
            glassApplies(PlayerStyle.MATERIAL, PlayerBackground.BLURRED_ARTWORK, true),
        )
        assertTrue(
            glassApplies(PlayerStyle.MATERIAL, PlayerBackground.GRADIENT, true),
        )
        assertFalse(
            glassApplies(PlayerStyle.MATERIAL, PlayerBackground.MINIMAL, true),
        )
        assertFalse(
            glassApplies(PlayerStyle.MATERIAL, PlayerBackground.BLURRED_ARTWORK, false),
        )
        assertFalse(
            glassApplies(PlayerStyle.APPLE, PlayerBackground.BLURRED_ARTWORK, true),
        )
        assertFalse(
            glassApplies(PlayerStyle.FULL_ART, PlayerBackground.BLURRED_ARTWORK, true),
        )
    }
}
