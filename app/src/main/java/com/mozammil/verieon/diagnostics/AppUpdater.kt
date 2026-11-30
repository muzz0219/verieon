package com.mozammil.verieon.diagnostics

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import androidx.core.content.FileProvider
import com.mozammil.verieon.BuildConfig
import com.mozammil.verieon.data.innertube.RemoteClientConfig
import com.mozammil.verieon.data.innertube.UpdateInfo
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * In-app updater (Slice F, user's order 29 Nov ~20:38 — ARCHITECTURE.md
 * §12.1). Versioned GitHub releases, in-app version check,
 * DownloadManager download, install intent. Works with the Slice F
 * fixed signing key: updates install over the old app, data kept.
 * The checkpoint build after 2.3 is the first build carrying it.
 *
 * Honest limits (stated on screen, not hidden):
 * - The repo is PRIVATE, so the GitHub Releases API needs auth.
 *   The version check therefore reads the `update` object inside
 *   the public remote client-config document (§6.1.1) — the same
 *   signed document as `clients.json`. Until that host exists,
 *   the check reports "no update info yet" instead of pretending.
 * - The downloaded APK is installed ONLY when its signers match
 *   the installed app's (T26) — a file signed with any other key
 *   is refused in plain words.
 * - Install needs the user to allow "Install unknown apps" for
 *   Verieon once (Android requirement); the prompt explains it.
 */
@Singleton
class AppUpdater @Inject constructor(
    @ApplicationContext private val context: Context,
    private val remoteClientConfig: RemoteClientConfig,
) {
    companion object {
        const val APK_FILE_NAME = "octave-update.apk"

        /**
         * Pure version comparison — unit-tested on the JVM. An
         * update is available only when the remote versionCode is
         * strictly newer than the installed one.
         */
        fun isUpdateAvailable(currentVersionCode: Int, latest: UpdateInfo): Boolean =
            latest.versionCode > currentVersionCode
    }

    sealed class CheckResult {
        /** The remote config has an update newer than this build. */
        data class Available(val update: UpdateInfo) : CheckResult()
        /** Checked, and this build is current (or newer). */
        data class UpToDate(val latest: UpdateInfo?) : CheckResult()
        /** No update info exists yet (remote host not set up). */
        object NoUpdateInfo : CheckResult()
        /** The check itself failed (network, bad signature…). */
        data class Failed(val reason: String) : CheckResult()
    }

    /** Refresh the remote config and compare versions. */
    suspend fun checkForUpdate(): CheckResult {
        val refresh = runCatching { remoteClientConfig.refreshNow() }.getOrNull()
        if (refresh is RemoteClientConfig.RefreshResult.Failed) {
            return CheckResult.Failed(refresh.reason)
        }
        val latest = remoteClientConfig.currentUpdate()
            ?: return CheckResult.NoUpdateInfo
        return if (isUpdateAvailable(BuildConfig.VERSION_CODE, latest)) {
            CheckResult.Available(latest)
        } else {
            CheckResult.UpToDate(latest)
        }
    }

    fun downloadedFile(): File =
        File(
            context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS),
            APK_FILE_NAME,
        )

    /**
     * Queue the APK download. Returns the DownloadManager id so the
     * UI can watch for completion. Any stale file is removed first.
     */
    fun downloadUpdate(update: UpdateInfo): Long {
        downloadedFile().delete()
        val request = DownloadManager.Request(Uri.parse(update.apkUrl))
            .setTitle("Verieon ${update.versionName}")
            .setDescription("Downloading Verieon update")
            .setMimeType("application/vnd.android.package-archive")
            .setNotificationVisibility(
                DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED,
            )
            .setDestinationInExternalFilesDir(
                context,
                Environment.DIRECTORY_DOWNLOADS,
                APK_FILE_NAME,
            )
        val manager = context.getSystemService(DownloadManager::class.java)
        return manager.enqueue(request)
    }

    /** True when the downloaded APK is signed with the Slice F key. */
    fun downloadedApkIsTrusted(): Boolean {
        val file = downloadedFile()
        if (!file.exists() || file.length() == 0L) return false
        return SigningInfo.apkMatchesInstalled(context, file.absolutePath)
    }

    /** Open the system install prompt for the downloaded APK. */
    fun promptInstall() {
        val file = downloadedFile()
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file,
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }
}
