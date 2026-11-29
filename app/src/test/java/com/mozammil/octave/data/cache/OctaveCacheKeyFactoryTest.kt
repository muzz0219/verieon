package com.mozammil.octave.data.cache

import android.net.Uri
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSpec
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Stream-cache key (Slice 2.3, ARCHITECTURE.md §7.3): the key is
 * videoId+itag, never the videoId alone — the same video as itag 251
 * and itag 140 is a different byte stream. Robolectric because
 * [DataSpec] carries an android.net.Uri.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@OptIn(UnstableApi::class)
class OctaveCacheKeyFactoryTest {

    @Test
    fun `custom cache key wins`() {
        val spec = DataSpec.Builder()
            .setUri(Uri.parse("https://example.googlevideo.com/videoplayback?x=1"))
            .setKey("abc123:251")
            .build()
        assertEquals("abc123:251", VideoIdItagCacheKeyFactory.buildCacheKey(spec))
    }

    @Test
    fun `no key falls back to the url`() {
        val url = "https://example.googlevideo.com/videoplayback?x=1"
        val spec = DataSpec.Builder()
            .setUri(Uri.parse(url))
            .build()
        assertEquals(url, VideoIdItagCacheKeyFactory.buildCacheKey(spec))
    }

    @Test
    fun `different itags are different keys`() {
        val spec251 = DataSpec.Builder()
            .setUri(Uri.parse("https://example.googlevideo.com/a"))
            .setKey("abc123:251")
            .build()
        val spec140 = DataSpec.Builder()
            .setUri(Uri.parse("https://example.googlevideo.com/a"))
            .setKey("abc123:140")
            .build()
        val key251 = VideoIdItagCacheKeyFactory.buildCacheKey(spec251)
        val key140 = VideoIdItagCacheKeyFactory.buildCacheKey(spec140)
        org.junit.Assert.assertNotEquals(key251, key140)
    }
}
