package com.mozammil.verieon.data.lyrics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Priority-order rules (pure): the user's order is honoured, an
 * old stored order never loses a provider, and a corrupt value
 * degrades to the default instead of an empty chain.
 */
class LyricsProvidersTest {

    @Test
    fun defaultOrderHasAllNineProvidersOnce() {
        assertEquals(9, LyricsProviders.DEFAULT_ORDER.size)
        assertEquals(LyricsProviders.DEFAULT_ORDER.toSet().size, 9)
        assertEquals("lrclib", LyricsProviders.DEFAULT_ORDER.first())
        assertEquals("youtube-subtitles", LyricsProviders.DEFAULT_ORDER.last())
    }

    @Test
    fun parseOrderKeepsStoredOrderAndAppendsMissing() {
        val parsed = LyricsProviders.parseOrder("kugou,lrclib")
        assertEquals("kugou", parsed[0])
        assertEquals("lrclib", parsed[1])
        assertEquals(9, parsed.size)
        assertEquals(9, parsed.toSet().size)
    }

    @Test
    fun parseOrderDropsUnknownIdsAndDuplicates() {
        val parsed = LyricsProviders.parseOrder("bogus,kugou,kugou,lrclib")
        assertTrue("bogus" !in parsed)
        assertEquals(9, parsed.size)
        assertEquals(9, parsed.toSet().size)
    }

    @Test
    fun parseOrderFallsBackToDefaultOnGarbage() {
        assertEquals(LyricsProviders.DEFAULT_ORDER, LyricsProviders.parseOrder(null))
        assertEquals(LyricsProviders.DEFAULT_ORDER, LyricsProviders.parseOrder(""))
        assertEquals(LyricsProviders.DEFAULT_ORDER, LyricsProviders.parseOrder("bogus,also-bogus"))
    }

    @Test
    fun moveShiftsOneStepAndClampsAtEnds() {
        val order = listOf("lrclib", "kugou", "betterlyrics")
        val moved = LyricsProviders.move(order, "kugou", -1)
        assertEquals(listOf("kugou", "lrclib", "betterlyrics"), moved.take(3))
        val clampedUp = LyricsProviders.move(order, "lrclib", -1)
        assertEquals("lrclib", clampedUp[0])
        val movedDown = LyricsProviders.move(order, "betterlyrics", 1)
        assertEquals("betterlyrics", movedDown[3])
        assertEquals("paxsenix", movedDown[2])
    }

    @Test
    fun encodeOrderRoundTrips() {
        val order = listOf("unison", "lrclib", "kugou")
        val encoded = LyricsProviders.encodeOrder(order)
        val parsed = LyricsProviders.parseOrder(encoded)
        assertEquals("unison", parsed[0])
        assertEquals("lrclib", parsed[1])
        assertEquals("kugou", parsed[2])
    }
}
