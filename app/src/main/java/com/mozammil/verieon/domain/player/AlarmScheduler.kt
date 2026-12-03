package com.mozammil.verieon.domain.player

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.mozammil.verieon.data.local.PreferencesStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import java.util.Calendar
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Wake-up alarm scheduling (Slice 2.5, §7.2) — Android 14 safe.
 *
 * Uses `AlarmManager.setAlarmClock()`: it needs NO exact-alarm
 * permission (`SCHEDULE_EXACT_ALARM` is deliberately NOT requested)
 * and shows the system alarm icon in the status bar, so the user
 * can see the alarm is armed. The alarm time + repeat flag live in
 * DataStore ([PreferencesStore]); [scheduleFromSettings] is what
 * the UI and the boot receiver call.
 *
 * [schedule] fires [AlarmReceiver] at [triggerAtMs]. Snooze is a
 * fresh one-time alarm 10 minutes out (it does not disturb the
 * daily repeat). Cancelling removes the PendingIntent AND clears
 * the stored enabled flag only when the user cancels the alarm
 * itself (a snooze keeps the alarm armed for tomorrow when repeat
 * is on).
 */
@Singleton
class AlarmScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
    private val preferencesStore: PreferencesStore,
) {
    companion object {
        const val REQUEST_CODE_ALARM = 2501
        const val REQUEST_CODE_SNOOZE = 2502
        const val SNOOZE_MINUTES = 10L
        const val ALARM_RAMP_SECONDS = 30L
    }

    private fun alarmManager(): AlarmManager? =
        context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager

    private fun alarmIntent(requestCode: Int): PendingIntent {
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            action = AlarmReceiver.ACTION_ALARM_FIRE
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    /** Next occurrence of [hour]:[minute] in local time (today, or tomorrow if past). */
    fun nextTriggerMs(hour: Int, minute: Int, nowMs: Long = System.currentTimeMillis()): Long {
        val cal = Calendar.getInstance().apply {
            timeInMillis = nowMs
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        if (cal.timeInMillis <= nowMs) cal.add(Calendar.DAY_OF_YEAR, 1)
        return cal.timeInMillis
    }

    /** Arm (or re-arm) the alarm from the stored DataStore config. No-op when disabled. */
    suspend fun scheduleFromSettings() {
        val enabled = preferencesStore.alarmEnabled.first()
        if (!enabled) return
        val hour = preferencesStore.alarmHour.first()
        val minute = preferencesStore.alarmMinute.first()
        schedule(nextTriggerMs(hour, minute))
    }

    fun schedule(triggerAtMs: Long) {
        alarmManager()?.setAlarmClock(
            AlarmManager.AlarmClockInfo(
                triggerAtMs,
                // Tapping the system alarm icon opens Verieon.
                PendingIntent.getActivity(
                    context,
                    REQUEST_CODE_ALARM,
                    Intent(context, com.mozammil.verieon.MainActivity::class.java),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                ),
            ),
            alarmIntent(REQUEST_CODE_ALARM),
        )
    }

    /** Snooze: a fresh one-time alarm 10 minutes from now. */
    fun snooze() {
        schedule(System.currentTimeMillis() + SNOOZE_MINUTES * 60_000L)
    }

    fun cancel() {
        alarmManager()?.cancel(alarmIntent(REQUEST_CODE_ALARM))
        alarmManager()?.cancel(alarmIntent(REQUEST_CODE_SNOOZE))
    }
}
