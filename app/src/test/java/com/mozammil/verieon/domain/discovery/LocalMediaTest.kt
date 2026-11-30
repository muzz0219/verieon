package com.mozammil.verieon.domain.discovery

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Local media (fix/features-discovery): filter, radio/mix order, picker search — all pure. */
class LocalMediaTest {

    private fun local(
        id: Long,
        title: String = "Song $id",
        artist: String = "Artist A",
        album: String = "Album A",
        durationMs: Long = 200_000L,
        path: String? = "/storage/emulated/0/Music/song$id.mp3",
    ) = LocalTrack(
        mediaId = id,
        title = title,
        artist = artist,
        album = album,
        durationMs = durationMs,
        uriString = "content://media/external/audio/media/$id",
        path = path,
    )

    @Test
    fun `toTrack uses the local prefix and back again`() {
        val track = local(42, "Hello", "Adele").toTrack()
        assertEquals("local:42", track.videoId)
        assertTrue(LocalTrack.isLocalVideoId(track.videoId))
        assertEquals(42L, LocalTrack.mediaIdOf(track.videoId))
        assertFalse(LocalTrack.isLocalVideoId("abc123"))
    }

    @Test
    fun `min duration drops short clips`() {
        val tracks = listOf(local(1, durationMs = 5_000L), local(2, durationMs = 200_000L))
        val kept = applyLocalMediaFilter(tracks, LocalMediaFilter(minDurationMs = 30_000))
        assertEquals(listOf(2L), kept.map { it.mediaId })
    }

    @Test
    fun `exclude mode drops excluded folders only`() {
        val tracks = listOf(
            local(1, path = "/storage/emulated/0/Music/a.mp3"),
            local(2, path = "/storage/emulated/0/Ringtones/b.mp3"),
            local(3, path = null),
        )
        val kept = applyLocalMediaFilter(
            tracks,
            LocalMediaFilter(
                excludedFolders = listOf("/storage/emulated/0/Ringtones"),
                folderFilterMode = "exclude",
            ),
        )
        // A track with no reported path is kept — dropping it would
        // silently hide a song MediaStore could not describe.
        assertEquals(listOf(1L, 3L), kept.map { it.mediaId })
    }

    @Test
    fun `include mode keeps only included folders`() {
        val tracks = listOf(
            local(1, path = "/storage/emulated/0/Music/a.mp3"),
            local(2, path = "/storage/emulated/0/Download/b.mp3"),
            local(3, path = null),
        )
        val kept = applyLocalMediaFilter(
            tracks,
            LocalMediaFilter(
                includedFolders = listOf("/storage/emulated/0/Music"),
                folderFilterMode = "include",
            ),
        )
        assertEquals(listOf(1L), kept.map { it.mediaId })
    }

    @Test
    fun `both mode is included minus excluded`() {
        val tracks = listOf(
            local(1, path = "/storage/emulated/0/Music/a.mp3"),
            local(2, path = "/storage/emulated/0/Music/ringtones/b.mp3"),
        )
        val kept = applyLocalMediaFilter(
            tracks,
            LocalMediaFilter(
                includedFolders = listOf("/storage/emulated/0/Music"),
                excludedFolders = listOf("/storage/emulated/0/Music/ringtones"),
                folderFilterMode = "both",
            ),
        )
        assertEquals(listOf(1L), kept.map { it.mediaId })
    }

    @Test
    fun `unknown filter mode behaves like exclude`() {
        val tracks = listOf(local(1, path = "/storage/emulated/0/Music/a.mp3"))
        val kept = applyLocalMediaFilter(tracks, LocalMediaFilter(folderFilterMode = "weird"))
        assertEquals(listOf(1L), kept.map { it.mediaId })
    }

    @Test
    fun `isUnderFolder matches the folder itself and below it`() {
        assertTrue(isUnderFolder("/a/b/c.mp3", "/a/b"))
        assertTrue(isUnderFolder("/a/b", "/a/b"))
        assertFalse(isUnderFolder("/a/bc/d.mp3", "/a/b"))
        assertFalse(isUnderFolder("/a/b/c.mp3", ""))
    }

    @Test
    fun `local radio orders album then artist then the rest`() {
        val seed = local(1, "Seed", "Artist A", "Album A")
        val library = listOf(
            seed,
            local(2, "Same Album", "Artist A", "Album A"),
            local(3, "Same Artist", "Artist A", "Album B"),
            local(4, "Other", "Artist B", "Album C"),
        )
        val order = localRadioOrder(seed, library, shuffledRest = listOf(local(4, "Other", "Artist B", "Album C")))
        assertEquals(listOf(1L, 2L, 3L, 4L), order.map { it.mediaId })
    }

    @Test
    fun `local mix puts played favourites first`() {
        val library = listOf(local(1), local(2), local(3))
        val order = localMixOrder(
            library,
            playCounts = mapOf(3L to 5, 1L to 2),
            shuffled = listOf(local(2), local(1), local(3)),
        )
        assertEquals(listOf(3L, 1L, 2L), order.map { it.mediaId })
    }

    @Test
    fun `picker search matches title artist album case-insensitively`() {
        val track = local(1, "Midnight Rain", "Taylor", "Midnights")
        assertTrue(matchesLocalQuery(track, "midnight"))
        assertTrue(matchesLocalQuery(track, "TAYLOR"))
        assertTrue(matchesLocalQuery(track, ""))
        assertFalse(matchesLocalQuery(track, "metal"))
    }
}
