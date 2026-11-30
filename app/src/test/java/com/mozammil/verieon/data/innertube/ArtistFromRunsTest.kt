package com.mozammil.verieon.data.innertube

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Hotfix 2.2 merge — the artist-only extraction that the playback
 * branch tested as [InnerTubeParsers.runsToText] now lives in
 * [InnerTubeParsers.artistFromRuns]: the search branch's design
 * splits the jobs — [InnerTubeParsers.runsToText] rebuilds the full
 * subtitle ("Artist • 219M plays", separators kept) while
 * [InnerTubeParsers.artistFromRuns] returns the artist segment
 * only. Same seven behaviours, tested against the function that
 * now implements them. The old version dropped the " • "
 * separators and joined everything else, so a Video result jammed
 * its plays count onto the artist name ("A.M. Turaz219M views") —
 * and the same jam hit shelf subtitles. Pure JVM, no fixtures
 * needed.
 */
class ArtistFromRunsTest {

    private fun run(text: String) = InnerTubeParsers.TextRun(text, null)

    @Test
    fun `song runs return the artist only`() {
        // Second column after the type label: artist, album, duration.
        val runs = listOf(
            run(" • "), run("Arijit Singh"),
            run(" • "), run("Padmaavat"),
            run(" • "), run("3:24"),
        )
        assertEquals("Arijit Singh", InnerTubeParsers.artistFromRuns(runs))
    }

    @Test
    fun `video runs never jam the views count onto the artist`() {
        // The reported bug: "A.M. Turaz219M views".
        val runs = listOf(
            run(" • "), run("A.M. Turaz"),
            run(" • "), run("219M views"),
        )
        assertEquals("A.M. Turaz", InnerTubeParsers.artistFromRuns(runs))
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
            InnerTubeParsers.artistFromRuns(runs),
        )
    }

    @Test
    fun `a views-only column is not an artist`() {
        // Album-page rows carry play counts in this column.
        assertEquals("", InnerTubeParsers.artistFromRuns(listOf(run("219M views"))))
        assertEquals(
            "",
            InnerTubeParsers.artistFromRuns(listOf(run("652M monthly audience"))),
        )
    }

    @Test
    fun `a duration-only column is not an artist`() {
        assertEquals("", InnerTubeParsers.artistFromRuns(listOf(run("3:24"))))
    }

    @Test
    fun `a leading type label is dropped for shelf subtitles`() {
        val runs = listOf(
            run("Song"), run(" • "), run("Arijit Singh"),
            run(" • "), run("Padmaavat"),
        )
        assertEquals("Arijit Singh", InnerTubeParsers.artistFromRuns(runs))
    }

    @Test
    fun `empty runs return empty`() {
        assertEquals("", InnerTubeParsers.artistFromRuns(emptyList()))
    }

    @Test
    fun `runsToText keeps the bullet between artist and count`() {
        // The subtitle side of the split: full text, separators kept.
        val runs = listOf(
            run("Arijit Singh"),
            run(" • "), run("219M plays"),
        )
        assertEquals(
            "Arijit Singh • 219M plays",
            InnerTubeParsers.runsToText(runs),
        )
    }
}
