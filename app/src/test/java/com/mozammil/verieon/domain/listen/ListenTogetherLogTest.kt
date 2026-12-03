package com.mozammil.verieon.domain.listen

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Listen Together diagnostics log (LT extras, 1 Dec 2026).
 * Pure JVM tests — the log is in-memory and framework-free.
 */
class ListenTogetherLogTest {

    @Test
    fun `entries append in order and format with a timestamp`() {
        val log = ListenTogetherLog()
        log.add("room", "Connected to room ABC123")
        log.add("sync", "Sought to room position")
        assertEquals(2, log.entries.value.size)
        assertTrue(log.entries.value[0].formatted().contains("[room] Connected to room ABC123"))
        assertTrue(log.asText().contains("Sought to room position"))
    }

    @Test
    fun `the buffer caps at 200 entries, oldest first out`() {
        val log = ListenTogetherLog()
        repeat(250) { i -> log.add("test", "entry $i") }
        assertEquals(ListenTogetherLog.MAX_ENTRIES, log.entries.value.size)
        assertEquals("entry 50", log.entries.value.first().message)
        assertEquals("entry 249", log.entries.value.last().message)
    }

    @Test
    fun `clear empties the log`() {
        val log = ListenTogetherLog()
        log.add("room", "something")
        log.clear()
        assertTrue(log.entries.value.isEmpty())
        assertEquals("", log.asText())
    }
}
