package com.mozammil.verieon.diagnostics

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import androidx.core.content.FileProvider
import com.mozammil.verieon.BuildConfig
import com.mozammil.verieon.data.backend.VerieonBackend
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
 * The version check reads `/v1/config` from the Verieon backend
 * (integrations, 30 Nov 2026): `latestVersionCode`,
 * `minSupportedVersionCode` and `updateUrl` are set in the admin
 * panel and apply instantly — no app update needed to publish one.
 * A version below `minSupportedVersionCode` is told plainly that
 * it is no longer supported. If an update exists but its download
 * URL is empty, the screen says the link is not published yet
 * instead of offering a broken download.
 *
 * Honest limits (stated on screen, not hidden):
 * - The downloaded APK is installed ONLY when its signers match
 *   the installed app's (T26) — a file signed with any other key
 *   is refused in plain words.
 * - Install needs the user to allow "Install unknown apps" for
 *   Verieon once (Android requirement); the prompt explains it.
 */
@Singleton
class AppUpdater @Inject constructor(
    @ApplicationContext private val context: Context,
    private val verieonBackend: VerieonBackend,
) {
    companion object {
        const val APK_FILE_NAME = "octave-update.apk"

        /**
         * A user may skip two updates, but three versions behind
         * (e.g. on v1 while v4 is out) the app blocks until they
         * update (user order 2 Dec 2026). Pure — unit-tested.
         */
        const val FORCED_UPDATE_GAP = 3

        /**
         * Forcing starts only from v1.5 (user order 2 Dec 2026):
         * before that, even a 3-behind user only gets the popup.
         * The gate reads the latest version NAME (e.g. "v1.5"),
         * not the code, so a hotfix code bump can't shift it.
         */
        const val FORCED_UPDATE_MIN_MAJOR = 1
        const val FORCED_UPDATE_MIN_MINOR = 5

        /**
         * True when the installed build is 3+ releases behind AND
         * the latest release is v1.5 or newer. Pure — unit-tested.
         */
        fun isForcedUpdate(currentVersionCode: Int, latest: UpdateInfo): Boolean {
            if (latest.versionCode - currentVersionCode < FORCED_UPDATE_GAP) return false
            return isAtLeastVersion(
                latest.versionName,
                FORCED_UPDATE_MIN_MAJOR,
                FORCED_UPDATE_MIN_MINOR,
            )
        }

        /**
         * "v1.5" / "1.5" → (1, 5). Anything unparseable (a bare
         * "v12", blank) → false: fail open, never block the app
         * on a label we can't read.
         */
        fun isAtLeastVersion(versionName: String, major: Int, minor: Int): Boolean {
            val clean = versionName.trim().removePrefix("v").removePrefix("V")
            val parts = clean.split(".")
            if (parts.size < 2) return false
            val gotMajor = parts[0].toIntOrNull() ?: return false
            val gotMinor = parts[1].toIntOrNull() ?: return false
            return gotMajor > major || (gotMajor == major && gotMinor >= minor)
        }

        /**
         * Pure version comparison — unit-tested on the JVM. An
         * update is available only when the remote versionCode is
         * strictly newer than the installed one.
         */
        fun isUpdateAvailable(currentVersionCode: Int, latest: UpdateInfo): Boolean =
            latest.versionCode > currentVersionCode

        /**
         * Pure changelog split — unit-tested on the JVM. The admin
         * panel stores the changelog as one string, one line per
         * change; blank lines and surrounding space are dropped.
         */
        fun parseChangelog(raw: String): List<String> =
            raw.lineSequence()
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .toList()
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

    /** Refresh the backend config and compare versions. */
    suspend fun checkForUpdate(): CheckResult {
        val config = runCatching { verieonBackend.getConfig() }.getOrNull()
            ?: return CheckResult.Failed(
                "Couldn't reach the Verieon server. " +
                    "Check your connection and try again.",
            )
        val settings = config.settings
        if (settings.latestVersionCode <= 0) return CheckResult.NoUpdateInfo
        val notes = if (BuildConfig.VERSION_CODE < settings.minSupportedVersionCode) {
            "This version is no longer supported — update to keep listening."
        } else {
            ""
        }
        val latest = UpdateInfo(
            versionCode = settings.latestVersionCode,
            versionName = settings.updateVersionLabel.ifBlank { "v${settings.latestVersionCode}" },
            apkUrl = settings.updateUrl,
            notes = notes,
            versionLabel = settings.updateVersionLabel,
            changelog = parseChangelog(settings.updateChangelog),
        )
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

    /** Size of the downloaded update file, 0 when there is none. */
    fun downloadedUpdateSizeBytes(): Long {
        val file = downloadedFile()
        return if (file.exists()) file.length() else 0L
    }

    /**
     * Clear downloaded updates (Echo §9.13 #288): delete the
     * downloaded APK, if any. Returns the bytes freed (0 when
     * there was nothing to delete).
     */
    fun clearDownloadedUpdates(): Long {
        val file = downloadedFile()
        if (!file.exists()) return 0L
        val size = file.length()
        return if (file.delete()) size else 0L
    }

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

    /** Live download state for the popup progress bar. */
    data class DownloadState(val status: Int, val percent: Int)

    fun downloadState(downloadId: Long): DownloadState? {
        if (downloadId == -1L) return null
        val manager = context.getSystemService(DownloadManager::class.java)
        val cursor = manager.query(DownloadManager.Query().setFilterById(downloadId))
        cursor?.use {
            if (it.moveToFirst()) {
                val status =
                    it.getInt(it.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
                val done = it.getLong(
                    it.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR),
                )
                val total = it.getLong(
                    it.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES),
                )
                val percent = if (total > 0) {
                    ((done * 100) / total).toInt().coerceIn(0, 100)
                } else {
                    0
                }
                return DownloadState(status, percent)
            }
        }
        return null
    }

    /** True when DownloadManager reports this id finished OK. */
    fun isDownloadComplete(downloadId: Long): Boolean {
        if (downloadId == -1L) return false
        val manager = context.getSystemService(DownloadManager::class.java)
        val cursor = manager.query(DownloadManager.Query().setFilterById(downloadId))
        cursor?.use {
            if (it.moveToFirst()) {
                val status =
                    it.getInt(it.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
                return status == DownloadManager.STATUS_SUCCESSFUL
            }
        }
        return false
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
