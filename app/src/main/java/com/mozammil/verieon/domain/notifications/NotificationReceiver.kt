package com.mozammil.verieon.domain.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Receives the daily notification-check alarms (09:00 + 19:00) and
 * runs the decision. Follows the existing
 * [com.mozammil.verieon.domain.player.BootReceiver] pattern: a Hilt
 * entry point reaches the scheduler, `goAsync()` keeps the receiver
 * alive while the coroutine runs, and every failure is swallowed —
 * a missed nudge is never a crash.
 *
 * Registered in the manifest (exported=false); the intents are
 * explicit, created only by [NotificationScheduler].
 */
class NotificationReceiver : BroadcastReceiver() {
    private val receiverScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != NotificationScheduler.ACTION_CHECK) return
        val slot = intent.getStringExtra(NotificationScheduler.EXTRA_SLOT)
            ?: NotificationScheduler.SLOT_MORNING
        val pending = goAsync()
        receiverScope.launch {
            try {
                val entry = EntryPointAccessors.fromApplication(
                    context.applicationContext,
                    NotificationEntryPoint::class.java,
                )
                entry.notificationScheduler().onAlarm(slot)
            } catch (_: Exception) {
                // Best-effort: a missed nudge is never a crash.
            } finally {
                pending.finish()
            }
        }
    }
}
