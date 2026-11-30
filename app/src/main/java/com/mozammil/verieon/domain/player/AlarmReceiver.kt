package com.mozammil.verieon.domain.player

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.mozammil.verieon.data.local.PreferencesStore
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Hilt entry point so a manifest receiver can reach the singletons. */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface AlarmReceiverEntryPoint {
    fun playerManager(): PlayerManager
    fun alarmScheduler(): AlarmScheduler
    fun preferencesStore(): PreferencesStore
}

/**
 * Wake-up alarm receiver (Slice 2.5, §7.2).
 *
 * On fire it does BOTH paths, in order:
 * 1. **Starts playback** — the playback service is started in the
 *    foreground and [PlayerManager.playAlarm] plays the saved queue
 *    with a gentle ~30 s volume ramp. This is the path that must be
 *    verified on the phone with the app closed / swiped away: a
 *    foreground-service start from an `setAlarmClock` broadcast is
 *    on Android's exemption list, but the MediaSession foreground
 *    handover (2.3d controller connect) has to happen in time.
 * 2. **Posts the full-screen alarm notification** with Snooze /
 *    Stop / Play — the guaranteed UI. If path 1 fails for any
 *    reason (background restriction, no saved queue, resolve
 *    failure), the notification itself is the fallback: the user
 *    taps Play and the app opens and plays. If the full-screen
 *    intent is unavailable, the same notification arrives as a
 *    heads-up notification — the second fallback.
 *
 * Every branch is wrapped so a failure in one path never takes the
 * other one down, and nothing here ever crashes the receiver.
 */
class AlarmReceiver : BroadcastReceiver() {
    companion object {
        const val ACTION_ALARM_FIRE = "com.mozammil.verieon.ALARM_FIRE"
        const val ACTION_SNOOZE = "com.mozammil.verieon.ALARM_SNOOZE"
        const val ACTION_STOP = "com.mozammil.verieon.ALARM_STOP"
        const val ACTION_PLAY = "com.mozammil.verieon.ALARM_PLAY"
    }

    private val receiverScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        receiverScope.launch {
            try {
                when (intent.action) {
                    ACTION_SNOOZE -> onSnooze(context)
                    ACTION_STOP -> onStop(context)
                    ACTION_PLAY -> onPlay(context)
                    else -> onAlarmFire(context)
                }
            } catch (_: Exception) {
                // A receiver must never crash: the notification is
                // the last-resort UI and it is posted in onAlarmFire
                // before any playback attempt.
            } finally {
                pending.finish()
            }
        }
    }

    private suspend fun onAlarmFire(context: Context) {
        val entry = entryPoint(context)
        val trackLabel = entry.playerManager().currentTrack.value?.let {
            "${it.title} — ${it.artist}"
        }
        // The guaranteed UI first — posted before playback is attempted.
        AlarmNotifications.postAlarm(context, trackLabel)
        // Then try the direct playback path (may fail with the app closed).
        runCatching {
            context.startForegroundService(
                Intent(context, PlaybackService::class.java),
            )
        }
        runCatching { entry.playerManager().playAlarm() }
        // Re-arm for tomorrow when this is a daily alarm.
        val prefs = entry.preferencesStore()
        if (prefs.alarmRepeatDaily.first()) {
            try {
                entry.alarmScheduler().scheduleFromSettings()
            } catch (_: Exception) {
            }
        } else {
            try {
                prefs.setAlarmEnabled(false)
            } catch (_: Exception) {
            }
        }
    }

    private suspend fun onSnooze(context: Context) {
        val entry = entryPoint(context)
        runCatching { entry.playerManager().pause() }
        AlarmNotifications.cancel(context)
        runCatching { entry.alarmScheduler().snooze() }
    }

    private suspend fun onStop(context: Context) {
        val entry = entryPoint(context)
        runCatching { entry.playerManager().pause() }
        AlarmNotifications.cancel(context)
        runCatching { entry.alarmScheduler().cancel() }
        val prefs = entry.preferencesStore()
        if (prefs.alarmRepeatDaily.first()) {
            try {
                entry.alarmScheduler().scheduleFromSettings()
            } catch (_: Exception) {
            }
        } else {
            try {
                prefs.setAlarmEnabled(false)
            } catch (_: Exception) {
            }
        }
    }

    private suspend fun onPlay(context: Context) {
        val entry = entryPoint(context)
        val manager = entry.playerManager()
        if (manager.isPlaying.value) {
            openApp(context)
            return
        }
        runCatching { manager.playAlarm() }
        openApp(context)
    }

    private fun openApp(context: Context) {
        val intent = Intent(context, com.mozammil.verieon.MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        runCatching { context.startActivity(intent) }
    }

    private fun entryPoint(context: Context): AlarmReceiverEntryPoint =
        EntryPointAccessors.fromApplication(
            context.applicationContext,
            AlarmReceiverEntryPoint::class.java,
        )
}
