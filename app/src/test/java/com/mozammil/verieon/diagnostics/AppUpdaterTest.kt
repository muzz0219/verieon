package com.mozammil.verieon.diagnostics

import com.mozammil.verieon.data.innertube.UpdateInfo
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Forced-update rule (user orders 2 Dec 2026): a user may skip two
 * updates, but 3+ releases behind the app blocks until updated —
 * and the forcing only starts from v1.5 (before that, even a
 * 3-behind user only gets the popup).
 */
class AppUpdaterTest {

    private fun latest(versionCode: Int, versionName: String = "v1.5") =
        UpdateInfo(versionCode, versionName, "https://example.com/v.apk", "")

    @Test
    fun forcedUpdateAtThreeBehind() {
        assertTrue(AppUpdater.isForcedUpdate(1, latest(4)))
        assertTrue(AppUpdater.isForcedUpdate(9, latest(12)))
        assertTrue(AppUpdater.isForcedUpdate(1, latest(5)))
    }

    @Test
    fun noForcedUpdateBelowThreeBehind() {
        assertFalse(AppUpdater.isForcedUpdate(1, latest(2)))
        assertFalse(AppUpdater.isForcedUpdate(1, latest(3)))
        assertFalse(AppUpdater.isForcedUpdate(2, latest(4)))
        assertFalse(AppUpdater.isForcedUpdate(10, latest(12)))
        assertFalse(AppUpdater.isForcedUpdate(12, latest(12)))
        assertFalse(AppUpdater.isForcedUpdate(13, latest(12)))
    }

    @Test
    fun forcedUpdateStartsAtV15() {
        // 3 behind but the latest is v1.1 → popup only, no block.
        assertFalse(AppUpdater.isForcedUpdate(10, latest(13, "v1.1")))
        assertFalse(AppUpdater.isForcedUpdate(1, latest(4, "v1.4")))
        // Latest v1.5+ → the block applies.
        assertTrue(AppUpdater.isForcedUpdate(1, latest(4, "v1.5")))
        assertTrue(AppUpdater.isForcedUpdate(1, latest(4, "v2.0")))
        // Old-style label with no minor → fail open, never block.
        assertFalse(AppUpdater.isForcedUpdate(1, latest(4, "v12")))
        assertFalse(AppUpdater.isForcedUpdate(1, latest(4, "")))
    }

    @Test
    fun isAtLeastVersionParsesLabels() {
        assertTrue(AppUpdater.isAtLeastVersion("v1.5", 1, 5))
        assertTrue(AppUpdater.isAtLeastVersion("1.5", 1, 5))
        assertTrue(AppUpdater.isAtLeastVersion("v1.10", 1, 5))
        assertTrue(AppUpdater.isAtLeastVersion("v2.0", 1, 5))
        assertFalse(AppUpdater.isAtLeastVersion("v1.4", 1, 5))
        assertFalse(AppUpdater.isAtLeastVersion("v12", 1, 5))
        assertFalse(AppUpdater.isAtLeastVersion("", 1, 5))
    }
}
