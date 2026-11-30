package com.mozammil.verieon.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Slice 2.4: the LRC parser (§7.4) — malformed input is skipped, never a crash. */
class LrcParserTest {

    private val syncedLrc = """
        [ti:Test Song]
        [ar:Test Artist]
        [00:01.00] First line
        [00:05.50] Second line
        [00:10.00] Third line
    """.trimIndent()

    @Test
    fun parsesSyncedLinesInOrder() {
        val lines = LrcParser.parse(syncedLrc)
        assertEquals(3, lines.size)
        assertEquals(1_000L, lines[0].startMs)
        assertEquals("First line", lines[0].text)
        assertEquals(5_500L, lines[1].startMs)
        assertEquals(10_000L, lines[2].startMs)
    }

    @Test
    fun metadataTagsAreSkipped() {
        val lines = LrcParser.parse("[ti:Title]\n[ar:Artist]\n[00:01.00] Only line")
        assertEquals(1, lines.size)
        assertEquals("Only line", lines[0].text)
    }

    @Test
    fun multipleTimeTagsProduceMultipleLines() {
        val lines = LrcParser.parse("[00:01.00][00:05.00] Chorus line")
        assertEquals(2, lines.size)
        assertEquals(1_000L, lines[0].startMs)
        assertEquals(5_000L, lines[1].startMs)
        assertEquals("Chorus line", lines[1].text)
    }

    @Test
    fun malformedLinesAreSkippedNotCrashed() {
        val lines = LrcParser.parse(
            "[00:01.00] Good line\n" +
                "No tag at all\n" +
                "[xx:yy.zz] Bad tag\n" +
                "[00:02.00]\n" +
                "[00:03.00] Another good line",
        )
        assertEquals(2, lines.size)
        assertEquals("Good line", lines[0].text)
        assertEquals("Another good line", lines[1].text)
    }

    @Test
    fun blankAndGarbageInputYieldsEmpty() {
        assertTrue(LrcParser.parse("").isEmpty())
        assertTrue(LrcParser.parse("   \n\n").isEmpty())
        assertTrue(LrcParser.parse("not lyrics at all").isEmpty())
    }

    @Test
    fun parsesWordTimings() {
        val lines = LrcParser.parse(
            "[00:01.00]<00:01.00>First <00:01.50>second <00:02.00>word",
        )
        assertEquals(1, lines.size)
        assertTrue(lines[0].hasWordTimings)
        assertEquals(3, lines[0].words.size)
        assertEquals("First", lines[0].words[0].text)
        assertEquals(1_000L, lines[0].words[0].startMs)
        assertEquals(1_500L, lines[0].words[0].endMs)
        assertEquals(1_500L, lines[0].words[1].startMs)
        assertEquals("word", lines[0].words[2].text)
    }

    @Test
    fun lineWithoutWordTagsHasNoWordTimings() {
        val lines = LrcParser.parse("[00:01.00] Plain line")
        assertFalse(lines[0].hasWordTimings)
        assertTrue(lines[0].words.isEmpty())
    }

    @Test
    fun activeLineIndexFollowsPosition() {
        val lines = LrcParser.parse(syncedLrc)
        assertEquals(-1, LrcParser.activeLineIndex(lines, 0))
        assertEquals(-1, LrcParser.activeLineIndex(lines, 999))
        assertEquals(0, LrcParser.activeLineIndex(lines, 1_000))
        assertEquals(0, LrcParser.activeLineIndex(lines, 5_499))
        assertEquals(1, LrcParser.activeLineIndex(lines, 5_500))
        assertEquals(2, LrcParser.activeLineIndex(lines, 60_000))
    }

    @Test
    fun activeWordIndexFollowsPosition() {
        val line = LrcParser.parse(
            "[00:01.00]<00:01.00>First <00:01.50>second <00:02.00>word",
        )[0]
        assertEquals(-1, LrcParser.activeWordIndex(line, 999))
        assertEquals(0, LrcParser.activeWordIndex(line, 1_000))
        assertEquals(1, LrcParser.activeWordIndex(line, 1_500))
        assertEquals(2, LrcParser.activeWordIndex(line, 2_500))
    }

    @Test
    fun renderRoundTripKeepsTimesAndText() {
        val lines = LrcParser.parse(syncedLrc)
        val rendered = LrcParser.render(lines)
        val reparsed = LrcParser.parse(rendered)
        assertEquals(lines.map { it.startMs }, reparsed.map { it.startMs })
        assertEquals(lines.map { it.text }, reparsed.map { it.text })
    }
}
