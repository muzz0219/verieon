package com.mozammil.verieon.ui.common

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Redesign Stage 4 — shared play-count formatting, hoisted from
 * `ui.aurora.AuroraChartsLogic` so every skin uses one copy.
 * Pure JVM tests: real counts only, never invented; null in, null out.
 */
class PlayCountFormatTest {

    @Test
    fun `formatPlayCount compacts server counts to the mockup form`() {
        assertEquals("219M", formatPlayCount("219M plays"))
        assertEquals("12.4k", formatPlayCount("12.4K plays"))
        assertEquals("9.1k", formatPlayCount("9.1k views"))
        assertEquals("1,234", formatPlayCount("1,234 plays"))
        assertEquals("3M", formatPlayCount("3 million plays"))
    }

    @Test
    fun `formatPlayCount passes null through — no count, no column`() {
        assertNull(formatPlayCount(null))
        assertNull(formatPlayCount(""))
        assertNull(formatPlayCount("   "))
    }
}
