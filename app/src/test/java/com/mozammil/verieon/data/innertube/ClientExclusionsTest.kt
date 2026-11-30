package com.mozammil.verieon.data.innertube

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Hotfix 2.3 — per-track client exclusions (Echo's 10-minute
 * exclusion window, behaviour only, own code): a 403'd client is
 * refused for that track until the window ends, never retried
 * immediately; other clients and other tracks are unaffected.
 */
class ClientExclusionsTest {

    @Test
    fun `excluded client is refused until the window ends`() {
        val exclusions = ClientExclusions()
        exclusions.exclude("abc123", "ANDROID", untilMs = 10_000L)
        assertTrue(exclusions.isExcluded("abc123", "ANDROID", nowMs = 9_999L))
        assertFalse(exclusions.isExcluded("abc123", "ANDROID", nowMs = 10_000L))
    }

    @Test
    fun `other clients and other tracks are unaffected`() {
        val exclusions = ClientExclusions()
        exclusions.exclude("abc123", "ANDROID", untilMs = 10_000L)
        assertFalse(exclusions.isExcluded("abc123", "VISIONOS", nowMs = 5_000L))
        assertFalse(exclusions.isExcluded("def456", "ANDROID", nowMs = 5_000L))
    }

    @Test
    fun `prune drops expired exclusions`() {
        val exclusions = ClientExclusions()
        exclusions.exclude("abc123", "ANDROID", untilMs = 10_000L)
        exclusions.exclude("def456", "VISIONOS", untilMs = 100_000L)
        exclusions.prune(nowMs = 10_000L)
        assertFalse(exclusions.isExcluded("abc123", "ANDROID", nowMs = 10_001L))
        assertTrue(exclusions.isExcluded("def456", "VISIONOS", nowMs = 10_001L))
    }

    @Test
    fun `exclusion window is ten minutes`() {
        assertEquals(600_000L, ClientExclusions.EXCLUDE_MS)
    }
}
