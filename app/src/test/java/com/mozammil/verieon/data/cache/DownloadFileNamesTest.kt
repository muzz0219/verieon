package com.mozammil.verieon.data.cache

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Download file naming (Slice 2.3, ARCHITECTURE.md §7.3): the
 * extension comes from the container/mime — itag 251 is WebM/Opus
 * (.webm), NOT .m4a; 140 is .m4a; 18/22 are .mp4.
 */
class DownloadFileNamesTest {

    @Test
    fun `opus webm mime gives webm`() {
        assertEquals(
            "webm",
            DownloadFileNames.extensionFor("audio/webm; codecs=\"opus\"", 251),
        )
    }

    @Test
    fun `aac mp4 mime gives m4a`() {
        assertEquals(
            "m4a",
            DownloadFileNames.extensionFor("audio/mp4; codecs=\"mp4a.40.2\"", 140),
        )
    }

    @Test
    fun `combined mp4 mime gives mp4`() {
        assertEquals(
            "mp4",
            DownloadFileNames.extensionFor(
                "video/mp4; codecs=\"avc1.42001E, mp4a.40.2\"",
                18,
            ),
        )
    }

    @Test
    fun `mime wins over itag when they disagree`() {
        // A webm container is .webm even if the itag looks like AAC.
        assertEquals("webm", DownloadFileNames.extensionFor("audio/webm", 140))
    }

    @Test
    fun `itag is the fallback for a vague mime`() {
        assertEquals("webm", DownloadFileNames.extensionFor("application/octet-stream", 251))
        assertEquals("m4a", DownloadFileNames.extensionFor("", 140))
        assertEquals("mp4", DownloadFileNames.extensionFor("", 22))
    }

    @Test
    fun `unknown mime and itag gives bin, never a fake m4a`() {
        assertEquals("bin", DownloadFileNames.extensionFor("", 999))
    }

    @Test
    fun `file name is videoId plus extension`() {
        assertEquals(
            "abc123.webm",
            DownloadFileNames.fileNameFor("abc123", "audio/webm; codecs=\"opus\"", 251),
        )
        assertEquals(
            "abc123.m4a",
            DownloadFileNames.fileNameFor("abc123", "audio/mp4; codecs=\"mp4a.40.2\"", 140),
        )
    }

    @Test
    fun `mime type round-trips the itag`() {
        assertEquals("audio/webm", DownloadFileNames.mimeTypeForItag(251))
        assertEquals("audio/mp4", DownloadFileNames.mimeTypeForItag(140))
        assertEquals("video/mp4", DownloadFileNames.mimeTypeForItag(18))
    }
}
