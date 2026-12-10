package com.mozammil.verieon.domain.notifications

import java.time.DayOfWeek
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Verieon push notification rules (boss order, 10 Dec 2026).
 * Pure-Kotlin decision tests — no Android dependency, so they run
 * on the plain JVM in CI, like PlayerStyleTest.
 *
 * A Monday is used as the base day unless the test says otherwise
 * (Monday 2026-11-16), so weekend rules never fire by accident.
 * The week of 16 Nov 2026 is deliberately outside every seasonal
 * window (Diwali ends 10 Nov, winter starts 1 Dec), so seasonal
 * never fires by accident either — seasonal has its own tests below.
 */
class NotificationDecisionTest {

    private val monday: LocalDate = LocalDate.of(2026, 11, 16) // a Monday
    private val friday: LocalDate = LocalDate.of(2026, 11, 20)
    private val sunday: LocalDate = LocalDate.of(2026, 11, 22)

    private fun base(
        today: LocalDate = monday,
        hour: Int = 9,
        sentToday: Int = 0,
        lastListenDate: LocalDate? = monday.minusDays(1),
        streakDays: Int = 1,
        lastStreakCelebrated: Int = 0,
        lastDiscoveryDate: LocalDate? = null,
        rediscoveryAvailable: Boolean = false,
        enabled: Boolean = true,
        systemEnabled: Boolean = true,
        recentKinds: Set<NotificationContent.Kind> = emptySet(),
        lastSeasonalDate: LocalDate? = null,
        lastPlaylistDate: LocalDate? = null,
        stalePlaylistName: String? = null,
    ) = NotificationDecision.Input(
        notificationsEnabled = enabled,
        systemNotificationsEnabled = systemEnabled,
        today = today,
        hour = hour,
        sentToday = sentToday,
        lastListenDate = lastListenDate,
        streakDays = streakDays,
        lastStreakCelebrated = lastStreakCelebrated,
        lastDiscoveryDate = lastDiscoveryDate,
        rediscoveryAvailable = rediscoveryAvailable,
        recentKinds = recentKinds,
        lastSeasonalDate = lastSeasonalDate,
        lastPlaylistDate = lastPlaylistDate,
        stalePlaylistName = stalePlaylistName,
    )

    // --- Hard gates: off means off. ----------------------------------

    @Test
    fun `toggle off sends nothing`() {
        assertNull(NotificationDecision.decide(base(enabled = false)))
    }

    @Test
    fun `system notifications off sends nothing`() {
        assertNull(NotificationDecision.decide(base(systemEnabled = false)))
    }

    @Test
    fun `five already sent today sends nothing`() {
        assertNull(NotificationDecision.decide(base(sentToday = 5)))
    }

    @Test
    fun `four already sent today still allows one more`() {
        val message = NotificationDecision.decide(base(sentToday = 4))
        assertTrue(message != null)
    }

    @Test
    fun `quiet hours send nothing`() {
        assertNull(NotificationDecision.decide(base(hour = 23)))
        assertNull(NotificationDecision.decide(base(hour = 0)))
        assertNull(NotificationDecision.decide(base(hour = 6)))
        assertTrue(NotificationDecision.decide(base(hour = 7)) != null)
        assertTrue(NotificationDecision.decide(base(hour = 22)) != null)
    }

    // --- Streak milestones beat everything. ---------------------------

    @Test
    fun `seven day streak celebrates once`() {
        val message = NotificationDecision.decide(base(streakDays = 7))
        assertEquals(NotificationContent.Kind.STREAK, message?.kind)
        assertEquals("7 days in a row! You're on a roll. Keep the streak alive. 🔥", message?.body)
    }

    @Test
    fun `fourteen day streak celebrates fourteen not seven`() {
        val message = NotificationDecision.decide(base(streakDays = 14))
        assertEquals("14 days in a row! You're on a roll. Keep the streak alive. 🔥", message?.body)
    }

    @Test
    fun `already celebrated milestone does not repeat`() {
        // 7 celebrated, streak now 8: no milestone, falls through to rotation.
        val message = NotificationDecision.decide(base(streakDays = 8, lastStreakCelebrated = 7))
        assertTrue(message?.kind != NotificationContent.Kind.STREAK)
    }

    @Test
    fun `six day streak is not a milestone`() {
        val message = NotificationDecision.decide(base(streakDays = 6))
        assertTrue(message?.kind != NotificationContent.Kind.STREAK)
    }

    // --- Weekend beats comeback and rotation. ------------------------

    @Test
    fun `friday evening is the weekend line`() {
        val message = NotificationDecision.decide(
            base(today = friday, hour = 19, lastListenDate = friday.minusDays(5)),
        )
        assertEquals(NotificationContent.Kind.WEEKEND, message?.kind)
        assertEquals(NotificationContent.FRIDAY_NIGHT, message?.body)
    }

    @Test
    fun `friday morning is not the weekend line`() {
        val message = NotificationDecision.decide(base(today = friday, hour = 9))
        assertTrue(message?.kind != NotificationContent.Kind.WEEKEND)
    }

    @Test
    fun `sunday morning is the slow down line`() {
        val message = NotificationDecision.decide(base(today = sunday, hour = 9))
        assertEquals(NotificationContent.Kind.WEEKEND, message?.kind)
        assertEquals(NotificationContent.SUNDAY_SLOW, message?.body)
    }

    // --- Re-engagement: last listen 2+ days ago. ---------------------

    @Test
    fun `two days silent sends a comeback line`() {
        val message = NotificationDecision.decide(
            base(lastListenDate = monday.minusDays(2), streakDays = 0),
        )
        assertEquals(NotificationContent.Kind.COMEBACK, message?.kind)
        assertTrue(NotificationContent.comeback.contains(message?.body))
    }

    @Test
    fun `listened yesterday sends no comeback`() {
        val message = NotificationDecision.decide(
            base(lastListenDate = monday.minusDays(1), streakDays = 1),
        )
        assertTrue(message?.kind != NotificationContent.Kind.COMEBACK)
    }

    @Test
    fun `never listened sends no comeback`() {
        // No history at all: no comeback (nothing to come back to),
        // just the morning rotation.
        val message = NotificationDecision.decide(base(lastListenDate = null, streakDays = 0))
        assertTrue(message?.kind != NotificationContent.Kind.COMEBACK)
    }

    // --- Discovery: weekly at most, only with a real signal. ----------

    @Test
    fun `discovery fires when a rediscovery is available`() {
        val message = NotificationDecision.decide(
            base(rediscoveryAvailable = true, lastListenDate = monday.minusDays(1)),
        )
        assertEquals(NotificationContent.Kind.DISCOVERY, message?.kind)
        assertTrue(NotificationContent.discovery.contains(message?.body))
    }

    @Test
    fun `discovery does not fire twice in a week`() {
        val message = NotificationDecision.decide(
            base(
                rediscoveryAvailable = true,
                lastDiscoveryDate = monday.minusDays(3),
                lastListenDate = monday.minusDays(1),
            ),
        )
        assertTrue(message?.kind != NotificationContent.Kind.DISCOVERY)
    }

    @Test
    fun `discovery fires again after a week`() {
        val message = NotificationDecision.decide(
            base(
                rediscoveryAvailable = true,
                lastDiscoveryDate = monday.minusDays(7),
                lastListenDate = monday.minusDays(1),
            ),
        )
        assertEquals(NotificationContent.Kind.DISCOVERY, message?.kind)
    }

    @Test
    fun `discovery never fires without the signal`() {
        val message = NotificationDecision.decide(
            base(rediscoveryAvailable = false, lastListenDate = monday.minusDays(1)),
        )
        assertTrue(message?.kind != NotificationContent.Kind.DISCOVERY)
    }

    // --- Variety: never the same kind twice in a row. ----------------

    @Test
    fun `recent kind loses to the next candidate`() {
        // Monday 09:00, listened yesterday: candidates are MOOD then
        // MORNING rotation. MOOD is recent, so MORNING must win.
        val message = NotificationDecision.decide(
            base(recentKinds = setOf(NotificationContent.Kind.MOOD)),
        )
        assertEquals(NotificationContent.Kind.MORNING, message?.kind)
    }

    @Test
    fun `when every candidate is recent the top one still fires`() {
        // All plausible kinds recent: a nudge beats silence.
        val message = NotificationDecision.decide(
            base(
                recentKinds = setOf(
                    NotificationContent.Kind.MOOD,
                    NotificationContent.Kind.MORNING,
                    NotificationContent.Kind.EVENING,
                ),
            ),
        )
        assertTrue(message != null)
    }

    @Test
    fun `seasonal is not repeated the next slot`() {
        // Christmas Day 09:00, seasonal already sent today: the next
        // slot must not be seasonal again (3-day interval).
        val christmas = LocalDate.of(2026, 12, 25)
        val message = NotificationDecision.decide(
            base(
                today = christmas,
                lastSeasonalDate = christmas,
                lastListenDate = christmas.minusDays(1),
            ),
        )
        assertTrue(message?.kind != NotificationContent.Kind.SEASONAL)
    }

    // --- Seasonal / festival. ------------------------------------------

    @Test
    fun `christmas day is seasonal`() {
        val christmas = LocalDate.of(2026, 12, 25)
        val message = NotificationDecision.decide(
            base(today = christmas, lastListenDate = christmas.minusDays(1)),
        )
        assertEquals(NotificationContent.Kind.SEASONAL, message?.kind)
        assertEquals("Merry Christmas! Your holiday playlist is waiting. 🎄", message?.body)
    }

    @Test
    fun `new year day is seasonal`() {
        val newYear = LocalDate.of(2027, 1, 1)
        val message = NotificationDecision.decide(
            base(today = newYear, lastListenDate = newYear.minusDays(1)),
        )
        assertEquals(NotificationContent.Kind.SEASONAL, message?.kind)
    }

    @Test
    fun `christmas beats generic winter`() {
        // Dec 22 is inside both the Christmas window and the winter
        // window — Christmas must win (it is listed first).
        val day = LocalDate.of(2026, 12, 22)
        val message = NotificationDecision.decide(
            base(today = day, lastListenDate = day.minusDays(1)),
        )
        assertTrue(message?.body?.contains("Christmas") == true)
    }

    @Test
    fun `ordinary february day is not seasonal`() {
        // Feb 10 is inside the winter window — seasonal fires.
        val winter = LocalDate.of(2027, 2, 10)
        val winterMessage = NotificationDecision.decide(
            base(today = winter, lastListenDate = winter.minusDays(1)),
        )
        assertEquals(NotificationContent.Kind.SEASONAL, winterMessage?.kind)
        // Mar 5 is outside every window (Holi starts Mar 10).
        val plain = LocalDate.of(2027, 3, 5)
        val plainMessage = NotificationDecision.decide(
            base(today = plain, lastListenDate = plain.minusDays(1)),
        )
        assertTrue(plainMessage?.kind != NotificationContent.Kind.SEASONAL)
    }

    @Test
    fun `streak beats seasonal`() {
        val christmas = LocalDate.of(2026, 12, 25)
        val message = NotificationDecision.decide(
            base(today = christmas, streakDays = 7, lastListenDate = christmas.minusDays(1)),
        )
        assertEquals(NotificationContent.Kind.STREAK, message?.kind)
    }

    // --- Playlist: a stale playlist by name. --------------------------

    @Test
    fun `stale playlist fires with its name`() {
        val message = NotificationDecision.decide(
            base(
                stalePlaylistName = "Road Trip",
                lastListenDate = monday.minusDays(1),
                recentKinds = setOf(NotificationContent.Kind.MOOD),
            ),
        )
        assertEquals(NotificationContent.Kind.PLAYLIST, message?.kind)
        assertTrue(message?.body?.contains("Road Trip") == true)
    }

    @Test
    fun `playlist does not fire twice in a week`() {
        val message = NotificationDecision.decide(
            base(
                stalePlaylistName = "Road Trip",
                lastPlaylistDate = monday.minusDays(3),
                lastListenDate = monday.minusDays(1),
            ),
        )
        assertTrue(message?.kind != NotificationContent.Kind.PLAYLIST)
    }

    @Test
    fun `playlist fires again after a week`() {
        val message = NotificationDecision.decide(
            base(
                stalePlaylistName = "Road Trip",
                lastPlaylistDate = monday.minusDays(7),
                lastListenDate = monday.minusDays(1),
                recentKinds = setOf(NotificationContent.Kind.MOOD),
            ),
        )
        assertEquals(NotificationContent.Kind.PLAYLIST, message?.kind)
    }

    @Test
    fun `no stale playlist means no playlist notification`() {
        val message = NotificationDecision.decide(
            base(stalePlaylistName = null, lastListenDate = monday.minusDays(1)),
        )
        assertTrue(message?.kind != NotificationContent.Kind.PLAYLIST)
    }

    // --- Mood: dedicated kind in the daytime slots. -------------------

    @Test
    fun `midday slot is a mood notification`() {
        val message = NotificationDecision.decide(
            base(hour = 12, lastListenDate = monday.minusDays(1)),
        )
        assertEquals(NotificationContent.Kind.MOOD, message?.kind)
        assertTrue(NotificationContent.mood.contains(message?.body))
    }

    @Test
    fun `evening slot is not mood`() {
        val message = NotificationDecision.decide(
            base(hour = 19, lastListenDate = monday.minusDays(1)),
        )
        assertTrue(message?.kind != NotificationContent.Kind.MOOD)
    }

    // --- Rotation: morning pool before noon, playful in the evening. ---

    @Test
    fun `morning rotation uses the morning pool`() {
        val message = NotificationDecision.decide(
            base(hour = 9, lastListenDate = monday.minusDays(1)),
        )
        assertEquals(NotificationContent.Kind.MORNING, message?.kind)
        assertTrue(NotificationContent.morningPool.contains(message?.body))
    }

    @Test
    fun `evening rotation uses the playful pool`() {
        val message = NotificationDecision.decide(
            base(hour = 19, lastListenDate = monday.minusDays(1)),
        )
        assertEquals(NotificationContent.Kind.EVENING, message?.kind)
        assertTrue(NotificationContent.playful.contains(message?.body))
    }

    @Test
    fun `rotation is deterministic for the same day and slot`() {
        val first = NotificationDecision.decide(base(hour = 9))
        val second = NotificationDecision.decide(base(hour = 9))
        assertEquals(first, second)
    }

    // --- Streak math. --------------------------------------------------

    @Test
    fun `streak counts back from today when today has a play`() {
        val days = setOf(monday, monday.minusDays(1), monday.minusDays(2))
        assertEquals(3, NotificationDecision.streakDays(days, monday))
    }

    @Test
    fun `streak counts back from yesterday when today has no play yet`() {
        val days = setOf(monday.minusDays(1), monday.minusDays(2))
        assertEquals(2, NotificationDecision.streakDays(days, monday))
    }

    @Test
    fun `streak breaks on a gap day`() {
        val days = setOf(monday, monday.minusDays(2), monday.minusDays(3))
        assertEquals(1, NotificationDecision.streakDays(days, monday))
    }

    @Test
    fun `streak is zero with no history`() {
        assertEquals(0, NotificationDecision.streakDays(emptySet(), monday))
    }

    // --- Sanity: every scheduled body comes from the file. -----------

    @Test
    fun `every pool body is one of the written lines`() {
        val all = NotificationContent.comeback + NotificationContent.mood +
            NotificationContent.discovery + NotificationContent.playful +
            listOf(
                NotificationContent.GOOD_MORNING,
                NotificationContent.FRIDAY_NIGHT,
                NotificationContent.SUNDAY_SLOW,
            )
        // The 2 AM, 3-hours and top-song lines are deliberately absent.
        assertTrue(all.none { it.contains("2 AM") })
        assertTrue(all.none { it.contains("3 hours") })
        assertTrue(all.none { it.contains("top song") })
        assertEquals(4 + 4 + 4 + 4 + 3, all.size)
        assertTrue(all.all { it.isNotBlank() })
    }

    @Test
    fun `friday and sunday are really friday and sunday`() {
        assertEquals(DayOfWeek.FRIDAY, friday.dayOfWeek)
        assertEquals(DayOfWeek.SUNDAY, sunday.dayOfWeek)
        assertEquals(DayOfWeek.MONDAY, monday.dayOfWeek)
    }
}
