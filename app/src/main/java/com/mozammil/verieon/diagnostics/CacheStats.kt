package com.mozammil.verieon.diagnostics

import android.content.Context
import java.io.File

/**
 * Storage breakdown for Diagnostics (Slice F): how much space the
 * app's cache, files and (from Slice 2.3) downloads use. One-tap
 * "clear stream cache" lands with 2.3 (R-CACHE/T25); this slice
 * only reports the numbers honestly.
 */
object CacheStats {
    data class Stats(
        val cacheBytes: Long,
        val filesBytes: Long,
        val downloadsBytes: Long,
        /** The LRU streaming cache inside cacheDir (a subset of cacheBytes). */
        val streamCacheBytes: Long = 0,
    )

    /** Recursive size; unreadable entries count as 0, never throw. */
    fun dirSizeBytes(dir: File?): Long {
        if (dir == null || !dir.exists()) return 0L
        if (dir.isFile) return dir.length()
        return dir.listFiles()?.sumOf { dirSizeBytes(it) } ?: 0L
    }

    fun collect(context: Context): Stats = Stats(
        cacheBytes = dirSizeBytes(context.cacheDir),
        filesBytes = dirSizeBytes(context.filesDir),
        downloadsBytes = dirSizeBytes(File(context.filesDir, "downloads")),
        // Slice 2.3: the LRU streaming cache lives in its own
        // directory under cacheDir, so its size is measurable
        // separately from the rest of the cache.
        streamCacheBytes = dirSizeBytes(File(context.cacheDir, "octave-stream-cache")),
    )

    /** "12.3 MB" / "456 KB" / "89 B". Pure — unit-tested on the JVM. */
    fun formatBytes(bytes: Long): String = when {
        bytes >= 1_000_000 -> "%.1f MB".format(bytes / 1_000_000.0)
        bytes >= 1_000 -> "%.0f KB".format(bytes / 1_000.0)
        else -> "$bytes B"
    }
}
