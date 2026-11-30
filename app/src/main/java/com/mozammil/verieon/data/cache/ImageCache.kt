package com.mozammil.verieon.data.cache

import android.content.Context
import coil.imageLoader
import com.mozammil.verieon.diagnostics.CacheStats
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Artwork image cache (Echo #269/#271, fix/privacy-backup).
 *
 * Coil 2's default disk cache lives in `cacheDir/image_cache`. The
 * cap ([maxImageCacheMb] in PreferencesStore, default 256 MB) is
 * applied where Coil's ImageLoader is built — [OctaveApp] reads it
 * once at app start, exactly like the stream-cache cap in
 * [OctaveCache]. A change applies on the next start.
 *
 * This helper only measures and clears: clearing wipes both the disk
 * cache and the in-memory cache, so artwork reloads from the network
 * (or from the thumbnail URLs the library already holds) afterwards.
 * Nothing here touches playback, downloads, or the stream cache.
 */
@Singleton
class ImageCache @Inject constructor(
    @ApplicationContext private val context: Context,
) {

    companion object {
        const val IMAGE_CACHE_DIR_NAME = "image_cache"
        const val DEFAULT_MAX_IMAGE_CACHE_MB = 256
    }

    /** The directory Coil uses for cached artwork. */
    fun imageCacheDir(): File = File(context.cacheDir, IMAGE_CACHE_DIR_NAME)

    /** Bytes of cached artwork right now (0 if untouched). */
    fun imageCacheBytes(): Long = CacheStats.dirSizeBytes(imageCacheDir())

    /**
     * Delete every cached artwork file + drop the memory cache.
     * Returns the bytes freed. Never throws — a failure to clear is
     * reported as 0 bytes freed, not a crash.
     */
    suspend fun clearImageCache(): Long = withContext(Dispatchers.IO) {
        val before = imageCacheBytes()
        runCatching {
            context.imageLoader.diskCache?.clear()
            context.imageLoader.memoryCache?.clear()
        }
        // The disk cache clear above is the real wipe; the directory
        // walk below only measures what is left (0 when it worked).
        before - imageCacheBytes()
    }
}
