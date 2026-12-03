package com.mozammil.verieon.ui.aurora

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Redesign Stage 2 — Mood Dial math.
 *
 * Pure JVM tests: the angle/offset mapping, the 8 named stops, the
 * per-mood default (Artwork everywhere — the app learns, it does
 * not presume).
 */
class MoodDialTest {

    @Test
    fun `top of the dial is Artwork offset zero`() {
        assertEquals(0f, offsetForAngle(0f), 0.001f)
        assertEquals(MoodDialStop.ARTWORK, stopForAngle(0f))
    }

    @Test
    fun `clockwise warms toward Gold and Rose`() {
        assertEquals(0.5f, offsetForAngle(90f), 0.001f)
        assertEquals(MoodDialStop.GOLD, stopForAngle(90f))
        assertEquals(MoodDialStop.ROSE, stopForAngle(135f))
    }

    @Test
    fun `counter-clockwise cools toward Teal and Violet`() {
        assertEquals(-0.5f, offsetForAngle(270f), 0.001f)
        assertEquals(MoodDialStop.TEAL, stopForAngle(270f))
        assertEquals(MoodDialStop.VIOLET, stopForAngle(315f))
    }

    @Test
    fun `bottom of the dial is Mono from either side`() {
        assertEquals(1f, offsetForAngle(180f), 0.001f)
        // -180 normalises to 180: the same point at the bottom, so
        // the offset is +1 (Mono is one stop, reached either way).
        assertEquals(1f, offsetForAngle(-180f), 0.001f)
        assertEquals(MoodDialStop.MONO, stopForAngle(180f))
        assertEquals(MoodDialStop.MONO, stopForAngle(-180f))
        assertTrue(isMonoOffset(1f))
        assertTrue(isMonoOffset(-0.95f))
        assertFalse(isMonoOffset(0.75f))
    }

    @Test
    fun `angle and offset round-trip`() {
        // -1 is the same dial point as +1 (Mono at the bottom), so it
        // round-trips to +1 instead of -1.
        assertEquals(1f, offsetForAngle(angleForOffset(-1f)), 0.001f)
        for (offset in listOf(-0.75f, -0.25f, 0f, 0.25f, 0.5f, 0.75f, 1f)) {
            assertEquals(offset, offsetForAngle(angleForOffset(offset)), 0.001f)
        }
    }

    @Test
    fun `touch point above centre is zero degrees, right is ninety`() {
        assertEquals(0f, angleForPoint(0f, -100f), 0.001f)
        assertEquals(90f, angleForPoint(100f, 0f), 0.001f)
        assertEquals(180f, angleForPoint(0f, 100f), 0.001f)
        assertEquals(270f, angleForPoint(-100f, 0f), 0.001f)
    }

    @Test
    fun `all eight stops are distinct and cover the dial`() {
        assertEquals(8, MoodDialStop.inDialOrder.size)
        assertEquals(8, MoodDialStop.inDialOrder.map { it.label }.toSet().size)
        assertEquals(8, MoodDialStop.inDialOrder.map { it.offset }.toSet().size)
        // Every stop is reachable: its own offset maps back to it.
        for (stop in MoodDialStop.inDialOrder) {
            assertEquals(stop, stopForOffset(stop.offset))
        }
    }

    @Test
    fun `dial distance wraps across Mono`() {
        // +0.9 and -0.9 are neighbours across the bottom of the dial.
        assertEquals(0.2f, dialDistance(0.9f, -0.9f), 0.001f)
        assertEquals(0.5f, dialDistance(0f, 0.5f), 0.001f)
    }

    @Test
    fun `every mood starts at Artwork`() {
        for (tag in MoodTag.entries) {
            assertEquals(0f, defaultOffsetForMood(tag), 0.001f)
        }
    }

    @Test
    fun `mood tags resolve by key and fall back to Focus`() {
        assertEquals(MoodTag.WORKOUT, MoodTag.fromKey("workout"))
        assertEquals(MoodTag.NIGHT, MoodTag.fromKey("night"))
        assertEquals(MoodTag.FOCUS, MoodTag.fromKey("nope"))
        assertEquals(MoodTag.FOCUS, MoodTag.fromKey(null))
    }
}
