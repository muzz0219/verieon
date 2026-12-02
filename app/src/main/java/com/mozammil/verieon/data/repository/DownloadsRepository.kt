package com.mozammil.verieon.data.repository

import android.content.Context
import com.mozammil.verieon.data.local.DownloadDao
import com.mozammil.verieon.data.local.PreferencesStore
import com.mozammil.verieon.data.cache.OctaveCache
import com.mozammil.verieon.domain.downloads.CacheAlerts
import com.mozammil.verieon.domain.downloads.DownloadManager
import com.mozammil.verieon.domain.downloads.DownloadNotifications
import com.mozammil.verieon.model.DownloadItem
import com.mozammil.verieon.model.Track
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Downloads (ARCHITECTURE.md §6.2, Slice 2.3): the `downloads` Room
 * table plus the files under `files/downloads/`. The list flow merges
 * the table with the engine's live progress, so the Downloads screen
 * sees bytes moving without polling.
 *
 * [getAllSync] is a blocking read for the MediaLibraryService browse
 * callback (binder thread only — never call it from Main).
 */
interface DownloadsRepository {
    fun downloads(): Flow<List<DownloadItem>>
    fun downloadState(videoId: String): Flow<DownloadItem?>
    fun isDownloaded(videoId: String): Flow<Boolean>
    suspend fun localFileFor(videoId: String): File?
    suspend fun localDownloadFor(videoId: String): DownloadItem?
    fun enqueue(track: Track)
    fun pause(videoId: String)
    fun resume(videoId: String)
    fun remove(videoId: String)
    fun retry(videoId: String)
    fun retryAllFailed()
    fun downloadAll(tracks: List<Track>)
    fun storageUsedBytes(): Flow<Long>
    fun downloadCount(): Flow<Int>
    fun getAllSync(): List<DownloadItem>
    suspend fun clearStreamCache()
    /**
     * Clear all downloads (Echo #273): every row + every file.
     * Returns how many downloads were removed.
     */
    suspend fun clearAllDownloads(): Int
    /** R-CACHE: posts the alert when the cache is over the limit. */
    suspend fun checkCacheAlert(): Boolean
}

@Singleton
class RoomDownloadsRepository @Inject constructor(
    private val downloadDao: DownloadDao,
    private val downloadManager: DownloadManager,
    private val octaveCache: OctaveCache,
    @ApplicationContext private val context: Context,
    private val preferencesStore: PreferencesStore,
) : DownloadsRepository {

    override fun downloads(): Flow<List<DownloadItem>> =
        combine(downloadDao.getAll(), downloadManager.activeDownloads) { rows, active ->
            rows.map { row ->
                val live = active[row.videoId]
                row.toDownloadItem(
                    live?.bytesDownloaded ?: row.fileSizeBytes,
                    live?.speedBytesPerSec ?: 0,
                )
            }
        }

    override fun downloadState(videoId: String): Flow<DownloadItem?> =
        combine(downloadDao.getFlow(videoId), downloadManager.activeDownloads) { row, active ->
            val live = active[videoId]
            row?.toDownloadItem(
                live?.bytesDownloaded ?: row.fileSizeBytes,
                live?.speedBytesPerSec ?: 0,
            )
        }

    override fun isDownloaded(videoId: String): Flow<Boolean> =
        downloadDao.getFlow(videoId).map { row ->
            row?.status == "COMPLETED" &&
                File(row.filePath).exists()
        }

    override suspend fun localFileFor(videoId: String): File? =
        withContext(Dispatchers.IO) {
            val row = downloadDao.get(videoId) ?: return@withContext null
            if (row.status != "COMPLETED") return@withContext null
            File(row.filePath).takeIf { it.exists() }
        }

    override suspend fun localDownloadFor(videoId: String): DownloadItem? =
        withContext(Dispatchers.IO) {
            val row = downloadDao.get(videoId) ?: return@withContext null
            if (row.status != "COMPLETED") return@withContext null
            row.toDownloadItem().takeIf { it.file != null }
        }

    override fun enqueue(track: Track) = downloadManager.enqueue(track)

    override fun pause(videoId: String) = downloadManager.pause(videoId)

    override fun resume(videoId: String) = downloadManager.resume(videoId)

    override fun remove(videoId: String) = downloadManager.remove(videoId)

    override fun retry(videoId: String) = downloadManager.retry(videoId)

    override fun retryAllFailed() = downloadManager.retryAllFailed()

    override fun downloadAll(tracks: List<Track>) = downloadManager.downloadAll(tracks)

    override fun storageUsedBytes(): Flow<Long> = downloadDao.completedBytes()

    override fun downloadCount(): Flow<Int> = downloadDao.completedCount()

    override fun getAllSync(): List<DownloadItem> =
        runBlocking(Dispatchers.IO) { downloadDao.getAllOnce() }
            .map { it.toDownloadItem() }
            .filter { it.file != null }

    override suspend fun clearStreamCache() = withContext(Dispatchers.IO) {
        octaveCache.clearStreamCache()
    }

    override suspend fun clearAllDownloads(): Int = withContext(Dispatchers.IO) {
        downloadManager.clearAll()
    }

    override suspend fun checkCacheAlert(): Boolean = withContext(Dispatchers.IO) {
        val enabled = preferencesStore.cacheAlertEnabled.first()
        val thresholdMb = preferencesStore.cacheAlertThresholdMb.first()
        val cacheBytes = octaveCache.streamCacheBytes()
        if (!CacheAlerts.shouldAlert(
                cacheBytes,
                CacheAlerts.thresholdBytes(thresholdMb),
                enabled,
            )
        ) {
            return@withContext false
        }
        if (DownloadNotifications.canPostNotifications(context)) {
            DownloadNotifications.ensureChannels(context)
            val manager =
                context.getSystemService(Context.NOTIFICATION_SERVICE)
                    as android.app.NotificationManager
            manager.notify(
                DownloadNotifications.CACHE_ALERT_NOTIFICATION_ID,
                DownloadNotifications.cacheAlertNotification(
                    context,
                    cacheBytes,
                    CacheAlerts.thresholdBytes(thresholdMb),
                ),
            )
        }
        true
    }
}
