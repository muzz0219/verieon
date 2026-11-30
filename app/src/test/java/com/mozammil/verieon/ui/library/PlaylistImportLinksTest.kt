package com.mozammil.verieon.ui.library

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Playlist link parsing (integrations, 30 Nov 2026): Verieon
 * share codes and YouTube Music links. Pure JVM tests — no
 * Android, no network.
 */
class PlaylistImportLinksTest {

    @Test
    fun `verieon deep link yields the code`() {
        assertEquals(
            "UEAP3CMU",
            extractVerieonPlaylistCode("verieon://playlist/UEAP3CMU"),
        )
    }

    @Test
    fun `bare code yields the code, uppercased`() {
        assertEquals("UEAP3CMU", extractVerieonPlaylistCode("ueap3cmu"))
    }

    @Test
    fun `https url carrying a playlist code yields the code`() {
        assertEquals(
            "UEAP3CMU",
            extractVerieonPlaylistCode("https://verieon.pages.dev/playlist/UEAP3CMU"),
        )
    }

    @Test
    fun `plain text yields nothing`() {
        assertNull(extractVerieonPlaylistCode("not a code"))
        assertNull(extractVerieonPlaylistCode(""))
    }

    @Test
    fun `a youtube playlist id is not a verieon code`() {
        assertNull(extractVerieonPlaylistCode("PL1234567890abcdef"))
    }

    @Test
    fun `youtube music playlist link yields VL id`() {
        assertEquals(
            "VLPLabc123",
            extractYoutubePlaylistId(
                "https://music.youtube.com/playlist?list=PLabc123",
            ),
        )
    }

    @Test
    fun `bare PL id yields VL id`() {
        assertEquals("VLPLabc123", extractYoutubePlaylistId("PLabc123"))
    }

    @Test
    fun `OLAK mix id yields VL id`() {
        assertEquals(
            "VLOLAK5uy_abc",
            extractYoutubePlaylistId(
                "https://music.youtube.com/playlist?list=OLAK5uy_abc",
            ),
        )
    }

    @Test
    fun `a plain video link yields nothing`() {
        assertNull(
            extractYoutubePlaylistId("https://music.youtube.com/watch?v=dQw4w9WgXcQ"),
        )
    }
}
