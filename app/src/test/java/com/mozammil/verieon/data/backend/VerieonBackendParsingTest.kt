package com.mozammil.verieon.data.backend

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Verieon backend JSON parsing (integrations, 30 Nov 2026).
 * Exercises the contract in API.md against hand-built JSON that
 * mirrors the live responses — no network, no Android. The JSON
 * shapes here must match the parsers in [VerieonBackend] and
 * [ListenSocket] exactly: field names, nesting and types.
 */
class VerieonBackendParsingTest {

    private val configJson = """
        {
          "version": 1,
          "updatedAt": "2026-11-30T00:00:00Z",
          "serverTime": 1000000,
          "banners": [{"id": 1, "title": "New skins", "subtitle": "Aurora is here", "imageUrl": "", "actionType": "none", "sortOrder": 0, "isActive": true}],
          "featuredSongs": [{"id": 1, "videoId": "dQw4w9WgXcQ", "title": "Never Gonna Give You Up", "artist": "Rick Astley", "thumbnailUrl": "", "sortOrder": 0, "isActive": true}],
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
        assertEquals(1, config.version)
        assertEquals(1, config.banners.size)
        assertEquals(1L, config.banners[0].id)
        assertEquals("New skins", config.banners[0].title)
        assertEquals("dQw4w9WgXcQ", config.featuredSongs[0].videoId)
        assertTrue(config.settings.listenTogetherEnabled)
        assertEquals(3, config.settings.latestVersionCode)
        assertEquals(1, config.settings.minSupportedVersionCode)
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
        assertEquals(0, config.settings.latestVersionCode)
        assertEquals("", config.settings.updateUrl)
        // Flags default to on for Listen Together, off for maintenance.
        assertTrue(config.settings.listenTogetherEnabled)
    }

    private val roomJson = """
        {
          "code": "ZBBH9T",
          "serverTime": 1002000,
          "state": {
            "track": {"videoId": "dQw4w9WgXcQ", "title": "Never Gonna Give You Up", "artist": "Rick Astley", "durationMs": 212000, "thumbnailUrl": "https://i.ytimg.com/vi/dQw4w9WgXcQ/hqdefault.jpg"},
            "status": "playing",
            "basePositionMs": 45000,
            "baseServerTimeMs": 1000000,
            "currentPositionMs": 47500,
            "updatedBy": "TestBot",
            "stateVersion": 12
          },
          "queue": [{"id": "q1", "track": {"videoId": "abc123", "title": "Second", "artist": "Someone"}, "addedBy": "d1", "addedByName": "TestBot", "addedAt": 1001000}],
          "members": [{"id": "d1", "name": "TestBot", "role": "host", "connected": true}],
          "recentChat": [{"id": "m1", "memberId": "d1", "name": "TestBot", "text": "hello", "serverTime": 1001000}]
        }
    """.trimIndent()

    @Test
    fun `room snapshot parses state queue members and chat`() {
        val snapshot = VerieonBackend.parseRoomSnapshot(JSONObject(roomJson))
        assertEquals("ZBBH9T", snapshot.code)
        assertEquals("dQw4w9WgXcQ", snapshot.state.track?.videoId)
        assertEquals("playing", snapshot.state.status)
        assertEquals(45_000L, snapshot.state.basePositionMs)
        assertEquals(12L, snapshot.state.stateVersion)
        assertEquals(1, snapshot.queue.size)
        assertEquals("abc123", snapshot.queue[0].track.videoId)
        assertEquals("TestBot", snapshot.queue[0].addedByName)
        assertEquals(1, snapshot.members.size)
        assertEquals("host", snapshot.members[0].role)
        assertTrue(snapshot.members[0].connected)
        assertEquals(1, snapshot.recentChat.size)
        assertEquals("hello", snapshot.recentChat[0].text)
    }

    @Test
    fun `charts parse week and month entries`() {
        val charts = VerieonBackend.parseCharts(
            JSONObject(
                """
                {"week": [
                  {"videoId": "dQw4w9WgXcQ", "title": "Never Gonna Give You Up", "streams": 42, "streamDurationMs": 8904000},
                  {"videoId": "abc", "title": "Second", "streams": 7, "streamDurationMs": 1000}
                ], "month": []}
                """.trimIndent(),
            ),
        )
        assertEquals(2, charts.week.size)
        assertEquals(42L, charts.week[0].streams)
        assertEquals("dQw4w9WgXcQ", charts.week[0].videoId)
        assertEquals(0, charts.month.size)
    }

    @Test
    fun `websocket frames parse welcome sync and chat`() {
        val welcome = ListenSocket.parseMessage(
            """
            {"type": "welcome", "memberId": "d1", "role": "host", "syncToleranceMs": 2500, "serverTime": 1000500,
             "room": $roomJson}
            """.trimIndent(),
        )
        assertTrue(welcome is ListenServerMessage.Welcome)
        val welcomeState = welcome as ListenServerMessage.Welcome
        assertEquals(1_000_500L, welcomeState.serverTime)
        assertEquals("d1", welcomeState.memberId)
        assertEquals("host", welcomeState.role)
        assertEquals(2_500L, welcomeState.syncToleranceMs)
        assertEquals("ZBBH9T", welcomeState.room.code)

        val sync = ListenSocket.parseMessage(
            """
            {"type": "sync", "serverTime": 1002000,
             "state": {"track": null, "status": "playing", "basePositionMs": 1000, "baseServerTimeMs": 1000000, "currentPositionMs": 1000, "updatedBy": "TestBot", "stateVersion": 5}}
            """.trimIndent(),
        )
        assertTrue(sync is ListenServerMessage.Sync)
        assertEquals(5L, (sync as ListenServerMessage.Sync).state.stateVersion)
        assertEquals("playing", sync.state.status)

        val chat = ListenSocket.parseMessage(
            """{"type": "chat", "serverTime": 1000000, "message": {"id": "m1", "memberId": "d1", "name": "TestBot", "text": "hello", "serverTime": 1000000}}""",
        )
        assertTrue(chat is ListenServerMessage.Chat)
        assertEquals("hello", (chat as ListenServerMessage.Chat).message.text)

        val unknown = ListenSocket.parseMessage("""{"type": "mystery", "serverTime": 1}""")
        assertTrue(unknown is ListenServerMessage.Unknown)
        assertEquals("mystery", (unknown as ListenServerMessage.Unknown).type)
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
        val parsed = VerieonBackend.parseTrack(VerieonBackend.trackToJson(track))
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

    // ---- Protocol v2 join results (LT extras, 1 Dec 2026) ----

    @Test
    fun `201 join without a status parses as admitted`() {
        val result = VerieonBackend.parseJoin(
            JSONObject(
                """{"roomCode":"ABC123","member":{"memberId":"m1","token":"t","role":"member"},
                   |"wsUrl":"/v1/rooms/ABC123/ws?token=t"}""".trimMargin(),
            ),
            "ABC123",
            201,
        )
        val admitted = result as JoinResult.Admitted
        assertEquals("m1", admitted.membership.memberId)
        assertEquals("member", admitted.membership.role)
    }

    @Test
    fun `202 join with pending status parses as pending`() {
        val result = VerieonBackend.parseJoin(
            JSONObject(
                """{"roomCode":"ABC123","member":{"memberId":"p1","token":"t","role":"pending"},
                   |"status":"pending","wsUrl":"/v1/rooms/ABC123/ws?token=t"}""".trimMargin(),
            ),
            "ABC123",
            202,
        )
        val pending = result as JoinResult.Pending
        assertEquals("p1", pending.membership.memberId)
        assertEquals("pending", pending.membership.role)
    }

    @Test
    fun `room snapshot carries v2 approval fields and defaults them for v1`() {
        val v2 = VerieonBackend.parseRoomSnapshot(
            JSONObject(
                """{"code":"ABC123","members":[],"autoApprove":false,"pendingCount":2,"serverTime":1000,
                   |"state":{"status":"paused","basePositionMs":0,"baseServerTimeMs":1000,"currentPositionMs":0,"stateVersion":0},
                   |"queue":[],"recentChat":[]}""".trimMargin(),
            ),
        )
        assertEquals(false, v2.autoApprove)
        assertEquals(2, v2.pendingCount)
        val v1 = VerieonBackend.parseRoomSnapshot(
            JSONObject(
                """{"code":"ABC123","members":[],"serverTime":1000,
                   |"state":{"status":"paused","basePositionMs":0,"baseServerTimeMs":1000,"currentPositionMs":0,"stateVersion":0},
                   |"queue":[],"recentChat":[]}""".trimMargin(),
            ),
        )
        assertEquals(true, v1.autoApprove)
        assertEquals(0, v1.pendingCount)
    }
}
