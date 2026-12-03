package com.mozammil.verieon.model

import java.io.File

/**
 * Download state (Slice 2.3, ARCHITECTURE.md §6.3/§7.3). Stored as the
 * [DownloadStatus.name] string in the `downloads` table.
 *
 * QUEUED — waiting (for its turn, or for Wi-Fi when Wi-Fi-only is on).
 * DOWNLOADING — bytes are flowing right now. PAUSED — the user paused
 * it (or the app died mid-download); the partial file is kept and the
 * download resumes from where it stopped. COMPLETED — the file is on
 * disk and plays offline. FAILED — gave up after one retry; the reason
 * is on [DownloadItem.errorMessage] and the user can retry.
 */
enum class DownloadStatus {
    QUEUED, DOWNLOADING, PAUSED, COMPLETED, FAILED
}

/**
 * One download: the track snapshot plus its on-disk state. The UI
 * reads this, never the Room entity directly — the [file] is null
 * until the download completes, and [bytesDownloaded] is live
 * progress while it runs.
 */
data class DownloadItem(
    val track: Track,
    val status: DownloadStatus,
    /** Bytes written so far (partial file while downloading). */
    val bytesDownloaded: Long,
    /** Expected total bytes, or -1 when the server did not say. */
    val totalBytes: Long,
    /** The finished audio file; null until COMPLETED. */
    val file: File?,
    /** The itag that was downloaded (251 = Opus, 140 = AAC, 18 = MP4). */
    val itag: Int,
    val errorMessage: String?,
    val downloadedAt: Long,
    /** Live download speed in bytes/sec; 0 when not downloading. */
    val speedBytesPerSec: Long = 0,
) {
    /** 0..1 while downloading; 0 when the total is unknown. */
    val progressFraction: Float
        get() = if (totalBytes > 0) {
            (bytesDownloaded.toFloat() / totalBytes).coerceIn(0f, 1f)
        } else {
            0f
        }

    /** "Opus 251 · 8.2 MB" — the line the Downloads screen shows. */
    fun formatLabel(): String {
        val codec = when (itag) {
            251 -> "Opus"
            140, 141 -> "AAC"
            18, 22 -> "MP4"
            else -> "Audio"
        }
        val size = when {
            bytesDownloaded >= 1_000_000 ->
                "%.1f MB".format(bytesDownloaded / 1_000_000.0)
            bytesDownloaded >= 1_000 ->
                "%.0f KB".format(bytesDownloaded / 1_000.0)
            else -> "$bytesDownloaded B"
        }
        return "$codec $itag · $size"
    }
}
