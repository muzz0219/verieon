package com.mozammil.verieon.model

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * fix/features-platform — canvas style keys round-trip through
 * DataStore; an unknown stored key falls back to WAVES so a bad
 * value can never leave the player without a canvas.
 */
class CanvasStyleTest {

    @Test
    fun `fromKey resolves every style`() {
        assertEquals(CanvasStyle.WAVES, CanvasStyle.fromKey("waves"))
        assertEquals(CanvasStyle.ORBS, CanvasStyle.fromKey("orbs"))
        assertEquals(CanvasStyle.BARS, CanvasStyle.fromKey("bars"))
    }

    @Test
    fun `fromKey falls back to WAVES for unknown or null keys`() {
        assertEquals(CanvasStyle.WAVES, CanvasStyle.fromKey("unknown"))
        assertEquals(CanvasStyle.WAVES, CanvasStyle.fromKey(null))
    }
}
