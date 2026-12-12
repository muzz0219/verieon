package com.mozammil.verieon.domain.downloads

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.mozammil.verieon.MainActivity

/**
 * Download notifications (Slice 2.3). Three channels, all local:
 *
 * - progress: the foreground service's ongoing notification (a
 *   foreground-service notification is shown even without the
 *   POST_NOTIFICATIONS runtime permission).
 * - done: "Downloaded — tap to open it" (N2). Posted only when the
 *   user granted POST_NOTIFICATIONS; otherwise the Downloads screen
 *   still shows the finished track.
 * - cache: the R-CACHE alert (cache past the chosen size).
 *
 * Tapping any of them opens the Downloads screen (MainActivity reads
 * the `octave_route` extra and navigates there).
 */
object DownloadNotifications {

    const val CHANNEL_PROGRESS = "octave_downloads"
    const val CHANNEL_DONE = "octave_downloads_done"
    const val CHANNEL_CACHE = "octave_cache_alert"

    // QS-player fix (12 Dec 2026, vCode 36): these IDs used to be
    // 1001/1002. 1001 is Media3's
    // DefaultMediaNotificationProvider.DEFAULT_NOTIFICATION_ID —
    // the media (QS tile / lock screen) notification. Every
    // download progress tick re-posted ID 1001 as a plain download
    // notification, replacing the media notification, and
    // stopForeground(STOP_FOREGROUND_REMOVE) then deleted it:
    // the QS player appeared and vanished within a second
    // whenever downloads were running (boss: 94 queued). Download
    // IDs now live in their own 41xx range, far from the playback
    // notification (4001, set explicitly in PlaybackService) and
    // every other app notification ID. Guarded by
    // NotificationIdCollisionTest — never reuse 1001 here.
    const val PROGRESS_NOTIFICATION_ID = 4101
    const val CACHE_ALERT_NOTIFICATION_ID = 4102

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager =
            context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_PROGRESS,
                "Downloads",
                NotificationManager.IMPORTANCE_LOW,
            ).apply { description = "Download progress" },
        )
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_DONE,
                "Download finished",
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply { description = "A download finished" },
        )
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_CACHE,
                "Cache alerts",
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply { description = "Cache size alerts" },
        )
    }

    /** False on Android 13+ when the user has not granted notifications. */
    fun canPostNotifications(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED

    private fun downloadsPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            putExtra("octave_route", "downloads")
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            context,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    /** Ongoing foreground-service notification, with a progress bar. */
    fun progressNotification(
        context: Context,
        title: String,
        bytesDownloaded: Long,
        totalBytes: Long,
    ): Notification {
        val builder = NotificationCompat.Builder(context, CHANNEL_PROGRESS)
            .setContentTitle("Downloading $title")
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentIntent(downloadsPendingIntent(context))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
        if (totalBytes > 0) {
            builder.setProgress(100, (bytesDownloaded * 100 / totalBytes).toInt(), false)
        } else {
            builder.setProgress(0, 0, true)
        }
        return builder.build()
    }

    /** Idle foreground-service notification while the queue drains. */
    fun idleNotification(context: Context): Notification =
        NotificationCompat.Builder(context, CHANNEL_PROGRESS)
            .setContentTitle("Downloads ready")
            .setContentText("Verieon downloads are up to date.")
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentIntent(downloadsPendingIntent(context))
            .setOngoing(false)
            .build()

    /** "Downloaded <title> — tap to open it" (N2). */
    fun completionNotification(context: Context, title: String): Notification =
        NotificationCompat.Builder(context, CHANNEL_DONE)
            .setContentTitle("Downloaded")
            .setContentText(title)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentIntent(downloadsPendingIntent(context))
            .setAutoCancel(true)
            .build()

    /** R-CACHE: the stream cache grew past the size the user chose. */
    fun cacheAlertNotification(
        context: Context,
        cacheBytes: Long,
        thresholdBytes: Long,
    ): Notification {
        fun size(bytes: Long): String = when {
            bytes >= 1_000_000 -> "%.1f MB".format(bytes / 1_000_000.0)
            bytes >= 1_000 -> "%.0f KB".format(bytes / 1_000.0)
            else -> "$bytes B"
        }
        return NotificationCompat.Builder(context, CHANNEL_CACHE)
            .setContentTitle("Cache is getting big")
            .setContentText(
                "Stream cache is using ${size(cacheBytes)} — " +
                    "over your ${size(thresholdBytes)} limit. " +
                    "Tap to clear it.",
            )
            .setSmallIcon(android.R.drawable.stat_sys_warning)
            .setContentIntent(downloadsPendingIntent(context))
            .setAutoCancel(true)
            .build()
    }
}
