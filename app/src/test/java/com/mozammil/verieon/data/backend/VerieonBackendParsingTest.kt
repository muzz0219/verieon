package com.mozammil.verieon.data.backend

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Verieon backend JSON parsing (integrations, 30 Nov 2026).
 * Exercises the contract in API.md against hand-built JSON that
 * mirrors the live responses — no network, no Android.
 */
class VerieonBackendParsingTest {

    private val configJson = """
        {
          "version": 1,
          "banners": [{"id": "b1", "title": "New skins", "message": "Aurora is here", "type": "info", "dismissible": true}],
          "featuredSongs": [{"videoId": "dQw4w9WgXcQ", "title": "Never Gonna Give You Up", "artist": "Rick Astley"}],
          "announcements": [],
          "settings": {
            "listenTogetherEnabled": true,
            "maintenanceMode": false,
            "latestVersionCode": 3,
            "minSupportedVersionCode": 1,
            "updateUrl": "https://verieon.pages.dev/verieon.apk"
          }
        }
    """.trimIndent()

    @Test
    fun `config parses flags and update info`() {
        val config = VerieonBackend.parseConfig(JSONObject(configJson))
        assertEquals(1L, config.version)
        assertEquals(1, config.banners.size)
        assertEquals("b1", config.banners[0].id)
        assertEquals("dQw4w9WgXcQ", config.featuredSongs[0].videoId)
        assertTrue(config.settings.listenTogetherEnabled)
        assertEquals(3L, config.settings.latestVersionCode)
        assertEquals(1L, config.settings.minSupportedVersionCode)
        assertEquals(
            "https://verieon.pages.dev/verieon.apk",
            config.settings.updateUrl,
        )
    }

    @Test
    fun `config tolerates missing sections`() {
        val config = VerieonBackend.parseConfig(JSONObject("{}"))
        assertEquals(0, config.banners.size)
        assertEquals(0, config.featuredSongs.size)
        assertEquals(1L, config.settings.latestVersionCode)
        assertEquals("", config.settings.updateUrl)
    }

    private val roomJson = """
        {
          "code": "ZBBH9T",
          "hostName": "TestBot",
          "state": {
            "track": {"videoId": "dQw4w9WgXcQ", "title": "Never Gonna Give You Up", "artist": "Rick Astley", "durationMs": 212000, "thumbnailUrl": "https://i.ytimg.com/vi/dQw4w9WgXcQ/hqdefault.jpg"},
            "status": "playing",
            "basePositionMs": 45000,
            "baseServerTimeMs": 1000000,
            "currentPositionMs": 47500,
            "updatedBy": "TestBot",
            "stateVersion": 12
          },
          "queue": [{"videoId": "abc123", "title": "Second", "artist": "Someone"}],
          "members": [{"name": "TestBot", "deviceId": "d1", "isHost": true, "connected": true}],
          "chat": [],
          "createdAt": 1000000,
          "expiresAt": 2000000
        }
    """.trimIndent()

    @Test
    fun `room snapshot parses state queue and members`() {
        val snapshot = VerieonBackend.parseRoomSnapshot(JSONObject(roomJson))
        assertEquals("ZBBH9T", snapshot.code)
        assertEquals("TestBot", snapshot.hostName)
        assertEquals("dQw4w9WgXcQ", snapshot.state.track?.videoId)
        assertEquals("playing", snapshot.state.status)
        assertEquals(45_000L, snapshot.state.basePositionMs)
        assertEquals(12L, snapshot.state.stateVersion)
        assertEquals(1, snapshot.queue.size)
        assertEquals(1, snapshot.members.size)
        assertTrue(snapshot.members[0].isHost)
    }

    @Test
    fun `charts parse ranked entries`() {
        val charts = VerieonBackend.parseCharts(
            JSONObject(
                """
                {"period": "week", "entries": [
                  {"rank": 1, "videoId": "dQw4w9WgXcQ", "title": "Never Gonna Give You Up", "artist": "Rick Astley", "plays": 42},
                  {"rank": 2, "videoId": "abc", "title": "Second", "artist": "Someone", "plays": 7}
                ]}
                """.trimIndent(),
            ),
        )
        assertEquals("week", charts.period)
        assertEquals(2, charts.entries.size)
        assertEquals(42L, charts.entries[0].plays)
        assertEquals(2, charts.entries[1].rank)
    }

    @Test
    fun `websocket frames parse welcome sync and chat`() {
        val welcome = parseMessage(
            JSONObject(
                """
                {"type": "welcome", "room": {"code": "ZBBH9T", "hostName": "TestBot",
                 "state": {"track": null, "status": "paused", "basePositionMs": 0, "baseServerTimeMs": 1000000, "currentPositionMs": 0, "updatedBy": null, "stateVersion": 0},
                 "queue": [], "members": [], "chat": [], "createdAt": 1000000, "expiresAt": 2000000},
                 "serverTimeMs": 1000500}
                """.trimIndent(),
            ),
        )
        assertTrue(welcome is ServerMessage.Welcome)
        assertEquals(1_000_500L, (welcome as ServerMessage.Welcome).serverTimeMs)

        val sync = parseMessage(
            JSONObject(
                """
                {"type": "sync", "room": {"code": "ZBBH9T", "hostName": "TestBot",
                 "state": {"track": null, "status": "playing", "basePositionMs": 1000, "baseServerTimeMs": 1000000, "currentPositionMs": 1000, "updatedBy": "TestBot", "stateVersion": 5},
                 "queue": [], "members": [], "chat": [], "createdAt": 1000000, "expiresAt": 2000000},
                 "serverTimeMs": 1002000, "cause": "change_track"}
                """.trimIndent(),
            ),
        )
        assertTrue(sync is ServerMessage.Sync)
        assertEquals("change_track", (sync as ServerMessage.Sync).cause)
        assertEquals(5L, sync.snapshot.state.stateVersion)

        val chat = parseMessage(
            JSONObject(
                """{"type": "chat", "message": {"id": "m1", "name": "TestBot", "text": "hello", "ts": 1000000}}""",
            ),
        )
        assertTrue(chat is ServerMessage.Chat)
        assertEquals("hello", (chat as ServerMessage.Chat).message.text)

        val unknown = parseMessage(JSONObject("""{"type": "mystery", "x": 1}"""))
        assertTrue(unknown is ServerMessage.Unknown)
        assertEquals("mystery", (unknown as ServerMessage.Unknown).type)
    }

    @Test
    fun `track round-trips through json`() {
        val track = BackendTrack(
            videoId = "dQw4w9WgXcQ",
            title = "Never Gonna Give You Up",
            artist = "Rick Astley",
            durationMs = 212_000L,
            thumbnailUrl = "https://i.ytimg.com/vi/dQw4w9WgXcQ/hqdefault.jpg",
        )
        val parsed = VerieonBackend.parseTrack(track.toJson())
        assertEquals(track.videoId, parsed.videoId)
        assertEquals(track.title, parsed.title)
        assertEquals(track.durationMs, parsed.durationMs)
    }

    @Test
    fun `track with no optional fields parses cleanly`() {
        val parsed = VerieonBackend.parseTrack(
            JSONObject("""{"videoId": "x", "title": "T", "artist": "A"}"""),
        )
        assertEquals(0L, parsed.durationMs)
        assertNull(parsed.thumbnailUrl)
    }
}
