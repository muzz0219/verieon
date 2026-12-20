package com.mozammil.verieon.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** YouTube link parsing (20 Dec 2026): every shape a boss tap can carry. */
class YouTubeLinkTest {

    private fun parse(
        scheme: String? = "https",
        host: String?,
        path: String?,
        v: String? = null,
    ) = YouTubeLink.videoIdFrom(scheme, host, path, v)

    @Test
    fun watchLinks() {
        assertEquals("L9WMW-GP5Aw", parse(host = "www.youtube.com", path = "/watch", v = "L9WMW-GP5Aw"))
        assertEquals("sVbpvsrtTzM", parse(host = "youtube.com", path = "/watch", v = "sVbpvsrtTzM"))
        assertEquals("w5sbpGSOvxY", parse(host = "music.youtube.com", path = "/watch", v = "w5sbpGSOvxY"))
        assertEquals("XI_CnaZeGJg", parse(host = "m.youtube.com", path = "/watch", v = "XI_CnaZeGJg"))
    }

    @Test
    fun shortAndPathLinks() {
        assertEquals("L9WMW-GP5Aw", parse(host = "youtu.be", path = "/L9WMW-GP5Aw"))
        assertEquals("L9WMW-GP5Aw", parse(host = "www.youtube.com", path = "/shorts/L9WMW-GP5Aw"))
        assertEquals("L9WMW-GP5Aw", parse(host = "www.youtube.com", path = "/live/L9WMW-GP5Aw"))
        assertEquals("L9WMW-GP5Aw", parse(host = "www.youtube-nocookie.com", path = "/embed/L9WMW-GP5Aw"))
    }

    @Test
    fun rejectsNonSongLinks() {
        assertNull(parse(host = "www.youtube.com", path = "/watch", v = null))
        assertNull(parse(host = "www.youtube.com", path = "/playlist", v = null))
        assertNull(parse(host = "www.youtube.com", path = "/watch", v = "short"))
        assertNull(parse(host = "evil-youtube.com", path = "/watch", v = "L9WMW-GP5Aw"))
        assertNull(parse(scheme = "verieon", host = "www.youtube.com", path = "/watch", v = "L9WMW-GP5Aw"))
        assertNull(parse(host = "youtu.be", path = "/"))
        assertNull(parse(host = null, path = "/watch", v = "L9WMW-GP5Aw"))
    }
}
