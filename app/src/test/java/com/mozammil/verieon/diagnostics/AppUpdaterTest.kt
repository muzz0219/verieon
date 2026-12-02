package com.mozammil.verieon.diagnostics

import com.mozammil.verieon.data.innertube.UpdateInfo
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Forced-update rule (user order 2 Dec 2026): a user may skip two
 * updates, but 3+ releases behind the app blocks until updated.
 */
class AppUpdaterTest {

    private fun latest(versionCode: Int) =
        UpdateInfo(versionCode, "v$versionCode", "https://example.com/v.apk", "")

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
}
