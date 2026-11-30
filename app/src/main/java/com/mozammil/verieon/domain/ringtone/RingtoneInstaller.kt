package com.mozammil.verieon.domain.ringtone

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.provider.MediaStore
import android.provider.Settings
import java.io.File

/**
 * The real Android ringtone install (own code).
 *
 * A trimmed file becomes a system sound in two steps, both real:
 * 1. Insert it into [MediaStore] under the public Ringtones /
 *    Notifications / Alarms folder (no storage permission needed
 *    on Android 10+ — the insert is scoped to the app's own row).
 * 2. [RingtoneManager.setActualDefaultRingtoneUri] makes it the
 *    default for that type — which only works when the app holds
 *    the WRITE_SETTINGS app-op ([Settings.System.canWrite]). Without
 *    it Android throws, so the UI must send the user to the system
 *    "allow modify system settings" screen first and say so plainly.
 *
 * Nothing here ever reports success it did not verify: after the
 * set call, the current default is read back and compared with the
 * inserted URI. A mismatch is a failure, not a success.
 */
object RingtoneInstaller {

    sealed interface InstallResult {
        /**
         * The sound is set — verified: the system's current default
         * for [type] is [uri], whose title is [currentDefaultTitle].
         */
        data class Set(val type: SoundType, val uri: Uri, val currentDefaultTitle: String?) :
            InstallResult

        /** The user must allow "modify system settings" first. */
        data object NeedsWriteSettingsPermission : InstallResult

        /** Not set; [message] is the honest, user-facing reason. */
        data class Failed(val message: String) : InstallResult
    }

    /** True when Android will let us change the default sound. */
    fun canWriteSettings(context: Context): Boolean =
        Settings.System.canWrite(context)

    /** Opens the system screen where the user grants that permission. */
    fun openWriteSettings(context: Context) {
        val intent = Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS).apply {
            data = Uri.parse("package:${context.packageName}")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    /**
     * Insert [trimmedFile] into MediaStore and make it the default
     * [type] sound. Returns [InstallResult.NeedsWriteSettingsPermission]
     * instead of failing silently when the permission is missing.
     */
    fun install(context: Context, trimmedFile: File, title: String, type: SoundType): InstallResult {
        if (!canWriteSettings(context)) {
            return InstallResult.NeedsWriteSettingsPermission
        }
        if (!trimmedFile.exists()) {
            return InstallResult.Failed("The trimmed file is gone — trim the song again.")
        }
        val displayName = RingtoneRules.trimmedFileName(title)
        return try {
            val values = ContentValues().apply {
                put(MediaStore.Audio.Media.TITLE, title)
                put(MediaStore.Audio.Media.DISPLAY_NAME, displayName)
                put(MediaStore.Audio.Media.MIME_TYPE, RingtoneRules.TRIMMED_MIME_TYPE)
                put(MediaStore.Audio.Media.RELATIVE_PATH, type.relativePath)
                // The three IS_* flags come from the enum's own
                // columns (literals — see SoundType): exactly one is
                // true, so the clip lands in one list only.
                put(SoundType.RINGTONE.mediaStoreColumn, type == SoundType.RINGTONE)
                put(SoundType.NOTIFICATION.mediaStoreColumn, type == SoundType.NOTIFICATION)
                put(SoundType.ALARM.mediaStoreColumn, type == SoundType.ALARM)
                put(MediaStore.Audio.Media.IS_MUSIC, false)
                put(
                    MediaStore.Audio.Media.DATE_ADDED,
                    System.currentTimeMillis() / 1_000L,
                )
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values,
            ) ?: return InstallResult.Failed(
                "Android wouldn't save the sound — check storage and try again.",
            )
            try {
                trimmedFile.inputStream().use { input ->
                    resolver.openOutputStream(uri)?.use { output ->
                        input.copyTo(output)
                    } ?: run {
                        runCatching { resolver.delete(uri, null, null) }
                        return InstallResult.Failed(
                            "Android wouldn't save the sound — check storage and try again.",
                        )
                    }
                }
            } catch (e: Exception) {
                runCatching { resolver.delete(uri, null, null) }
                return InstallResult.Failed(
                    "Couldn't copy the sound into place (${e.message ?: "unknown error"}).",
                )
            }
            try {
                RingtoneManager.setActualDefaultRingtoneUri(context, type.ringtoneManagerType, uri)
            } catch (e: SecurityException) {
                runCatching { resolver.delete(uri, null, null) }
                return InstallResult.Failed(
                    "Android refused to change the sound — allow Verieon to modify system settings and try again.",
                )
            }
            // Verify: read the current default back. Only a match
            // counts as set — anything else is an honest failure.
            val current = RingtoneManager.getActualDefaultRingtoneUri(
                context, type.ringtoneManagerType,
            )
            if (current != uri) {
                return InstallResult.Failed(
                    "Android didn't keep the new sound as default — it may have been replaced by another app.",
                )
            }
            InstallResult.Set(type, uri, currentDefaultTitle(context, type))
        } catch (e: Exception) {
            InstallResult.Failed(
                "Couldn't set the sound (${e.message ?: "unknown error"}).",
            )
        }
    }

    /** Human title of the current default sound for [type], if known. */
    fun currentDefaultTitle(context: Context, type: SoundType): String? {
        val uri = runCatching {
            RingtoneManager.getActualDefaultRingtoneUri(context, type.ringtoneManagerType)
        }.getOrNull() ?: return null
        return runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(MediaStore.Audio.Media.TITLE),
                null, null, null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        }.getOrNull()
    }
}
