package com.mozammil.verieon.domain.notifications

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.mozammil.verieon.MainActivity
import com.mozammil.verieon.R

/**
 * Verieon push notifications — posting side (10 Dec 2026, boss order).
 *
 * Local only: no server, no Firebase. Follows the existing
 * [com.mozammil.verieon.domain.player.AlarmNotifications] pattern —
 * lazy channel creation, a content intent that opens the app, and a
 * plain NotificationCompat build. The only difference from the alarm
 * channel: this one is IMPORTANCE_DEFAULT (a nudge, not an alarm),
 * it auto-cancels on tap, and it never uses a full-screen intent.
 *
 * The small icon is the note-mark logo already in the repo
 * ([R.drawable.verieon_logo_note]); a proper monochrome vector is a
 * follow-up polish, not a blocker.
 */
object VerieonNotifications {

    const val CHANNEL_ID = "verieon_updates"
    const val NOTIFICATION_ID = 3000

    fun ensureChannel(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Verieon",
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = "Verieon nudges — new music, streaks and the odd reminder. " +
                "Never more than five a day, and never after 11 PM."
        }
        manager.createNotificationChannel(channel)
    }

    /** Post one notification. No-op when the system-level switch is off. */
    fun post(context: Context, message: NotificationContent.Message) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return
        if (!manager.areNotificationsEnabled()) return
        ensureChannel(context)
        val openApp = PendingIntent.getActivity(
            context,
            NOTIFICATION_ID,
            Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.verieon_logo_note)
            .setContentTitle(message.title)
            .setContentText(message.body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message.body))
            .setCategory(NotificationCompat.CATEGORY_RECOMMENDATION)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(openApp)
            .setAutoCancel(true)
            .build()
        // One id per kind (via the tag): a new morning nudge replaces
        // yesterday's morning nudge, but never eats a streak notice.
        manager.notify(message.kind.name, NOTIFICATION_ID, notification)
    }
}
