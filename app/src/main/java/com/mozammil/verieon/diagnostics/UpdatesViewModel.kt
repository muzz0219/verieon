package com.mozammil.verieon.diagnostics

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Updates screen state (Slice F — ARCHITECTURE.md §12.1). The
 * ViewModel owns the check/download/verify/install flow; the screen
 * only renders it and watches for the download finishing.
 */
@HiltViewModel
class UpdatesViewModel @Inject constructor(
    private val appUpdater: AppUpdater,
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

    fun checkForUpdate() {
        viewModelScope.launch {
            _checking.value = true
            _installReady.value = false
            _message.value = null
            _checkResult.value = runCatching { appUpdater.checkForUpdate() }
                .getOrElse { AppUpdater.CheckResult.Failed(it.message ?: "check failed") }
            _checking.value = false
        }
    }

    fun download(update: com.mozammil.verieon.data.innertube.UpdateInfo) {
        _downloadId.value = appUpdater.downloadUpdate(update)
        _downloading.value = true
        _installReady.value = false
        _message.value = "Downloading… the notification shows progress."
    }

    /** Called when DownloadManager reports a download finished. */
    fun onDownloadComplete(completedId: Long) {
        if (completedId != _downloadId.value || _downloadId.value == -1L) return
        _downloading.value = false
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
}
