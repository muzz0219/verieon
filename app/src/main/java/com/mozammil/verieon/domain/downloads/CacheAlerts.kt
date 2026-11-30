package com.mozammil.verieon.domain.downloads

/**
 * Cache alerts — R-CACHE (Slice 2.3, ARCHITECTURE.md §9.5): notify
 * when the cache grows past a size the user chose. Pure logic so the
 * threshold behaviour is unit-tested; the notification itself lives
 * in [DownloadNotifications].
 */
object CacheAlerts {

    /** True when alerts are on, the threshold is sane, and the cache is over it. */
    fun shouldAlert(cacheBytes: Long, thresholdBytes: Long, enabled: Boolean): Boolean =
        enabled && thresholdBytes > 0 && cacheBytes > thresholdBytes

    fun thresholdBytes(thresholdMb: Long): Long = thresholdMb * 1_000_000L
}
