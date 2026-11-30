package com.mozammil.verieon.data.innertube

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Slice 2.3d: the hi-res artwork URL rewriter.
 *
 * Fixtures are the REAL thumbnail URL shapes observed live from this
 * VM on 30 Nov 2026 in the WEB_REMIX /search response for
 * "Binte Dil Padmaavat" (see [ArtworkUrls] doc). The rewrite itself
 * was verified end-to-end with curl + PIL the same day: the lh3
 * `=w120-h120` URL returns a 120x120 JPEG, the rewritten `=w540-h540`
 * URL returns HTTP 200, a 540x540 JPEG; `maxresdefault.jpg` for a
 * real videoId returns HTTP 200, 1280x720; `hqdefault.jpg` 480x360.
 */
class ArtworkUrlsTest {

    private val lh3Song120 =
        "https://lh3.googleusercontent.com/W_yOqnKSDYyeVOY_AsXhuAtb6rW3vCL3GtJ9DA1GxWOrJfyeSOqzvTv_TkFHijdkVPXWutASBlRFPg=w120-h120-p-l90-rj"
    private val lh3Song60 =
        "https://lh3.googleusercontent.com/W_yOqnKSDYyeVOY_AsXhuAtb6rW3vCL3GtJ9DA1GxWOrJfyeSOqzvTv_TkFHijdkVPXWutASBlRFPg=w60-h60-p-l90-rj"
    private val yt3Artist60 =
        "https://yt3.googleusercontent.com/5AWXYskfu5i-fPpoUFIHgz3MLyPzWs7njVfig6KHVy1tdyiyeCiIkDBU00itkwriIhQmgXl6KNs9Jlvf=w60-h60-l90-rj"
    private val ggpht192 =
        "https://yt3.ggpht.com/ORPOa514kJKALivBSKXSUjPCvicsfcbpYQZEDd4S00BtABjYqQHccPmD2MAmOvuKITioRyEeWA=s192"
    private val ytimgHq =
        "https://i.ytimg.com/vi/9aoUpCXY7uk/hqdefault.jpg?sqp=-oaymwEWCJADEOEBIAQqCggAEOADGC0guwJIWg&rs=AMzJL3ma-VPQd3H_FpaoBZCGayPx6SorEA"
    private val ytimgDefault = "https://i.ytimg.com/vi/9aoUpCXY7uk/default.jpg"

    @Test
    fun `lh3 song thumb w120 upgrades to w540 keeping flags`() {
        assertEquals(
            "https://lh3.googleusercontent.com/W_yOqnKSDYyeVOY_AsXhuAtb6rW3vCL3GtJ9DA1GxWOrJfyeSOqzvTv_TkFHijdkVPXWutASBlRFPg=w540-h540-p-l90-rj",
            ArtworkUrls.upgradeArtworkUrl(lh3Song120),
        )
    }

    @Test
    fun `lh3 song thumb w60 upgrades to w540`() {
        assertEquals(
            "https://lh3.googleusercontent.com/W_yOqnKSDYyeVOY_AsXhuAtb6rW3vCL3GtJ9DA1GxWOrJfyeSOqzvTv_TkFHijdkVPXWutASBlRFPg=w540-h540-p-l90-rj",
            ArtworkUrls.upgradeArtworkUrl(lh3Song60),
        )
    }

    @Test
    fun `yt3 artist thumb upgrades to w540`() {
        assertEquals(
            "https://yt3.googleusercontent.com/5AWXYskfu5i-fPpoUFIHgz3MLyPzWs7njVfig6KHVy1tdyiyeCiIkDBU00itkwriIhQmgXl6KNs9Jlvf=w540-h540-l90-rj",
            ArtworkUrls.upgradeArtworkUrl(yt3Artist60),
        )
    }

    @Test
    fun `ggpht s192 upgrades to s540`() {
        assertEquals(
            "https://yt3.ggpht.com/ORPOa514kJKALivBSKXSUjPCvicsfcbpYQZEDd4S00BtABjYqQHccPmD2MAmOvuKITioRyEeWA=s540",
            ArtworkUrls.upgradeArtworkUrl(ggpht192),
        )
    }

    @Test
    fun `explicit size is honoured`() {
        assertEquals(
            "https://lh3.googleusercontent.com/W_yOqnKSDYyeVOY_AsXhuAtb6rW3vCL3GtJ9DA1GxWOrJfyeSOqzvTv_TkFHijdkVPXWutASBlRFPg=w544-h544-p-l90-rj",
            ArtworkUrls.upgradeArtworkUrl(lh3Song120, size = 544),
        )
    }

    @Test
    fun `i ytimg hqdefault with sqp params becomes maxresdefault without query`() {
        assertEquals(
            "https://i.ytimg.com/vi/9aoUpCXY7uk/maxresdefault.jpg",
            ArtworkUrls.upgradeArtworkUrl(ytimgHq),
        )
    }

    @Test
    fun `i ytimg default becomes maxresdefault`() {
        assertEquals(
            "https://i.ytimg.com/vi/9aoUpCXY7uk/maxresdefault.jpg",
            ArtworkUrls.upgradeArtworkUrl(ytimgDefault),
        )
    }

    @Test
    fun `already-maxres url is unchanged`() {
        val maxres = "https://i.ytimg.com/vi/9aoUpCXY7uk/maxresdefault.jpg"
        assertEquals(maxres, ArtworkUrls.upgradeArtworkUrl(maxres))
    }

    @Test
    fun `unrelated url is unchanged`() {
        val other = "https://example.com/m83.jpg"
        assertEquals(other, ArtworkUrls.upgradeArtworkUrl(other))
    }

    @Test
    fun `null and blank upgrade to null`() {
        assertNull(ArtworkUrls.upgradeArtworkUrl(null))
        assertNull(ArtworkUrls.upgradeArtworkUrl("   "))
    }

    @Test
    fun `fallback maps maxresdefault to hqdefault`() {
        assertEquals(
            "https://i.ytimg.com/vi/9aoUpCXY7uk/hqdefault.jpg",
            ArtworkUrls.fallbackArtworkUrl(
                "https://i.ytimg.com/vi/9aoUpCXY7uk/maxresdefault.jpg",
            ),
        )
    }

    @Test
    fun `fallback is null when there is nothing to fall back to`() {
        assertNull(ArtworkUrls.fallbackArtworkUrl(lh3Song120))
        assertNull(
            ArtworkUrls.fallbackArtworkUrl(
                "https://i.ytimg.com/vi/9aoUpCXY7uk/hqdefault.jpg",
            ),
        )
        assertNull(ArtworkUrls.fallbackArtworkUrl(null))
    }

    @Test
    fun `video artwork urls are built from the video id`() {
        assertEquals(
            "https://i.ytimg.com/vi/9aoUpCXY7uk/maxresdefault.jpg",
            ArtworkUrls.videoArtworkUrl("9aoUpCXY7uk"),
        )
        assertEquals(
            "https://i.ytimg.com/vi/9aoUpCXY7uk/hqdefault.jpg",
            ArtworkUrls.videoArtworkFallbackUrl("9aoUpCXY7uk"),
        )
    }

    @Test
    fun `highResArtworkUrl upgrades the thumb when present`() {
        assertEquals(
            "https://lh3.googleusercontent.com/W_yOqnKSDYyeVOY_AsXhuAtb6rW3vCL3GtJ9DA1GxWOrJfyeSOqzvTv_TkFHijdkVPXWutASBlRFPg=w540-h540-p-l90-rj",
            ArtworkUrls.highResArtworkUrl(lh3Song120, "9aoUpCXY7uk"),
        )
    }

    @Test
    fun `highResArtworkUrl falls back to the video id when no thumb`() {
        assertEquals(
            "https://i.ytimg.com/vi/9aoUpCXY7uk/maxresdefault.jpg",
            ArtworkUrls.highResArtworkUrl(null, "9aoUpCXY7uk"),
        )
        assertNull(ArtworkUrls.highResArtworkUrl(null, null))
        assertNull(ArtworkUrls.highResArtworkUrl(null, "  "))
    }

    // --- Redesign Stage 1, fix #2: hero 1080 / row 540 -----------

    @Test
    fun `hero size rewrites lh3 thumb to w1080-h1080`() {
        assertEquals(
            "https://lh3.googleusercontent.com/W_yOqnKSDYyeVOY_AsXhuAtb6rW3vCL3GtJ9DA1GxWOrJfyeSOqzvTv_TkFHijdkVPXWutASBlRFPg=w1080-h1080-p-l90-rj",
            ArtworkUrls.upgradeArtworkUrl(lh3Song120, size = ArtworkUrls.HERO_SIZE),
        )
    }

    @Test
    fun `hero size rewrites ggpht thumb to s1080`() {
        assertEquals(
            "https://yt3.ggpht.com/ORPOa514kJKALivBSKXSUjPCvicsfcbpYQZEDd4S00BtABjYqQHccPmD2MAmOvuKITioRyEeWA=s1080",
            ArtworkUrls.upgradeArtworkUrl(ggpht192, size = ArtworkUrls.HERO_SIZE),
        )
    }

    @Test
    fun `heroArtworkUrl asks for 1080 on the thumb`() {
        assertEquals(
            "https://lh3.googleusercontent.com/W_yOqnKSDYyeVOY_AsXhuAtb6rW3vCL3GtJ9DA1GxWOrJfyeSOqzvTv_TkFHijdkVPXWutASBlRFPg=w1080-h1080-p-l90-rj",
            ArtworkUrls.heroArtworkUrl(lh3Song120, "9aoUpCXY7uk"),
        )
    }

    @Test
    fun `heroArtworkUrl falls back to maxres when no thumb`() {
        assertEquals(
            "https://i.ytimg.com/vi/9aoUpCXY7uk/maxresdefault.jpg",
            ArtworkUrls.heroArtworkUrl(null, "9aoUpCXY7uk"),
        )
        assertNull(ArtworkUrls.heroArtworkUrl(null, null))
    }

    @Test
    fun `rowArtworkUrl asks for 540 minimum`() {
        assertEquals(
            "https://lh3.googleusercontent.com/W_yOqnKSDYyeVOY_AsXhuAtb6rW3vCL3GtJ9DA1GxWOrJfyeSOqzvTv_TkFHijdkVPXWutASBlRFPg=w540-h540-p-l90-rj",
            ArtworkUrls.rowArtworkUrl(lh3Song120, "9aoUpCXY7uk"),
        )
    }

    @Test
    fun `rowArtworkUrl falls back to maxres when no thumb`() {
        assertEquals(
            "https://i.ytimg.com/vi/9aoUpCXY7uk/maxresdefault.jpg",
            ArtworkUrls.rowArtworkUrl(null, "9aoUpCXY7uk"),
        )
        assertNull(ArtworkUrls.rowArtworkUrl(null, null))
    }

    @Test
    fun `maxres fallback is kept for hero urls`() {
        // A hero URL that 404s still falls back to hqdefault — the
        // fallback is never dropped (spec fix #2).
        val hero = ArtworkUrls.heroArtworkUrl(null, "9aoUpCXY7uk")!!
        assertEquals(
            "https://i.ytimg.com/vi/9aoUpCXY7uk/hqdefault.jpg",
            ArtworkUrls.fallbackArtworkUrl(hero),
        )
    }
}
