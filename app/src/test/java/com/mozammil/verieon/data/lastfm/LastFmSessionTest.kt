package com.mozammil.verieon.data.lastfm

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Last.fm signing (Integrations hub, 1 Dec 2026). Plain JVM tests:
 * [md5Hex] and [computeApiSig] use only java.security.
 *
 * The signature expectation is computed by hand: the parameters
 * api_key=testkey, artist=Cher, method=track.love, sk=abc123,
 * track=Believe sort to api_key, artist, method, sk, track, so the
 * signed string is
 * "api_keytestkeyartistChermethodtrack.loveskabc123trackBelieve"
 * + "secret" — md5 verified with md5sum at authoring time.
 */
class LastFmSessionTest {

    @Test
    fun `md5 of abc is the well-known digest`() {
        assertEquals(
            "900150983cd24fb0d6963f7d28e17f72",
            md5Hex("abc"),
        )
    }

    @Test
    fun `md5 of the empty string is the well-known digest`() {
        assertEquals(
            "d41d8cd98f00b204e9800998ecf8427e",
            md5Hex(""),
        )
    }

    @Test
    fun `api signature sorts parameters and appends the secret`() {
        val params = mapOf(
            "track" to "Believe",
            "method" to "track.love",
            "api_key" to "testkey",
            "sk" to "abc123",
            "artist" to "Cher",
        )
        assertEquals(
            "7a9c1c458325b166af4f526cd82f198b",
            computeApiSig(params, "secret"),
        )
    }

    @Test
    fun `api signature is order-independent`() {
        val first = computeApiSig(
            mapOf("b" to "2", "a" to "1"),
            "secret",
        )
        val second = computeApiSig(
            mapOf("a" to "1", "b" to "2"),
            "secret",
        )
        assertEquals(first, second)
    }
}
