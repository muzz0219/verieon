package com.mozammil.verieon.domain.discovery

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BrowseCardGradientTest {

    @Test
    fun `same name always maps to the same gradient`() {
        assertEquals(
            BrowseCardGradient.gradientFor("Pop"),
            BrowseCardGradient.gradientFor("Pop"),
        )
        assertEquals(
            BrowseCardGradient.gradientFor("Hip-Hop"),
            BrowseCardGradient.gradientFor("Hip-Hop"),
        )
    }

    @Test
    fun `every name maps inside the palette`() {
        listOf("Pop", "Rock", "Workout", "Party", "", "A very long category name").forEach {
            assertTrue(BrowseCardGradient.palette.contains(BrowseCardGradient.gradientFor(it)))
        }
    }

    @Test
    fun `palette has enough entries to vary the grid`() {
        assertTrue(BrowseCardGradient.palette.size >= 6)
    }
}
