package com.mozammil.verieon.domain.notifications

import java.time.LocalDate

/**
 * Pure decision logic for Verieon push notifications.
 *
 * No Android dependency — everything here runs on the plain JVM, so
 * the rules are covered by unit tests ([NotificationDecisionTest]).
 * The scheduler ([NotificationScheduler]) only gathers the inputs
 * and posts the result; it never decides.
 *
 * Rules (boss order, 10 Dec 2026):
 * - Max 5 notifications per day, total (boss order — was 2, raised).
 * - Quiet hours 23:00–07:00: never send (the alarms only fire at
 *   09:00 / 12:00 / 15:00 / 19:00 / 21:00, so this is a defensive
 *   second check).
 * - NEVER the same kind twice in a row: candidates are built in
 *   priority order, and the first candidate whose kind was NOT among
 *   the last 3 kinds sent wins. If every candidate is a recent kind,
 *   the top candidate still fires — a nudge beats silence. New kinds
 *   keep being invented (see NotificationContent) so the rotation
 *   never goes stale.
 * - Priority: streak milestone > seasonal/festival > weekend >
 *   playlist > mood > re-engagement > discovery > morning/evening
 *   rotation.
 * - Streak milestones are 7 / 14 / 30 days, each celebrated once.
 * - Seasonal fires at most once every 3 days inside its window.
 * - Playlist fires at most once a week, only when a real playlist
 *   went unplayed for 14+ days.
 * - Re-engagement fires when the last listen was 2+ days ago.
 * - Discovery fires at most once a week, and only when a liked track
 *   went unplayed for 30+ days (a real local signal, not a guess).
 */
object NotificationDecision {

    const val MAX_PER_DAY = 5
    const val REENGAGEMENT_DAYS = 2L
    const val DISCOVERY_MIN_INTERVAL_DAYS = 7L
    const val DISCOVERY_UNPLAYED_DAYS = 30L
    const val PLAYLIST_MIN_INTERVAL_DAYS = 7L
    const val PLAYLIST_UNPLAYED_DAYS = 14L
    const val SEASONAL_MIN_INTERVAL_DAYS = 3L
    val STREAK_MILESTONES = listOf(7, 14, 30)
    const val QUIET_START_HOUR = 23
    const val QUIET_END_HOUR = 7
    /** How many recently-sent kinds the variety rule remembers. */
    const val RECENT_KINDS_KEPT = 3

    data class Input(
        /** The Settings toggle. */
        val notificationsEnabled: Boolean,
        /** System-level gate (NotificationManager.areNotificationsEnabled). */
        val systemNotificationsEnabled: Boolean,
        val today: LocalDate,
        /** Local hour of the slot that fired (9, 12, 15, 19 or 21). */
        val hour: Int,
        /** How many notifications already sent today. */
        val sentToday: Int,
        /** Last day with at least one play, null when never listened. */
        val lastListenDate: LocalDate?,
        /** Consecutive listen days ending today/yesterday. */
        val streakDays: Int,
        /** Highest streak milestone already celebrated (0 = none). */
        val lastStreakCelebrated: Int,
        /** Last day a discovery notification was sent, null when never. */
        val lastDiscoveryDate: LocalDate?,
        /** True when a liked track went unplayed for 30+ days. */
        val rediscoveryAvailable: Boolean,
        /** Kinds of the last few notifications sent (variety rule). */
        val recentKinds: Set<NotificationContent.Kind> = emptySet(),
        /** Last day a seasonal notification was sent, null when never. */
        val lastSeasonalDate: LocalDate? = null,
        /** Last day a playlist notification was sent, null when never. */
        val lastPlaylistDate: LocalDate? = null,
        /** Name of a playlist unplayed 14+ days, null when none. */
        val stalePlaylistName: String? = null,
    )

    /**
     * Consecutive days with at least one play. Counts back from today
     * when today has a play, otherwise from yesterday — so a 09:00
     * check before today's first play still sees yesterday's streak.
     */
    fun streakDays(listenDays: Set<LocalDate>, today: LocalDate): Int {
        var streak = 0
        var day = if (today in listenDays) today else today.minusDays(1)
        while (day in listenDays) {
            streak++
            day = day.minusDays(1)
        }
        return streak
    }

    /** Deterministic daily rotation: same pool entry all day, a different one tomorrow. */
    internal fun <T> rotate(pool: List<T>, today: LocalDate, hour: Int): T =
        pool[(today.dayOfYear + hour) % pool.size]

    private fun dueSince(last: LocalDate?, today: LocalDate, minDays: Long): Boolean =
        last == null ||
            java.time.temporal.ChronoUnit.DAYS.between(last, today) >= minDays

    fun decide(input: Input): NotificationContent.Message? {
        if (!input.notificationsEnabled) return null
        if (!input.systemNotificationsEnabled) return null
        if (input.hour >= QUIET_START_HOUR || input.hour < QUIET_END_HOUR) return null
        if (input.sentToday >= MAX_PER_DAY) return null

        val today = input.today
        val isFriday = today.dayOfWeek == java.time.DayOfWeek.FRIDAY
        val isSunday = today.dayOfWeek == java.time.DayOfWeek.SUNDAY

        // Candidates in priority order. Each is built lazily — the
        // first one whose kind is NOT among the recently-sent kinds
        // wins (variety rule); if all are recent, the top one fires.
        val candidates = mutableListOf<NotificationContent.Message>()

        // 1. Streak milestone — highest uncelebrated one wins.
        val milestone = STREAK_MILESTONES
            .filter { it <= input.streakDays && it > input.lastStreakCelebrated }
            .maxOrNull()
        if (milestone != null) {
            candidates += NotificationContent.message(
                NotificationContent.streakBody(milestone),
                NotificationContent.Kind.STREAK,
            )
        }

        // 2. Seasonal / festival — only inside its window, at most
        // once every 3 days while the window lasts.
        val seasonal = NotificationContent.seasonalBody(today)
        if (seasonal != null &&
            dueSince(input.lastSeasonalDate, today, SEASONAL_MIN_INTERVAL_DAYS)
        ) {
            candidates += NotificationContent.message(
                seasonal,
                NotificationContent.Kind.SEASONAL,
            )
        }

        // 3. Weekend — Friday night at the evening slot, Sunday slow morning.
        if (isFriday && input.hour >= 19) {
            candidates += NotificationContent.message(
                NotificationContent.FRIDAY_NIGHT,
                NotificationContent.Kind.WEEKEND,
            )
        }
        if (isSunday && input.hour < 12) {
            candidates += NotificationContent.message(
                NotificationContent.SUNDAY_SLOW,
                NotificationContent.Kind.WEEKEND,
            )
        }

        // 4. Playlist — a real playlist unplayed 14+ days, weekly max.
        val stalePlaylist = input.stalePlaylistName
        if (stalePlaylist != null &&
            dueSince(input.lastPlaylistDate, today, PLAYLIST_MIN_INTERVAL_DAYS)
        ) {
            candidates += NotificationContent.message(
                NotificationContent.playlistBody(stalePlaylist),
                NotificationContent.Kind.PLAYLIST,
            )
        }

        // 5. Mood — dedicated kind for the midday/afternoon slots
        // only (12:00 / 15:00). The 09:00 slot belongs to the morning
        // pool and the evening slots to the playful pool, so mood
        // never swallows comeback, discovery or the rotation.
        if (input.hour == 12 || input.hour == 15) {
            candidates += NotificationContent.message(
                rotate(NotificationContent.mood, today, input.hour),
                NotificationContent.Kind.MOOD,
            )
        }

        // 6. Re-engagement — last listen 2+ days ago.
        val lastListen = input.lastListenDate
        if (lastListen != null &&
            java.time.temporal.ChronoUnit.DAYS.between(lastListen, today) >= REENGAGEMENT_DAYS
        ) {
            candidates += NotificationContent.message(
                rotate(NotificationContent.comeback, today, input.hour),
                NotificationContent.Kind.COMEBACK,
            )
        }

        // 7. Discovery — at most once a week, only with a real signal.
        if (input.rediscoveryAvailable &&
            dueSince(input.lastDiscoveryDate, today, DISCOVERY_MIN_INTERVAL_DAYS)
        ) {
            candidates += NotificationContent.message(
                rotate(NotificationContent.discovery, today, input.hour),
                NotificationContent.Kind.DISCOVERY,
            )
        }

        // 8. Rotation — morning pool before noon, playful pool later.
        candidates += if (input.hour < 12) {
            NotificationContent.message(
                rotate(NotificationContent.morningPool, today, input.hour),
                NotificationContent.Kind.MORNING,
            )
        } else {
            NotificationContent.message(
                rotate(NotificationContent.eveningPool, today, input.hour),
                NotificationContent.Kind.EVENING,
            )
        }

        // Variety rule: first candidate whose kind is not recent wins.
        return candidates.firstOrNull { it.kind !in input.recentKinds }
            ?: candidates.firstOrNull()
    }
}
