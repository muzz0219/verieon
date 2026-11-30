package com.mozammil.verieon.diagnostics

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.mozammil.verieon.MainActivity
import com.mozammil.verieon.data.local.PreferencesStore
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Auto update check (Echo §9.13 #291 — the setting behind the
 * "Update available" badge, #287).
 *
 * How it works, own code throughout (REA: only Echo's behaviour —
 * a daily check that notifies — was studied, nothing copied):
 *
 * - A daily inexact [AlarmManager] alarm fires
 *   [AutoUpdateCheckReceiver], which runs the same
 *   [AppUpdater.checkForUpdate] the Updates screen uses (the
 *   `/v1/config` latest-version check) and persists the outcome.
 * - When a newer build exists it posts a notification (tap opens
 *   the Updates screen) AND the Settings "Updates" row shows the
 *   badge — both read the same persisted outcome, so the badge
 *   appears without opening the app first.
 * - The check also runs opportunistically on app start when the
 *   last check is over a day old (Doze can defer alarms; the
 *   app-open check is the backstop, not a second scheduler).
 * - No new dependency: AlarmManager, not WorkManager — the APK
 *   size cap leaves no room for the WorkManager library.
 * - Alarms do not survive a reboot: the receiver re-arms on
 *   BOOT_COMPLETED, and app start re-arms too.
 * - Android 13+: the notification is posted only when the user
 *   granted POST_NOTIFICATIONS; without it the badge still shows.
 *   Turning the toggle off cancels the alarm and clears the badge.
 */
object AutoUpdateCheck {
    const val ACTION_CHECK = "com.mozammil.verieon.ACTION_AUTO_UPDATE_CHECK"
    const val CHECK_INTERVAL_MS = 24L * 60 * 60 * 1000
    private const val REQUEST_CODE = 9101

    /** Pure due-check — unit-tested on the JVM. */
    fun isCheckDue(lastCheckedAtMs: Long?, nowMs: Long): Boolean {
        if (lastCheckedAtMs == null) return true
        return nowMs - lastCheckedAtMs >= CHECK_INTERVAL_MS
    }

    fun checkPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, AutoUpdateCheckReceiver::class.java).apply {
            action = ACTION_CHECK
        }
        return PendingIntent.getBroadcast(
            context,
            REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}

/** The update-available notification (one channel, local only). */
object UpdateNotifications {
    const val CHANNEL_UPDATES = "verieon_updates"
    const val UPDATE_AVAILABLE_NOTIFICATION_ID = 1101

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager =
            context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_UPDATES,
                "App updates",
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply { description = "A newer Verieon build is available" },
        )
    }

    /** False on Android 13+ when the user has not granted notifications. */
    fun canPostNotifications(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED

    fun postUpdateAvailable(context: Context, versionName: String) {
        if (!canPostNotifications(context)) return
        ensureChannel(context)
        val intent = Intent(context, MainActivity::class.java).apply {
            putExtra("octave_route", "updates")
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pending = PendingIntent.getActivity(
            context,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_UPDATES)
            .setContentTitle("Verieon update available")
            .setContentText("Version $versionName is ready — tap to download it.")
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentIntent(pending)
            .setAutoCancel(true)
            .build()
        val manager =
            context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(UPDATE_AVAILABLE_NOTIFICATION_ID, notification)
    }
}

@Singleton
class AutoUpdateCheckScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
    private val preferencesStore: PreferencesStore,
    private val appUpdater: AppUpdater,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** Schedule the daily alarm (or cancel it when the toggle is off). */
    suspend fun scheduleFromSettings() {
        if (preferencesStore.autoUpdateCheck.first()) schedule() else cancel()
    }

    fun schedule() {
        val alarm = context.getSystemService(AlarmManager::class.java) ?: return
        alarm.setInexactRepeating(
            AlarmManager.RTC_WAKEUP,
            System.currentTimeMillis() + AutoUpdateCheck.CHECK_INTERVAL_MS,
            AutoUpdateCheck.CHECK_INTERVAL_MS,
            AutoUpdateCheck.checkPendingIntent(context),
        )
    }

    fun cancel() {
        val alarm = context.getSystemService(AlarmManager::class.java) ?: return
        alarm.cancel(AutoUpdateCheck.checkPendingIntent(context))
    }

    /** App-start backstop: check now when enabled and the last check is stale. */
    fun runCheckIfDue() {
        scope.launch {
            runCatching {
                if (!preferencesStore.autoUpdateCheck.first()) return@launch
                val last = preferencesStore.updateLastCheckedAt.first()
                if (!AutoUpdateCheck.isCheckDue(last, System.currentTimeMillis())) return@launch
                runCheck()
            }
        }
    }

    /**
     * One check: same flow as the manual button. Persists the
     * outcome (badge source) and notifies only on a newer build.
     * Never throws — the receiver and app start must not crash.
     */
    suspend fun runCheck(): AppUpdater.CheckResult {
        val result = runCatching { appUpdater.checkForUpdate() }
            .getOrElse { AppUpdater.CheckResult.Failed(it.message ?: "check failed") }
        when (result) {
            is AppUpdater.CheckResult.Available -> {
                preferencesStore.setUpdateCheckResult(true, result.update.versionName)
                UpdateNotifications.postUpdateAvailable(context, result.update.versionName)
            }
            is AppUpdater.CheckResult.UpToDate -> {
                preferencesStore.setUpdateCheckResult(false, "")
            }
            // No update info / failed: keep the previous badge, but
            // record that a check ran so the due logic does not spin.
            else -> {
                val wasAvailable = preferencesStore.updateAvailable.first()
                val version = preferencesStore.updateAvailableVersion.first()
                preferencesStore.setUpdateCheckResult(wasAvailable, version)
            }
        }
        return result
    }
}

/** Hilt entry point so the manifest receiver can reach the scheduler. */
@EntryPoint
@InstallIn(dagger.hilt.components.SingletonComponent::class)
interface AutoUpdateCheckEntryPoint {
    fun autoUpdateCheckScheduler(): AutoUpdateCheckScheduler
}

/**
 * Fires on the daily alarm (runs the check) and on boot / clock
 * changes (re-arms the alarm). A receiver must never crash: every
 * branch is wrapped and failures are swallowed.
 */
class AutoUpdateCheckReceiver : BroadcastReceiver() {
    private val receiverScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        receiverScope.launch {
            try {
                val entry = EntryPointAccessors.fromApplication(
                    context.applicationContext,
                    AutoUpdateCheckEntryPoint::class.java,
                )
                val scheduler = entry.autoUpdateCheckScheduler()
                when (intent.action) {
                    Intent.ACTION_BOOT_COMPLETED,
                    Intent.ACTION_TIME_CHANGED,
                    Intent.ACTION_TIMEZONE_CHANGED,
                    -> scheduler.scheduleFromSettings()
                    else -> scheduler.runCheckIfDue()
                }
            } catch (_: Exception) {
                // Best-effort background check; never crash the receiver.
            } finally {
                pending.finish()
            }
        }
    }
}
