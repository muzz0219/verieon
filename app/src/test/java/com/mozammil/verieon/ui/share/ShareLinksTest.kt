package com.mozammil.verieon.ui.share

import com.mozammil.verieon.model.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Song-share links: the landing-page URL, the deep link, the captions. */
class ShareLinksTest {

    private val track = Track(
        videoId = "TiP72S9tf7o",
        title = "Teri Meri Kahani",
        artist = "Arijit Singh & Palak Muchhal",
        album = null,
        durationSeconds = 300L,
        thumbnailUrl = "https://i.ytimg.com/vi/TiP72S9tf7o/hqdefault.jpg",
    )

    @Test
    fun songUrlUsesLandingPageWithVideoIdParam() {
        assertEquals(
            "https://verieon.pages.dev/song.html?v=TiP72S9tf7o",
            ShareLinks.songUrl("TiP72S9tf7o"),
        )
    }

    @Test
    fun songDeepLinkUsesVerieonScheme() {
        assertEquals("verieon://song/TiP72S9tf7o", ShareLinks.songDeepLink("TiP72S9tf7o"))
    }

    @Test
    fun shareCaptionCarriesTitleArtistAndLink() {
        val caption = ShareLinks.shareCaption(track)
        assertTrue(caption.contains("Teri Meri Kahani"))
        assertTrue(caption.contains("Arijit Singh & Palak Muchhal"))
        assertTrue(caption.contains("https://verieon.pages.dev/song.html?v=TiP72S9tf7o"))
    }

    @Test
    fun snapchatCaptionIsCappedAt250Chars() {
        val longTrack = track.copy(
            title = "A".repeat(200),
            artist = "B".repeat(200),
        )
        val caption = ShareLinks.snapchatCaption(longTrack)
        assertTrue(caption.length <= 250)
        assertTrue(caption.contains("https://verieon.pages.dev/song.html?v="))
    }
}
