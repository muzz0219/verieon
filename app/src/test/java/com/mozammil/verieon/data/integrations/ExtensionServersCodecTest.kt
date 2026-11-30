package com.mozammil.verieon.data.integrations

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Extension servers (Integrations leftover, 1 Dec 2026 — Echo
 * settings #333–338): the server list codec, endpoint validation,
 * and the /stream answer parsing. The resolver itself needs a
 * network + DataStore, so it is covered by the screen, not here.
 */
class ExtensionServersCodecTest {

    private fun server() = ExtensionServer(
        id = "id-1",
        name = "My server",
        endpoint = "https://example.com",
        enabled = true,
    )

    @Test
    fun codecRoundTrip() {
        val servers = listOf(
            server(),
            ExtensionServer(
                id = "id-2",
                name = "Second",
                endpoint = "http://192.168.1.5:8080/",
                enabled = false,
            ),
        )
        assertEquals(
            servers,
            ExtensionServersCodec.decode(ExtensionServersCodec.encode(servers)),
        )
    }

    @Test
    fun codecSkipsBadEntries() {
        assertEquals(emptyList<ExtensionServer>(), ExtensionServersCodec.decode(""))
        assertEquals(
            emptyList<ExtensionServer>(),
            ExtensionServersCodec.decode("not json"),
        )
        assertEquals(
            emptyList<ExtensionServer>(),
            ExtensionServersCodec.decode(
                """[{"id":"","name":"x","endpoint":"https://example.com"}]""",
            ),
        )
    }

    @Test
    fun endpointValidation() {
        assertTrue(
            ExtensionServersCodec.isValidEndpoint("https://example.com"),
        )
        assertTrue(
            ExtensionServersCodec.isValidEndpoint("http://192.168.1.5:8080"),
        )
        assertTrue(
            ExtensionServersCodec.isValidEndpoint("  https://example.com/  "),
        )
        assertFalse(ExtensionServersCodec.isValidEndpoint(""))
        assertFalse(ExtensionServersCodec.isValidEndpoint("example.com"))
        assertFalse(ExtensionServersCodec.isValidEndpoint("ftp://example.com"))
        assertFalse(ExtensionServersCodec.isValidEndpoint("https://"))
    }

    @Test
    fun normalizeEndpointStripsTrailingSlash() {
        assertEquals(
            "https://example.com",
            ExtensionServersCodec.normalizeEndpoint("https://example.com/"),
        )
        assertEquals(
            "https://example.com",
            ExtensionServersCodec.normalizeEndpoint("  https://example.com  "),
        )
    }

    @Test
    fun parseStreamResponse() {
        val stream = ExtensionServersCodec.parseStreamResponse(
            """{"url":"https://cdn.example.com/a.opus","itag":251,"bitrate":160000,"mimeType":"audio/webm; codecs=\"opus\"","expiresInSeconds":3600}""",
        )
        assertEquals("https://cdn.example.com/a.opus", stream?.url)
        assertEquals(251, stream?.itag)
        assertEquals(160_000L, stream?.bitrate)
        assertEquals("audio/webm; codecs=\"opus\"", stream?.mimeType)
        assertEquals(3600L, stream?.expiresInSeconds)
    }

    @Test
    fun parseStreamResponseMinimal() {
        // Only url + itag are required; the rest have defaults.
        val stream = ExtensionServersCodec.parseStreamResponse(
            """{"url":"https://cdn.example.com/a.flac","itag":999}""",
        )
        assertEquals("https://cdn.example.com/a.flac", stream?.url)
        assertEquals(999, stream?.itag)
        assertEquals(0L, stream?.bitrate)
        assertEquals(6 * 3600L, stream?.expiresInSeconds)
    }

    @Test
    fun parseStreamResponseRejectsUnusable() {
        assertNull(
            ExtensionServersCodec.parseStreamResponse(
                """{"itag":251,"bitrate":160000}""",
            ),
        )
        assertNull(
            ExtensionServersCodec.parseStreamResponse(
                """{"url":"https://cdn.example.com/a.opus"}""",
            ),
        )
        assertNull(ExtensionServersCodec.parseStreamResponse("not json"))
        assertNull(ExtensionServersCodec.parseStreamResponse(""))
    }
}
