package com.mozammil.verieon.domain.player

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.mozammil.verieon.MainActivity

/**
 * The wake-up alarm notification (Slice 2.5, §7.2).
 *
 * A high-importance alarm notification with a full-screen intent:
 * with the `USE_FULL_SCREEN_INTENT` permission (declared in the
 * manifest) Android 14 shows it full-screen over the lock screen,
 * with Snooze / Stop / Play actions. If the full-screen intent is
 * unavailable (permission revoked in Settings), the same
 * notification still arrives as a heads-up notification with the
 * Play action — the spec's second fallback — so the alarm is never
 * silent.
 *
 * The channel is created lazily on first post; nothing is posted
 * until an alarm actually fires.
 */
object AlarmNotifications {
    const val CHANNEL_ID = "octave_alarm"
    const val NOTIFICATION_ID = 2501

    fun ensureChannel(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Wake-up alarm",
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = "Verieon wake-up alarm — plays your music to wake you up."
        }
        manager.createNotificationChannel(channel)
    }

    private fun actionIntent(context: Context, action: String, requestCode: Int): PendingIntent {
        val intent = Intent(context, AlarmReceiver::class.java).apply { this.action = action }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    fun postAlarm(context: Context, trackLabel: String?) {
        ensureChannel(context)
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return
        val openApp = PendingIntent.getActivity(
            context,
            AlarmScheduler.REQUEST_CODE_ALARM,
            Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("Wake-up alarm")
            .setContentText(trackLabel ?: "Time to wake up — your music is playing.")
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setFullScreenIntent(openApp, true)
            .setContentIntent(openApp)
            .setOngoing(true)
            .setAutoCancel(false)
            .addAction(
                android.R.drawable.ic_media_pause,
                "Snooze 10 min",
                actionIntent(context, AlarmReceiver.ACTION_SNOOZE, 2503),
            )
            .addAction(
                android.R.drawable.ic_media_play,
                "Play",
                actionIntent(context, AlarmReceiver.ACTION_PLAY, 2504),
            )
            .addAction(
                android.R.drawable.ic_delete,
                "Stop",
                actionIntent(context, AlarmReceiver.ACTION_STOP, 2505),
            )
            .build()
        manager.notify(NOTIFICATION_ID, notification)
    }

    fun cancel(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return
        manager.cancel(NOTIFICATION_ID)
    }
}
