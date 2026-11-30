package com.mozammil.verieon.data.cache

import android.net.Uri
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSpec
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Stream-cache key (Slice 2.3, ARCHITECTURE.md §7.3; Hotfix 2.3:
 * the key is the videoId — Echo parity. A replayed song streams
 * from the cache with data off; a later resolve that picks a
 * different itag for the same video may serve the earlier format's
 * bytes, which the extractor still decodes — the same trade-off
 * Echo makes). Robolectric because [DataSpec] carries an
 * android.net.Uri.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@OptIn(UnstableApi::class)
class OctaveCacheKeyFactoryTest {

    @Test
    fun `custom cache key wins`() {
        val spec = DataSpec.Builder()
            .setUri(Uri.parse("https://example.googlevideo.com/videoplayback?x=1"))
            .setKey("abc123")
            .build()
        assertEquals("abc123", VideoIdItagCacheKeyFactory.buildCacheKey(spec))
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
    fun `same video keyed by videoId is one cache entry whatever the itag`() {
        // Hotfix 2.3 — the seed MediaItem's custom cache key is the
        // plain videoId, so itag 251 and itag 140 for the same video
        // share one entry (Echo parity; the old videoId:itag split
        // is gone with the resolve-then-feed handoff).
        val spec251 = DataSpec.Builder()
            .setUri(Uri.parse("https://example.googlevideo.com/a"))
            .setKey("abc123")
            .build()
        val spec140 = DataSpec.Builder()
            .setUri(Uri.parse("https://example.googlevideo.com/b"))
            .setKey("abc123")
            .build()
        assertEquals(
            VideoIdItagCacheKeyFactory.buildCacheKey(spec251),
            VideoIdItagCacheKeyFactory.buildCacheKey(spec140),
        )
    }
}
