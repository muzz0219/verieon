package com.mozammil.verieon.data.account

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * fix/account-system: cookie parsing + SAPISIDHASH (ytmusicapi
 * technique, own implementation). The SHA-1 vectors below are
 * independent ground truth (sha1sum on the same input strings).
 */
class SapisidHashTest {

    @Test
    fun `sha1 of abc matches the known vector`() {
        assertEquals(
            "a9993e364706816aba3e25717850c26c9cd0d89d",
            SapisidHash.sha1Hex("abc"),
        )
    }

    @Test
    fun `header value signs timestamp sapisid and origin`() {
        assertEquals(
            "SAPISIDHASH 1700000000_17d748c166afd876ceb872a291e5befdca771528",
            SapisidHash.headerValue("test-sapisid", 1700000000L),
        )
    }

    @Test
    fun `cookie header parses to name-value pairs`() {
        val parsed = SapisidHash.parseCookieHeader(
            "SID=abc123; SAPISID=sapisid-value; VISITOR_INFO1_LIVE=xyz; " +
                "BADSEGMENT; =noname; EMPTY=;",
        )
        assertEquals("abc123", parsed["SID"])
        assertEquals("sapisid-value", parsed["SAPISID"])
        assertEquals("xyz", parsed["VISITOR_INFO1_LIVE"])
        assertFalse(parsed.containsKey("BADSEGMENT"))
        assertFalse(parsed.containsKey(""))
        assertFalse(parsed.containsKey("EMPTY"))
    }

    @Test
    fun `secure 3papisid wins over plain sapisid`() {
        val cookies = mapOf(
            "SAPISID" to "plain",
            "__Secure-3PAPISID" to "secure",
        )
        assertEquals("secure", SapisidHash.sapisidFromCookies(cookies))
        assertEquals("plain", SapisidHash.sapisidFromCookies(mapOf("SAPISID" to "plain")))
        assertEquals(null, SapisidHash.sapisidFromCookies(emptyMap()))
    }

    @Test
    fun `looksLikeYtmCookie needs sapisid and a session cookie`() {
        assertTrue(
            SapisidHash.looksLikeYtmCookie(
                mapOf("SAPISID" to "s", "SID" to "x"),
            ),
        )
        assertFalse(
            SapisidHash.looksLikeYtmCookie(mapOf("SAPISID" to "s")),
        )
        assertFalse(
            SapisidHash.looksLikeYtmCookie(mapOf("SID" to "x")),
        )
        assertFalse(SapisidHash.looksLikeYtmCookie(emptyMap()))
    }
}
