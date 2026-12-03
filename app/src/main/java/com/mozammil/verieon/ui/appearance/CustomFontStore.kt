package com.mozammil.verieon.ui.appearance

import android.content.Context
import android.graphics.Typeface
import android.net.Uri
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import java.io.File

/**
 * Custom app font (Echo §9.5.2 #44, Dec 2026) — own code.
 *
 * The user picks a TTF/OTF file (Settings → Appearance → Font →
 * Import custom font). The file is copied into internal storage
 * (`filesDir/custom_font.ttf` — private to the app, never shared)
 * and validated by parsing it with [Typeface]: a file that is not
 * a real font is rejected, so a bad pick can never break rendering.
 * The stored [FontFamily] is rebuilt from the file on every app
 * start; a missing/unreadable file falls back to the Verieon font
 * (see [loadFontFamily]) — deleting the file never leaves the app
 * fontless.
 */
object CustomFontStore {

    const val FILE_NAME = "custom_font.ttf"

    private val VALID_EXTENSIONS = setOf("ttf", "otf")

    fun fontFile(context: Context): File = File(context.filesDir, FILE_NAME)

    /**
     * Copy [uri] into internal storage and validate it. Returns the
     * display name on success, or null when the file is not a usable
     * font (wrong extension, unreadable, or Typeface cannot parse
     * it). A failed import leaves any previously stored font in
     * place — it never deletes the working font.
     */
    fun importFont(context: Context, uri: Uri, displayName: String?): String? {
        val name = displayName?.takeIf { it.isNotBlank() } ?: "custom_font.ttf"
        val ext = name.substringAfterLast('.', "").lowercase()
        if (ext !in VALID_EXTENSIONS) return null
        val target = fontFile(context)
        val temp = File(context.filesDir, "custom_font.tmp")
        return try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                temp.outputStream().use { output -> input.copyTo(output) }
            } ?: return null
            // Validate before promoting: Typeface.createFromFile
            // returns null (or throws) for a non-font file.
            val parsed = try {
                Typeface.createFromFile(temp)
            } catch (_: RuntimeException) {
                null
            } ?: run {
                temp.delete()
                return null
            }
            parsed.toString() // touch the parsed face; the value is unused
            if (!temp.renameTo(target)) {
                temp.copyTo(target, overwrite = true)
                temp.delete()
            }
            name
        } catch (_: Exception) {
            temp.delete()
            null
        }
    }

    /** The imported font as a Compose [FontFamily], or null when absent/unreadable. */
    fun loadFontFamily(context: Context): FontFamily? {
        val file = fontFile(context)
        if (!file.isFile || file.length() == 0L) return null
        return try {
            // Validate with the platform parser first — a corrupt
            // file must fall back, never crash composition.
            Typeface.createFromFile(file) ?: return null
            FontFamily(Font(file))
        } catch (_: Exception) {
            null
        }
    }

    /** Delete the imported font (Settings → Remove custom font). */
    fun removeFont(context: Context) {
        runCatching { fontFile(context).delete() }
    }
}
