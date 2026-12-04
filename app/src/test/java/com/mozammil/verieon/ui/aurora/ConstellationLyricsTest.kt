package com.mozammil.verieon.ui.aurora

import com.mozammil.verieon.model.LyricLine
import com.mozammil.verieon.model.LyricWord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v1.3 — constellation-lyrics map.
 *
 * Pure JVM tests: words are flattened in singing order with
 * timings, the active word tracks the playback position, the
 * window is the sung line plus the next, the layout never puts a
 * word off-canvas or two words in one cell, and the same song
 * always draws the same map.
 */
class ConstellationLyricsTest {

    private fun threeLines() = listOf(
        LyricLine(startMs = 0L, text = "hello world"),
        LyricLine(startMs = 4_000L, text = "foo bar baz"),
        LyricLine(startMs = 8_000L, text = "last one"),
    )

    @Test
    fun `words spread evenly across a line window when no word timings exist`() {
        val words = buildConstellationWords(threeLines())
        // Line 0 (0–4000 ms): hello @0, world @2000.
        assertEquals("hello", words[0].text)
        assertEquals(0L, words[0].startMs)
        assertEquals(2_000L, words[0].endMs)
        assertEquals("world", words[1].text)
        assertEquals(2_000L, words[1].startMs)
        // Line 1 (4000–8000 ms): three words, ~1333 ms each.
        assertEquals("foo", words[2].text)
        assertEquals(4_000L, words[2].startMs)
        assertEquals(1, words[2].lineIndex)
        assertEquals(2, words[2].globalIndex)
        // Last line (8000–12000 ms): two words, 2000 ms each.
        assertEquals("last", words[5].text)
        assertEquals(8_000L, words[5].startMs)
        assertEquals("one", words[6].text)
        assertEquals(10_000L, words[6].startMs)
        assertEquals(7, words.size)
    }

    @Test
    fun `real enhanced word timings are kept, not re-spread`() {
        val lines = listOf(
            LyricLine(
                startMs = 0L,
                text = "a b",
                words = listOf(
                    LyricWord(startMs = 100L, endMs = 300L, text = "a"),
                    LyricWord(startMs = 300L, endMs = 900L, text = "b"),
                ),
            ),
        )
        val words = buildConstellationWords(lines)
        assertEquals(100L, words[0].startMs)
        assertEquals(300L, words[0].endMs)
        assertEquals(300L, words[1].startMs)
        assertEquals(900L, words[1].endMs)
    }

    @Test
    fun `active word is the last word that has started`() {
        val words = buildConstellationWords(threeLines())
        assertEquals(-1, activeWordIndex(words, -1L))
        assertEquals(0, activeWordIndex(words, 0L))
        assertEquals(0, activeWordIndex(words, 1_999L))
        assertEquals(1, activeWordIndex(words, 2_000L))
        assertEquals(5, activeWordIndex(words, 8_000L))
        assertEquals(6, activeWordIndex(words, 99_000L))
    }

    @Test
    fun `window is the sung line plus the next line`() {
        val words = buildConstellationWords(threeLines())
        // Active word in line 0 -> lines 0 and 1.
        var window = constellationWindow(words, activeWordIndex(words, 1_000L))
        assertEquals(listOf(0, 0, 1, 1, 1), window.map { it.lineIndex })
        // Active word in line 1 -> lines 1 and 2.
        window = constellationWindow(words, activeWordIndex(words, 5_000L))
        assertEquals(listOf(1, 1, 1, 2, 2), window.map { it.lineIndex })
        // Active word on the last line -> that line alone.
        window = constellationWindow(words, activeWordIndex(words, 9_000L))
        assertEquals(listOf(2, 2), window.map { it.lineIndex })
        // Before the first word -> the first two lines.
        window = constellationWindow(words, -1)
        assertEquals(listOf(0, 0, 1, 1, 1), window.map { it.lineIndex })
    }

    @Test
    fun `window caps at 24 words`() {
        val manyWords = (1..30).joinToString(" ") { "w$it" }
        val words = buildConstellationWords(
            listOf(LyricLine(startMs = 0L, text = manyWords)),
        )
        assertEquals(30, words.size)
        val window = constellationWindow(words, 0)
        assertEquals(CONSTELLATION_MAX_WORDS, window.size)
    }

    @Test
    fun `layout keeps every word inside the canvas`() {
        val words = buildConstellationWords(threeLines())
        val window = constellationWindow(words, 2)
        val placed = layoutConstellation(window, 1080f, 1400f, seed = 42L)
        assertEquals(window.size, placed.size)
        for (word in placed) {
            assertTrue("x=${word.x} in bounds", word.x in 24f..(1080f - 24f))
            assertTrue("y=${word.y} in bounds", word.y in 24f..(1400f - 24f))
        }
    }

    @Test
    fun `layout is deterministic for the same seed`() {
        val words = buildConstellationWords(threeLines())
        val window = constellationWindow(words, 2)
        val first = layoutConstellation(window, 1080f, 1400f, seed = 7L)
        val second = layoutConstellation(window, 1080f, 1400f, seed = 7L)
        assertEquals(first, second)
        // A different seed draws a different map.
        val other = layoutConstellation(window, 1080f, 1400f, seed = 8L)
        assertFalse(first == other)
    }

    @Test
    fun `layout never puts two words in the same cell`() {
        val words = buildConstellationWords(threeLines())
        val window = constellationWindow(words, 2)
        val width = 1080f
        val height = 1400f
        val placed = layoutConstellation(window, width, height, seed = 99L)
        val margin = 24f
        val cols = 4
        val rows = 2 // 5 words -> 2 rows
        val cellW = (width - margin * 2) / cols
        val cellH = (height - margin * 2) / rows
        val cells = placed.map { word ->
            val col = ((word.x - margin) / cellW).toInt().coerceIn(0, cols - 1)
            val row = ((word.y - margin) / cellH).toInt().coerceIn(0, rows - 1)
            col to row
        }
        assertEquals(cells.size, cells.toSet().size)
    }

    @Test
    fun `active and sung classification follows the active index`() {
        val words = buildConstellationWords(threeLines())
        val active = 2
        assertTrue(isConstellationActive(words[2], active))
        assertFalse(isConstellationSung(words[2], active))
        assertTrue(isConstellationSung(words[0], active))
        assertTrue(isConstellationSung(words[1], active))
        assertFalse(isConstellationActive(words[3], active))
        assertFalse(isConstellationSung(words[3], active))
        assertFalse(isConstellationActive(words[0], -1))
        assertFalse(isConstellationSung(words[0], -1))
    }

    @Test
    fun `empty lines produce an empty map`() {
        assertTrue(buildConstellationWords(emptyList()).isEmpty())
        assertEquals(-1, activeWordIndex(emptyList(), 5_000L))
        assertTrue(constellationWindow(emptyList(), -1).isEmpty())
        assertTrue(layoutConstellation(emptyList(), 1080f, 1400f, 1L).isEmpty())
    }
}
