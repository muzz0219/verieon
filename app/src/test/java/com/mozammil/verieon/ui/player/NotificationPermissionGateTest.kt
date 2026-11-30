package com.mozammil.verieon.ui.player

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Slice 2.3d: the first-play notification-permission trigger rule. */
class NotificationPermissionGateTest {

    @Test
    fun `requests on Android 13 when not granted and never asked`() {
        assertTrue(
            NotificationPermissionGate.shouldRequestNotificationPermission(
                sdkInt = 33,
                granted = false,
                alreadyAsked = false,
            ),
        )
    }

    @Test
    fun `requests on Android 14 too`() {
        assertTrue(
            NotificationPermissionGate.shouldRequestNotificationPermission(
                sdkInt = 34,
                granted = false,
                alreadyAsked = false,
            ),
        )
    }

    @Test
    fun `does not request when already granted`() {
        assertFalse(
            NotificationPermissionGate.shouldRequestNotificationPermission(
                sdkInt = 33,
                granted = true,
                alreadyAsked = false,
            ),
        )
    }

    @Test
    fun `does not request twice`() {
        assertFalse(
            NotificationPermissionGate.shouldRequestNotificationPermission(
                sdkInt = 33,
                granted = false,
                alreadyAsked = true,
            ),
        )
    }

    @Test
    fun `does not request below Android 13`() {
        assertFalse(
            NotificationPermissionGate.shouldRequestNotificationPermission(
                sdkInt = 32,
                granted = false,
                alreadyAsked = false,
            ),
        )
    }
}
