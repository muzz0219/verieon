package com.mozammil.verieon.ui.player

import android.os.Build

/**
 * Slice 2.3d — the pure decision behind the in-context
 * `POST_NOTIFICATIONS` request on first play.
 *
 * Android 13+ requires the runtime `POST_NOTIFICATIONS` permission
 * before Media3 can post the media notification — and without the
 * notification the system has nothing to show in Quick Settings /
 * lock screen terms either. The permission is asked once, in
 * context, the first time a song plays (from the MiniPlayer, which
 * appears on first play — never on launch), following the same
 * `ActivityResultContracts.RequestPermission` launcher pattern
 * DownloadsScreen already uses. Playback still works if denied
 * (ARCHITECTURE.md §7.2); only the notification is hidden.
 *
 * Pure function so the trigger rule is unit-tested
 * ([NotificationPermissionGateTest]); the composable in MiniPlayer
 * supplies the live values and owns the once-only flag (kept on the
 * activity-scoped MainViewModel so navigating away and back cannot
 * re-prompt).
 */
object NotificationPermissionGate {

    /**
     * True only when a request should be issued now: Android 13+,
     * not yet granted, and never asked before in this app lifetime.
     */
    fun shouldRequestNotificationPermission(
        sdkInt: Int,
        granted: Boolean,
        alreadyAsked: Boolean,
    ): Boolean =
        sdkInt >= Build.VERSION_CODES.TIRAMISU && !granted && !alreadyAsked
}
