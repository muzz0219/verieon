package com.mozammil.verieon.ui.common

import com.mozammil.verieon.model.Track
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Hotfix 2.2, Job 8 — the song-row meta line. The plays/views count
 * and the duration share their own line under the artist, so they can
 * never collide with the artist name; the one-line subtitle keeps
 * them joined with " • " for any caller that needs a single string.
 * Pure JVM, no Compose needed.
 */
class SongRowTest {

    private fun track(
        artist: String = "Arijit Singh, Sanjay Leela Bhansali & A.M. Turaz",
        viewCount: String? = "219M plays",
        durationSeconds: Long? = 204L,
    ) = Track(
        videoId = "mThwDbcEqaI",
        title = "Binte Dil",
        artist = artist,
        album = "Padmaavat",
        durationSeconds = durationSeconds,
        thumbnailUrl = null,
        viewCount = viewCount,
    )

    @Test
    fun metaJoinsCountAndDuration() {
        assertEquals("219M plays • 3:24", formatSongMeta(track()))
    }

    @Test
    fun metaWithCountOnly() {
        assertEquals("219M plays", formatSongMeta(track(durationSeconds = null)))
    }

    @Test
    fun metaWithDurationOnly() {
        assertEquals("3:24", formatSongMeta(track(viewCount = null)))
    }

    @Test
    fun metaBlankWhenNeither() {
        assertEquals("", formatSongMeta(track(viewCount = null, durationSeconds = null)))
    }

    @Test
    fun subtitleJoinsArtistCountAndDuration() {
        assertEquals(
            "Arijit Singh, Sanjay Leela Bhansali & A.M. Turaz • 219M plays • 3:24",
            formatSongSubtitle(track()),
        )
    }

    @Test
    fun subtitleSkipsBlankArtist() {
        assertEquals(
            "101K views",
            formatSongSubtitle(track(artist = "", viewCount = "101K views", durationSeconds = null)),
        )
    }

    // ---- Verdict fix (30 Nov 2026): a count glued onto the artist ----

    @Test
    fun gluedCountIsStrippedFromArtist() {
        assertEquals(
            "Arijit Singh, Sanjay Leela Bhansali & A.M. Turaz",
            cleanArtistName("Arijit Singh, Sanjay Leela Bhansali & A.M. Turaz219M plays"),
        )
    }

    @Test
    fun gluedCountWithoutUnitWordIsStripped() {
        assertEquals(
            "Arijit Singh, Sanjay Leela Bhansali & A.M. Turaz",
            cleanArtistName("Arijit Singh, Sanjay Leela Bhansali & A.M. Turaz219M"),
        )
    }

    @Test
    fun separatedCountIsStrippedFromArtist() {
        assertEquals(
            "Arijit Singh, Sanjay Leela Bhansali & A.M. Turaz",
            cleanArtistName("Arijit Singh, Sanjay Leela Bhansali & A.M. Turaz • 219M plays"),
        )
    }

    @Test
    fun cleanArtistIsUnchanged() {
        assertEquals("One Direction", cleanArtistName("One Direction"))
        assertEquals("Maroon 5", cleanArtistName("Maroon 5"))
        assertEquals("Blink-182", cleanArtistName("Blink-182"))
    }

    @Test
    fun gluedCountMovesToMetaLine() {
        val glued = track(
            artist = "Arijit Singh, Sanjay Leela Bhansali & A.M. Turaz219M plays",
            viewCount = null,
        )
        assertEquals("219M • 3:24", formatSongMeta(glued))
        assertEquals(
            "Arijit Singh, Sanjay Leela Bhansali & A.M. Turaz • 219M • 3:24",
            formatSongSubtitle(glued),
        )
    }

    @Test
    fun metaPrefersRealViewCountOverGluedOne() {
        // viewCount set AND a glued artist: the count appears once.
        val both = track(
            artist = "Arijit Singh, Sanjay Leela Bhansali & A.M. Turaz219M plays",
            viewCount = "219M plays",
        )
        assertEquals("219M plays • 3:24", formatSongMeta(both))
    }
}
