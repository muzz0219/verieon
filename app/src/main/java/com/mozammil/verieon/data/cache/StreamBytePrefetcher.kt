package com.mozammil.verieon.data.cache

import android.net.Uri
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.cache.CacheDataSource
import com.mozammil.verieon.data.innertube.ResolvedStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Cache key for a video stream's bytes (v1.2 prefetch).
 *
 * Audio bytes live under the plain videoId (the audio player's seed
 * MediaItem already sets that as its custom cache key — Hotfix 2.3,
 * Echo parity). Video bytes MUST NOT share that key: an audio
 * stream and a video stream for the same video are different
 * content, and serving one as the other would corrupt playback.
 * Video keys carry the itag too, so a 720p / 360p switch never
 * reads the other itag's bytes either.
 */
fun videoStreamCacheKey(videoId: String, itag: Int): String =
    "video:$videoId:$itag"

/** Audio byte prefetch: how many leading bytes of each upcoming track are cached. */
const val AUDIO_BYTE_PREFETCH_MAX_BYTES: Long = 2L * 1024 * 1024

/** Video byte prefetch: how many leading bytes of each upcoming video are cached. */
const val VIDEO_BYTE_PREFETCH_MAX_BYTES: Long = 4L * 1024 * 1024

/** Video prefetch: how many upcoming videos get their first bytes cached. */
const val VIDEO_BYTE_PREFETCH_ITEMS = 2

/**
 * Prefetch stream BYTES into the shared stream cache (v1.2).
 *
 * URL prefetch ([com.mozammil.verieon.domain.player.StreamResolver.prefetch])
 * already resolves the next tracks' stream URLs — but a resolved URL
 * still costs a cold network fetch for its first bytes when the
 * track starts, and that fetch is what the user feels as "loading"
 * on Next (YouTube throttles the first bytes of a fresh stream).
 * This reads a bounded prefix of the resolved stream through the
 * SAME [CacheDataSource] + [VideoIdItagCacheKeyFactory] the player
 * reads through, under the SAME cache key the player will open —
 * so the next track starts from cached bytes instead of a cold
 * fetch, and the player keeps streaming from the network after
 * the cached prefix.
 *
 * Bounds (the data respect): at most [maxBytes] per item, and the
 * caller caps how many items are prefetched (audio: next 2,
 * video: next 2). A failure is silent — the track just streams
 * normally when it plays. Downloaded (file://) streams are skipped:
 * the file is already on the phone.
 *
 * Runs on [Dispatchers.IO] with a per-item timeout, so a stalled
 * connection can never hold the prefetch job open.
 */
@OptIn(UnstableApi::class)
@Singleton
class StreamBytePrefetcher @Inject constructor(
    private val octaveCache: OctaveCache,
) {

    /**
     * Read the first [maxBytes] of [stream] into the stream cache
     * under [cacheKey]. Returns the bytes cached (0 when nothing
     * was read — skipped, already cached, or failed). Never throws.
     *
     * [upstreamFactory] is test-only: production passes null and
     * the prefetcher builds the HTTP source with the stream's own
     * User-Agent (the one that minted the URL).
     */
    suspend fun prefetch(
        cacheKey: String,
        stream: ResolvedStream,
        maxBytes: Long,
        upstreamFactory: DataSource.Factory? = null,
    ): Long {
        if (cacheKey.isBlank() || maxBytes <= 0L) return 0L
        val url = stream.url
        if (url.isBlank()) return 0L
        // An expired signed URL is dead — fetching it would 403.
        // Callers only pass fresh streams; this is the backstop.
        if (stream.isExpired(System.currentTimeMillis())) return 0L
        val uri = runCatching { Uri.parse(url) }.getOrNull() ?: return 0L
        // Downloaded files are already on the phone — nothing to fetch.
        if (uri.scheme != "http" && uri.scheme != "https") return 0L
        return runCatching {
            withContext(Dispatchers.IO) {
                withTimeout(PREFETCH_READ_TIMEOUT_MS) {
                    prefetchIntoCache(cacheKey, uri, stream, maxBytes, upstreamFactory)
                }
            }
        }.getOrDefault(0L)
    }

    private suspend fun prefetchIntoCache(
        cacheKey: String,
        uri: Uri,
        stream: ResolvedStream,
        maxBytes: Long,
        upstreamFactory: DataSource.Factory?,
    ): Long {
        val cache = octaveCache.streamCache
        // Already cached enough — no network at all.
        val alreadyCached = runCatching {
            cache.getCachedBytes(cacheKey, 0L, maxBytes)
        }.getOrDefault(0L)
        if (alreadyCached >= maxBytes) return alreadyCached
        val upstream = upstreamFactory
            ?: DefaultHttpDataSource.Factory().setUserAgent(stream.userAgent)
        val source = CacheDataSource.Factory()
            .setCache(cache)
            .setUpstreamDataSourceFactory(upstream)
            .setCacheKeyFactory(VideoIdItagCacheKeyFactory)
            .createDataSource()
        val spec = DataSpec.Builder()
            .setUri(uri)
            .setKey(cacheKey)
            .setHttpRequestHeaders(
                mapOf("User-Agent" to stream.userAgent),
            )
            .build()
        val buffer = ByteArray(PREFETCH_READ_BUFFER_BYTES)
        var read = 0L
        try {
            source.open(spec)
            while (read < maxBytes) {
                currentCoroutineContext().ensureActive()
                val toRead = minOf(
                    buffer.size.toLong(),
                    maxBytes - read,
                ).toInt()
                val n = source.read(buffer, 0, toRead)
                if (n == -1) break
                read += n
            }
        } finally {
            runCatching { source.close() }
        }
        return read
    }

    private companion object {
        /** One item's byte prefetch gets this long, then it gives up silently. */
        const val PREFETCH_READ_TIMEOUT_MS = 20_000L
        const val PREFETCH_READ_BUFFER_BYTES = 32 * 1024
    }
}
