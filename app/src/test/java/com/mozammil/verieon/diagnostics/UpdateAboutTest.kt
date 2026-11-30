package com.mozammil.verieon.diagnostics

import com.mozammil.verieon.ui.about.CHANGELOG
import com.mozammil.verieon.ui.about.CONTRIBUTORS
import com.mozammil.verieon.ui.about.CONTRIBUTORS_TOTAL_COMMITS
import com.mozammil.verieon.ui.about.RECENT_COMMITS
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Update / About tests (Echo §9.13–9.14, 1 Dec 2026). All
 * pure/JVM-testable: the auto-check due logic, the size formatter,
 * and the real-data sanity of the baked changelog / commits /
 * contributors (dates parse, hashes are hex, counts add up).
 * Android-only paths (AlarmManager, notifications, DownloadManager)
 * are exercised on the phone, not here.
 */
class UpdateAboutTest {

    // -- Auto update check due logic (#291) ------------------------

    @Test
    fun neverCheckedIsDue() {
        assertTrue(AutoUpdateCheck.isCheckDue(null, 1_000L))
    }

    @Test
    fun checkedAnHourAgoIsNotDue() {
        val now = 1_000_000_000L
        assertFalse(AutoUpdateCheck.isCheckDue(now - 3_600_000L, now))
    }

    @Test
    fun checkedTwentyFiveHoursAgoIsDue() {
        val now = 1_000_000_000L
        assertTrue(AutoUpdateCheck.isCheckDue(now - 25L * 3_600_000L, now))
    }

    @Test
    fun exactlyOneDayAgoIsDue() {
        val now = 1_000_000_000L
        assertTrue(
            AutoUpdateCheck.isCheckDue(now - AutoUpdateCheck.CHECK_INTERVAL_MS, now),
        )
    }

    @Test
    fun checkIntervalIsOneDay() {
        assertEquals(24L * 60 * 60 * 1000, AutoUpdateCheck.CHECK_INTERVAL_MS)
    }

    // -- Size formatter (clear downloaded updates, #288) ----------

    @Test
    fun formatSizeBytes() {
        assertEquals("512 B", UpdatesViewModel.formatSize(512))
    }

    @Test
    fun formatSizeKilobytes() {
        assertEquals("42 KB", UpdatesViewModel.formatSize(42_000))
    }

    @Test
    fun formatSizeMegabytes() {
        assertEquals("25.9 MB", UpdatesViewModel.formatSize(25_900_000))
    }

    // -- Baked real data: changelog (#293) ------------------------

    @Test
    fun changelogIsNonEmptyAndNewestFirst() {
        assertTrue(CHANGELOG.isNotEmpty())
        val dates = CHANGELOG.map { it.date }
        assertEquals(dates.sortedDescending(), dates)
    }

    @Test
    fun changelogEntriesNameRealCommits() {
        val hex = Regex("^[0-9a-f]{7}$")
        val date = Regex("^\\d{4}-\\d{2}-\\d{2}$")
        for (entry in CHANGELOG) {
            assertTrue("bad hash ${entry.commit}", hex.matches(entry.commit))
            assertTrue("bad date ${entry.date}", date.matches(entry.date))
            assertTrue(entry.title.isNotBlank())
            assertTrue(entry.details.isNotEmpty())
        }
    }

    // -- Baked real data: recent commits (#294) --------------------

    @Test
    fun recentCommitsAreFiftyNewestFirst() {
        assertEquals(50, RECENT_COMMITS.size)
        val dates = RECENT_COMMITS.map { it.date }
        assertEquals(dates.sortedDescending(), dates)
    }

    @Test
    fun recentCommitHashesAreHex() {
        val hex = Regex("^[0-9a-f]{7}$")
        for (commit in RECENT_COMMITS) {
            assertTrue("bad hash ${commit.hash}", hex.matches(commit.hash))
            assertTrue(commit.subject.isNotBlank())
            assertTrue(commit.author.isNotBlank())
        }
    }

    // -- Baked real data: contributors (#290) ----------------------

    @Test
    fun contributorCountsAddUpToTotal() {
        assertEquals(
            CONTRIBUTORS_TOTAL_COMMITS,
            CONTRIBUTORS.sumOf { it.commits },
        )
    }

    @Test
    fun contributorDatesAreOrdered() {
        for (contributor in CONTRIBUTORS) {
            assertTrue(contributor.firstCommit <= contributor.lastCommit)
            assertTrue(contributor.commits > 0)
        }
    }

    @Test
    fun ownerIsTopContributor() {
        assertEquals("Md. Mozammil Siddiqui", CONTRIBUTORS.first().name)
    }
}
