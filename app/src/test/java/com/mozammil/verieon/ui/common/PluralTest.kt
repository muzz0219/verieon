package com.mozammil.verieon.ui.common

import org.junit.Assert.assertEquals
import org.junit.Test

/** Slice 2.3b: "1 songs" must read "1 song", everywhere counts appear. */
class PluralTest {

    @Test
    fun zeroUsesPlural() {
        assertEquals("0 songs", plural(0, "song"))
    }

    @Test
    fun oneUsesSingular() {
        assertEquals("1 song", plural(1, "song"))
    }

    @Test
    fun manyUsesPlural() {
        assertEquals("2 songs", plural(2, "song"))
        assertEquals("12 songs", plural(12, "song"))
    }

    @Test
    fun otherNouns() {
        assertEquals("1 playlist", plural(1, "playlist"))
        assertEquals("3 playlists", plural(3, "playlist"))
    }

    @Test
    fun irregularPluralOverride() {
        assertEquals("1 person", plural(1, "person", "people"))
        assertEquals("4 people", plural(4, "person", "people"))
    }
}
