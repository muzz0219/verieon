package com.mozammil.verieon.domain.ringtone

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Ringtone + trimmer rules — pure JVM, no device needed. */
class RingtoneRulesTest {

    @Test
    fun clampKeepsALegalRange() {
        val (start, end) = RingtoneRules.clampRange(10_000, 40_000, 200_000)
        assertEquals(10_000L, start)
        assertEquals(40_000L, end)
    }

    @Test
    fun clampCapsAtSixtySeconds() {
        val (start, end) = RingtoneRules.clampRange(0, 200_000, 200_000)
        assertEquals(0L, start)
        assertEquals(60_000L, end)
    }

    @Test
    fun clampFixesAReversedRange() {
        val (start, end) = RingtoneRules.clampRange(50_000, 10_000, 200_000)
        assertEquals(50_000L, start)
        assertEquals(51_000L, end)
    }

    @Test
    fun clampKeepsAShortSongWhole() {
        val (start, end) = RingtoneRules.clampRange(0, 20_000, 20_000)
        assertEquals(0L, start)
        assertEquals(20_000L, end)
    }

    @Test
    fun clampNeverLeavesTheSong() {
        val (start, end) = RingtoneRules.clampRange(190_000, 250_000, 200_000)
        assertEquals(190_000L, start)
        assertEquals(200_000L, end)
    }

    @Test
    fun defaultRangeIsFirstThirtySeconds() {
        val (start, end) = RingtoneRules.defaultRange(200_000)
        assertEquals(0L, start)
        assertEquals(30_000L, end)
    }

    @Test
    fun defaultRangeIsWholeSongWhenShort() {
        val (start, end) = RingtoneRules.defaultRange(20_000)
        assertEquals(0L, start)
        assertEquals(20_000L, end)
    }

    @Test
    fun formatTimeIsMinutesColonSeconds() {
        assertEquals("0:00", RingtoneRules.formatTimeMs(0))
        assertEquals("0:05", RingtoneRules.formatTimeMs(5_000))
        assertEquals("1:05", RingtoneRules.formatTimeMs(65_000))
        assertEquals("3:24", RingtoneRules.formatTimeMs(204_000))
    }

    @Test
    fun parseTimeAcceptsMinutesAndBareSeconds() {
        assertEquals(65_000L, RingtoneRules.parseTimeMs("1:05"))
        assertEquals(65_000L, RingtoneRules.parseTimeMs("01:05"))
        assertEquals(65_000L, RingtoneRules.parseTimeMs("65"))
    }

    @Test
    fun parseTimeRejectsNonsense() {
        assertNull(RingtoneRules.parseTimeMs(""))
        assertNull(RingtoneRules.parseTimeMs("abc"))
        assertNull(RingtoneRules.parseTimeMs("1:60"))
        assertNull(RingtoneRules.parseTimeMs("1:05:30"))
        assertNull(RingtoneRules.parseTimeMs("-1:00"))
    }

    @Test
    fun fileNameSanitizesIllegalCharacters() {
        assertEquals(
            "My - Song - Live ringtone.m4a",
            RingtoneRules.trimmedFileName("My / Song : Live"),
        )
    }

    @Test
    fun fileNameFallsBackWhenBlank() {
        assertEquals(
            "Verieon ringtone ringtone.m4a",
            RingtoneRules.trimmedFileName("   "),
        )
    }

    @Test
    fun soundTypesMapToTheirOwnSystemTypeAndFolder() {
        // Values are the RingtoneManager / Environment constants'
        // documented values (1 / 2 / 4, "Ringtones" / "Notifications"
        // / "Alarms") — asserted as literals, because the stub
        // android.jar returns 0 / null for those fields under plain
        // JVM unit tests.
        assertEquals(1, SoundType.RINGTONE.ringtoneManagerType)
        assertEquals("Ringtones", SoundType.RINGTONE.relativePath)
        assertEquals("is_ringtone", SoundType.RINGTONE.mediaStoreColumn)
        assertEquals(2, SoundType.NOTIFICATION.ringtoneManagerType)
        assertEquals("Notifications", SoundType.NOTIFICATION.relativePath)
        assertEquals("is_notification", SoundType.NOTIFICATION.mediaStoreColumn)
        assertEquals(4, SoundType.ALARM.ringtoneManagerType)
        assertEquals("Alarms", SoundType.ALARM.relativePath)
        assertEquals("is_alarm", SoundType.ALARM.mediaStoreColumn)
    }
}
