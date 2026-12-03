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

    @Test
    fun `stripe colour becomes the gradient start`() {
        val (start, end) = BrowseCardGradient.gradientFor("Chill", 4288988671.toInt())
        assertEquals(4288988671L, start)
        assertTrue(end != start)
        // The dark end keeps full opacity and the same hue, darker.
        assertEquals(0xFF000000L, end and 0xFF000000L)
        assertTrue((end shr 16) and 0xFF < (start shr 16) and 0xFF)
    }

    @Test
    fun `null stripe falls back to the name palette`() {
        assertEquals(
            BrowseCardGradient.gradientFor("Chill"),
            BrowseCardGradient.gradientFor("Chill", null),
        )
    }
}
