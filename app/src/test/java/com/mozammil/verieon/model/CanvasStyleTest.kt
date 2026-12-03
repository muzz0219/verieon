package com.mozammil.verieon.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * fix/features-platform — canvas style keys round-trip through
 * DataStore; an unknown stored key falls back to ORBS so a bad
 * value can never leave the player without a canvas. (WAVES was
 * removed 2 Dec 2026 — its lines cut across the player.)
 *
 * Per-skin motion (2 Dec 2026): motionForSkin maps a skin to one
 * of the three kept motions only where it matches; anything else
 * is null (leave the skin as it is).
 */
class CanvasStyleTest {

    @Test
    fun `fromKey resolves every style`() {
        assertEquals(CanvasStyle.ORBS, CanvasStyle.fromKey("orbs"))
        assertEquals(CanvasStyle.BARS, CanvasStyle.fromKey("bars"))
        assertEquals(CanvasStyle.AURORA_FLOW, CanvasStyle.fromKey("aurora_flow"))
        assertEquals(CanvasStyle.FIREFLIES, CanvasStyle.fromKey("fireflies"))
        assertEquals(CanvasStyle.SMOKE, CanvasStyle.fromKey("smoke"))
    }

    @Test
    fun `fromKey falls back to ORBS for unknown or null keys`() {
        assertEquals(CanvasStyle.ORBS, CanvasStyle.fromKey("waves"))
        assertEquals(CanvasStyle.ORBS, CanvasStyle.fromKey("unknown"))
        assertEquals(CanvasStyle.ORBS, CanvasStyle.fromKey(null))
    }

    @Test
    fun `motionForSkin maps only matching skins`() {
        assertEquals(CanvasStyle.AURORA_FLOW, CanvasStyle.motionForSkin("aurora"))
        assertEquals(CanvasStyle.AURORA_FLOW, CanvasStyle.motionForSkin("orbit"))
        assertEquals(CanvasStyle.AURORA_FLOW, CanvasStyle.motionForSkin("vinyl_flow"))
        assertEquals(CanvasStyle.SMOKE, CanvasStyle.motionForSkin("frost"))
        assertEquals(CanvasStyle.SMOKE, CanvasStyle.motionForSkin("deck"))
        assertEquals(CanvasStyle.FIREFLIES, CanvasStyle.motionForSkin("concert_stage"))
    }

    @Test
    fun `motionForSkin leaves unmatched skins alone`() {
        assertNull(CanvasStyle.motionForSkin("neon_grid"))
        assertNull(CanvasStyle.motionForSkin("clean_light"))
        assertNull(CanvasStyle.motionForSkin("waveform_live"))
        assertNull(CanvasStyle.motionForSkin("retro_cassette"))
        assertNull(CanvasStyle.motionForSkin("spotify_minimal"))
        assertNull(CanvasStyle.motionForSkin("unknown_skin"))
    }
}
