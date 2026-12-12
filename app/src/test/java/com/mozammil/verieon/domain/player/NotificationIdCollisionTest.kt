package com.mozammil.verieon.domain.player

import androidx.media3.session.DefaultMediaNotificationProvider
import com.mozammil.verieon.diagnostics.UpdateNotifications
import com.mozammil.verieon.domain.connect.EchoConnectService
import com.mozammil.verieon.domain.downloads.DownloadNotifications
import com.mozammil.verieon.domain.notifications.VerieonNotifications
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/**
 * QS-player regression (12 Dec 2026, boss phone test of v1.3.2):
 * the QS player appeared and vanished within a second while
 * downloads were running. Root cause: the download progress
 * notification posted on ID 1001 — Media3's
 * [DefaultMediaNotificationProvider.DEFAULT_NOTIFICATION_ID], the
 * media notification behind the QS tile. Every download progress
 * tick replaced the media notification with a plain download
 * notification, and the download service's
 * stopForeground(STOP_FOREGROUND_REMOVE) deleted it outright.
 *
 * These tests pin the invariant: every feature owns a distinct
 * notification ID, and nothing posts on Media3's default media
 * ID or on the reserved playback ID except PlaybackService.
 */
class NotificationIdCollisionTest {

    private val allIds: Map<String, Int> = mapOf(
        "playback" to PlaybackService.PLAYBACK_NOTIFICATION_ID,
        "downloadProgress" to DownloadNotifications.PROGRESS_NOTIFICATION_ID,
        "downloadCacheAlert" to DownloadNotifications.CACHE_ALERT_NOTIFICATION_ID,
        "alarm" to AlarmNotifications.NOTIFICATION_ID,
        "verieonNotifications" to VerieonNotifications.NOTIFICATION_ID,
        "echoConnect" to EchoConnectService.NOTIFICATION_ID,
        "updateAvailable" to UpdateNotifications.UPDATE_AVAILABLE_NOTIFICATION_ID,
    )

    @Test
    fun `no feature posts on the Media3 default media notification id`() {
        // The exact v35 bug: downloads on 1001 killed the QS tile.
        for ((name, id) in allIds) {
            assertNotEquals(
                "$name must not use Media3's default media notification ID",
                DefaultMediaNotificationProvider.DEFAULT_NOTIFICATION_ID,
                id,
            )
        }
    }

    @Test
    fun `download progress never overwrites the playback notification`() {
        assertNotEquals(
            PlaybackService.PLAYBACK_NOTIFICATION_ID,
            DownloadNotifications.PROGRESS_NOTIFICATION_ID,
        )
        assertNotEquals(
            PlaybackService.PLAYBACK_NOTIFICATION_ID,
            DownloadNotifications.CACHE_ALERT_NOTIFICATION_ID,
        )
    }

    @Test
    fun `every notification id in the app is unique`() {
        assertEquals(
            "duplicate notification IDs: $allIds",
            allIds.size,
            allIds.values.toSet().size,
        )
    }
}
