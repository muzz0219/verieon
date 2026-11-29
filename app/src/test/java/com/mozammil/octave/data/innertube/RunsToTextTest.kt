package com.mozammil.octave.data.innertube

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Hotfix 2.2 — [InnerTubeParsers.runsToText] returns the ARTIST
 * segment only. The old version dropped the " • " separators and
 * joined everything else, so a Video result jammed its plays count
 * onto the artist name ("A.M. Turaz219M views") — and the same jam
 * hit shelf subtitles. Pure JVM, no fixtures needed.
 */
class RunsToTextTest {

    private fun run(text: String) = InnerTubeParsers.TextRun(text, null)

    @Test
    fun `song runs return the artist only`() {
        // Second column after the type label: artist, album, duration.
        val runs = listOf(
            run(" • "), run("Arijit Singh"),
            run(" • "), run("Padmaavat"),
            run(" • "), run("3:24"),
        )
        assertEquals("Arijit Singh", InnerTubeParsers.runsToText(runs))
    }

    @Test
    fun `video runs never jam the views count onto the artist`() {
        // The reported bug: "A.M. Turaz219M views".
        val runs = listOf(
            run(" • "), run("A.M. Turaz"),
            run(" • "), run("219M views"),
        )
        assertEquals("A.M. Turaz", InnerTubeParsers.runsToText(runs))
    }

    @Test
    fun `multi-artist runs keep their separators`() {
        val runs = listOf(
            run(" • "), run("Artist1"), run(", "), run("Artist2"),
            run(" & "), run("Artist3"),
            run(" • "), run("Some Album"),
        )
        assertEquals(
            "Artist1, Artist2 & Artist3",
            InnerTubeParsers.runsToText(runs),
        )
    }

    @Test
    fun `a views-only column is not an artist`() {
        // Album-page rows carry play counts in this column.
        assertEquals("", InnerTubeParsers.runsToText(listOf(run("219M views"))))
        assertEquals(
            "",
            InnerTubeParsers.runsToText(listOf(run("652M monthly audience"))),
        )
    }

    @Test
    fun `a duration-only column is not an artist`() {
        assertEquals("", InnerTubeParsers.runsToText(listOf(run("3:24"))))
    }

    @Test
    fun `a leading type label is dropped for shelf subtitles`() {
        val runs = listOf(
            run("Song"), run(" • "), run("Arijit Singh"),
            run(" • "), run("Padmaavat"),
        )
        assertEquals("Arijit Singh", InnerTubeParsers.runsToText(runs))
    }

    @Test
    fun `empty runs return empty`() {
        assertEquals("", InnerTubeParsers.runsToText(emptyList()))
    }
}
