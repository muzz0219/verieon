package com.mozammil.verieon.domain.listen

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Listen Together server URL + volume helpers (LT extras, 1 Dec
 * 2026). Pure JVM tests — no Android, no network.
 */
class ListenServerUrlTest {

    private val default = "https://verieon-backend.mozammilsiddiqui74.workers.dev"

    @Test
    fun `blank override means the default backend`() {
        assertEquals(default, ListenServerUrl.effectiveBaseUrl("", default))
        assertEquals(default, ListenServerUrl.effectiveBaseUrl(null, default))
        assertEquals(default, ListenServerUrl.effectiveBaseUrl("   ", default))
    }

    @Test
    fun `a valid https override is kept, trailing slash stripped`() {
        assertEquals(
            "https://my-relay.example.com",
            ListenServerUrl.effectiveBaseUrl("https://my-relay.example.com/", default),
        )
        assertEquals(
            "http://192.168.1.5:8787",
            ListenServerUrl.effectiveBaseUrl("http://192.168.1.5:8787", default),
        )
    }

    @Test
    fun `invalid overrides fall back to the default`() {
        assertEquals(default, ListenServerUrl.effectiveBaseUrl("my-relay.example.com", default))
        assertEquals(default, ListenServerUrl.effectiveBaseUrl("wss://my-relay.example.com", default))
        assertEquals(default, ListenServerUrl.effectiveBaseUrl("https://", default))
        assertEquals(default, ListenServerUrl.effectiveBaseUrl("https://exa mple.com", default))
        assertEquals(default, ListenServerUrl.effectiveBaseUrl("ftp://example.com", default))
    }

    @Test
    fun `override validity matches the fallback rule`() {
        assertFalse(ListenServerUrl.isValidOverride(""))
        assertFalse(ListenServerUrl.isValidOverride("example.com"))
        assertTrue(ListenServerUrl.isValidOverride("https://relay.example.com"))
    }

    @Test
    fun `websocket base swaps the scheme`() {
        assertEquals(
            "wss://verieon-backend.mozammilsiddiqui74.workers.dev",
            ListenServerUrl.wsBaseFor(default),
        )
        assertEquals("ws://192.168.1.5:8787", ListenServerUrl.wsBaseFor("http://192.168.1.5:8787"))
    }

    @Test
    fun `volume clamps to 0-1 and NaN becomes silence`() {
        assertEquals(0.5f, ListenServerUrl.clampVolume01(0.5f))
        assertEquals(1f, ListenServerUrl.clampVolume01(2f))
        assertEquals(0f, ListenServerUrl.clampVolume01(-1f))
        assertEquals(0f, ListenServerUrl.clampVolume01(Float.NaN))
    }
}
