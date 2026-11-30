package com.mozammil.verieon.domain.downloads

import android.content.Context
import android.content.Intent
import android.os.Build
import com.mozammil.verieon.data.cache.DownloadFileNames
import com.mozammil.verieon.data.cache.OctaveCache
import com.mozammil.verieon.data.innertube.SearchRepository
import com.mozammil.verieon.data.local.DownloadDao
import com.mozammil.verieon.data.local.PreferencesStore
import com.mozammil.verieon.data.local.toDownloadEntity
import com.mozammil.verieon.data.repository.LibraryRepository
import com.mozammil.verieon.data.repository.LyricsLoadResult
import com.mozammil.verieon.data.repository.LyricsRepository
import com.mozammil.verieon.model.LrcParser
import com.mozammil.verieon.model.DownloadStatus
import com.mozammil.verieon.model.Track
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.Collections
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The download engine (Slice 2.3, ARCHITECTURE.md §7.3).
 *
 * - One track at a time, the rest queued. A failed download is
 *   retried once, then FAILED with the reason.
 * - The URL comes from the SAME two-pass resolve as playback
 *   ([SearchRepository.getResolvedStream]) — audio-only first — so a
 *   download is exactly the file playback would have streamed.
 * - Files land in `files/downloads/<videoId>.<ext>` (extension from
 *   the container/mime). A `.part` file holds the in-progress bytes;
 *   pause/resume works with HTTP Range, so a paused download picks
 *   up where it stopped instead of starting over.
 * - Respects `download_on_wifi_only` and Data Saver: on mobile data
 *   with either on, downloads wait (QUEUED, "Waiting for Wi-Fi")
 *   instead of burning data.
 * - The foreground service ([OctaveDownloadService]) keeps the
 *   process alive while a download runs; the engine itself works
 *   without it (a service start that the system refuses just means
 *   the download dies with the app — the row stays resumable).
 *
 * Pause/remove are flag-based, not call-cancel based: the copy loop
 * checks the flags every chunk, so stopping never races the file
 * writes — a removed download's row is gone before its bytes are.
 */
@Singleton
class DownloadManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val okHttpClient: OkHttpClient,
    private val searchRepository: SearchRepository,
    private val downloadDao: DownloadDao,
    private val libraryRepository: LibraryRepository,
    private val preferencesStore: PreferencesStore,
    private val networkStatus: NetworkStatus,
    private val octaveCache: OctaveCache,
    private val lyricsRepository: LyricsRepository,
) {

    /** The download in flight right now (null when idle). */
    data class ActiveDownload(
        val videoId: String,
        val title: String,
        val bytesDownloaded: Long,
        val totalBytes: Long,
    )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val queue = ArrayDeque<Track>()
    private val queueMutex = Mutex()
    private val processing = AtomicBoolean(false)

    private val _active = MutableStateFlow<ActiveDownload?>(null)
    val active: StateFlow<ActiveDownload?> = _active.asStateFlow()

    private val _pendingCount = MutableStateFlow(0)
    val pendingCount: StateFlow<Int> = _pendingCount.asStateFlow()

    /** videoIds the user paused (copy loop stops on these). */
    private val pausedIds = Collections.synchronizedSet(mutableSetOf<String>())

    /** videoIds the user removed (copy loop stops, writes nothing). */
    private val deletedIds = Collections.synchronizedSet(mutableSetOf<String>())

    private class DownloadStopped : IOException("Download stopped")

    // ------------------------------------------------------------------
    // Public API — all fire-and-forget; the Room rows are the state.
    // ------------------------------------------------------------------

    fun enqueue(track: Track) {
        scope.launch {
            val existing = downloadDao.get(track.videoId)
            if (existing?.status == DownloadStatus.COMPLETED.name &&
                File(existing.filePath).exists()
            ) {
                return@launch // Already downloaded.
            }
            if (existing?.status == DownloadStatus.PAUSED.name) {
                // A paused download keeps its partial file — resume
                // it instead of starting a fresh row over it.
                pausedIds.remove(track.videoId)
                downloadDao.updateStatus(track.videoId, DownloadStatus.QUEUED.name)
                enqueueInternal(track)
                return@launch
            }
            val filePath = File(
                octaveCache.downloadsDir,
                DownloadFileNames.fileNameFor(track.videoId, "audio/mp4", 140),
            ).absolutePath
            downloadDao.insert(track.toDownloadEntity(filePath, 140, System.currentTimeMillis()))
            enqueueInternal(track)
        }
    }

    fun downloadAll(tracks: List<Track>) {
        scope.launch {
            for (track in tracks) {
                val existing = downloadDao.get(track.videoId)
                if (existing?.status == DownloadStatus.COMPLETED.name &&
                    File(existing.filePath).exists()
                ) {
                    continue
                }
                if (existing?.status == DownloadStatus.PAUSED.name) {
                    pausedIds.remove(track.videoId)
                    downloadDao.updateStatus(track.videoId, DownloadStatus.QUEUED.name)
                    enqueueInternal(track)
                    continue
                }
                val filePath = File(
                    octaveCache.downloadsDir,
                    DownloadFileNames.fileNameFor(track.videoId, "audio/mp4", 140),
                ).absolutePath
                downloadDao.insert(
                    track.toDownloadEntity(filePath, 140, System.currentTimeMillis()),
                )
                enqueueInternal(track)
            }
        }
    }

    fun pause(videoId: String) {
        scope.launch {
            pausedIds.add(videoId)
            queueMutex.withLock { queue.removeAll { it.videoId == videoId } }
            refreshPendingCount()
            downloadDao.updateStatus(videoId, DownloadStatus.PAUSED.name)
        }
    }

    fun resume(videoId: String) {
        scope.launch {
            val row = downloadDao.get(videoId) ?: return@launch
            if (row.status == DownloadStatus.COMPLETED.name) return@launch
            pausedIds.remove(videoId)
            downloadDao.updateStatus(videoId, DownloadStatus.QUEUED.name)
            enqueueInternal(row.toTrack())
        }
    }

    fun remove(videoId: String) {
        scope.launch {
            deletedIds.add(videoId)
            queueMutex.withLock { queue.removeAll { it.videoId == videoId } }
            refreshPendingCount()
            val row = downloadDao.get(videoId)
            downloadDao.delete(videoId)
            row?.let {
                File(it.filePath).delete()
                File(it.filePath + ".part").delete()
                // The lyrics sidecar from #165 goes with the audio.
                File(File(it.filePath).parent, File(it.filePath).nameWithoutExtension + ".lrc")
                    .delete()
            }
            deletedIds.remove(videoId)
        }
    }

    fun retry(videoId: String) {
        scope.launch {
            val row = downloadDao.get(videoId) ?: return@launch
            if (row.status == DownloadStatus.COMPLETED.name) return@launch
            pausedIds.remove(videoId)
            downloadDao.updateStatus(videoId, DownloadStatus.QUEUED.name)
            enqueueInternal(row.toTrack())
        }
    }

    fun retryAllFailed() {
        scope.launch {
            val failed = downloadDao.getByStatus(DownloadStatus.FAILED.name)
            for (row in failed) {
                pausedIds.remove(row.videoId)
                downloadDao.updateStatus(row.videoId, DownloadStatus.QUEUED.name)
                enqueueInternal(row.toTrack())
            }
            // Rows waiting for Wi-Fi are QUEUED with a reason, not
            // FAILED — revive those too, so one tap restarts the queue.
            val waiting = downloadDao.getByStatus(DownloadStatus.QUEUED.name)
                .filter { it.errorMessage == "Waiting for Wi-Fi" }
            for (row in waiting) {
                downloadDao.fail(row.videoId, DownloadStatus.QUEUED.name, null)
                enqueueInternal(row.toTrack())
            }
        }
    }

    /**
     * Clear all downloads (Echo #273, fix/privacy-backup): stop
     * every queued + in-flight download, delete every row and every
     * file (.part files too). Returns how many downloads were
     * removed. The in-flight copy loop checks [deletedIds] every
     * chunk and throws DownloadStopped before the completion insert,
     * so a stopped download can never resurrect its row — and
     * [enqueueInternal] lifts the flag again on a fresh enqueue, so
     * a cleared song can still be downloaded again later.
     */
    suspend fun clearAll(): Int = withContext(Dispatchers.IO) {
        val rows = downloadDao.getAllOnce()
        rows.forEach { deletedIds.add(it.videoId) }
        queueMutex.withLock { queue.clear() }
        refreshPendingCount()
        _active.value = null
        rows.forEach { row ->
            downloadDao.delete(row.videoId)
            File(row.filePath).delete()
            File(row.filePath + ".part").delete()
        }
        rows.size
    }

    /**
     * Auto-promote (§7.3): a track finished ≥3 times, on Wi-Fi, with
     * smart downloads on, quietly becomes a real download. Called
     * from the player when a track ends. Never runs on mobile data
     * and never re-downloads what is already there.
     */
    fun maybeAutoPromote(track: Track) {
        scope.launch {
            runCatching {
                if (!preferencesStore.smartDownloads.first()) return@launch
                if (!networkStatus.isWifi()) return@launch
                val existing = downloadDao.get(track.videoId)
                if (existing?.status == DownloadStatus.COMPLETED.name) return@launch
                if (existing?.status == DownloadStatus.QUEUED.name ||
                    existing?.status == DownloadStatus.DOWNLOADING.name
                ) {
                    return@launch
                }
                if (libraryRepository.playCount(track.videoId) < 3) return@launch
                enqueue(track)
            }
        }
    }

    /**
     * Rows left DOWNLOADING when the app died never finished — mark
     * them PAUSED so the user can resume them (the .part file is
     * still there). QUEUED rows are re-queued. Called once at app
     * start (MainViewModel init).
     */
    fun resumeInterrupted() {
        scope.launch {
            val interrupted = downloadDao.getByStatus(DownloadStatus.DOWNLOADING.name)
            for (row in interrupted) {
                downloadDao.updateStatus(row.videoId, DownloadStatus.PAUSED.name)
            }
            val queued = downloadDao.getByStatus(DownloadStatus.QUEUED.name)
            for (row in queued) {
                enqueueInternal(row.toTrack())
            }
        }
    }

    // ------------------------------------------------------------------
    // Queue
    // ------------------------------------------------------------------

    private suspend fun enqueueInternal(track: Track) {
        // A re-enqueue after a remove / clear-all means the user
        // wants the track again — lift the stop flag first, or the
        // copy loop would throw DownloadStopped on the first chunk.
        deletedIds.remove(track.videoId)
        queueMutex.withLock {
            if (queue.none { it.videoId == track.videoId } &&
                _active.value?.videoId != track.videoId
            ) {
                queue.addLast(track)
            }
        }
        refreshPendingCount()
        startDownloadService()
        ensureProcessing()
    }

    private suspend fun refreshPendingCount() {
        _pendingCount.value = queueMutex.withLock { queue.size }
    }

    private fun ensureProcessing() {
        if (processing.compareAndSet(false, true)) {
            scope.launch { processLoop() }
        }
    }

    private suspend fun processLoop() {
        try {
            while (true) {
                val track = queueMutex.withLock {
                    if (queue.isEmpty()) null else queue.removeFirst()
                } ?: break
                refreshPendingCount()
                if (!downloadOne(track)) break // Waiting for Wi-Fi — stop here.
            }
        } finally {
            processing.set(false)
            // A track enqueued while the loop was exiting restarts it.
            if (queueMutex.withLock { queue.isNotEmpty() }) ensureProcessing()
        }
    }

    private fun startDownloadService() {
        runCatching {
            val intent = Intent(context, OctaveDownloadService::class.java)
                .setAction(OctaveDownloadService.ACTION_START)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }
    }

    // ------------------------------------------------------------------
    // One download — resolve, fetch, write. Returns false when the
    // loop should stop (waiting for Wi-Fi), true otherwise.
    // ------------------------------------------------------------------

    private suspend fun downloadOne(track: Track): Boolean {
        // Wi-Fi-only / Data Saver: on mobile data, wait — don't burn it.
        val wifiOnly = preferencesStore.downloadOnWifiOnly.first()
        val dataSaver = preferencesStore.dataSaver.first()
        if ((wifiOnly || dataSaver) && !networkStatus.isWifi()) {
            downloadDao.fail(
                track.videoId,
                DownloadStatus.QUEUED.name,
                "Waiting for Wi-Fi",
            )
            return false
        }

        var attempt = 0
        while (attempt < 2) {
            attempt++
            try {
                downloadAttempt(track)
                return true
            } catch (e: DownloadStopped) {
                // Paused or removed — the status is already written
                // (or the row is gone); nothing more to do.
                return true
            } catch (e: IOException) {
                if (pausedIds.contains(track.videoId) ||
                    deletedIds.contains(track.videoId)
                ) {
                    return true
                }
                if (attempt >= 2) {
                    downloadDao.fail(
                        track.videoId,
                        DownloadStatus.FAILED.name,
                        e.message ?: "Download failed",
                    )
                    return true
                }
                // One retry, then FAILED.
            }
        }
        return true
    }

    private suspend fun downloadAttempt(track: Track) {
        // Resolve — the same two-pass resolve as playback, so the
        // download is the file playback would have streamed.
        val resolved = searchRepository.getResolvedStream(track.videoId)
            .getOrElse { throw IOException(it.message ?: "Could not load this song") }
        checkStopped(track.videoId)

        val format = resolved.format
        val finalFile = File(
            octaveCache.downloadsDir,
            DownloadFileNames.fileNameFor(
                track.videoId,
                format.mimeType,
                format.itag,
            ),
        )
        val partFile = File(finalFile.absolutePath + ".part")
        val offset = if (partFile.exists()) partFile.length() else 0L

        val requestBuilder = Request.Builder()
            .url(resolved.url)
            .header("User-Agent", resolved.userAgent)
        if (offset > 0) {
            requestBuilder.header("Range", "bytes=$offset-")
        }

        downloadDao.insert(
            track.toDownloadEntity(
                finalFile.absolutePath,
                format.itag,
                System.currentTimeMillis(),
            ).copy(status = DownloadStatus.DOWNLOADING.name),
        )

        withContext(Dispatchers.IO) {
            val response = okHttpClient.newCall(requestBuilder.build()).execute()
            response.use { resp ->
                if (!resp.isSuccessful) {
                    throw IOException("Download failed (HTTP ${resp.code})")
                }
                val body = resp.body ?: throw IOException("Empty download response")
                // 206 = the server honoured our Range; 200 = it did
                // not, so the partial file restarts from zero.
                val resumed = offset > 0 && resp.code == 206
                val startAt = if (resumed) offset else 0L
                if (!resumed) partFile.delete()
                val remaining = body.contentLength()
                val total = if (remaining >= 0) startAt + remaining else -1L

                var written = startAt
                var lastDaoWrite = 0L
                var lastProgressEmit = 0L
                _active.value = ActiveDownload(track.videoId, track.title, written, total)
                body.byteStream().use { input ->
                    FileOutputStream(partFile, resumed).use { output ->
                        val buffer = ByteArray(32 * 1024)
                        while (true) {
                            checkStopped(track.videoId)
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            written += read
                            val now = System.currentTimeMillis()
                            if (now - lastProgressEmit >= 500) {
                                lastProgressEmit = now
                                _active.value =
                                    ActiveDownload(track.videoId, track.title, written, total)
                            }
                            if (now - lastDaoWrite >= 2_000) {
                                lastDaoWrite = now
                                downloadDao.updateProgress(
                                    track.videoId,
                                    DownloadStatus.DOWNLOADING.name,
                                    written,
                                    total,
                                )
                            }
                        }
                    }
                }

                // Finished: the .part becomes the file, atomically
                // enough for our purposes (same directory, rename).
                if (!partFile.renameTo(finalFile)) {
                    throw IOException("Could not save the downloaded file")
                }
                _active.value = null
                downloadDao.insert(
                    track.toDownloadEntity(
                        finalFile.absolutePath,
                        format.itag,
                        System.currentTimeMillis(),
                    ).copy(
                        status = DownloadStatus.COMPLETED.name,
                        fileSizeBytes = finalFile.length(),
                        totalBytes = total,
                    ),
                )
                writeLyricsSidecar(track, finalFile)
                postCompletionNotification(track)
                checkCacheAlert()
            }
        }
    }

    /**
     * Download with metadata (fix/player-audio, Echo #165): when the
     * setting is on (default ON), the downloaded song gets a
     * `<name>.lrc` sidecar next to the audio file — synced lines
     * when LRCLib has them, plain text otherwise. A track with no
     * lyrics gets no sidecar (honest empty state, never a fake
     * file), and a lyrics failure never fails the download.
     */
    private suspend fun writeLyricsSidecar(track: Track, audioFile: File) {
        if (!preferencesStore.downloadWithMetadata.first()) return
        val load = runCatching { lyricsRepository.lyricsFor(track) }.getOrNull()
            ?: return
        val loaded = load as? LyricsLoadResult.Loaded ?: return
        val lrc = loaded.data.syncedLines?.takeIf { it.isNotEmpty() }
            ?.let { LrcParser.render(it) }
            ?: loaded.data.plainText?.takeIf { it.isNotBlank() }
            ?: return
        val sidecar = File(
            audioFile.parent,
            audioFile.nameWithoutExtension + ".lrc",
        )
        runCatching { sidecar.writeText(lrc) }
    }

    private fun checkStopped(videoId: String) {
        if (pausedIds.contains(videoId) || deletedIds.contains(videoId)) {
            throw DownloadStopped()
        }
    }

    private fun postCompletionNotification(track: Track) {
        if (!DownloadNotifications.canPostNotifications(context)) return
        runCatching {
            DownloadNotifications.ensureChannels(context)
            val manager =
                context.getSystemService(Context.NOTIFICATION_SERVICE)
                    as android.app.NotificationManager
            manager.notify(
                2000 + (track.videoId.hashCode() and 0xFFFF),
                DownloadNotifications.completionNotification(context, track.title),
            )
        }
    }

    private suspend fun checkCacheAlert() {
        runCatching {
            val enabled = preferencesStore.cacheAlertEnabled.first()
            val thresholdMb = preferencesStore.cacheAlertThresholdMb.first()
            val cacheBytes = octaveCache.streamCacheBytes()
            if (CacheAlerts.shouldAlert(
                    cacheBytes,
                    CacheAlerts.thresholdBytes(thresholdMb),
                    enabled,
                ) && DownloadNotifications.canPostNotifications(context)
            ) {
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
        }
    }
}
