package com.mozammil.verieon.data.backend

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Listen Together socket frame parsing — protocol v2 extras
 * (LT extras, 1 Dec 2026). Pure JVM tests, no network: every
 * frame the v2 server can send must parse into the right typed
 * message, and a v1 welcome (no protocolVersion) must still
 * parse as version 0.
 */
class ListenSocketTest {

    @Test
    fun `v1 welcome parses with protocol version 0`() {
        val message = ListenSocket.parseMessage(
            """{"type":"welcome","memberId":"m1","role":"host","syncToleranceMs":2500,
               |"serverTime":1000,"room":{"code":"ABC123","members":[],"state":{"status":"paused","basePositionMs":0,"baseServerTimeMs":1000,"currentPositionMs":0,"stateVersion":0},"queue":[],"recentChat":[],"serverTime":1000}}""".trimMargin(),
        )
        val welcome = message as ListenServerMessage.Welcome
        assertEquals("host", welcome.role)
        assertEquals(0, welcome.protocolVersion)
        assertEquals(2500L, welcome.syncToleranceMs)
    }

    @Test
    fun `v2 welcome parses protocol version and host room settings`() {
        val message = ListenSocket.parseMessage(
            """{"type":"welcome","memberId":"m1","role":"host","syncToleranceMs":2500,"protocolVersion":2,
               |"serverTime":1000,"roomSettings":{"autoApprove":false,"blockedNames":["Spammer"]},
               |"room":{"code":"ABC123","members":[],"autoApprove":false,"pendingCount":1,"state":{"status":"paused","basePositionMs":0,"baseServerTimeMs":1000,"currentPositionMs":0,"stateVersion":0},"queue":[],"recentChat":[],"serverTime":1000}}""".trimMargin(),
        )
        val welcome = message as ListenServerMessage.Welcome
        assertEquals(2, welcome.protocolVersion)
        assertEquals(false, welcome.roomSettings?.autoApprove)
        assertEquals(listOf("Spammer"), welcome.roomSettings?.blockedNames)
        assertEquals(false, welcome.room.autoApprove)
        assertEquals(1, welcome.room.pendingCount)
    }

    @Test
    fun `pending welcome parses as role pending`() {
        val message = ListenSocket.parseMessage(
            """{"type":"welcome","memberId":"p1","role":"pending","syncToleranceMs":2500,"protocolVersion":2,"serverTime":1000,
               |"room":{"code":"ABC123","members":[],"state":{"status":"paused","basePositionMs":0,"baseServerTimeMs":1000,"currentPositionMs":0,"stateVersion":0},"queue":[],"recentChat":[],"serverTime":1000}}""".trimMargin(),
        )
        assertEquals("pending", (message as ListenServerMessage.Welcome).role)
    }

    @Test
    fun `join request and cancellation parse`() {
        val request = ListenSocket.parseMessage(
            """{"type":"join_request","memberId":"p1","name":"Ayesha","requestedAt":5000,"serverTime":1000}""",
        ) as ListenServerMessage.JoinRequest
        assertEquals("Ayesha", request.name)
        assertEquals(5000L, request.requestedAt)
        val cancelled = ListenSocket.parseMessage(
            """{"type":"join_request_cancelled","memberId":"p1","serverTime":1000}""",
        ) as ListenServerMessage.JoinRequestCancelled
        assertEquals("p1", cancelled.memberId)
    }

    @Test
    fun `declined and blocked parse`() {
        val declined = ListenSocket.parseMessage(
            """{"type":"declined","message":"The host declined your request to join.","serverTime":1000}""",
        ) as ListenServerMessage.Declined
        assertTrue(declined.message.contains("declined"))
        val blocked = ListenSocket.parseMessage(
            """{"type":"blocked","message":"The host blocked you from this room.","serverTime":1000}""",
        ) as ListenServerMessage.Blocked
        assertTrue(blocked.message.contains("blocked"))
    }

    @Test
    fun `room settings blocked updated volume and buffering parse`() {
        val settings = ListenSocket.parseMessage(
            """{"type":"room_settings","autoApprove":false,"serverTime":1000}""",
        ) as ListenServerMessage.RoomSettings
        assertEquals(false, settings.autoApprove)
        val blocked = ListenSocket.parseMessage(
            """{"type":"blocked_updated","blockedNames":["A","B"],"serverTime":1000}""",
        ) as ListenServerMessage.BlockedUpdated
        assertEquals(listOf("A", "B"), blocked.blockedNames)
        val volume = ListenSocket.parseMessage(
            """{"type":"volume","memberId":"m1","name":"Host","volume":0.7,"serverTime":1000}""",
        ) as ListenServerMessage.Volume
        assertEquals(0.7f, volume.volume, 0.001f)
        val buffering = ListenSocket.parseMessage(
            """{"type":"buffering","memberId":"m2","name":"Ayesha","buffering":true,"serverTime":1000}""",
        ) as ListenServerMessage.Buffering
        assertTrue(buffering.buffering)
    }

    @Test
    fun `unknown v2-era frames stay unknown, socket stays open`() {
        val message = ListenSocket.parseMessage(
            """{"type":"something_future","serverTime":1000}""",
        )
        assertTrue(message is ListenServerMessage.Unknown)
    }
}
