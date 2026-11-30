package com.mozammil.verieon.domain.downloads

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** R-CACHE (Slice 2.3, ARCHITECTURE.md §9.5): the alert fires only
 * when it is on, the threshold is sane, and the cache is over it. */
class CacheAlertsTest {

    @Test
    fun `alerts when cache is over the threshold`() {
        assertTrue(CacheAlerts.shouldAlert(1_500_000_000, 1_000_000_000, true))
    }

    @Test
    fun `no alert when cache is under the threshold`() {
        assertFalse(CacheAlerts.shouldAlert(500_000_000, 1_000_000_000, true))
    }

    @Test
    fun `no alert when exactly at the threshold`() {
        assertFalse(CacheAlerts.shouldAlert(1_000_000_000, 1_000_000_000, true))
    }

    @Test
    fun `no alert when alerts are off`() {
        assertFalse(CacheAlerts.shouldAlert(9_999_999_999, 1_000_000_000, false))
    }

    @Test
    fun `no alert for a zero or negative threshold`() {
        assertFalse(CacheAlerts.shouldAlert(9_999_999_999, 0, true))
        assertFalse(CacheAlerts.shouldAlert(9_999_999_999, -5, true))
    }

    @Test
    fun `threshold megabytes convert to bytes`() {
        assertEquals(1_024_000_000L, CacheAlerts.thresholdBytes(1024))
        assertEquals(256_000_000L, CacheAlerts.thresholdBytes(256))
    }

    private fun assertEquals(expected: Long, actual: Long) {
        org.junit.Assert.assertEquals(expected, actual)
    }
}
