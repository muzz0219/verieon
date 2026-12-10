package com.mozammil.verieon.domain.player

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.mozammil.verieon.domain.notifications.NotificationScheduler
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Hilt entry point so a manifest receiver can reach the scheduler. */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface BootReceiverEntryPoint {
    fun alarmScheduler(): AlarmScheduler
    fun notificationScheduler(): NotificationScheduler
}

/**
 * Re-arms the wake-up alarm after a reboot or a clock change
 * (Slice 2.5, §7.2). AlarmManager alarms do not survive a reboot,
 * so without this the alarm would silently die the first time the
 * phone restarts. Reads the stored config and schedules again when
 * the alarm is enabled; a no-op otherwise.
 */
class BootReceiver : BroadcastReceiver() {
    private val receiverScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            -> {
                val pending = goAsync()
                receiverScope.launch {
                    try {
                        val entry = EntryPointAccessors.fromApplication(
                            context.applicationContext,
                            BootReceiverEntryPoint::class.java,
                        )
                        entry.alarmScheduler().scheduleFromSettings()
                        // Push notifications: re-arm the five daily
                        // slots (no-op when the user turned them off).
                        entry.notificationScheduler().scheduleDaily()
                    } catch (_: Exception) {
                        // Re-arm is best-effort; never crash boot.
                    } finally {
                        pending.finish()
                    }
                }
            }
        }
    }
}
