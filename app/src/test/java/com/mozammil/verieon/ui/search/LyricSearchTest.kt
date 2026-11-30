package com.mozammil.verieon.ui.search

import org.junit.Assert.assertEquals
import org.junit.Test

/** Slice 2.4: find-by-lyric (§7.4 S3) — the snippet shows the remembered line. */
class LyricSearchTest {

    @Test
    fun snippetQuotesTheRememberedLine() {
        assertEquals(
            "Lyric: \"tum hi ho\"",
            lyricMatchSnippet("tum hi ho"),
        )
    }

    @Test
    fun snippetKeepsTheLineVerbatim() {
        val line = "  dil ne yeh kaha hai dil se  "
        assertEquals("Lyric: \"$line\"", lyricMatchSnippet(line))
    }
}
