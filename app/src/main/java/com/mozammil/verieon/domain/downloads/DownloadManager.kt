package com.mozammil.verieon.domain.downloads

import android.content.Context
import android.content.Intent
import android.os.Build
import com.mozammil.verieon.data.cache.DownloadFileNames
import com.mozammil.verieon.data.cache.OctaveCache
import com.mozammil.verieon.data.innertube.ResolvedStream
import com.mozammil.verieon.data.innertube.SearchRepository
import com.mozammil.verieon.data.local.DownloadDao
import com.mozammil.verieon.data.local.DownloadEntity
import com.mozammil.verieon.data.local.PreferencesStore
import com.mozammil.verieon.data.local.toDownloadEntity
import com.mozammil.verieon.data.repository.LibraryRepository
import com.mozammil.verieon.data.repository.LyricsLoadResult
import com.mozammil.verieon.data.repository.LyricsRepository
import com.mozammil.verieon.diagnostics.CrashLog
import com.mozammil.verieon.model.LrcParser
import com.mozammil.verieon.model.DownloadStatus
import com.mozammil.verieon.model.Track
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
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
import java.io.FileNotFoundException
import java.io.FileOutputStream
import java.io.IOException
import java.net.SocketTimeoutException
import java.util.Collections
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The download engine (Slice 2.3, ARCHITECTURE.md §7.3).
 *
 * - Two tracks at a time, the rest queued; each file pulls in 4
 *   parallel HTTP Range chunks when the server honours Range (v1.1,
 *   user order 2 Dec 2026 — the old single connection was ~22 KB/s
 *   on 5G). A failed download is retried once, then FAILED with the
 *   reason. Small files (< 1 MB), servers without Range, and legacy
 *   single `.part` resumes stay on the single-stream path.
 * - The URL comes from the SAME two-pass resolve as playback
 *   ([SearchRepository.getResolvedStream]) — audio-only first — so a
 *   download is exactly the file playback would have streamed.
 * - Files land in `files/downloads/<videoId>.<ext>` (extension from
 *   the container/mime). A `.part` file holds the in-progress bytes;
 *   pause/resume works with HTTP Range, so a paused download picks
 *   up where it stopped instead of starting over. Chunked downloads
 *   keep `.part.0`…`.part.3` instead (one per chunk, same resume).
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

    /** The downloads in flight right now, keyed by videoId. */
    data class ActiveDownload(
        val videoId: String,
        val title: String,
        val bytesDownloaded: Long,
        val totalBytes: Long,
        /** Live speed in bytes/sec, measured over the last emit. */
        val speedBytesPerSec: Long = 0,
    )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val queue = ArrayDeque<Track>()
    private val queueMutex = Mutex()
    /** One flag per worker (v1.1: two tracks download at once). */
    private val workerRunning = arrayOf(AtomicBoolean(false), AtomicBoolean(false))

    private val _activeDownloads =
        MutableStateFlow<Map<String, ActiveDownload>>(emptyMap())
    val activeDownloads: StateFlow<Map<String, ActiveDownload>> =
        _activeDownloads.asStateFlow()

    private val _pendingCount = MutableStateFlow(0)
    val pendingCount: StateFlow<Int> = _pendingCount.asStateFlow()

    /** videoIds the user paused (copy loop stops on these). */
    private val pausedIds = Collections.synchronizedSet(mutableSetOf<String>())

    /** videoIds the user removed (copy loop stops, writes nothing). */
    private val deletedIds = Collections.synchronizedSet(mutableSetOf<String>())

    /**
     * videoIds a worker is actively downloading right now (v1.2
     * fix, Dec 2026): the queue check in [enqueueInternal] cannot
     * see a download that a worker already dequeued but has not
     * announced via [setActive] yet (resolve + probe take seconds),
     * so a second enqueue in that window started a duplicate run
     * for the same song — both runs wrote the same `.part.N`
     * files, and the loser's concat threw ENOENT on the part the
     * winner had just deleted.
     */
    private val processingIds = Collections.synchronizedSet(mutableSetOf<String>())

    /**
     * The download HTTP client (v1.2 fix, Dec 2026): the shared
     * client with tighter timeouts, so a stalled connection fails
     * in ~20 s instead of hanging the worker. Shares the pool and
     * dispatcher with the app client (newBuilder keeps them), so
     * playback is untouched.
     */
    private val downloadClient: OkHttpClient by lazy {
        okHttpClient.newBuilder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .build()
    }

    private class DownloadStopped : IOException("Download stopped")

    init {
        // Queue revival (12 Dec 2026): when connectivity returns
        // (train tunnel, Wi-Fi back), revive QUEUED rows whose
        // in-memory queue was lost and retry FAILED rows once —
        // the queue must never sit at "Waiting in line…" forever
        // waiting for a manual tap.
        networkStatus.registerOnAvailable {
            scope.launch {
                val queued = downloadDao.getByStatus(DownloadStatus.QUEUED.name)
                for (row in queued) {
                    if (row.errorMessage == "Waiting for Wi-Fi" &&
                        !networkStatus.isWifi()
                    ) {
                        continue
                    }
                    downloadDao.fail(row.videoId, DownloadStatus.QUEUED.name, null)
                    enqueueInternal(row.toTrack())
                }
                val failed = downloadDao.getByStatus(DownloadStatus.FAILED.name)
                for (row in failed) {
                    pausedIds.remove(row.videoId)
                    downloadDao.updateStatus(row.videoId, DownloadStatus.QUEUED.name)
                    enqueueInternal(row.toTrack())
                }
            }
        }
    }

    /** Record live progress for one in-flight download. */
    private fun setActive(entry: ActiveDownload) {
        _activeDownloads.value = _activeDownloads.value + (entry.videoId to entry)
    }

    /** Drop one in-flight download (finished, paused, removed). */
    private fun clearActive(videoId: String) {
        _activeDownloads.value = _activeDownloads.value - videoId
    }

    /** Delete a finished file's part files, single + chunked. */
    private fun deletePartFiles(finalFile: File) {
        File(finalFile.absolutePath + ".part").delete()
        for (i in 0 until CHUNK_COUNT) {
            File("${finalFile.absolutePath}.part.$i").delete()
        }
    }

    companion object {
        /** Parallel Range chunks per file (v1.1). */
        const val CHUNK_COUNT = 4
        /** Files below this stay single-stream — chunks buy nothing. */
        const val CHUNK_MIN_BYTES = 1_000_000L
        /**
         * A range request that returns zero bytes, this many times
         * in a row, is a stalled connection (v1.2 fix, Dec 2026).
         */
        const val MAX_ZERO_PROGRESS_REQUESTS = 5
        /** Wall-clock silence per chunk before it is declared stalled. */
        const val STALL_WATCHDOG_MS = 60_000L
    }

    // ------------------------------------------------------------------
    // Public API — all fire-and-forget; the Room rows are the state.
    // ------------------------------------------------------------------

    fun enqueue(track: Track) {
        scope.launch {
            enqueueChecked(track, downloadDao.getAllOnce().toMutableList())
        }
    }

    fun downloadAll(tracks: List<Track>) {
        scope.launch {
            // Dedupe inside the batch first (boss order 12 Dec
            // 2026: ek song 2 baar download nahi hona chahiye),
            // then check each against existing rows by identity.
            val known = downloadDao.getAllOnce().toMutableList()
            for (track in DownloadIdentity.dedupeBatch(tracks)) {
                enqueueChecked(track, known)
            }
        }
    }

    /**
     * One enqueue with identity dedupe: same videoId OR same
     * normalized title+artist under another videoId means the
     * song is already downloaded/queued — reuse it, never fetch
     * a second copy. QUEUED/DOWNLOADING rows are re-queued (their
     * in-memory queue may have been lost with the process) without
     * resetting the row; FAILED rows restart clean.
     */
    private suspend fun enqueueChecked(
        track: Track,
        known: MutableList<DownloadEntity>,
    ) {
        val sameId = known.firstOrNull { it.videoId == track.videoId }
        if (sameId != null) {
            when {
                sameId.status == DownloadStatus.COMPLETED.name &&
                    File(sameId.filePath).exists() -> return
                sameId.status == DownloadStatus.PAUSED.name -> {
                    pausedIds.remove(track.videoId)
                    downloadDao.updateStatus(track.videoId, DownloadStatus.QUEUED.name)
                    enqueueInternal(track)
                }
                sameId.status == DownloadStatus.QUEUED.name ||
                    sameId.status == DownloadStatus.DOWNLOADING.name -> {
                    // Already queued — revive the in-memory queue
                    // entry (dedupe inside enqueueInternal makes
                    // this a no-op when a worker already has it).
                    enqueueInternal(track)
                }
                sameId.status == DownloadStatus.FAILED.name -> {
                    pausedIds.remove(track.videoId)
                    deletePartFiles(File(sameId.filePath))
                    downloadDao.updateStatus(track.videoId, DownloadStatus.QUEUED.name)
                    enqueueInternal(track)
                }
                else -> insertFresh(track, known) // COMPLETED but file gone
            }
            return
        }
        val sameSong = known.firstOrNull {
            DownloadIdentity.isSameSong(track, it.videoId, it.title, it.artist)
        }
        if (sameSong != null) {
            // Same song, different upload: reuse the existing
            // copy/queue entry. A FAILED twin is retried instead
            // of downloading this second copy.
            if (sameSong.status == DownloadStatus.FAILED.name) {
                pausedIds.remove(sameSong.videoId)
                deletePartFiles(File(sameSong.filePath))
                downloadDao.updateStatus(sameSong.videoId, DownloadStatus.QUEUED.name)
                enqueueInternal(sameSong.toTrack())
            }
            return
        }
        insertFresh(track, known)
    }

    private suspend fun insertFresh(
        track: Track,
        known: MutableList<DownloadEntity>,
    ) {
        val filePath = File(
            octaveCache.downloadsDir,
            DownloadFileNames.fileNameFor(track.videoId, "audio/mp4", 140),
        ).absolutePath
        val entity = track.toDownloadEntity(filePath, 140, System.currentTimeMillis())
        downloadDao.insert(entity)
        known.removeAll { it.videoId == track.videoId }
        known.add(entity)
        enqueueInternal(track)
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
                deletePartFiles(File(it.filePath))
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
            // Clean restart (v1.2 fix, Dec 2026): a poisoned .part
            // file (stale offset, deleted parent) wedged the last
            // attempt — drop every part file and start from byte 0.
            deletePartFiles(File(row.filePath))
            downloadDao.updateStatus(videoId, DownloadStatus.QUEUED.name)
            enqueueInternal(row.toTrack())
        }
    }

    fun retryAllFailed() {
        scope.launch {
            val failed = downloadDao.getByStatus(DownloadStatus.FAILED.name)
            for (row in failed) {
                pausedIds.remove(row.videoId)
                // Clean restart, same as [retry].
                deletePartFiles(File(row.filePath))
                downloadDao.updateStatus(row.videoId, DownloadStatus.QUEUED.name)
                enqueueInternal(row.toTrack())
            }
            // QUEUED rows (waiting for Wi-Fi, or plain QUEUED
            // whose in-memory queue was lost when the process
            // died) revive too, so one tap restarts the whole
            // queue — not only the FAILED rows.
            val waiting = downloadDao.getByStatus(DownloadStatus.QUEUED.name)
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
        _activeDownloads.value = emptyMap()
        rows.forEach { row ->
            downloadDao.delete(row.videoId)
            File(row.filePath).delete()
            deletePartFiles(File(row.filePath))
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
     * Rows left DOWNLOADING when the app died never finished —
     * re-queue them (the .part file resumes). QUEUED rows are
     * re-queued too. Called once at app start (MainViewModel init).
     */
    fun resumeInterrupted() {
        scope.launch {
            // Auto-resume (12 Dec 2026): interrupted downloads
            // re-queue themselves (the .part files resume where
            // they stopped) instead of sitting PAUSED forever
            // while the rest of the queue waits behind them.
            val interrupted = downloadDao.getByStatus(DownloadStatus.DOWNLOADING.name)
            for (row in interrupted) {
                pausedIds.remove(row.videoId)
                downloadDao.updateStatus(row.videoId, DownloadStatus.QUEUED.name)
                enqueueInternal(row.toTrack())
            }
            val queued = downloadDao.getByStatus(DownloadStatus.QUEUED.name)
            for (row in queued) {
                enqueueInternal(row.toTrack())
            }
            // Self-heal the old manual-retry pile (12 Dec 2026):
            // FAILED rows from before auto-retry re-queue
            // themselves on app start, unless the song is truly
            // unavailable.
            val failed = downloadDao.getByStatus(DownloadStatus.FAILED.name)
            for (row in failed) {
                if (DownloadRetryPolicy.isPermanent(row.errorMessage)) continue
                pausedIds.remove(row.videoId)
                downloadDao.updateStatus(row.videoId, DownloadStatus.QUEUED.name)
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
                !_activeDownloads.value.containsKey(track.videoId) &&
                !processingIds.contains(track.videoId)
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

    /** Start any worker that is not already running (v1.1: two). */
    private fun ensureProcessing() {
        workerRunning.forEach { flag ->
            if (flag.compareAndSet(false, true)) {
                scope.launch { workerLoop(flag) }
            }
        }
    }

    private suspend fun workerLoop(flag: AtomicBoolean) {
        try {
            while (true) {
                val track = queueMutex.withLock {
                    if (queue.isEmpty()) null else queue.removeFirst()
                } ?: break
                refreshPendingCount()
                processingIds.add(track.videoId)
                try {
                    if (!downloadOne(track)) break // Waiting for Wi-Fi — stop here.
                } catch (e: Exception) {
                    // A non-IO failure must not kill the worker or
                    // strand the track in DOWNLOADING forever
                    // (12 Dec 2026 queue-stall fix): mark it FAILED
                    // (retryable) and keep draining the queue.
                    if (e is kotlinx.coroutines.CancellationException) throw e
                    CrashLog.recordEvent(
                        context,
                        "download_worker_error",
                        "${track.videoId} :: ${e.message}",
                        e,
                    )
                    runCatching {
                        downloadDao.fail(
                            track.videoId,
                            DownloadStatus.FAILED.name,
                            "Download failed — retrying automatically",
                        )
                    }
                } finally {
                    processingIds.remove(track.videoId)
                }
            }
        } finally {
            flag.set(false)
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

        // Auto-retry with backoff (boss order 12 Dec 2026:
        // "Retry wla error ni hona chahiye"): up to
        // MAX_ATTEMPTS tries, each re-resolving a fresh stream
        // URL and resuming the .part files. A transient failure
        // that exhausts attempts goes back to QUEUED ("Waiting
        // for network…") and silently re-queues itself — it
        // NEVER parks in a manual-retry FAILED pile. Only a
        // truly unavailable song shows FAILED, with the reason.
        var attempt = 0
        while (attempt < DownloadRetryPolicy.MAX_ATTEMPTS) {
            attempt++
            try {
                downloadAttempt(track)
                return true
            } catch (e: DownloadStopped) {
                return true
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                if (pausedIds.contains(track.videoId) ||
                    deletedIds.contains(track.videoId)
                ) {
                    return true
                }
                if (DownloadRetryPolicy.isPermanent(e.message)) {
                    CrashLog.recordEvent(
                        context,
                        "download_unavailable",
                        "${track.videoId} :: ${e.message}",
                        e,
                    )
                    downloadDao.fail(
                        track.videoId,
                        DownloadStatus.FAILED.name,
                        "Song unavailable — it may be deleted or private",
                    )
                    return true
                }
                if (attempt >= DownloadRetryPolicy.MAX_ATTEMPTS) {
                    CrashLog.recordEvent(
                        context,
                        "download_waiting_network",
                        "${track.videoId} :: ${e.message}",
                        e,
                    )
                    downloadDao.fail(
                        track.videoId,
                        DownloadStatus.QUEUED.name,
                        "Waiting for network…",
                    )
                    // Self-heal: try again after a pause even if
                    // no network-change callback fires; the
                    // callback path usually revives it sooner.
                    scope.launch {
                        delay(DownloadRetryPolicy.REQUEUE_DELAY_MS)
                        val row = downloadDao.get(track.videoId)
                        if (row?.status == DownloadStatus.QUEUED.name &&
                            !pausedIds.contains(track.videoId) &&
                            !deletedIds.contains(track.videoId)
                        ) {
                            enqueueInternal(track)
                        }
                    }
                    return true
                }
                try {
                    delay(DownloadRetryPolicy.delayMs(attempt))
                    checkStopped(track.videoId)
                } catch (stopped: DownloadStopped) {
                    return true
                }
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
        // Belt and braces (v1.2 fix, Dec 2026): the downloads
        // getter mkdirs, but its result was never checked — create
        // the parent here, at the point of use, before any open.
        finalFile.parentFile?.mkdirs()
        val partFile = File(finalFile.absolutePath + ".part")
        val legacyBytes = if (partFile.exists()) partFile.length() else 0L

        downloadDao.insert(
            track.toDownloadEntity(
                finalFile.absolutePath,
                format.itag,
                System.currentTimeMillis(),
            ).copy(status = DownloadStatus.DOWNLOADING.name),
        )

        try {
            // Probe for Range support + the total size with one
            // byte. A legacy .part with bytes always resumes
            // single-stream, so its bytes are never stranded by
            // the chunked path.
            val total = probeTotal(resolved.url, resolved.userAgent)
            val useChunks = total != null && total >= CHUNK_MIN_BYTES && legacyBytes == 0L
            val downloadedTotal = if (useChunks) {
                downloadChunked(track, resolved, finalFile, total!!)
            } else {
                downloadSingle(track, resolved, finalFile, partFile, legacyBytes)
            }
            finishDownload(track, finalFile, format.itag, downloadedTotal)
        } catch (e: Exception) {
            // A failed/paused/removed attempt must not leave a
            // stale live entry behind (the old code kept one after
            // FAILED, so the service never stopped itself).
            clearActive(track.videoId)
            throw e
        }
    }

    /** Probe Range support + total size with a 1-byte request. Null = unknown. */
    private suspend fun probeTotal(url: String, userAgent: String): Long? =
        withContext(Dispatchers.IO) {
            runCatching {
                val request = Request.Builder()
                    .url(url)
                    .header("User-Agent", userAgent)
                    .header("Range", "bytes=0-0")
                    .build()
                downloadClient.newCall(request).execute().use { resp ->
                    if (resp.code != 206) return@runCatching null
                    val contentRange = resp.header("Content-Range") ?: return@runCatching null
                    // "bytes 0-0/<total>"
                    contentRange.substringAfterLast("/").toLongOrNull()
                }
            }.getOrNull()
        }

    /** The old single-connection path (small files, no Range, legacy resume). */
    private suspend fun downloadSingle(
        track: Track,
        resolved: ResolvedStream,
        finalFile: File,
        partFile: File,
        legacyBytes: Long,
    ): Long {
        partFile.parentFile?.mkdirs()
        var written = legacyBytes
        var total = -1L
        var stalls = 0
        var lastProgressAt = System.currentTimeMillis()
        var lastDaoWrite = 0L
        var lastProgressEmit = 0L
        var prevWritten = written
        var prevTime = System.currentTimeMillis()
        setActive(ActiveDownload(track.videoId, track.title, written, total))

        // v1.2 fix (Dec 2026): the old code made ONE request and
        // trusted the body to the end — a server that closed early
        // silently finished an incomplete file, and a stalled read
        // hung the worker. Now a short body or a read timeout
        // re-requests the remainder from `written`; zero progress
        // too many times in a row fails visibly instead of freezing
        // at a few KB forever.
        return withContext(Dispatchers.IO) {
            var finished = false
            while (!finished) {
                checkStopped(track.videoId)
                if (System.currentTimeMillis() - lastProgressAt > STALL_WATCHDOG_MS) {
                    throw IOException("Connection stalled")
                }
                val requestBuilder = Request.Builder()
                    .url(resolved.url)
                    .header("User-Agent", resolved.userAgent)
                if (written > 0) {
                    requestBuilder.header("Range", "bytes=$written-")
                }
                val before = written
                try {
                    downloadClient.newCall(requestBuilder.build()).execute().use { resp ->
                        if (!resp.isSuccessful) {
                            throw IOException("Download failed (HTTP ${resp.code})")
                        }
                        val body = resp.body ?: throw IOException("Empty download response")
                        // 206 = the server honoured our Range; 200 =
                        // it did not, so a partial file restarts
                        // from zero.
                        val resumed = written > 0 && resp.code == 206
                        if (!resumed && written > 0) {
                            partFile.delete()
                            written = 0L
                            total = -1L
                        }
                        val remaining = body.contentLength()
                        if (total < 0 && remaining >= 0) {
                            total = written + remaining
                        }
                        setActive(ActiveDownload(track.videoId, track.title, written, total))
                        body.byteStream().use { input ->
                            FileOutputStream(partFile, resumed).use { output ->
                                val buffer = ByteArray(32 * 1024)
                                while (true) {
                                    checkStopped(track.videoId)
                                    val read = input.read(buffer)
                                    if (read == -1) break
                                    output.write(buffer, 0, read)
                                    written += read
                                    lastProgressAt = System.currentTimeMillis()
                                    val now = lastProgressAt
                                    if (now - lastProgressEmit >= 500) {
                                        lastProgressEmit = now
                                        val speed = if (now > prevTime) {
                                            (written - prevWritten) * 1000 / (now - prevTime)
                                        } else {
                                            0L
                                        }
                                        prevWritten = written
                                        prevTime = now
                                        setActive(
                                            ActiveDownload(
                                                track.videoId,
                                                track.title,
                                                written,
                                                total,
                                                speed,
                                            ),
                                        )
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
                        // A body that ended is the whole body when
                        // the server never gave a total; with a
                        // known total, only `written >= total` ends it.
                        if (total < 0 || written >= total) finished = true
                    }
                } catch (e: DownloadStopped) {
                    throw e
                } catch (e: SocketTimeoutException) {
                    // A read stalled mid-body — the loop
                    // re-requests the remainder from `written`.
                }
                if (!finished) {
                    if (written == before) {
                        stalls++
                        if (stalls >= MAX_ZERO_PROGRESS_REQUESTS) {
                            throw IOException("Connection stalled")
                        }
                    } else {
                        stalls = 0
                    }
                }
            }

            if (total >= 0 && written < total) throw IOException("Download incomplete")

            // Finished: the .part becomes the file, atomically
            // enough for our purposes (same directory, rename).
            if (!partFile.renameTo(finalFile)) {
                throw IOException("Could not save the downloaded file")
            }
            if (total >= 0) total else written
        }
    }

    /**
     * 4 parallel Range chunks (v1.1). Each chunk keeps its own
     * `.part.N` file, so a retry resumes every chunk where it
     * stopped. A chunk failure fails the whole attempt — the
     * existing one-retry in [downloadOne] re-resolves and the
     * surviving parts make the retry cheap.
     */
    private suspend fun downloadChunked(
        track: Track,
        resolved: ResolvedStream,
        finalFile: File,
        total: Long,
    ): Long = withContext(Dispatchers.IO) {
        val chunkSize = (total + CHUNK_COUNT - 1) / CHUNK_COUNT
        val partFiles = (0 until CHUNK_COUNT).map { File("${finalFile.absolutePath}.part.$it") }
        val written = AtomicLong(0L)
        partFiles.forEach { if (it.exists()) written.addAndGet(it.length()) }
        val lastProgressEmit = AtomicLong(0L)
        val lastDaoWrite = AtomicLong(0L)
        val prevWritten = AtomicLong(written.get())
        val prevTime = AtomicLong(System.currentTimeMillis())
        setActive(ActiveDownload(track.videoId, track.title, written.get(), total))

        fun emitProgress(nowWritten: Long) {
            val now = System.currentTimeMillis()
            if (now - lastProgressEmit.get() >= 500) {
                lastProgressEmit.set(now)
                val prevT = prevTime.getAndSet(now)
                val prevW = prevWritten.getAndSet(nowWritten)
                val speed = if (now > prevT) (nowWritten - prevW) * 1000 / (now - prevT) else 0L
                setActive(
                    ActiveDownload(track.videoId, track.title, nowWritten, total, speed),
                )
            }
            if (now - lastDaoWrite.get() >= 2_000) {
                lastDaoWrite.set(now)
                scope.launch {
                    downloadDao.updateProgress(
                        track.videoId,
                        DownloadStatus.DOWNLOADING.name,
                        nowWritten,
                        total,
                    )
                }
            }
        }

        coroutineScope {
            (0 until CHUNK_COUNT).map { index ->
                async {
                    val start = index * chunkSize
                    val end = minOf(start + chunkSize - 1, total - 1)
                    val chunkLen = end - start + 1
                    val partFile = partFiles[index]
                    var done = if (partFile.exists()) partFile.length() else 0L
                    if (done > chunkLen) {
                        // Stale over-long part — restart this chunk.
                        partFile.delete()
                        done = 0L
                    }
                    partFile.parentFile?.mkdirs()
                    // v1.2 fix (Dec 2026): the old loop re-requested
                    // forever when the server kept answering 206
                    // with an empty body — each request finished
                    // instantly, so no read timeout ever fired and
                    // the download sat at a few KB forever. Now a
                    // range request that moves zero bytes counts as
                    // a stall; five in a row (or 60 s with no
                    // progress at all) fails the chunk, the attempt
                    // re-resolves a fresh URL once, then the
                    // download FAILS visibly with a retryable error.
                    var stalls = 0
                    var lastProgressAt = System.currentTimeMillis()
                    var rangeResetDone = false
                    while (done < chunkLen) {
                        checkStopped(track.videoId)
                        if (System.currentTimeMillis() - lastProgressAt > STALL_WATCHDOG_MS) {
                            throw IOException("Connection stalled")
                        }
                        val before = done
                        try {
                            val request = Request.Builder()
                                .url(resolved.url)
                                .header("User-Agent", resolved.userAgent)
                                .header("Range", "bytes=${start + done}-$end")
                                .build()
                            val response = downloadClient.newCall(request).execute()
                            response.use { resp ->
                                if (resp.code == 416 && !rangeResetDone) {
                                    // Our offset is past the server's
                                    // EOF (stale part from an older
                                    // total) — restart this chunk
                                    // once from byte 0.
                                    rangeResetDone = true
                                    partFile.delete()
                                    done = 0L
                                    return@use
                                }
                                if (resp.code != 206) {
                                    throw IOException("Range not honoured (HTTP ${resp.code})")
                                }
                                val body = resp.body ?: throw IOException("Empty download response")
                                body.byteStream().use { input ->
                                    FileOutputStream(partFile, true).use { output ->
                                        val buffer = ByteArray(32 * 1024)
                                        while (true) {
                                            checkStopped(track.videoId)
                                            val read = input.read(buffer)
                                            if (read == -1) break
                                            output.write(buffer, 0, read)
                                            done += read
                                            lastProgressAt = System.currentTimeMillis()
                                            emitProgress(written.addAndGet(read.toLong()))
                                        }
                                    }
                                }
                            }
                        } catch (e: DownloadStopped) {
                            throw e
                        } catch (e: SocketTimeoutException) {
                            // A read stalled mid-chunk — the loop
                            // re-requests the remainder from `done`.
                        }
                        if (done == before) {
                            stalls++
                            if (stalls >= MAX_ZERO_PROGRESS_REQUESTS) {
                                throw IOException("Connection stalled")
                            }
                        } else {
                            stalls = 0
                        }
                    }
                }
            }.awaitAll()
        }

        // Concatenate the chunks in order into the final file.
        finalFile.parentFile?.mkdirs()
        FileOutputStream(finalFile, false).use { out ->
            partFiles.forEach { part ->
                // A missing part here used to leak the raw ENOENT
                // path into the UI — fail with a plain reason
                // instead (the friendly text is applied by the
                // caller; the raw detail goes to Diagnostics).
                if (!part.exists()) throw IOException("Download incomplete")
                part.inputStream().use { it.copyTo(out) }
                part.delete()
            }
        }
        if (finalFile.length() != total) throw IOException("Download incomplete")
        total
    }

    /** Shared finish: row → COMPLETED, lyrics sidecar, alerts. */
    private suspend fun finishDownload(
        track: Track,
        finalFile: File,
        itag: Int,
        total: Long,
    ) {
        clearActive(track.videoId)
        downloadDao.insert(
            track.toDownloadEntity(
                finalFile.absolutePath,
                itag,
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

    /** The one line the Downloads list shows for a failed download
     * (v1.2 fix, Dec 2026). Never a file path, never a raw
     * exception — those live in Diagnostics only. */
    private fun friendlyDownloadError(e: Exception): String {
        val raw = e.message.orEmpty()
        return when {
            e is FileNotFoundException || raw.contains("ENOENT") ->
                "Couldn't save the file — retrying automatically"
            e is SocketTimeoutException || raw.contains("stalled", ignoreCase = true) ->
                "Connection stalled — retrying automatically"
            raw.contains("incomplete", ignoreCase = true) ->
                "Download stopped early — retrying automatically"
            else -> "Download failed — retrying automatically"
        }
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
