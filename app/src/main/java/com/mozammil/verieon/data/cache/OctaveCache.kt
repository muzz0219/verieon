package com.mozammil.verieon.data.cache

import android.content.Context
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.cache.CacheKeyFactory
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.datasource.DataSpec
import com.mozammil.verieon.data.local.PreferencesStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The ONE Media3 cache setup (Slice 2.3, ARCHITECTURE.md §7.3 —
 * Claude NIT: never two cache setups fighting).
 *
 * - Streaming cache: one [SimpleCache] under `cacheDir/octave-stream-cache`,
 *   LRU-evicted at `cache_size_mb` (default 1 GB), keyed by
 *   videoId (Hotfix 2.3 — Echo parity; see [VideoIdItagCacheKeyFactory]).
 *   A replayed song streams from here with data off — until the LRU evicts it.
 * - Downloads: plain files under `filesDir/downloads/` — NOT a
 *   Media3 cache, so nothing ever evicts them. A downloaded track is
 *   a file the user owns; it is deleted only when the user removes it.
 *   (That is the "downloads cache with no eviction" from §7.3.)
 *
 * Both live behind this one owner, so the player, the downloader and
 * the storage screen can never disagree about where bytes live.
 *
 * The cache cap is read from DataStore once, when the cache is first
 * created (a synchronous read — a few ms of file IO; the setting
 * applies on the next app start after a change, like the evictor
 * itself, which is fixed at construction).
 */
@OptIn(UnstableApi::class)
@Singleton
class OctaveCache @Inject constructor(
    @ApplicationContext private val context: Context,
    private val preferencesStore: PreferencesStore,
) {

    companion object {
        const val STREAM_CACHE_DIR_NAME = "octave-stream-cache"
        const val DOWNLOADS_DIR_NAME = "downloads"
        const val DEFAULT_CACHE_SIZE_MB = 1024L
    }

    /** Plain files the user owns. No eviction, ever. */
    val downloadsDir: File
        get() = File(context.filesDir, DOWNLOADS_DIR_NAME).apply { mkdirs() }

    val streamCacheDir: File
        get() = File(context.cacheDir, STREAM_CACHE_DIR_NAME)

    /**
     * The single LRU streaming cache. Created once per process, on
     * first use (a plain nullable holder — `by lazy` cannot answer
     * "was it created yet", which [clearStreamCache] needs).
     */
    private val streamCacheLock = Any()
    @Volatile
    private var streamCacheInstance: SimpleCache? = null

    val streamCache: SimpleCache
        get() = streamCacheInstance ?: synchronized(streamCacheLock) {
            streamCacheInstance ?: createStreamCache().also { streamCacheInstance = it }
        }

    private fun createStreamCache(): SimpleCache {
        val sizeMb = runCatching {
            runBlocking { kotlinx.coroutines.withTimeoutOrNull(1_500) { preferencesStore.cacheSizeMb.first() } } ?: DEFAULT_CACHE_SIZE_MB
        }.getOrDefault(DEFAULT_CACHE_SIZE_MB).coerceAtLeast(64L)
        return try {
            SimpleCache(
                streamCacheDir,
                LeastRecentlyUsedCacheEvictor(sizeMb * 1_000_000L),
            )
        } catch (_: Throwable) {
            // Hotfix 2.2 — a corrupt cache index (left behind by a
            // crash mid-write, or by the older install the user
            // updated over) throws here. Drop the corrupt index and
            // start clean instead of taking playback down with it;
            // if even the clean build fails, the throw reaches
            // OctaveDataSource, which streams uncached.
            runCatching { streamCacheDir.deleteRecursively() }
            SimpleCache(
                streamCacheDir,
                LeastRecentlyUsedCacheEvictor(sizeMb * 1_000_000L),
            )
        }
    }

    /** Bytes the streaming cache is using right now (0 if untouched). */
    fun streamCacheBytes(): Long {
        val dir = streamCacheDir
        if (!dir.exists()) return 0L
        return dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }

    /**
     * Remove every streamed byte, keeping the cache instance alive
     * (so a song playing right now is not cut off mid-read — the
     * next stream just re-fetches). Downloads are untouched.
     */
    fun clearStreamCache() {
        val cache = streamCacheInstance ?: return
        val keys = cache.keys.toList()
        for (key in keys) {
            runCatching { cache.removeResource(key) }
        }
    }
}

/**
 * Cache key = videoId (Hotfix 2.3 — Echo parity; ARCHITECTURE.md
 * §7.3 as amended). The player sets the key on each seed
 * [androidx.media3.common.MediaItem] as its custom cache key (the
 * plain `videoId`); the factory honours it, and falls back to the
 * URL when a media item carries no key.
 *
 * Honest caveat: if a later resolve picks a different itag for the
 * same video, the byte cache may serve the earlier format's bytes
 * (the extractor still decodes them — only the codec line could
 * disagree). Echo makes exactly this trade-off: one key per video,
 * resolved fresh at play time.
 */
@OptIn(UnstableApi::class)
object VideoIdItagCacheKeyFactory : CacheKeyFactory {
    override fun buildCacheKey(dataSpec: DataSpec): String =
        dataSpec.key ?: dataSpec.uri.toString()
}
