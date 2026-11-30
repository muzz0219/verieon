package com.mozammil.verieon.domain.backup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Drive PKCE + Spotify link parsing (fix/privacy-backup). Pure
 * functions — plain JVM tests, no Android, no network.
 */
class DrivePkceTest {

    @Test
    fun `pkce challenge matches the RFC 7636 Appendix B vector`() {
        // RFC 7636 Appendix B: verifier dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk
        // → challenge E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM.
        assertEquals(
            "E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM",
            DriveAuth.codeChallenge("dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk"),
        )
    }

    @Test
    fun `generated verifier is 64 chars from the unreserved set`() {
        val verifier = DriveAuth.generateCodeVerifier()
        assertEquals(64, verifier.length)
        assertTrue(verifier.all { it.isLetterOrDigit() || it in "-._~" })
        assertEquals(64, DriveAuth.generateCodeVerifier().length)
    }

    @Test
    fun `generated state is 16 hex chars`() {
        val state = DriveAuth.generateState()
        assertEquals(16, state.length)
        assertTrue(state.all { it in '0'..'9' || it in 'a'..'f' })
    }

    @Test
    fun `auth url carries client id, redirect, scope and S256 challenge`() {
        val url = DriveAuth.buildAuthUrl("my-client-id", "state123", "dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk")
        assertTrue(url.startsWith("https://accounts.google.com/o/oauth2/v2/auth?"))
        assertTrue("client_id=my-client-id" in url)
        assertTrue("code_challenge_method=S256" in url)
        assertTrue("E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM" in url)
        assertTrue("drive.appdata" in url)
        assertTrue("access_type=offline" in url)
    }

    @Test
    fun `spotify playlist id extraction`() {
        assertEquals(
            "37i9dQZF1DXcBWIGoYBM5M",
            SpotifyImport.extractPlaylistId(
                "https://open.spotify.com/playlist/37i9dQZF1DXcBWIGoYBM5M?si=abc",
            ),
        )
        assertEquals(
            "37i9dQZF1DXcBWIGoYBM5M",
            SpotifyImport.extractPlaylistId("spotify:playlist:37i9dQZF1DXcBWIGoYBM5M"),
        )
        assertNull(SpotifyImport.extractPlaylistId("https://open.spotify.com/track/abc123"))
        assertNull(SpotifyImport.extractPlaylistId("not a link"))
        assertTrue(SpotifyImport.isSpotifyLink("https://open.spotify.com/playlist/abc"))
        assertTrue(!SpotifyImport.isSpotifyLink("https://music.youtube.com/playlist?list=xyz"))
    }
}
