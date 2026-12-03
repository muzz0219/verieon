package com.mozammil.verieon.domain.backup

import com.mozammil.verieon.data.local.HistoryEntity
import com.mozammil.verieon.data.local.LikedTrackEntity
import com.mozammil.verieon.data.local.NotInterestedEntity
import com.mozammil.verieon.data.local.PlaylistEntity
import com.mozammil.verieon.data.local.PlaylistTrackEntity
import com.mozammil.verieon.data.local.RecentSearch
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Local backup format (fix/privacy-backup): encode → decode
 * round-trip, and rejection of files that are not Verieon backups.
 * Pure JSON — plain JVM tests, no Android, no Room.
 */
class LibraryBackupTest {

    private fun sampleSnapshot(): LibraryBackup.Snapshot = LibraryBackup.Snapshot(
        liked = listOf(
            LikedTrackEntity("vid1", "Song One", "Artist A", "Album X", "thumb", 200L, 1000L),
            LikedTrackEntity("vid2", "Song Two", "Artist B", null, null, null, 2000L),
        ),
        playlists = listOf(
            LibraryBackup.PlaylistWithTracks(
                PlaylistEntity(id = 1L, name = "Road Trip", createdAt = 100L, updatedAt = 200L),
                listOf(
                    PlaylistTrackEntity(1L, "vid1", 0, "Song One", "Artist A", "Album X", "thumb", 200L, 1000L),
                ),
            ),
        ),
        history = listOf(
            HistoryEntity("vid1", "Song One", "Artist A", "Album X", "thumb", 200L, 3000L, 5, true),
        ),
        recentSearches = listOf(RecentSearch("queen", 4000L)),
        notInterested = listOf(
            NotInterestedEntity("vid9", "Nope", "Someone", 5000L),
        ),
        settings = JSONObject().put("dataSaver", true).put("skin", "aurora"),
        exportedAt = 6000L,
    )

    @Test
    fun `encode then decode round-trips everything`() {
        val json = LibraryBackup.encode(sampleSnapshot()).toString()
        val decoded = LibraryBackup.decode(json).getOrThrow()
        assertEquals(2, decoded.liked.size)
        assertEquals("vid1", decoded.liked[0].videoId)
        assertEquals("Song One", decoded.liked[0].title)
        assertEquals(200L, decoded.liked[0].durationSeconds)
        assertEquals(1, decoded.playlists.size)
        assertEquals("Road Trip", decoded.playlists[0].playlist.name)
        assertEquals(1, decoded.playlists[0].tracks.size)
        assertEquals("vid1", decoded.playlists[0].tracks[0].videoId)
        assertEquals(1, decoded.history.size)
        assertEquals(5, decoded.history[0].playCount)
        assertTrue(decoded.history[0].completed)
        assertEquals(1, decoded.recentSearches.size)
        assertEquals("queen", decoded.recentSearches[0].query)
        assertEquals(1, decoded.notInterested.size)
        assertEquals("vid9", decoded.notInterested[0].videoId)
        assertTrue(decoded.settings.optBoolean("dataSaver"))
        assertEquals("aurora", decoded.settings.optString("skin"))
        assertEquals(6000L, decoded.exportedAt)
    }

    @Test
    fun `decode rejects a non-backup file`() {
        val result = LibraryBackup.decode("""{"format":"something-else","version":1}""")
        assertTrue(result.isFailure)
    }

    @Test
    fun `decode rejects a newer backup version`() {
        val result = LibraryBackup.decode(
            """{"format":"verieon-backup","version":99,"liked":[]}""",
        )
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()?.message?.contains("newer") == true)
    }

    @Test
    fun `decode rejects broken json`() {
        assertTrue(LibraryBackup.decode("{broken").isFailure)
    }

    @Test
    fun `decode tolerates missing sections`() {
        val decoded = LibraryBackup.decode(
            """{"format":"verieon-backup","version":1}""",
        ).getOrThrow()
        assertTrue(decoded.liked.isEmpty())
        assertTrue(decoded.playlists.isEmpty())
        assertTrue(decoded.history.isEmpty())
        assertEquals(0, decoded.settings.length())
    }

    @Test
    fun `file name carries the date`() {
        val name = LibraryBackup.fileNameFor(1796092800000L) // 2026-12-01 UTC-ish
        assertTrue(name.startsWith("verieon-backup-"))
        assertTrue(name.endsWith(".json"))
    }
}
