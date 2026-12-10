package com.mozammil.verieon.domain.notifications

import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.mozammil.verieon.data.local.HistoryDao
import com.mozammil.verieon.data.local.LikedTrackDao
import com.mozammil.verieon.data.local.PlaylistDao
import com.mozammil.verieon.data.local.PreferencesStore
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.flow.first
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.Calendar
import javax.inject.Inject
import javax.inject.Singleton

/** Hilt entry point so manifest receivers / the Application can reach the scheduler. */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface NotificationEntryPoint {
    fun notificationScheduler(): NotificationScheduler
}

/**
 * Verieon push notifications — scheduling side (10 Dec 2026, boss order).
 *
 * Local only: five daily inexact alarms ([SLOT_HOURS]) via
 * [AlarmManager.setAndAllowWhileIdle]. Inexact is deliberate — the
 * manifest deliberately does NOT request SCHEDULE_EXACT_ALARM (same
 * rule as the wake-up alarm, which uses setAlarmClock instead), and
 * a music nudge never needs to-the-minute precision. Doze may defer
 * a fire; that is fine. Max 5 notifications a day (boss order);
 * quiet hours 23:00–07:00 are structural — no slot fires at night.
 *
 * Follows the [com.mozammil.verieon.domain.player.AlarmScheduler]
 * pattern: one PendingIntent per slot, [scheduleDaily] arms all
 * five, [cancel] removes all five, and the receiver + boot re-arm
 * keep the schedule alive across reboots and force-stops.
 *
 * The scheduler only READS history + liked tracks + playlists — it
 * never writes to them and never touches playback. The decision
 * itself lives in the pure [NotificationDecision]; this class only
 * gathers inputs, posts the result, and records the daily counters.
 */
@Singleton
class NotificationScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
    private val preferencesStore: PreferencesStore,
    private val historyDao: HistoryDao,
    private val likedTrackDao: LikedTrackDao,
    private val playlistDao: PlaylistDao,
) {
    companion object {
        const val ACTION_CHECK = "com.mozammil.verieon.NOTIFICATION_CHECK"
        const val EXTRA_SLOT = "slot"
        const val SLOT_MORNING = "morning"
        const val SLOT_MIDDAY = "midday"
        const val SLOT_AFTERNOON = "afternoon"
        const val SLOT_EVENING = "evening"
        const val SLOT_NIGHT = "night"
        const val REQUEST_CODE_MORNING = 3001
        const val REQUEST_CODE_MIDDAY = 3002
        const val REQUEST_CODE_AFTERNOON = 3003
        const val REQUEST_CODE_EVENING = 3004
        const val REQUEST_CODE_NIGHT = 3005
        /** Five daily slots — boss order: max 5 notifications a day. */
        val SLOTS: List<Triple<String, Int, Int>> = listOf(
            Triple(SLOT_MORNING, 9, REQUEST_CODE_MORNING),
            Triple(SLOT_MIDDAY, 12, REQUEST_CODE_MIDDAY),
            Triple(SLOT_AFTERNOON, 15, REQUEST_CODE_AFTERNOON),
            Triple(SLOT_EVENING, 19, REQUEST_CODE_EVENING),
            Triple(SLOT_NIGHT, 21, REQUEST_CODE_NIGHT),
        )
    }

    private fun alarmManager(): AlarmManager? =
        context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager

    private fun checkIntent(slot: String, requestCode: Int): PendingIntent {
        val intent = Intent(context, NotificationReceiver::class.java).apply {
            action = ACTION_CHECK
            putExtra(EXTRA_SLOT, slot)
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    /** Next occurrence of [hour]:00 local time (today, or tomorrow if past). */
    fun nextSlotMs(hour: Int, nowMs: Long = System.currentTimeMillis()): Long {
        val cal = Calendar.getInstance().apply {
            timeInMillis = nowMs
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        if (cal.timeInMillis <= nowMs) cal.add(Calendar.DAY_OF_YEAR, 1)
        return cal.timeInMillis
    }

    /**
     * Arm (or re-arm) all five daily slots. No-op when the user turned
     * notifications off — the toggle is the master switch, and the
     * setting is re-read here so a stale alarm can never outlive it.
     * Safe to call repeatedly: the same PendingIntents are replaced.
     */
    suspend fun scheduleDaily() {
        if (!preferencesStore.notificationsEnabled.first()) return
        val manager = alarmManager() ?: return
        for ((slot, hour, requestCode) in SLOTS) {
            manager.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                nextSlotMs(hour),
                checkIntent(slot, requestCode),
            )
        }
    }

    fun cancel() {
        val manager = alarmManager() ?: return
        for ((slot, _, requestCode) in SLOTS) {
            manager.cancel(checkIntent(slot, requestCode))
        }
    }

    /**
     * Run one slot: gather the inputs, decide, post if there is
     * anything to say, record the counters, and re-arm tomorrow.
     * Best-effort throughout — a failure here must never crash the
     * receiver or the boot path.
     */
    suspend fun onAlarm(slot: String) {
        try {
            val now = LocalDateTime.now()
            val today = now.toLocalDate()
            val hour = now.hour
            val zone = ZoneId.systemDefault()

            val enabled = preferencesStore.notificationsEnabled.first()
            val systemEnabled =
                (context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager)
                    ?.areNotificationsEnabled() ?: false

            val lastSentDate = preferencesStore.notificationsLastSentDate.first()
            val sentToday =
                if (lastSentDate == today.toString()) preferencesStore.notificationsSentToday.first()
                else 0

            // History is read-only here: last listen day + streak.
            val history = historyDao.getAll().first()
            val listenDays = history
                .map { Instant.ofEpochMilli(it.playedAt).atZone(zone).toLocalDate() }
                .toSet()
            val lastListenDate = listenDays.maxOrNull()
            val streak = NotificationDecision.streakDays(listenDays, today)
            val lastCelebrated = preferencesStore.notificationsLastStreakCelebrated.first()
            val lastDiscovery = preferencesStore.notificationsLastDiscoveryDate.first()
                .takeIf { it.isNotBlank() }
                ?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
            val thirtyDaysAgoMs = today.minusDays(NotificationDecision.DISCOVERY_UNPLAYED_DAYS)
                .atStartOfDay(zone).toInstant().toEpochMilli()
            val rediscoveryAvailable =
                likedTrackDao.countUnplayedLikedSince(thirtyDaysAgoMs) > 0

            // Variety: kinds of the last few notifications sent.
            val recentKinds = preferencesStore.notificationsRecentKinds.first()
                .mapNotNull { runCatching { NotificationContent.Kind.valueOf(it) }.getOrNull() }
                .toSet()
            val lastSeasonal = preferencesStore.notificationsLastSeasonalDate.first()
                .takeIf { it.isNotBlank() }
                ?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
            val lastPlaylist = preferencesStore.notificationsLastPlaylistDate.first()
                .takeIf { it.isNotBlank() }
                ?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
            val fourteenDaysAgoMs = today.minusDays(NotificationDecision.PLAYLIST_UNPLAYED_DAYS)
                .atStartOfDay(zone).toInstant().toEpochMilli()
            val stalePlaylistName =
                runCatching { playlistDao.findStalePlaylistName(fourteenDaysAgoMs) }.getOrNull()

            val message = NotificationDecision.decide(
                NotificationDecision.Input(
                    notificationsEnabled = enabled,
                    systemNotificationsEnabled = systemEnabled,
                    today = today,
                    hour = hour,
                    sentToday = sentToday,
                    lastListenDate = lastListenDate,
                    streakDays = streak,
                    lastStreakCelebrated = lastCelebrated,
                    lastDiscoveryDate = lastDiscovery,
                    rediscoveryAvailable = rediscoveryAvailable,
                    recentKinds = recentKinds,
                    lastSeasonalDate = lastSeasonal,
                    lastPlaylistDate = lastPlaylist,
                    stalePlaylistName = stalePlaylistName,
                ),
            )
            if (message != null) {
                VerieonNotifications.post(context, message)
                val milestone = if (message.kind == NotificationContent.Kind.STREAK) {
                    NotificationDecision.STREAK_MILESTONES
                        .filter { it <= streak && it > lastCelebrated }
                        .maxOrNull()
                } else null
                val discoveryDate =
                    if (message.kind == NotificationContent.Kind.DISCOVERY) today.toString()
                    else null
                val seasonalDate =
                    if (message.kind == NotificationContent.Kind.SEASONAL) today.toString()
                    else null
                val playlistDate =
                    if (message.kind == NotificationContent.Kind.PLAYLIST) today.toString()
                    else null
                preferencesStore.recordNotificationSent(
                    date = today.toString(),
                    countToday = sentToday + 1,
                    kind = message.kind.name,
                    streakMilestone = milestone,
                    discoveryDate = discoveryDate,
                    seasonalDate = seasonalDate,
                    playlistDate = playlistDate,
                )
            }
        } catch (_: Exception) {
            // Best-effort: a failed nudge is never a crash.
        } finally {
            runCatching { scheduleDaily() }
        }
    }
}
