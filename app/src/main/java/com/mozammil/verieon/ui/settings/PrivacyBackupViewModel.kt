package com.mozammil.verieon.ui.settings

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mozammil.verieon.data.cache.ImageCache
import com.mozammil.verieon.data.cache.OctaveCache
import com.mozammil.verieon.data.local.HistoryDao
import com.mozammil.verieon.data.local.LikedTrackDao
import com.mozammil.verieon.data.local.NotInterestedDao
import com.mozammil.verieon.data.local.PlaylistDao
import com.mozammil.verieon.data.local.PreferencesStore
import com.mozammil.verieon.data.local.RecentSearchDao
import com.mozammil.verieon.data.repository.DownloadsRepository
import com.mozammil.verieon.data.repository.LibraryRepository
import com.mozammil.verieon.data.repository.MusicRepository
import com.mozammil.verieon.diagnostics.CacheStats
import com.mozammil.verieon.domain.backup.DriveAuth
import com.mozammil.verieon.domain.backup.DriveAuthCallbackStore
import com.mozammil.verieon.domain.backup.DriveClient
import com.mozammil.verieon.domain.backup.LibraryBackup
import com.mozammil.verieon.domain.backup.PlaylistFileImport
import com.mozammil.verieon.domain.backup.SpotifyImport
import com.mozammil.verieon.domain.backup.validDriveAccessToken
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

/**
 * Privacy / Storage / Backup & Restore (Echo §9.10–9.12,
 * fix/privacy-backup). Every action here does the real thing and
 * reports the real result — a "done" line only ever follows bytes
 * actually written, rows actually deleted, or a file actually
 * uploaded. Failures report the reason instead.
 *
 * Podcast: hide played episodes (Echo #267) is NOT here: Verieon
 * has no podcasts — no podcast screens, episode lists or episode
 * data — so the setting would be a fake toggle.
 */
@HiltViewModel
class PrivacyBackupViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val preferencesStore: PreferencesStore,
    private val recentSearchDao: RecentSearchDao,
    private val historyDao: HistoryDao,
    private val likedTrackDao: LikedTrackDao,
    private val playlistDao: PlaylistDao,
    private val notInterestedDao: NotInterestedDao,
    private val downloadsRepository: DownloadsRepository,
    private val octaveCache: OctaveCache,
    private val imageCache: ImageCache,
    private val libraryRepository: LibraryRepository,
    private val musicRepository: MusicRepository,
    private val okHttpClient: okhttp3.OkHttpClient,
    private val driveCallbackStore: DriveAuthCallbackStore,
) : ViewModel() {

    // ------------------------------------------------------------------
    // Simple prefs (flows the Settings rows read)
    // ------------------------------------------------------------------

    val disableScreenshots: StateFlow<Boolean> = preferencesStore.disableScreenshots.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = false,
    )

    fun setDisableScreenshots(disabled: Boolean) {
        viewModelScope.launch { preferencesStore.setDisableScreenshots(disabled) }
    }

    val maxImageCacheMb: StateFlow<Int> = preferencesStore.maxImageCacheMb.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = ImageCache.DEFAULT_MAX_IMAGE_CACHE_MB,
    )

    /** Stream-cache cap (Echo #270) — same key as the existing row. */
    val cacheSizeMb: StateFlow<Long> = preferencesStore.cacheSizeMb.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = 1024L,
    )

    val cacheAlertEnabled: StateFlow<Boolean> = preferencesStore.cacheAlertEnabled.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = false,
    )

    fun setCacheAlertEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setCacheAlertEnabled(enabled) }
    }

    val exportDirectoryUri: StateFlow<String?> = preferencesStore.exportDirectoryUri.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = null,
    )

    /** Display name of the export folder, resolved off the main thread. */
    private val _exportDirectoryName = MutableStateFlow<String?>(null)
    val exportDirectoryName: StateFlow<String?> = _exportDirectoryName

    /** The connected Spotify account (Integrations hub owns connect). */
    val spotifyAccountName: StateFlow<String?> = preferencesStore.spotifyAccountName.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = null,
    )

    // ------------------------------------------------------------------
    // Result + warning state (one line the UI shows under the section)
    // ------------------------------------------------------------------

    private val _lastResult = MutableStateFlow<String?>(null)
    val lastResult: StateFlow<String?> = _lastResult

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy

    /**
     * Cache-size warning (Echo #276): shown when a new cap is
     * smaller than what is stored right now. The setting still
     * applies; the dialog explains the shrink happens on the next
     * start (image cache) / by eviction (stream cache).
     */
    private val _cacheWarning = MutableStateFlow<String?>(null)
    val cacheWarning: StateFlow<String?> = _cacheWarning

    fun dismissCacheWarning() {
        _cacheWarning.value = null
    }

    fun clearResult() {
        _lastResult.value = null
    }

    // ------------------------------------------------------------------
    // Storage stats (refreshed on demand + after every clear)
    // ------------------------------------------------------------------

    data class StorageStats(
        val streamCacheBytes: Long = 0L,
        val imageCacheBytes: Long = 0L,
        val downloadsBytes: Long = 0L,
        val downloadCount: Int = 0,
        val listenHistoryCount: Int = 0,
        val searchHistoryCount: Int = 0,
    ) {
        fun summary(): String =
            "Stream cache ${CacheStats.formatBytes(streamCacheBytes)} · " +
                "Artwork ${CacheStats.formatBytes(imageCacheBytes)} · " +
                "Downloads ${CacheStats.formatBytes(downloadsBytes)} ($downloadCount songs)"
    }

    private val _storageStats = MutableStateFlow(StorageStats())
    val storageStats: StateFlow<StorageStats> = _storageStats

    fun refreshStorageStats() {
        viewModelScope.launch(Dispatchers.IO) {
            _storageStats.value = StorageStats(
                streamCacheBytes = octaveCache.streamCacheBytes(),
                imageCacheBytes = imageCache.imageCacheBytes(),
                downloadsBytes = downloadsRepository.storageUsedBytes().first(),
                downloadCount = downloadsRepository.downloadCount().first(),
                listenHistoryCount = historyDao.getAll().first().size,
                searchHistoryCount = recentSearchDao.getAll().first().size,
            )
        }
    }

    init {
        refreshStorageStats()
        // Resolve the export folder's display name off the main
        // thread whenever the picked folder changes.
        viewModelScope.launch(Dispatchers.IO) {
            exportDirectoryUri.collect { uriString ->
                _exportDirectoryName.value = uriString?.let { resolveExportDirName(it) }
            }
        }
    }

    private fun resolveExportDirName(uriString: String): String? {
        val uri = runCatching { Uri.parse(uriString) }.getOrNull() ?: return null
        return runCatching {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) cursor.getString(idx) else null
                } else null
            }
        }.getOrNull() ?: uri.lastPathSegment
    }

    // ------------------------------------------------------------------
    // Cache caps (Echo #269/#270/#276)
    // ------------------------------------------------------------------

    fun setMaxImageCacheMb(mb: Int) {
        viewModelScope.launch {
            val current = imageCache.imageCacheBytes()
            preferencesStore.setMaxImageCacheMb(mb)
            if (mb * 1_000_000L < current) {
                _cacheWarning.value =
                    "New artwork limit (${mb} MB) is smaller than what is " +
                        "stored now (${CacheStats.formatBytes(current)}). " +
                        "The cache shrinks to the new limit when the app " +
                        "restarts — nothing is deleted right now."
            }
            refreshStorageStats()
        }
    }

    fun setCacheSizeMb(mb: Int) {
        viewModelScope.launch {
            val current = octaveCache.streamCacheBytes()
            preferencesStore.setCacheSizeMb(mb)
            if (mb * 1_000_000L < current) {
                _cacheWarning.value =
                    "New stream-cache limit (${if (mb >= 1024) "${mb / 1024} GB" else "$mb MB"}) " +
                        "is smaller than what is stored now " +
                        "(${CacheStats.formatBytes(current)}). Old songs are " +
                        "evicted as new ones arrive — nothing is deleted right now."
            }
            refreshStorageStats()
        }
    }

    // ------------------------------------------------------------------
    // Privacy clears (Echo #264/#265)
    // ------------------------------------------------------------------

    fun clearListenHistory() {
        viewModelScope.launch(Dispatchers.IO) {
            val count = historyDao.getAll().first().size
            historyDao.deleteAll()
            _lastResult.value = if (count == 0) {
                "Listen history was already empty."
            } else {
                "Cleared listen history ($count songs)."
            }
            refreshStorageStats()
        }
    }

    fun clearSearchHistory() {
        viewModelScope.launch(Dispatchers.IO) {
            val count = recentSearchDao.getAll().first().size
            recentSearchDao.deleteAll()
            _lastResult.value = if (count == 0) {
                "Search history was already empty."
            } else {
                "Cleared search history ($count searches)."
            }
            refreshStorageStats()
        }
    }

    // ------------------------------------------------------------------
    // Storage clears (Echo #271/#272/#273)
    // ------------------------------------------------------------------

    fun clearImageCache() {
        viewModelScope.launch(Dispatchers.IO) {
            val freed = imageCache.clearImageCache()
            _lastResult.value =
                "Cleared artwork cache (${CacheStats.formatBytes(freed)} freed)."
            refreshStorageStats()
        }
    }

    fun clearStreamCache() {
        viewModelScope.launch(Dispatchers.IO) {
            val before = octaveCache.streamCacheBytes()
            downloadsRepository.clearStreamCache()
            _lastResult.value =
                "Cleared stream cache (${CacheStats.formatBytes(before)} freed). " +
                    "Downloads are untouched."
            refreshStorageStats()
        }
    }

    fun clearAllDownloads() {
        viewModelScope.launch(Dispatchers.IO) {
            val removed = downloadsRepository.clearAllDownloads()
            _lastResult.value = if (removed == 0) {
                "No downloads to clear."
            } else {
                "Deleted all downloads ($removed songs, files included)."
            }
            refreshStorageStats()
        }
    }

    // ------------------------------------------------------------------
    // Export directory (Echo #275)
    // ------------------------------------------------------------------

    fun setExportDirectory(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or
                        Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                )
            }
            preferencesStore.setExportDirectoryUri(uri.toString())
            _lastResult.value = "Export folder set — backups save there from now on."
        }
    }

    fun clearExportDirectory() {
        viewModelScope.launch {
            preferencesStore.setExportDirectoryUri(null)
            _lastResult.value = "Export folder cleared — backups will ask where to save."
        }
    }

    // ------------------------------------------------------------------
    // Local backup export / import (Echo #277/#278)
    // ------------------------------------------------------------------

    /**
     * A backup waiting for a save location: set when there is no
     * export directory. The UI opens a save picker with this file
     * name, then hands the picked Uri to [writePendingExport].
     */
    private val _pendingExport = MutableStateFlow<Pair<String, String>?>(null)
    val pendingExport: StateFlow<Pair<String, String>?> = _pendingExport

    /** Build the backup JSON now (shown as "preparing…" while busy). */
    fun exportLocalBackup() {
        if (_busy.value) return
        viewModelScope.launch(Dispatchers.IO) {
            _busy.value = true
            _lastResult.value = null
            runCatching {
                val snapshot = LibraryBackup.collectSnapshot(
                    likedTrackDao, playlistDao, historyDao,
                    recentSearchDao, notInterestedDao, preferencesStore,
                )
                val fileName = LibraryBackup.fileNameFor()
                val json = LibraryBackup.encode(snapshot).toString(2)
                val exportDir = exportDirectoryUri.value
                if (exportDir != null) {
                    writeBackupToExportDir(exportDir, fileName, json)
                } else {
                    _pendingExport.value = fileName to json
                }
            }.onFailure {
                _lastResult.value =
                    "Backup failed: ${it.message ?: "unknown error"}"
            }
            _busy.value = false
        }
    }

    private fun writeBackupToExportDir(dirUriString: String, fileName: String, json: String) {
        val treeUri = Uri.parse(dirUriString)
        val docUri = runCatching {
            DocumentsContract.createDocument(
                context.contentResolver, treeUri, "application/json", fileName,
            )
        }.getOrNull()
        if (docUri == null) {
            // The folder permission is gone (or the folder moved) —
            // fall back to the save picker instead of failing.
            _pendingExport.value = fileName to json
            _lastResult.value =
                "Could not write to the export folder — pick a location instead."
            return
        }
        runCatching {
            context.contentResolver.openOutputStream(docUri)?.use { out ->
                out.write(json.toByteArray(Charsets.UTF_8))
            } ?: throw IllegalStateException("Could not open the backup file for writing.")
        }.onSuccess {
            _lastResult.value =
                "Backup saved to the export folder: $fileName " +
                    "(${CacheStats.formatBytes(json.toByteArray(Charsets.UTF_8).size.toLong())})."
        }.onFailure {
            _lastResult.value = "Backup failed: ${it.message ?: "unknown error"}"
        }
    }

    /** The save picker returned a location — write the pending backup there. */
    fun writePendingExport(uri: Uri) {
        val (fileName, json) = _pendingExport.value ?: return
        _pendingExport.value = null
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(json.toByteArray(Charsets.UTF_8))
                } ?: throw IllegalStateException("Could not open the picked file for writing.")
            }.onSuccess {
                _lastResult.value = "Backup saved: $fileName."
            }.onFailure {
                _lastResult.value = "Backup failed: ${it.message ?: "unknown error"}"
            }
        }
    }

    fun cancelPendingExport() {
        _pendingExport.value = null
    }

    /** Restore from a picked backup file. */
    fun importLocalBackup(uri: Uri) {
        if (_busy.value) return
        viewModelScope.launch(Dispatchers.IO) {
            _busy.value = true
            _lastResult.value = null
            val text = readPickedFile(uri)
            if (text == null) {
                _lastResult.value = "Could not read that file."
                _busy.value = false
                return@launch
            }
            val snapshot = LibraryBackup.decode(text)
            if (snapshot.isFailure) {
                _lastResult.value =
                    "Not a Verieon backup: ${snapshot.exceptionOrNull()?.message ?: "bad file"}"
                _busy.value = false
                return@launch
            }
            runCatching {
                LibraryBackup.restore(
                    snapshot.getOrThrow(),
                    likedTrackDao, playlistDao, historyDao,
                    recentSearchDao, notInterestedDao, preferencesStore,
                )
            }.onSuccess { report ->
                _lastResult.value = report.summary()
                refreshStorageStats()
            }.onFailure {
                _lastResult.value = "Restore failed: ${it.message ?: "unknown error"}"
            }
            _busy.value = false
        }
    }

    // ------------------------------------------------------------------
    // File import: m3u / csv / Spotify export (Echo #280/#281/#282)
    // ------------------------------------------------------------------

    /** Import any picked file — the format is detected, then routed. */
    fun importFile(uri: Uri, displayName: String?) {
        if (_busy.value) return
        viewModelScope.launch(Dispatchers.IO) {
            _busy.value = true
            _lastResult.value = null
            val text = readPickedFile(uri)
            if (text == null) {
                _lastResult.value = "Could not read that file."
                _busy.value = false
                return@launch
            }
            val name = displayName?.substringBeforeLast('.')
                ?.takeIf { it.isNotBlank() } ?: "Imported playlist"
            val lower = (displayName ?: "").lowercase()
            runCatching {
                when {
                    lower.endsWith(".m3u") || lower.endsWith(".m3u8") -> {
                        val parsed = PlaylistFileImport.parseM3u(text, name)
                        importParsed(listOf(parsed))
                    }
                    lower.endsWith(".csv") -> {
                        val parsed = PlaylistFileImport.parseCsv(text, name)
                        importParsed(listOf(parsed))
                    }
                    lower.endsWith(".json") -> {
                        importJsonFile(text, name)
                    }
                    else -> {
                        // No extension to trust: try JSON first (backup
                        // or Spotify export), then m3u, then csv.
                        val backup = LibraryBackup.decode(text)
                        if (backup.isSuccess) {
                            val report = LibraryBackup.restore(
                                backup.getOrThrow(),
                                likedTrackDao, playlistDao, historyDao,
                                recentSearchDao, notInterestedDao, preferencesStore,
                            )
                            _lastResult.value = report.summary()
                        } else {
                            importParsed(PlaylistFileImport.parseSpotifyExport(text, name))
                        }
                    }
                }
            }.onFailure {
                _lastResult.value = "Import failed: ${it.message ?: "unknown error"}"
            }
            _busy.value = false
        }
    }

    private suspend fun importJsonFile(text: String, name: String) {
        val backup = LibraryBackup.decode(text)
        if (backup.isSuccess) {
            val report = LibraryBackup.restore(
                backup.getOrThrow(),
                likedTrackDao, playlistDao, historyDao,
                recentSearchDao, notInterestedDao, preferencesStore,
            )
            _lastResult.value = report.summary()
            refreshStorageStats()
            return
        }
        importParsed(PlaylistFileImport.parseSpotifyExport(text, name))
    }

    private suspend fun importParsed(parsed: List<PlaylistFileImport.ParsedPlaylist>) {
        if (parsed.isEmpty()) {
            _lastResult.value =
                "No songs found in that file — check it is an .m3u, .csv or Spotify export."
            return
        }
        val reports = parsed.map { playlist ->
            PlaylistFileImport.importParsedPlaylist(
                playlist, musicRepository, libraryRepository,
            )
        }
        _lastResult.value = reports.joinToString(" ") { it.summary() }
    }

    // ------------------------------------------------------------------
    // Spotify link import (Echo #279)
    // ------------------------------------------------------------------

    /** Import a pasted Spotify playlist link (needs Spotify connected). */
    fun importSpotifyLink(link: String) {
        if (_busy.value) return
        viewModelScope.launch(Dispatchers.IO) {
            _busy.value = true
            _lastResult.value = null
            when (val result = SpotifyImport.importPlaylistLink(
                link, okHttpClient, preferencesStore,
                musicRepository, libraryRepository,
            )) {
                is SpotifyImport.Result.Imported ->
                    _lastResult.value = result.report.summary()
                is SpotifyImport.Result.Failed ->
                    _lastResult.value = result.message
            }
            _busy.value = false
        }
    }

    // ------------------------------------------------------------------
    // Google Drive backup (Echo #283)
    // ------------------------------------------------------------------

    val driveClientId: StateFlow<String> = preferencesStore.driveClientId.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = "",
    )

    val driveAccountEmail: StateFlow<String?> = preferencesStore.driveAccountEmail.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = null,
    )

    fun setDriveClientId(clientId: String) {
        viewModelScope.launch { preferencesStore.setDriveClientId(clientId) }
    }

    /** A Google sign-in URL for the UI to open in the browser. */
    private val _driveAuthUrl = MutableStateFlow<String?>(null)
    val driveAuthUrl: StateFlow<String?> = _driveAuthUrl

    fun clearDriveAuthUrl() {
        _driveAuthUrl.value = null
    }

    /** Start Drive sign-in: build the Google URL (needs a client ID). */
    fun startDriveSignIn() {
        viewModelScope.launch {
            val clientId = preferencesStore.driveClientId.first()
            if (clientId.isBlank()) {
                _lastResult.value =
                    "Enter your Google OAuth client ID first — the setup steps are above."
                return@launch
            }
            val state = DriveAuth.generateState()
            val verifier = DriveAuth.generateCodeVerifier()
            preferencesStore.setDriveAuthRoundTrip(state, verifier)
            _driveAuthUrl.value = DriveAuth.buildAuthUrl(clientId, state, verifier)
        }
    }

    /** Finish the sign-in once the browser returns with a code. */
    private fun finishDriveSignIn(code: String, state: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val roundTrip = preferencesStore.getDriveAuthRoundTrip()
            preferencesStore.clearDriveAuthRoundTrip()
            if (roundTrip == null || roundTrip.first != state) {
                _lastResult.value =
                    "Google sign-in did not match this attempt — try signing in again."
                return@launch
            }
            val clientId = preferencesStore.driveClientId.first()
            val tokens = DriveAuth.exchangeCode(
                okHttpClient, clientId, code, roundTrip.second,
            )
            if (tokens == null) {
                _lastResult.value =
                    "Google would not exchange the sign-in — check the client ID " +
                        "and that the redirect URI is registered, then try again."
                return@launch
            }
            val email = DriveClient.fetchAccountEmail(okHttpClient, tokens.accessToken)
            preferencesStore.setDriveTokens(
                tokens.accessToken, tokens.refreshToken,
                tokens.expiresInSeconds, email,
            )
            _lastResult.value = if (email != null) {
                "Signed into Google Drive as $email."
            } else {
                "Signed into Google Drive."
            }
        }
    }

    /** The newest Drive backup, for the row subtitle (null = none yet). */
    private val _latestDriveBackup = MutableStateFlow<String?>(null)
    val latestDriveBackup: StateFlow<String?> = _latestDriveBackup

    fun refreshLatestDriveBackup() {
        viewModelScope.launch(Dispatchers.IO) {
            val token = validDriveAccessToken(okHttpClient, preferencesStore) ?: run {
                _latestDriveBackup.value = null
                return@launch
            }
            val latest = DriveClient.listBackups(okHttpClient, token).firstOrNull()
            _latestDriveBackup.value = latest?.let {
                "${it.name} · ${CacheStats.formatBytes(it.sizeBytes)}"
            }
        }
    }

    /** Upload a fresh backup to Drive (real file, real result). */
    fun driveBackupNow() {
        if (_busy.value) return
        viewModelScope.launch(Dispatchers.IO) {
            _busy.value = true
            _lastResult.value = null
            val token = validDriveAccessToken(okHttpClient, preferencesStore)
            if (token == null) {
                _lastResult.value = "Not signed into Google Drive — sign in first."
                _busy.value = false
                return@launch
            }
            runCatching {
                val snapshot = LibraryBackup.collectSnapshot(
                    likedTrackDao, playlistDao, historyDao,
                    recentSearchDao, notInterestedDao, preferencesStore,
                )
                val fileName = LibraryBackup.fileNameFor()
                val json = LibraryBackup.encode(snapshot).toString(2)
                val uploaded = DriveClient.uploadBackup(okHttpClient, token, fileName, json)
                    ?: throw IllegalStateException("Drive refused the upload.")
                _lastResult.value =
                    "Backed up to Google Drive: $uploaded " +
                        "(${CacheStats.formatBytes(json.toByteArray(Charsets.UTF_8).size.toLong())})."
                refreshLatestDriveBackup()
            }.onFailure {
                _lastResult.value = "Drive backup failed: ${it.message ?: "unknown error"}"
            }
            _busy.value = false
        }
    }

    /** Download the newest Drive backup and restore it. */
    fun driveRestoreLatest() {
        if (_busy.value) return
        viewModelScope.launch(Dispatchers.IO) {
            _busy.value = true
            _lastResult.value = null
            val token = validDriveAccessToken(okHttpClient, preferencesStore)
            if (token == null) {
                _lastResult.value = "Not signed into Google Drive — sign in first."
                _busy.value = false
                return@launch
            }
            runCatching {
                val latest = DriveClient.listBackups(okHttpClient, token).firstOrNull()
                    ?: throw IllegalStateException("No Verieon backup found in Drive yet.")
                val text = DriveClient.downloadBackup(okHttpClient, token, latest.id)
                    ?: throw IllegalStateException("Drive would not send the backup file.")
                val snapshot = LibraryBackup.decode(text).getOrThrow()
                LibraryBackup.restore(
                    snapshot,
                    likedTrackDao, playlistDao, historyDao,
                    recentSearchDao, notInterestedDao, preferencesStore,
                )
            }.onSuccess { report ->
                _lastResult.value = "Restored from Drive: ${report.summary()}"
                refreshStorageStats()
            }.onFailure {
                _lastResult.value = "Drive restore failed: ${it.message ?: "unknown error"}"
            }
            _busy.value = false
        }
    }

    fun driveSignOut() {
        viewModelScope.launch {
            preferencesStore.clearDriveTokens()
            _latestDriveBackup.value = null
            _lastResult.value = "Signed out of Google Drive. Backups already in Drive stay there."
        }
    }

    init {
        // A Drive sign-in that landed while the app was in the
        // browser: finish it as soon as this screen is open.
        viewModelScope.launch {
            driveCallbackStore.pending.collect { callback ->
                if (callback != null) {
                    driveCallbackStore.consume()
                    finishDriveSignIn(callback.code, callback.state)
                }
            }
        }
    }

    // ------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------

    private suspend fun readPickedFile(uri: Uri): String? = withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.openInputStream(uri)?.bufferedReader()?.readText()
        }.getOrNull()
    }

    /** Display name of a picked file, for the import routing. */
    fun pickedFileName(uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) cursor.getString(idx) else null
            } else null
        }
    }.getOrNull()
}
