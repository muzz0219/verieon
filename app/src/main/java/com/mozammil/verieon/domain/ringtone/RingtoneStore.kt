package com.mozammil.verieon.domain.ringtone

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Where trimmed segments live before they are installed: the app's
 * private `filesDir/ringtones/` folder. A trimmed file is kept here
 * so the user can re-set it (or set it as a different type) without
 * trimming again — and so a failed install never loses the trim.
 * The system copy in MediaStore is separate; deleting here never
 * removes the sound from the system picker.
 */
@Singleton
class RingtoneStore @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    val dir: File
        get() = File(context.filesDir, "ringtones").apply { mkdirs() }

    /** Fresh output file for a trim of [title]. Overwrites same-name. */
    fun newTrimmedFile(title: String): File =
        File(dir, RingtoneRules.trimmedFileName(title))

    /** Trimmed files saved by earlier trims, newest first. */
    fun savedTrims(): List<File> =
        dir.listFiles()?.filter { it.isFile }
            ?.sortedByDescending { it.lastModified() }
            ?: emptyList()

    fun delete(file: File): Boolean =
        runCatching { file.delete() }.getOrDefault(false)
}
