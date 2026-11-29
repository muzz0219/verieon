package com.mozammil.octave.ui.common

import com.mozammil.octave.model.Track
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
}
