package com.mozammil.verieon.domain.connect

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.mozammil.verieon.MainActivity
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/**
 * Foreground service that keeps the Echo Connect server alive while
 * the user is away from the app.
 *
 * The server socket lives in [EchoConnectManager]; this service only
 * owns the foreground lifetime (and the notification that Android
 * requires for it). Type `dataSync` matches the already-declared
 * `FOREGROUND_SERVICE_DATA_SYNC` permission — the same pattern as
 * the download service. START_NOT_STICKY: if the system kills it,
 * the server stays off until the user starts it again from the
 * Echo Connect screen — never a surprise background server.
 */
@AndroidEntryPoint
class EchoConnectService : Service() {

    @Inject
    lateinit var manager: EchoConnectManager

    override fun onCreate() {
        super.onCreate()
        createChannel()
        startForeground(NOTIFICATION_ID, buildNotification())
        manager.onServiceStarted()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        manager.onServiceDestroyed()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun createChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Verieon Connect",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "Keeps the Echo Connect server running so a paired desktop or phone can sync and control playback."
        }
        val notificationManager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.createNotificationChannel(channel)
    }

    private fun buildNotification(): android.app.Notification {
        val address = manager.lanAddress.value
        val text = if (address != null) {
            "Listening on $address:${EchoConnectProtocol.PORT} — same Wi-Fi only"
        } else {
            "Listening on port ${EchoConnectProtocol.PORT} — same Wi-Fi only"
        }
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle("Verieon Connect running")
            .setContentText(text)
            .setContentIntent(openIntent)
            .setOngoing(true)
            .build()
    }

    companion object {
        const val CHANNEL_ID = "echo_connect"
        const val NOTIFICATION_ID = 2001
    }
}
