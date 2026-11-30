package com.mozammil.verieon.domain.connect

import com.mozammil.verieon.domain.connect.EchoConnectProtocol.LibrarySnapshot
import com.mozammil.verieon.domain.connect.EchoConnectProtocol.PlaylistSnapshot
import com.mozammil.verieon.domain.connect.EchoConnectProtocol.TrackSnapshot
import com.mozammil.verieon.ui.echoconnect.EchoConnectViewModel
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Echo Connect protocol (1 Dec 2026). Pure JVM tests — no Android,
 * no player, no network. Covers the pairing code, the token, the
 * library JSON codec, and the bidirectional no-duplicates merge.
 */
class EchoConnectProtocolTest {

    private fun track(id: String) = TrackSnapshot(
        videoId = id,
        title = "Song $id",
        artist = "Artist $id",
        album = null,
        thumbnailUrl = null,
        durationSeconds = 180L,
    )

    // --- pairing code ------------------------------------------------------

    @Test
    fun `pair code is always six digits`() {
        repeat(200) {
            val code = EchoConnectProtocol.generatePairCode()
            assertEquals(6, code.length)
            assertTrue(EchoConnectProtocol.isPairCodeFormat(code))
            assertTrue(code[0] != '0')
        }
    }

    @Test
    fun `pair code format rejects junk`() {
        assertFalse(EchoConnectProtocol.isPairCodeFormat(""))
        assertFalse(EchoConnectProtocol.isPairCodeFormat("12345"))
        assertFalse(EchoConnectProtocol.isPairCodeFormat("1234567"))
        assertFalse(EchoConnectProtocol.isPairCodeFormat("12a456"))
        assertFalse(EchoConnectProtocol.isPairCodeFormat(" 12345"))
        assertTrue(EchoConnectProtocol.isPairCodeFormat("000000"))
    }

    @Test
    fun `tokens are unique per pairing`() {
        val a = EchoConnectProtocol.generateToken()
        val b = EchoConnectProtocol.generateToken()
        assertNotEquals(a, b)
        assertTrue(a.isNotBlank() && b.isNotBlank())
    }

    // --- JSON codec ----------------------------------------------------------

    @Test
    fun `library round-trips through JSON including nulls`() {
        val snapshot = LibrarySnapshot(
            liked = listOf(track("a"), track("b")),
            playlists = listOf(
                PlaylistSnapshot("Road trip", listOf(track("c"))),
                PlaylistSnapshot("Empty", emptyList()),
            ),
        )
        val decoded = EchoConnectProtocol.decodeLibrary(EchoConnectProtocol.encodeLibrary(snapshot))
        assertNotNull(decoded)
        assertEquals(listOf("a", "b"), decoded!!.liked.map { it.videoId })
        assertEquals(listOf("Road trip", "Empty"), decoded.playlists.map { it.name })
        assertEquals(listOf("c"), decoded.playlists[0].tracks.map { it.videoId })
        assertTrue(decoded.playlists[1].tracks.isEmpty())
        assertNull(decoded.liked[0].album)
        assertEquals(180L, decoded.liked[0].durationSeconds)
    }

    @Test
    fun `decode skips tracks without a video id and dedupes`() {
        val json = JSONObject().apply {
            put("liked", org.json.JSONArray().apply {
                put(JSONObject().put("title", "No id"))
                put(JSONObject().put("videoId", "x").put("title", "X").put("artist", "A"))
                put(JSONObject().put("videoId", "x").put("title", "X dup").put("artist", "A"))
            })
            put("playlists", org.json.JSONArray())
        }
        val decoded = EchoConnectProtocol.decodeLibrary(json)
        assertNotNull(decoded)
        assertEquals(listOf("x"), decoded!!.liked.map { it.videoId })
    }

    @Test
    fun `decode of an empty object is an empty library, not a crash`() {
        val decoded = EchoConnectProtocol.decodeLibrary(JSONObject())
        assertNotNull(decoded)
        assertTrue(decoded!!.liked.isEmpty())
        assertTrue(decoded.playlists.isEmpty())
    }

    // --- merge -----------------------------------------------------------------

    @Test
    fun `merge adds only what is missing, nothing is deleted`() {
        val incoming = LibrarySnapshot(
            liked = listOf(track("a"), track("new")),
            playlists = listOf(
                PlaylistSnapshot("Road trip", listOf(track("a"), track("b"))),
                PlaylistSnapshot("Brand new", listOf(track("c"))),
            ),
        )
        val plan = EchoConnectProtocol.computeMerge(
            incoming = incoming,
            existingLikedIds = setOf("a"),
            existingPlaylists = mapOf("Road trip" to setOf("a")),
        )
        assertEquals(listOf("new"), plan.likedToAdd.map { it.videoId })
        assertEquals(listOf("Brand new"), plan.playlistsToCreate.map { it.name })
        assertEquals(mapOf("Road trip" to listOf("b")), plan.tracksToAddByPlaylist.mapValues { it.value.map { t -> t.videoId } })
        assertEquals(1, plan.likedAdded)
        assertEquals(1, plan.playlistsCreated)
        assertEquals(2, plan.tracksAdded)
    }

    @Test
    fun `merge matches playlist names case-insensitively`() {
        val incoming = LibrarySnapshot(
            liked = emptyList(),
            playlists = listOf(PlaylistSnapshot("road TRIP", listOf(track("z")))),
        )
        val plan = EchoConnectProtocol.computeMerge(
            incoming = incoming,
            existingLikedIds = emptySet(),
            existingPlaylists = mapOf("Road trip" to emptySet()),
        )
        assertTrue(plan.playlistsToCreate.isEmpty())
        assertEquals(listOf("z"), plan.tracksToAddByPlaylist["Road trip"]?.map { it.videoId })
    }

    @Test
    fun `merge of an identical library is a no-op`() {
        val incoming = LibrarySnapshot(
            liked = listOf(track("a")),
            playlists = listOf(PlaylistSnapshot("Road trip", listOf(track("a")))),
        )
        val plan = EchoConnectProtocol.computeMerge(
            incoming = incoming,
            existingLikedIds = setOf("a"),
            existingPlaylists = mapOf("Road trip" to setOf("a")),
        )
        assertTrue(plan.likedToAdd.isEmpty())
        assertTrue(plan.playlistsToCreate.isEmpty())
        assertTrue(plan.tracksToAddByPlaylist.isEmpty())
        assertEquals(0, plan.tracksAdded)
    }

    @Test
    fun `merge summary says already in sync when nothing is new`() {
        val empty = EchoConnectProtocol.MergePlan(emptyList(), emptyList(), emptyMap())
        assertTrue(EchoConnectProtocol.mergeSummary(empty, "Pulled from X").contains("already in sync"))
        val some = EchoConnectProtocol.MergePlan(
            likedToAdd = listOf(track("n")),
            playlistsToCreate = listOf(PlaylistSnapshot("P", listOf(track("x")))),
            tracksToAddByPlaylist = emptyMap(),
        )
        val summary = EchoConnectProtocol.mergeSummary(some, "Pulled from X")
        assertTrue(summary.contains("1 liked song"))
        assertTrue(summary.contains("1 new playlist"))
    }

    // --- host:port parsing (ViewModel helper) -----------------------------------

    @Test
    fun `host port parsing accepts bare addresses and explicit ports`() {
        assertEquals("192.168.1.5" to 4691, EchoConnectViewModel.parseHostPort("192.168.1.5"))
        assertEquals("192.168.1.5" to 8080, EchoConnectViewModel.parseHostPort("192.168.1.5:8080"))
        assertEquals("192.168.1.5" to 4691, EchoConnectViewModel.parseHostPort("http://192.168.1.5:4691/"))
    }
}
