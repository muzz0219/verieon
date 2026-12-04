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

    @Test
    fun parseStripsWordTagsFromLineText() {
        val lines = LrcParser.parse(
            "[00:01.00]<00:01.00>First <00:01.50>second <00:02.00>word",
        )
        assertEquals(1, lines.size)
        assertEquals("First second word", lines[0].text)
        assertFalse(lines[0].text.contains("<"))
        assertTrue(lines[0].hasWordTimings)
    }

    @Test
    fun renderRoundTripKeepsWordTimings() {
        val lines = LrcParser.parse(
            "[00:01.00]<00:01.00>First <00:01.50>second <00:02.00>word",
        )
        val reparsed = LrcParser.parse(LrcParser.render(lines))
        assertEquals(1, reparsed.size)
        assertTrue(reparsed[0].hasWordTimings)
        assertEquals(
            lines[0].words.map { it.startMs },
            reparsed[0].words.map { it.startMs },
        )
        assertEquals(
            lines[0].words.map { it.text },
            reparsed[0].words.map { it.text },
        )
        assertEquals("First second word", reparsed[0].text)
    }

    @Test
    fun wordsForLineReturnsRealTimingsWhenPresent() {
        val line = LrcParser.parse(
            "[00:01.00]<00:01.00>First <00:01.50>second <00:02.00>word",
        )[0]
        val words = LrcParser.wordsForLine(line, 5_000L)
        assertEquals(line.words, words)
    }

    @Test
    fun wordsForLineEstimatesByWordLength() {
        // "one two three four": lengths 3, 3, 5, 4 (total 15).
        // Window 1000..5000 (4000 ms), minimums 240 ms, remaining
        // 3760 ms: slots 812 / 812 / 1313 / 1062 — no longer the
        // old even 1000 ms each.
        val line = LyricLine(startMs = 1_000L, text = "one two three four")
        val words = LrcParser.wordsForLine(line, 5_000L)
        assertEquals(4, words.size)
        assertEquals("one", words[0].text)
        assertEquals(1_000L, words[0].startMs)
        assertEquals(1_812L, words[0].endMs)
        assertEquals(1_812L, words[1].startMs)
        assertEquals(2_624L, words[2].startMs)
        assertEquals("four", words[3].text)
        assertEquals(3_937L, words[3].startMs)
        assertEquals(5_000L, words[3].endMs)
    }

    @Test
    fun wordsForLineWeightsByWordLength() {
        // Rap-like line: one 1-letter word, then 4, 6 and 4 letters.
        // Window 1000..4000 (3000 ms). Minimums take 4*60 = 240 ms,
        // the remaining 2760 ms split 1:4:6:4 over total length 15:
        // slots 244 / 796 / 1164 / 796. The even split would give
        // every word 750 ms — the long word must get clearly more
        // time than the short one.
        val line = LyricLine(startMs = 1_000L, text = "a bada rapper hoon")
        val words = LrcParser.wordsForLine(line, 4_000L)
        assertEquals(4, words.size)
        assertEquals(1_000L, words[0].startMs)
        assertEquals(1_244L, words[0].endMs)
        assertEquals(1_244L, words[1].startMs)
        assertEquals(2_040L, words[1].endMs)
        assertEquals(2_040L, words[2].startMs)
        assertEquals(3_204L, words[2].endMs)
        assertEquals(3_204L, words[3].startMs)
        assertEquals(4_000L, words[3].endMs)
        assertEquals(244L, words[0].endMs - words[0].startMs)
        assertEquals(1_164L, words[2].endMs - words[2].startMs)
    }

    @Test
    fun wordsForLineWeightsHindiWords() {
        // "मैंने तुझको चुना है": lengths 5, 5, 4, 2 (मैंने carries
        // an anusvara, so it is 5 code units, not 4) — total 16.
        // Window 1000..5000 (4000 ms), minimums 240 ms, remaining
        // 3760 ms: slots 1235 / 1235 / 1000 / 530.
        val line = LyricLine(startMs = 1_000L, text = "मैंने तुझको चुना है")
        val words = LrcParser.wordsForLine(line, 5_000L)
        assertEquals(4, words.size)
        assertEquals(1_000L, words[0].startMs)
        assertEquals(2_235L, words[0].endMs)
        assertEquals(2_235L, words[1].startMs)
        assertEquals(3_470L, words[1].endMs)
        assertEquals(3_470L, words[2].startMs)
        assertEquals(4_470L, words[2].endMs)
        assertEquals(4_470L, words[3].startMs)
        assertEquals(5_000L, words[3].endMs)
    }

    @Test
    fun wordsForLineMinimumSlotProtectsShortWords() {
        // A 1-letter word next to a 20-letter word in a 1000 ms
        // window: remaining 880 ms over total length 21 gives the
        // short word 60 + 41 = 101 ms — never 0, and far less than
        // the even split's 500 ms.
        val line = LyricLine(startMs = 0L, text = "a supercalifragilistic")
        val words = LrcParser.wordsForLine(line, 1_000L)
        assertEquals(2, words.size)
        assertEquals(0L, words[0].startMs)
        assertEquals(101L, words[0].endMs)
        assertEquals(101L, words[1].startMs)
        assertEquals(1_000L, words[1].endMs)
        // Window too small for the minimums (20 one-letter words in
        // 1000 ms): falls back to an even split, 50 ms each.
        val crowded = LrcParser.wordsForLine(
            LyricLine(startMs = 0L, text = "a a a a a a a a a a a a a a a a a a a a"),
            1_000L,
        )
        assertEquals(20, crowded.size)
        assertEquals(50L, crowded[1].startMs - crowded[0].startMs)
        assertEquals(1_000L, crowded[19].endMs)
        for (word in crowded) {
            assertTrue(word.endMs > word.startMs)
        }
    }

    @Test
    fun wordsForLineLastLineUsesFourSecondWindow() {
        val line = LyricLine(startMs = 10_000L, text = "last line here")
        val words = LrcParser.wordsForLine(line, null)
        assertEquals(3, words.size)
        assertEquals(10_000L, words[0].startMs)
        assertEquals(14_000L, words[2].endMs)
    }

    @Test
    fun wordsForLineHandlesDegenerateWindow() {
        // Next line at or before this line's start: fall back to the
        // 4 s window instead of dividing by zero or going backwards.
        val line = LyricLine(startMs = 5_000L, text = "two words")
        val words = LrcParser.wordsForLine(line, 5_000L)
        assertEquals(2, words.size)
        assertEquals(5_000L, words[0].startMs)
        assertEquals(9_000L, words[1].endMs)
        // A single word spans the whole window.
        val single = LrcParser.wordsForLine(
            LyricLine(startMs = 5_000L, text = "solo"),
            7_000L,
        )
        assertEquals(1, single.size)
        assertEquals(5_000L, single[0].startMs)
        assertEquals(7_000L, single[0].endMs)
    }

    @Test
    fun activeWordIndexFollowsEstimatedWords() {
        // Weighted boundaries for "one two three four": starts at
        // 1000, 1812, 2624, 3937 (see wordsForLineEstimatesByWordLength).
        val line = LyricLine(startMs = 1_000L, text = "one two three four")
        val estimated = LrcParser.wordsForLine(line, 5_000L)
        val withWords = line.copy(words = estimated)
        assertEquals(-1, LrcParser.activeWordIndex(withWords, 999))
        assertEquals(0, LrcParser.activeWordIndex(withWords, 1_000))
        assertEquals(0, LrcParser.activeWordIndex(withWords, 1_811))
        assertEquals(1, LrcParser.activeWordIndex(withWords, 1_812))
        assertEquals(1, LrcParser.activeWordIndex(withWords, 2_623))
        assertEquals(2, LrcParser.activeWordIndex(withWords, 2_624))
        assertEquals(3, LrcParser.activeWordIndex(withWords, 4_500))
    }
}
