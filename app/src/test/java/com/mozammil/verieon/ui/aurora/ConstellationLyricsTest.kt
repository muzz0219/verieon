package com.mozammil.verieon.ui.aurora

import com.mozammil.verieon.model.LyricLine
import com.mozammil.verieon.model.LyricWord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * v1.3 — constellation-lyrics map.
 *
 * Pure JVM tests: words are flattened in singing order with
 * timings, the active word tracks the playback position, the
 * window is the sung line plus the next (capped at 14), the layout
 * measures words first and places them scattered so no two ever
 * overlap and none ever leaves the canvas, and the same song
 * always draws the same map.
 */
class ConstellationLyricsTest {

    private fun threeLines() = listOf(
        LyricLine(startMs = 0L, text = "hello world"),
        LyricLine(startMs = 4_000L, text = "foo bar baz"),
        LyricLine(startMs = 8_000L, text = "last one"),
    )

    @Test
    fun `words spread across a line window weighted by length when no word timings exist`() {
        val words = buildConstellationWords(threeLines())
        // Line 0 (0–4000 ms): "hello" and "world" are equal length,
        // so the weighted spread stays even: hello @0, world @2000.
        assertEquals("hello", words[0].text)
        assertEquals(0L, words[0].startMs)
        assertEquals(2_000L, words[0].endMs)
        assertEquals("world", words[1].text)
        assertEquals(2_000L, words[1].startMs)
        // Line 1 (4000–8000 ms): three equal words, ~1333 ms each.
        assertEquals("foo", words[2].text)
        assertEquals(4_000L, words[2].startMs)
        assertEquals(1, words[2].lineIndex)
        assertEquals(2, words[2].globalIndex)
        // Last line (8000–12000 ms): "last" (4 chars) gets a longer
        // slot than "one" (3 chars) — 2277 ms vs 1722 ms — so "one"
        // starts at 10277, not at the even-split 10000. The last
        // word's end is pinned to the window end (12000).
        assertEquals("last", words[5].text)
        assertEquals(8_000L, words[5].startMs)
        assertEquals(10_277L, words[5].endMs)
        assertEquals("one", words[6].text)
        assertEquals(10_277L, words[6].startMs)
        assertEquals(12_000L, words[6].endMs)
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
        // Before the first word -> nothing: the map stays quiet
        // during a music intro (Blue Eyes: ~20 s before the vocal).
        window = constellationWindow(words, -1)
        assertTrue(window.isEmpty())
    }

    @Test
    fun `map stays empty until the first word is sung`() {
        // Blue Eyes (5 Dec 2026): ~20 s music intro, first line
        // at [00:20.28] — the map must not show words before that.
        val lines = listOf(
            LyricLine(startMs = 20_280L, text = "Blue eyes hypnotize teri kardi ai mennu"),
            LyricLine(startMs = 24_000L, text = "second line here"),
        )
        val words = buildConstellationWords(lines)
        // Intro: nothing sung yet — no words on the map.
        assertEquals(-1, activeWordIndex(words, 0L))
        assertTrue(constellationWindow(words, activeWordIndex(words, 0L)).isEmpty())
        assertTrue(constellationWindow(words, -1).isEmpty())
        // First word starts: the map appears with lines 0 and 1.
        val window = constellationWindow(words, activeWordIndex(words, 20_280L))
        assertEquals(listOf(0, 0, 0, 0, 0, 0, 0, 1, 1, 1), window.map { it.lineIndex })
    }

    @Test
    fun `window caps at 14 words`() {
        val manyWords = (1..30).joinToString(" ") { "w$it" }
        val words = buildConstellationWords(
            listOf(LyricLine(startMs = 0L, text = manyWords)),
        )
        assertEquals(30, words.size)
        val window = constellationWindow(words, 0)
        assertEquals(CONSTELLATION_MAX_WORDS, window.size)
        assertEquals(14, window.size)
    }

    /** Estimated measured sizes: width per character, fixed height. */
    private fun estimatedSizes(
        words: List<ConstellationWord>,
        widthPerChar: Float,
        height: Float,
    ): List<WordSize> =
        words.map { WordSize(it.text.length * widthPerChar, height) }

    private data class TestRect(
        val left: Float,
        val top: Float,
        val right: Float,
        val bottom: Float,
    ) {
        fun intersects(other: TestRect): Boolean =
            left < other.right && right > other.left &&
                top < other.bottom && bottom > other.top
    }

    /**
     * The axis-aligned box of a placed (possibly rotated) word,
     * with the layout's padding — mirrors layoutConstellation.
     */
    private fun placedRect(placed: PlacedWord, size: WordSize): TestRect {
        val radians = Math.toRadians(placed.rotationDegrees.toDouble())
        val cos = abs(cos(radians)).toFloat()
        val sin = abs(sin(radians)).toFloat()
        val boxW = size.width * cos + size.height * sin +
            CONSTELLATION_WORD_PADDING_PX * 2
        val boxH = size.width * sin + size.height * cos +
            CONSTELLATION_WORD_PADDING_PX * 2
        return TestRect(
            placed.x - boxW / 2,
            placed.y - boxH / 2,
            placed.x + boxW / 2,
            placed.y + boxH / 2,
        )
    }

    /** No two placed words overlap, and none leaves the canvas. */
    private fun assertNoOverlapOrClip(
        window: List<ConstellationWord>,
        sizes: List<WordSize>,
        placed: List<PlacedWord>,
        width: Float,
        height: Float,
    ) {
        val sizeByGlobal = window.zip(sizes).associate { (word, size) ->
            word.globalIndex to size
        }
        val rects = placed.map {
            placedRect(it, sizeByGlobal.getValue(it.word.globalIndex))
        }
        for (rect in rects) {
            assertTrue(
                "rect $rect inside ${width}x$height canvas",
                rect.left >= 0f && rect.top >= 0f &&
                    rect.right <= width && rect.bottom <= height,
            )
        }
        for (i in rects.indices) {
            for (j in i + 1 until rects.size) {
                assertFalse(
                    "rects $i and $j overlap: ${rects[i]} vs ${rects[j]}",
                    rects[i].intersects(rects[j]),
                )
            }
        }
    }

    @Test
    fun `layout keeps every word inside the canvas`() {
        val words = buildConstellationWords(threeLines())
        val window = constellationWindow(words, 2)
        val sizes = estimatedSizes(window, widthPerChar = 14f, height = 36f)
        val placed = layoutConstellation(window, sizes, 1080f, 1400f, seed = 42L)
        assertEquals(window.size, placed.size)
        assertNoOverlapOrClip(window, sizes, placed, 1080f, 1400f)
    }

    @Test
    fun `layout is deterministic for the same seed`() {
        val words = buildConstellationWords(threeLines())
        val window = constellationWindow(words, 2)
        val sizes = estimatedSizes(window, widthPerChar = 14f, height = 36f)
        val first = layoutConstellation(window, sizes, 1080f, 1400f, seed = 7L)
        val second = layoutConstellation(window, sizes, 1080f, 1400f, seed = 7L)
        assertEquals(first, second)
        // A different seed draws a different map.
        val other = layoutConstellation(window, sizes, 1080f, 1400f, seed = 8L)
        assertFalse(first == other)
    }

    @Test
    fun `placed words never overlap`() {
        val words = buildConstellationWords(threeLines())
        val window = constellationWindow(words, 2)
        val sizes = estimatedSizes(window, widthPerChar = 14f, height = 36f)
        val placed = layoutConstellation(window, sizes, 1080f, 1400f, seed = 99L)
        assertEquals(window.size, placed.size)
        assertNoOverlapOrClip(window, sizes, placed, 1080f, 1400f)
    }

    @Test
    fun `hindi words in a short panel never overlap or clip`() {
        // The Chaleya case from the phone test (5 Dec): the old grid
        // crammed these into each other in a ~950x330 panel.
        val lines = listOf(
            LyricLine(startMs = 0L, text = "इश्क़ में दिल बना है"),
            LyricLine(startMs = 4_000L, text = "मैंने तुझको चुना है"),
        )
        val words = buildConstellationWords(lines)
        val window = constellationWindow(words, 0)
        // Line 0 (5 words) + line 1 (4 words).
        assertEquals(9, window.size)
        val sizes = estimatedSizes(window, widthPerChar = 22f, height = 48f)
        val placed = layoutConstellation(window, sizes, 950f, 330f, seed = 42L)
        assertEquals("every word must fit", window.size, placed.size)
        assertNoOverlapOrClip(window, sizes, placed, 950f, 330f)
    }

    @Test
    fun `long english words in a short panel never overlap or clip`() {
        val lines = listOf(
            LyricLine(
                startMs = 0L,
                text = "constellation wonderful everything beautiful",
            ),
            LyricLine(
                startMs = 4_000L,
                text = "supercalifragilistic wonderful tonight",
            ),
        )
        val words = buildConstellationWords(lines)
        val window = constellationWindow(words, 0)
        assertEquals(7, window.size)
        val sizes = estimatedSizes(window, widthPerChar = 13f, height = 40f)
        val placed = layoutConstellation(window, sizes, 950f, 330f, seed = 7L)
        assertEquals("every word must fit", window.size, placed.size)
        assertNoOverlapOrClip(window, sizes, placed, 950f, 330f)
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
        assertTrue(
            layoutConstellation(emptyList(), emptyList(), 1080f, 1400f, 1L).isEmpty(),
        )
    }
}
