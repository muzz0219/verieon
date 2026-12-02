package com.mozammil.verieon.domain.downloads

import android.app.Service
import android.content.Intent
import android.os.IBinder
import com.mozammil.verieon.domain.downloads.DownloadNotifications
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Foreground service for downloads (Slice 2.3, ARCHITECTURE.md §7.3).
 *
 * Declared with `foregroundServiceType="dataSync"` and the matching
 * `FOREGROUND_SERVICE_DATA_SYNC` permission — the type and the
 * permission must match or the service throws a SecurityException
 * on Android 14. Target SDK is 34, so Android 15's ~6 h dataSync
 * cap (target 35) does not apply here; if the target moves to 35,
 * long downloads switch to WorkManager user-initiated data transfer
 * or Media3 DownloadService instead of this plain service.
 *
 * The service owns no download logic — [DownloadManager] does the
 * work. This service only keeps the process alive while the queue
 * runs and shows the progress notification. It stops itself a
 * moment after the queue drains.
 */
@AndroidEntryPoint
class OctaveDownloadService : Service() {

    companion object {
        const val ACTION_START = "com.mozammil.verieon.action.START_DOWNLOAD_SERVICE"
    }

    @Inject
    lateinit var downloadManager: DownloadManager

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var watching = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        DownloadNotifications.ensureChannels(this)
        startForeground(
            DownloadNotifications.PROGRESS_NOTIFICATION_ID,
            DownloadNotifications.idleNotification(this),
        )
        if (!watching) {
            watching = true
            scope.launch { watchQueue() }
        }
        return START_NOT_STICKY
    }

    private suspend fun watchQueue() {
        combine(
            downloadManager.activeDownloads,
            downloadManager.pendingCount,
        ) { active, pending -> active.values.firstOrNull() to pending }
            .collect { (active, pending) ->
                val manager =
                    getSystemService(NOTIFICATION_SERVICE) as android.app.NotificationManager
                if (active != null) {
                    manager.notify(
                        DownloadNotifications.PROGRESS_NOTIFICATION_ID,
                        DownloadNotifications.progressNotification(
                            this,
                            active.title,
                            active.bytesDownloaded,
                            active.totalBytes,
                        ),
                    )
                } else if (pending > 0) {
                    manager.notify(
                        DownloadNotifications.PROGRESS_NOTIFICATION_ID,
                        DownloadNotifications.idleNotification(this),
                    )
                } else {
                    // Queue drained — give a late enqueue a moment
                    // to arrive, then stop.
                    delay(1_500)
                    if (downloadManager.activeDownloads.value.isEmpty() &&
                        downloadManager.pendingCount.value == 0
                    ) {
                        stopForeground(STOP_FOREGROUND_REMOVE)
                        stopSelf()
                        return@collect
                    }
                }
            }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
