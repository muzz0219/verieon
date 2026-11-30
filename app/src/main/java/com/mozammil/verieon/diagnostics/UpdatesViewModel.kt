package com.mozammil.verieon.diagnostics

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mozammil.verieon.data.innertube.UpdateInfo
import com.mozammil.verieon.data.local.PreferencesStore
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Updates screen state (Slice F — ARCHITECTURE.md §12.1). The
 * ViewModel owns the check/download/verify/install flow; the screen
 * only renders it and watches for the download finishing.
 *
 * Update / About (Echo §9.13): also owns the auto update check
 * toggle (#291), the persisted last-check outcome behind the
 * Settings badge (#287), and clearing downloaded updates (#288).
 * Every manual check writes the same persisted outcome the
 * scheduled check writes, so the badge never disagrees with the
 * last check, manual or automatic.
 */
@HiltViewModel
class UpdatesViewModel @Inject constructor(
    private val appUpdater: AppUpdater,
    private val preferencesStore: PreferencesStore,
    private val autoUpdateCheckScheduler: AutoUpdateCheckScheduler,
) : ViewModel() {

    private val _checkResult = MutableStateFlow<AppUpdater.CheckResult?>(null)
    val checkResult: StateFlow<AppUpdater.CheckResult?> = _checkResult

    private val _checking = MutableStateFlow(false)
    val checking: StateFlow<Boolean> = _checking

    private val _downloading = MutableStateFlow(false)
    val downloading: StateFlow<Boolean> = _downloading

    private val _downloadId = MutableStateFlow(-1L)
    val downloadId: StateFlow<Long> = _downloadId

    private val _installReady = MutableStateFlow(false)
    val installReady: StateFlow<Boolean> = _installReady

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message

    /** Auto update check toggle (#291), default ON. */
    val autoUpdateCheck: StateFlow<Boolean> = preferencesStore.autoUpdateCheck.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = true,
    )

    /** Persisted badge state (#287): a newer build was found. */
    val updateAvailable: StateFlow<Boolean> = preferencesStore.updateAvailable.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = false,
    )

    val updateAvailableVersion: StateFlow<String> =
        preferencesStore.updateAvailableVersion.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = "",
        )

    val updateLastCheckedAt: StateFlow<Long?> =
        preferencesStore.updateLastCheckedAt.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = null,
        )

    private val _downloadedUpdateBytes = MutableStateFlow(0L)
    val downloadedUpdateBytes: StateFlow<Long> = _downloadedUpdateBytes

    init {
        refreshDownloadedSize()
    }

    fun checkForUpdate() {
        viewModelScope.launch {
            _checking.value = true
            _installReady.value = false
            _message.value = null
            _checkResult.value = runCatching { appUpdater.checkForUpdate() }
                .getOrElse { AppUpdater.CheckResult.Failed(it.message ?: "check failed") }
            // Persist the outcome — the same record the scheduled
            // check writes, so the Settings badge follows manual
            // checks too.
            when (val result = _checkResult.value) {
                is AppUpdater.CheckResult.Available -> {
                    preferencesStore.setUpdateCheckResult(true, result.update.versionName)
                }
                is AppUpdater.CheckResult.UpToDate -> {
                    preferencesStore.setUpdateCheckResult(false, "")
                }
                else -> {
                    val wasAvailable = preferencesStore.updateAvailable.first()
                    val version = preferencesStore.updateAvailableVersion.first()
                    preferencesStore.setUpdateCheckResult(wasAvailable, version)
                }
            }
            _checking.value = false
        }
    }

    /** Turn the daily scheduled check on/off (#291). */
    fun setAutoUpdateCheck(enabled: Boolean) {
        viewModelScope.launch {
            preferencesStore.setAutoUpdateCheck(enabled)
            if (enabled) {
                autoUpdateCheckScheduler.schedule()
                autoUpdateCheckScheduler.runCheckIfDue()
            } else {
                autoUpdateCheckScheduler.cancel()
                preferencesStore.setUpdateCheckResult(false, "")
            }
        }
    }

    fun download(update: UpdateInfo) {
        _downloadId.value = appUpdater.downloadUpdate(update)
        _downloading.value = true
        _installReady.value = false
        _message.value = "Downloading… the notification shows progress."
    }

    /** Called when DownloadManager reports a download finished. */
    fun onDownloadComplete(completedId: Long) {
        if (completedId != _downloadId.value || _downloadId.value == -1L) return
        _downloading.value = false
        refreshDownloadedSize()
        if (appUpdater.downloadedApkIsTrusted()) {
            _installReady.value = true
            _message.value = "Download ready — signed with the Verieon key. " +
                "Tap Install to update (your library is kept)."
            appUpdater.promptInstall()
        } else {
            _installReady.value = false
            _message.value = "Install refused — the downloaded file was NOT " +
                "signed with the Verieon key. It may be a bad build; " +
                "delete it and check again later."
        }
    }

    fun installNow() {
        if (appUpdater.downloadedApkIsTrusted()) {
            appUpdater.promptInstall()
        } else {
            _message.value = "Install refused — the downloaded file was NOT " +
                "signed with the Verieon key."
        }
    }

    fun refreshDownloadedSize() {
        _downloadedUpdateBytes.value = appUpdater.downloadedUpdateSizeBytes()
    }

    /** Clear downloaded updates (#288): delete the APK, report what was freed. */
    fun clearDownloadedUpdates() {
        viewModelScope.launch {
            val freed = appUpdater.clearDownloadedUpdates()
            _downloadedUpdateBytes.value = 0L
            _message.value = if (freed > 0) {
                "Deleted the downloaded update (${formatSize(freed)} freed)."
            } else {
                "No downloaded update to delete."
            }
        }
    }

    companion object {
        fun formatSize(bytes: Long): String = when {
            bytes >= 1_000_000 -> "%.1f MB".format(bytes / 1_000_000.0)
            bytes >= 1_000 -> "%.0f KB".format(bytes / 1_000.0)
            else -> "$bytes B"
        }
    }
}
