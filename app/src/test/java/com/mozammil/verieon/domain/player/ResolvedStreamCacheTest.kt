package com.mozammil.verieon.domain.player

import com.mozammil.verieon.data.innertube.ResolvedStream
import com.mozammil.verieon.data.innertube.StreamFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Hotfix 2.3 — the handoff cache: a prefetched URL is served only
 * while unexpired; an expired entry is dropped, never served stale.
 * An unknown expiry (0) counts as already expired.
 */
class ResolvedStreamCacheTest {

    private fun stream(expiresAtMs: Long) = ResolvedStream(
        url = "https://example.googlevideo.com/videoplayback?x=1",
        format = StreamFormat(
            itag = 251,
            mimeType = "audio/webm; codecs=\"opus\"",
            bitrate = 136_000L,
            url = "https://example.googlevideo.com/videoplayback?x=1",
        ),
        clientName = "VISIONOS",
        userAgent = "com.google.ios.youtube/19.0",
        expiresAtMs = expiresAtMs,
    )

    @Test
    fun `fresh stream is served`() {
        val cache = ResolvedStreamCache()
        cache.put("abc123", stream(expiresAtMs = 10_000L))
        assertEquals("VISIONOS", cache.get("abc123", nowMs = 5_000L)?.clientName)
    }

    @Test
    fun `expired stream returns null and is evicted`() {
        val cache = ResolvedStreamCache()
        cache.put("abc123", stream(expiresAtMs = 10_000L))
        assertNull(cache.get("abc123", nowMs = 10_000L))
        // Evicted, not just hidden: a later fresh put is the only way back.
        assertNull(cache.get("abc123", nowMs = 1L))
    }

    @Test
    fun `unknown expiry counts as already expired`() {
        val cache = ResolvedStreamCache()
        cache.put("abc123", stream(expiresAtMs = 0L))
        assertNull(cache.get("abc123", nowMs = 1L))
    }

    @Test
    fun `ResolvedStream isExpired treats 0 as expired`() {
        assertTrue(stream(expiresAtMs = 0L).isExpired(nowMs = 0L))
        assertFalse(stream(expiresAtMs = 10_000L).isExpired(nowMs = 9_999L))
        assertTrue(stream(expiresAtMs = 10_000L).isExpired(nowMs = 10_000L))
    }

    @Test
    fun `clear forgets one video, clearAll forgets everything`() {
        val cache = ResolvedStreamCache()
        cache.put("abc123", stream(expiresAtMs = 10_000L))
        cache.put("def456", stream(expiresAtMs = 10_000L))
        cache.clear("abc123")
        assertNull(cache.get("abc123", nowMs = 5_000L))
        assertEquals("VISIONOS", cache.get("def456", nowMs = 5_000L)?.clientName)
        cache.clearAll()
        assertNull(cache.get("def456", nowMs = 5_000L))
    }

    @Test
    fun `miss returns null`() {
        assertNull(ResolvedStreamCache().get("never-cached", nowMs = 5_000L))
    }
}
