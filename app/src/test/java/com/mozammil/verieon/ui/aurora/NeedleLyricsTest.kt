package com.mozammil.verieon.ui.aurora

import com.mozammil.verieon.model.LyricLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v1.3 — Needle lyrics (needlemac reel).
 *
 * Pure JVM tests: the visible stack is the sung word plus the
 * three before it (max four), oldest first so the current word is
 * last (bottom); size and opacity grade by recency; nothing shows
 * before the first word is sung.
 */
class NeedleLyricsTest {

    private fun threeLines() = listOf(
        LyricLine(startMs = 0L, text = "hello world"),
        LyricLine(startMs = 4_000L, text = "foo bar baz"),
        LyricLine(startMs = 8_000L, text = "last one"),
    )

    private fun words() = buildConstellationWords(threeLines())

    @Test
    fun `stack is empty before the first word is sung`() {
        val all = words()
        assertEquals(-1, activeWordIndex(all, -1L))
        assertTrue(needleStack(all, -1).isEmpty())
        assertTrue(needleStack(all, activeWordIndex(all, -1L)).isEmpty())
    }

    @Test
    fun `stack at the start shows only the sung words`() {
        val all = words()
        var stack = needleStack(all, activeWordIndex(all, 0L))
        assertEquals(listOf("hello"), stack.map { it.text })
        assertEquals(listOf(0), stack.map { it.recency })
        stack = needleStack(all, activeWordIndex(all, 2_000L))
        assertEquals(listOf("hello", "world"), stack.map { it.text })
        assertEquals(listOf(1, 0), stack.map { it.recency })
    }

    @Test
    fun `stack shows the current word plus the three before it`() {
        val all = words()
        // At 8000 ms the sung word is "last" (index 5).
        val stack = needleStack(all, activeWordIndex(all, 8_000L))
        assertEquals(listOf("foo", "bar", "baz", "last"), stack.map { it.text })
        assertEquals(listOf(3, 2, 1, 0), stack.map { it.recency })
        assertEquals(4_000L, stack[0].startMs)
        assertEquals(8_000L, stack[3].startMs)
    }

    @Test
    fun `stack is capped at four words mid-song`() {
        val all = words()
        // At 11000 ms the sung word is "one" (index 6); "hello" and
        // "world" have already left at the top.
        val stack = needleStack(all, activeWordIndex(all, 11_000L))
        assertEquals(listOf("bar", "baz", "last", "one"), stack.map { it.text })
        assertEquals(listOf(3, 2, 1, 0), stack.map { it.recency })
        assertEquals(4, stack.size)
    }

    @Test
    fun `current word is always last and largest`() {
        val all = words()
        for (position in listOf(0L, 2_500L, 5_000L, 8_500L, 99_000L)) {
            val stack = needleStack(all, activeWordIndex(all, position))
            assertTrue(stack.isNotEmpty())
            assertEquals(0, stack.last().recency)
            assertEquals(1.0f, needleSizeFactor(stack.last().recency), 0.001f)
            assertEquals(1.0f, needleAlpha(stack.last().recency), 0.001f)
        }
    }

    @Test
    fun `size factors grade by recency`() {
        assertEquals(1.0f, needleSizeFactor(0), 0.001f)
        assertEquals(0.5f, needleSizeFactor(1), 0.001f)
        assertEquals(0.25f, needleSizeFactor(2), 0.001f)
        assertEquals(0.14f, needleSizeFactor(3), 0.001f)
        assertEquals(0.14f, needleSizeFactor(9), 0.001f)
    }

    @Test
    fun `alphas grade by recency`() {
        assertEquals(1.0f, needleAlpha(0), 0.001f)
        assertEquals(0.78f, needleAlpha(1), 0.001f)
        assertEquals(0.58f, needleAlpha(2), 0.001f)
        assertEquals(0.42f, needleAlpha(3), 0.001f)
        assertEquals(0.42f, needleAlpha(9), 0.001f)
    }
}
