package com.mozammil.verieon.domain.pcsync

import com.mozammil.verieon.model.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Sync to PC (20 Dec 2026): QR/manual pairing parsing, LAN-only
 * destination guard, and the exact payload shape the PC app's
 * /verieon/sync route expects.
 */
class PcSyncProtocolTest {

    private val now = 1_800_000_000_000L

    private fun qr(
        url: String = "http://192.168.1.5:54321/verieon/sync",
        code: String = "123456",
        exp: Long = now + 300_000,
        app: String = "verieon",
        v: Int = 1,
    ) = """{"v":$v,"app":"$app","url":"$url","code":"$code","exp":$exp}"""

    @Test
    fun `valid PC QR parses`() {
        val pairing = PcSyncProtocol.parseQr(qr(), now).getOrThrow()
        assertEquals("http://192.168.1.5:54321/verieon/sync", pairing.url)
        assertEquals("123456", pairing.code)
        assertEquals("192.168.1.5:54321", pairing.hostLabel)
    }

    @Test
    fun `expired QR is refused`() {
        assertTrue(PcSyncProtocol.parseQr(qr(exp = now - 1), now).isFailure)
    }

    @Test
    fun `foreign QR is refused`() {
        assertTrue(PcSyncProtocol.parseQr("https://example.com", now).isFailure)
        assertTrue(PcSyncProtocol.parseQr(qr(app = "other"), now).isFailure)
        assertTrue(PcSyncProtocol.parseQr(qr(v = 2), now).isFailure)
    }

    @Test
    fun `public internet destination is refused`() {
        assertTrue(
            PcSyncProtocol.parseQr(qr(url = "http://8.8.8.8:54321/verieon/sync"), now).isFailure,
        )
        assertTrue(
            PcSyncProtocol.parseQr(
                qr(url = "http://evil.example.com:54321/verieon/sync"), now,
            ).isFailure,
        )
    }

    @Test
    fun `private ranges accepted, others not`() {
        assertTrue(PcSyncProtocol.isPrivateHost("10.0.0.7"))
        assertTrue(PcSyncProtocol.isPrivateHost("172.16.0.7"))
        assertTrue(PcSyncProtocol.isPrivateHost("172.31.255.1"))
        assertTrue(PcSyncProtocol.isPrivateHost("192.168.0.7"))
        assertTrue(PcSyncProtocol.isPrivateHost("my-pc.local"))
        assertTrue(!PcSyncProtocol.isPrivateHost("172.32.0.7"))
        assertTrue(!PcSyncProtocol.isPrivateHost("8.8.8.8"))
    }

    @Test
    fun `manual address and code build the sync URL`() {
        val pairing = PcSyncProtocol.manualPairing("192.168.1.5:54321", "123456", now)
            .getOrThrow()
        assertEquals("http://192.168.1.5:54321/verieon/sync", pairing.url)
        val withScheme = PcSyncProtocol.manualPairing(
            "http://192.168.1.5:54321/verieon/sync", "123456", now,
        ).getOrThrow()
        assertEquals(pairing.url, withScheme.url)
        assertTrue(PcSyncProtocol.manualPairing("192.168.1.5", "123456", now).isFailure)
        assertTrue(PcSyncProtocol.manualPairing("192.168.1.5:54321", "12345", now).isFailure)
    }

    @Test
    fun `payload matches PC contract shape`() {
        val song = Track("abc123", "Song", "Artist", null, null, "https://img/x.jpg")
        val snapshot = PcLibrarySnapshot(
            liked = listOf(song),
            playlists = listOf("Favourites" to listOf(song)),
            history = listOf(song),
        )
        val json = PcSyncProtocol.payloadJson("123456", snapshot)
        assertEquals("123456", json.getString("code"))
        val library = json.getJSONObject("library")
        val liked = library.getJSONArray("liked").getJSONObject(0)
        assertEquals("abc123", liked.getString("videoId"))
        assertEquals("Song", liked.getString("title"))
        assertEquals("Artist", liked.getString("artist"))
        assertEquals("https://img/x.jpg", liked.getString("thumbnail"))
        val playlist = library.getJSONArray("playlists").getJSONObject(0)
        assertEquals("Favourites", playlist.getString("title"))
        assertEquals(1, playlist.getJSONArray("songs").length())
        assertEquals(1, library.getJSONArray("history").length())
    }
}
