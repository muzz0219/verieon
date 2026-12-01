package com.mozammil.verieon.ui.settings

import android.net.Uri
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * fix/ytm-stay-in-webview: the sign-in WebView's host gate and the
 * intent:// fallback extraction. Robolectric because the helpers
 * take android.net.Uri.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class YtmLoginHostsTest {

    @Test
    fun `google country-code domains stay in the WebView`() {
        assertTrue(hostAllowed("google.co.in"))
        assertTrue(hostAllowed("accounts.google.co.in"))
        assertTrue(hostAllowed("google.co.uk"))
        assertTrue(hostAllowed("google.de"))
        assertTrue(hostAllowed("google.com.au"))
    }

    @Test
    fun `the standard sign-in hosts stay in the WebView`() {
        assertTrue(hostAllowed("accounts.google.com"))
        assertTrue(hostAllowed("music.youtube.com"))
        assertTrue(hostAllowed("ssl.gstatic.com"))
        assertTrue(hostAllowed("lh3.googleusercontent.com"))
        assertTrue(hostAllowed("g.co"))
    }

    @Test
    fun `lookalike and unrelated hosts do not`() {
        assertFalse(hostAllowed("google.co.in.evil.com"))
        assertFalse(hostAllowed("notgoogle.com"))
        assertFalse(hostAllowed("fakegoogle.co.in"))
        assertFalse(hostAllowed(null))
        assertFalse(hostAllowed(""))
    }

    @Test
    fun `intent fallback url is extracted`() {
        val url = Uri.parse(
            "intent://music.youtube.com#Intent;scheme=https;" +
                "S.browser_fallback_url=https%3A%2F%2Fmusic.youtube.com%2F;" +
                "end",
        )
        assertEquals("https://music.youtube.com/", intentFallbackUrl(url))
    }

    @Test
    fun `intent without a fallback returns null`() {
        val url = Uri.parse(
            "intent://music.youtube.com#Intent;scheme=https;end",
        )
        assertNull(intentFallbackUrl(url))
    }

    @Test
    fun `non-intent urls return null`() {
        assertNull(intentFallbackUrl(Uri.parse("https://music.youtube.com/")))
    }
}
