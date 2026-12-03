package com.mozammil.verieon.data.lyrics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** TTML parsing (pure): line/word times, time formats, entity decoding. */
class TtmlParserTest {

    private val ttml = """
        <tt xmlns="http://www.w3.org/ns/ttml" xmlns:itunes="http://music.apple.com/lyric-ttml-internal">
          <body><div>
            <p begin="00:00:01.234" end="00:00:03.000"><span begin="00:00:01.234" end="00:00:01.800">Hello </span><span begin="00:00:01.800" end="00:00:03.000">world</span></p>
            <p begin="00:00:05.000" end="00:00:07.000">Second &amp; line</p>
            <p begin="8.500s" end="10s">Offset time</p>
            <p>No begin — skipped</p>
          </div></body>
        </tt>
    """.trimIndent()

    @Test
    fun parsesLinesWithWordTimings() {
        val lines = TtmlParser.parse(ttml)
        assertEquals(3, lines.size)
        assertEquals(1234L, lines[0].startMs)
        assertEquals("Hello world", lines[0].text)
        assertEquals(2, lines[0].words.size)
        assertEquals("Hello", lines[0].words[0].text)
        assertEquals(1234L, lines[0].words[0].startMs)
        assertEquals(1800L, lines[0].words[1].startMs)
        assertEquals("Second & line", lines[1].text)
        assertEquals(5000L, lines[1].startMs)
        assertEquals(8500L, lines[2].startMs)
    }

    @Test
    fun parseTimeHandlesAllFormats() {
        assertEquals(3723456L, TtmlParser.parseTime("01:02:03.456"))
        assertEquals(62340L, TtmlParser.parseTime("01:02.34"))
        assertEquals(1234L, TtmlParser.parseTime("1.234s"))
        assertEquals(1234L, TtmlParser.parseTime("1234ms"))
        assertEquals(null, TtmlParser.parseTime("not-a-time"))
        assertEquals(null, TtmlParser.parseTime(null))
    }

    @Test
    fun blankOrGarbageReturnsEmpty() {
        assertTrue(TtmlParser.parse("").isEmpty())
        assertTrue(TtmlParser.parse("not xml at all").isEmpty())
        assertTrue(TtmlParser.parse("<tt></tt>").isEmpty())
    }

    @Test
    fun decodeEntitiesHandlesNumericRefs() {
        assertEquals("a'b", TtmlParser.decodeEntities("a&#39;b"))
        assertEquals("a'b", TtmlParser.decodeEntities("a&#x27;b"))
    }
}
