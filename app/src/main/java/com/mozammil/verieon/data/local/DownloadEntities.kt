package com.mozammil.verieon.data.local

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import com.mozammil.verieon.model.DownloadItem
import com.mozammil.verieon.model.DownloadStatus
import com.mozammil.verieon.model.Track
import kotlinx.coroutines.flow.Flow
import java.io.File

// ---------------------------------------------------------------------------
// Room v3 downloads table (ARCHITECTURE.md §6.3, Slice 2.3).
// One row per downloaded track: the full Track snapshot (so a download
// plays with no network at all), the file path, the size, the status
// and which itag was fetched. Extra columns over the §6.3 list:
// `totalBytes` (progress needs the expected total), `itag` (the
// format line + the stream-cache key) and `errorMessage` (the FAILED
// reason the UI shows with its Retry button).
// ---------------------------------------------------------------------------

@Entity(tableName = "downloads")
data class DownloadEntity(
    @PrimaryKey val videoId: String,
    val title: String,
    val artist: String,
    val album: String?,
    val thumbnailUrl: String?,
    val durationSeconds: Long?,
    /** Absolute path of the finished file under files/downloads/. */
    val filePath: String,
    /** Bytes written so far (partial file while downloading). */
    val fileSizeBytes: Long,
    /** Expected total bytes, or -1 when the server did not say. */
    val totalBytes: Long,
    /** The itag that was downloaded (251 = Opus, 140 = AAC, 18 = MP4). */
    val itag: Int,
    /** [DownloadStatus.name]. */
    val status: String,
    /** Why a FAILED download gave up; null otherwise. */
    val errorMessage: String?,
    val downloadedAt: Long,
) {
    fun toTrack(): Track =
        Track(videoId, title, artist, album, durationSeconds, thumbnailUrl)

    fun toDownloadItem(
        progressBytes: Long = fileSizeBytes,
        speedBytesPerSec: Long = 0,
    ): DownloadItem =
        DownloadItem(
            track = toTrack(),
            status = DownloadStatus.valueOf(status),
            bytesDownloaded = progressBytes,
            totalBytes = totalBytes,
            file = File(filePath).takeIf { status == DownloadStatus.COMPLETED.name && it.exists() },
            itag = itag,
            errorMessage = errorMessage,
            downloadedAt = downloadedAt,
            speedBytesPerSec = speedBytesPerSec,
        )
}

@Dao
interface DownloadDao {

    @Query("SELECT * FROM downloads ORDER BY downloadedAt DESC")
    fun getAll(): Flow<List<DownloadEntity>>

    @Query("SELECT * FROM downloads ORDER BY downloadedAt DESC")
    suspend fun getAllOnce(): List<DownloadEntity>

    @Query("SELECT * FROM downloads WHERE videoId = :videoId")
    suspend fun get(videoId: String): DownloadEntity?

    @Query("SELECT * FROM downloads WHERE videoId = :videoId")
    fun getFlow(videoId: String): Flow<DownloadEntity?>

    @Query("SELECT * FROM downloads WHERE status = :status ORDER BY downloadedAt DESC")
    suspend fun getByStatus(status: String): List<DownloadEntity>

    @Query("SELECT COUNT(*) FROM downloads WHERE status = 'COMPLETED'")
    fun completedCount(): Flow<Int>

    @Query("SELECT COALESCE(SUM(fileSizeBytes), 0) FROM downloads WHERE status = 'COMPLETED'")
    fun completedBytes(): Flow<Long>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: DownloadEntity)

    @Query(
        "UPDATE downloads SET status = :status, fileSizeBytes = :bytes, " +
            "totalBytes = :total WHERE videoId = :videoId",
    )
    suspend fun updateProgress(videoId: String, status: String, bytes: Long, total: Long)

    @Query("UPDATE downloads SET status = :status WHERE videoId = :videoId")
    suspend fun updateStatus(videoId: String, status: String)

    @Query("UPDATE downloads SET status = :status, errorMessage = :error WHERE videoId = :videoId")
    suspend fun fail(videoId: String, status: String, error: String?)

    @Query("DELETE FROM downloads WHERE videoId = :videoId")
    suspend fun delete(videoId: String)
}

/** Track + resolved format → a fresh QUEUED row. */
fun Track.toDownloadEntity(
    filePath: String,
    itag: Int,
    downloadedAt: Long,
): DownloadEntity = DownloadEntity(
    videoId = videoId,
    title = title,
    artist = artist,
    album = album,
    thumbnailUrl = thumbnailUrl,
    durationSeconds = durationSeconds,
    filePath = filePath,
    fileSizeBytes = 0L,
    totalBytes = -1L,
    itag = itag,
    status = DownloadStatus.QUEUED.name,
    errorMessage = null,
    downloadedAt = downloadedAt,
)
