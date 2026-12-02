package com.mozammil.verieon.domain.player

import org.junit.Assert.assertEquals
import org.junit.Test

/** v1.2 queue work (Dec 2026): Repeat cycles OFF → ALL → ONE → OFF. */
class RepeatModeTest {

    @Test
    fun `repeat cycles off all one off`() {
        assertEquals(RepeatMode.ALL, RepeatMode.OFF.next())
        assertEquals(RepeatMode.ONE, RepeatMode.ALL.next())
        assertEquals(RepeatMode.OFF, RepeatMode.ONE.next())
    }
}
