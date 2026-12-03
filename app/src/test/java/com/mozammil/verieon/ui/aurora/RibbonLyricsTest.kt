package com.mozammil.verieon.ui.aurora

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Redesign Stage 2 — ribbon-lyrics treatment.
 *
 * Pure JVM tests: the active line is full-size and fully opaque,
 * past lines fade into the aurora, upcoming lines stay readable,
 * and the auto-scroll keeps one line of look-ahead.
 */
class RibbonLyricsTest {

    @Test
    fun `active line is full size and fully opaque`() {
        assertEquals(1f, ribbonAlpha(3, 3), 0.001f)
        assertEquals(1f, ribbonScale(3, 3), 0.001f)
        assertTrue(isRibbonActive(3, 3))
    }

    @Test
    fun `past lines fade the further back they are`() {
        assertEquals(0.55f, ribbonAlpha(2, 3), 0.001f)
        assertEquals(0.35f, ribbonAlpha(1, 3), 0.001f)
        assertEquals(0.22f, ribbonAlpha(0, 3), 0.001f)
        assertTrue(ribbonAlpha(2, 3) > ribbonAlpha(1, 3))
        assertTrue(ribbonAlpha(1, 3) > ribbonAlpha(0, 3))
    }

    @Test
    fun `upcoming lines stay brighter than past lines`() {
        assertEquals(0.8f, ribbonAlpha(4, 3), 0.001f)
        assertEquals(0.55f, ribbonAlpha(5, 3), 0.001f)
        assertTrue(ribbonAlpha(4, 3) > ribbonAlpha(2, 3))
    }

    @Test
    fun `inactive lines are smaller than the active one`() {
        assertEquals(0.94f, ribbonScale(2, 3), 0.001f)
        assertEquals(0.94f, ribbonScale(4, 3), 0.001f)
        assertFalse(isRibbonActive(2, 3))
    }

    @Test
    fun `no active line means calm resting opacity everywhere`() {
        assertEquals(0.7f, ribbonAlpha(0, -1), 0.001f)
        assertEquals(0.7f, ribbonAlpha(5, -1), 0.001f)
        assertFalse(isRibbonActive(0, -1))
    }

    @Test
    fun `line progress ramps from zero to one across the line`() {
        assertEquals(0f, ribbonLineProgress(10_000L, 14_000L, 9_999L), 0.001f)
        assertEquals(0f, ribbonLineProgress(10_000L, 14_000L, 10_000L), 0.001f)
        assertEquals(0.5f, ribbonLineProgress(10_000L, 14_000L, 12_000L), 0.001f)
        assertEquals(1f, ribbonLineProgress(10_000L, 14_000L, 14_000L), 0.001f)
        assertEquals(1f, ribbonLineProgress(10_000L, 14_000L, 99_000L), 0.001f)
    }

    @Test
    fun `last line without a next line ramps over four seconds`() {
        assertEquals(0.5f, ribbonLineProgress(10_000L, null, 12_000L), 0.001f)
        assertEquals(1f, ribbonLineProgress(10_000L, null, 14_000L), 0.001f)
    }

    @Test
    fun `auto-scroll keeps one line of look-ahead`() {
        assertEquals(-1, ribbonAutoScrollIndex(-1))
        assertEquals(0, ribbonAutoScrollIndex(0))
        assertEquals(0, ribbonAutoScrollIndex(1))
        assertEquals(4, ribbonAutoScrollIndex(5))
    }

    @Test
    fun `tapping a ribbon seeks to its start, never negative`() {
        assertEquals(12_340L, ribbonSeekTarget(12_340L))
        assertEquals(0L, ribbonSeekTarget(-50L))
    }
}
