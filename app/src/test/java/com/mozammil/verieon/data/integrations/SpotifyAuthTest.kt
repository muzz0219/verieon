package com.mozammil.verieon.data.integrations

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Spotify PKCE auth (Integrations hub, 1 Dec 2026).
 *
 * Robolectric because [SpotifyAuth.codeChallenge] uses
 * android.util.Base64. The challenge vector is RFC 7636 Appendix B.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SpotifyAuthTest {

    @Test
    fun `code challenge matches the RFC 7636 Appendix B vector`() {
        val verifier = "dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk"
        assertEquals(
            "E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM",
            SpotifyAuth.codeChallenge(verifier),
        )
    }

    @Test
    fun `code verifier is 64 chars from the unreserved set`() {
        val verifier = SpotifyAuth.generateCodeVerifier()
        assertEquals(64, verifier.length)
        assertTrue(verifier.all { it.isLetterOrDigit() || it in "-._~" })
        // Two verifiers are never the same.
        assertNotEquals(verifier, SpotifyAuth.generateCodeVerifier())
    }

    @Test
    fun `state is 16 hex chars and differs per call`() {
        val state = SpotifyAuth.generateState()
        assertEquals(16, state.length)
        assertTrue(state.all { it in '0'..'9' || it in 'a'..'f' })
        assertNotEquals(state, SpotifyAuth.generateState())
    }

    @Test
    fun `auth URL carries every parameter Spotify needs`() {
        val url = SpotifyAuth.buildAuthUrl(
            clientId = "test-client-id",
            state = "abcdef0123456789",
            codeChallenge = "E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM",
        )
        assertTrue(url.startsWith("https://accounts.spotify.com/authorize?"))
        assertTrue(url.contains("response_type=code"))
        assertTrue(url.contains("client_id=test-client-id"))
        assertTrue(url.contains("redirect_uri=verieon%3A%2F%2Fspotify-callback"))
        assertTrue(url.contains("state=abcdef0123456789"))
        assertTrue(url.contains("code_challenge_method=S256"))
        assertTrue(url.contains("scope="))
        assertTrue(url.contains("user-top-read"))
        assertTrue(url.contains("playlist-read-private"))
    }

    @Test
    fun `token response parses, and a missing access token is null`() {
        val tokens = parseSpotifyTokens(
            JSONObject(
                "{\"access_token\":\"abc\",\"refresh_token\":\"def\",\"expires_in\":3600}",
            ),
        )
        assertEquals("abc", tokens?.accessToken)
        assertEquals("def", tokens?.refreshToken)
        assertEquals(3600L, tokens?.expiresInSeconds)

        val noRefresh = parseSpotifyTokens(
            JSONObject("{\"access_token\":\"abc\",\"expires_in\":3600}"),
        )
        assertEquals("abc", noRefresh?.accessToken)
        assertNull(noRefresh?.refreshToken)

        assertNull(parseSpotifyTokens(JSONObject("{\"error\":\"invalid_grant\"}")))
        assertNull(parseSpotifyTokens(JSONObject("{}")))
    }
}
