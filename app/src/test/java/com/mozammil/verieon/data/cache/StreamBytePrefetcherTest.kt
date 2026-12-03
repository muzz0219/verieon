package com.mozammil.verieon.data.cache

import android.content.Context
import android.net.Uri
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.ByteArrayDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.cache.CacheDataSource
import androidx.test.core.app.ApplicationProvider
import com.mozammil.verieon.data.innertube.ResolvedStream
import com.mozammil.verieon.data.innertube.StreamFormat
import com.mozammil.verieon.data.local.PreferencesStore
import java.io.IOException
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * v1.2 prefetch — the first bytes of a resolved stream land in the
 * shared stream cache under the key the player will open, so the
 * next track starts from cached bytes. Robolectric because
 * [DataSpec] carries an android.net.Uri.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@OptIn(UnstableApi::class)
class StreamBytePrefetcherTest {

    private lateinit var octaveCache: OctaveCache
    private lateinit var prefetcher: StreamBytePrefetcher

    private val data = ByteArray(100 * 1024) { (it % 251).toByte() }

    private fun stream(url: String, expiresAtMs: Long = Long.MAX_VALUE) =
        ResolvedStream(
            url = url,
            format = StreamFormat(
                itag = 251,
                mimeType = "audio/webm; codecs=\"opus\"",
                bitrate = 136_000L,
                url = url,
            ),
            clientName = "VISIONOS",
            userAgent = "test-ua/1.0",
            expiresAtMs = expiresAtMs,
        )

    private fun fakeUpstream(): DataSource.Factory =
        DataSource.Factory { ByteArrayDataSource(data) }

    /** Read [length] bytes back through the cache under [key] — the upstream throws, so a miss fails loudly. */
    private fun readCached(key: String, url: String, length: Int): ByteArray {
        val failingUpstream = DataSource.Factory {
            object : DataSource {
                override fun open(dataSpec: DataSpec): Long =
                    throw IOException("cache miss — upstream must not be touched")

                override fun read(buffer: ByteArray, offset: Int, length: Int): Int = -1
                override fun getUri(): Uri? = null
                override fun getResponseHeaders(): Map<String, List<String>> = emptyMap()
                override fun addTransferListener(transferListener: androidx.media3.datasource.TransferListener) {}
                override fun close() {}
            }
        }
        val source = CacheDataSource.Factory()
            .setCache(octaveCache.streamCache)
            .setUpstreamDataSourceFactory(failingUpstream)
            .setCacheKeyFactory(VideoIdItagCacheKeyFactory)
            .createDataSource()
        val spec = DataSpec.Builder()
            .setUri(Uri.parse(url))
            .setKey(key)
            .build()
        val out = ByteArray(length)
        var read = 0
        source.open(spec)
        try {
            while (read < length) {
                val n = source.read(out, read, length - read)
                if (n == -1) break
                read += n
            }
        } finally {
            source.close()
        }
        assertEquals("expected $length cached bytes", length, read)
        return out
    }

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        octaveCache = OctaveCache(context, PreferencesStore(context))
        prefetcher = StreamBytePrefetcher(octaveCache)
    }

    @After
    fun tearDown() {
        runCatching { octaveCache.streamCache.release() }
    }

    @Test
    fun `prefetch caches the bounded prefix`() = runBlocking {
        val url = "https://example.googlevideo.com/videoplayback?x=1"
        val cached = prefetcher.prefetch("abc123", stream(url), 10_000L, fakeUpstream())
        assertEquals(10_000L, cached)
        val back = readCached("abc123", url, 10_000)
        assertArrayEquals(data.copyOfRange(0, 10_000), back)
    }

    @Test
    fun `prefetch respects the byte cap`() = runBlocking {
        val url = "https://example.googlevideo.com/videoplayback?x=2"
        val cached = prefetcher.prefetch("cap123", stream(url), 1_000L, fakeUpstream())
        assertEquals(1_000L, cached)
        assertEquals(
            1_000L,
            octaveCache.streamCache.getCachedBytes("cap123", 0L, 100_000L),
        )
    }

    @Test
    fun `second prefetch of the same key does not hit the network`() = runBlocking {
        val url = "https://example.googlevideo.com/videoplayback?x=3"
        var opens = 0
        val counting = DataSource.Factory {
            opens++
            ByteArrayDataSource(data)
        }
        prefetcher.prefetch("twice1", stream(url), 5_000L, counting)
        assertEquals(1, opens)
        val cached = prefetcher.prefetch("twice1", stream(url), 5_000L, counting)
        assertEquals(5_000L, cached)
        assertEquals("already cached — no second fetch", 1, opens)
    }

    @Test
    fun `non-http stream is skipped`() = runBlocking {
        val cached = prefetcher.prefetch(
            "local1",
            stream("file:///data/user/0/com.mozammil.verieon/files/downloads/x.webm"),
            10_000L,
            fakeUpstream(),
        )
        assertEquals(0L, cached)
        assertEquals(
            0L,
            octaveCache.streamCache.getCachedBytes("local1", 0L, 10_000L),
        )
    }

    @Test
    fun `expired stream is skipped`() = runBlocking {
        val cached = prefetcher.prefetch(
            "old1",
            stream(
                "https://example.googlevideo.com/videoplayback?x=4",
                expiresAtMs = 1L,
            ),
            10_000L,
            fakeUpstream(),
        )
        assertEquals(0L, cached)
    }

    @Test
    fun `video key differs by itag and from the audio key`() {
        val audioKey = "abc123"
        val key720 = videoStreamCacheKey("abc123", 22)
        val key360 = videoStreamCacheKey("abc123", 18)
        assertNotEquals(audioKey, key720)
        assertNotEquals(audioKey, key360)
        assertNotEquals(key720, key360)
        assertTrue(key720.startsWith("video:abc123:"))
    }
}
