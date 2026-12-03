package com.mozammil.verieon.diagnostics

import android.content.Context
import android.os.Build
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Local crash log (Slice F, ARCHITECTURE.md §6.1.1). An
 * [Thread.UncaughtExceptionHandler] writes the stack trace to an
 * app-private file; the Diagnostics screen shows it and can share
 * it as text. No crash SDK, no network, nothing uploaded (Rule 0.1).
 *
 * The handler always chains to the previous handler, so the app
 * still crashes normally — the log is a record, not a swallow.
 * Writing is wrapped so a failure in the handler can never mask
 * the real crash.
 */
object CrashLog {
    const val FILE_NAME = "crash-log.txt"
    private const val MAX_BYTES = 128 * 1024
    private const val SEPARATOR = "\n--- crash ---\n"
    private const val EVENT_SEPARATOR = "\n--- playback event ---\n"

    /**
     * Hotfix 2.2 — record a NON-fatal playback failure (resolve
     * failed, player error, a listener guard catching something) in
     * the same Diagnostics log, with the track + stream detail the
     * UI never shows. A real crash still goes through the uncaught
     * handler above; this is the record for the failures that used
     * to be silent — the next phone test can share the log from
     * Diagnostics and the failing itag / error code is in it.
     * Never throws; a logging failure must not break playback.
     */
    fun recordEvent(context: Context, tag: String, detail: String, throwable: Throwable? = null) {
        runCatching {
            writeCrashReport(
                file(context.applicationContext),
                formatEventReport(tag, detail, throwable, System.currentTimeMillis()),
                EVENT_SEPARATOR,
            )
        }
    }

    /** Pure formatting for [recordEvent] — unit-tested on the JVM. */
    fun formatEventReport(
        tag: String,
        detail: String,
        throwable: Throwable?,
        timestampMs: Long,
    ): String {
        val date = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date(timestampMs))
        return buildString {
            append("Playback event — $date [$tag]\n")
            append(detail)
            append("\n")
            if (throwable != null) {
                val writer = StringWriter()
                throwable.printStackTrace(PrintWriter(writer))
                append(writer.toString().lineSequence().take(30).joinToString("\n"))
                append("\n")
            }
        }
    }

    @Volatile
    private var installed = false

    /** Install once (called from OctaveApp.onCreate). */
    fun install(context: Context) {
        if (installed) return
        installed = true
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        val appContext = context.applicationContext
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching {
                writeCrashReport(
                    file(appContext),
                    formatCrashReport(
                        threadName = thread.name,
                        throwable = throwable,
                        appVersion = appVersion(appContext),
                        timestampMs = System.currentTimeMillis(),
                    ),
                )
            }
            previous?.uncaughtException(thread, throwable)
        }
    }

    fun file(context: Context): File = File(context.filesDir, FILE_NAME)

    /** App version label used in the report ("1.0 (1)"). */
    fun appVersion(context: Context): String =
        runCatching {
            val info = context.packageManager.getPackageInfo(context.packageName, 0)
            "${info.versionName} (${info.versionCode})"
        }.getOrDefault("unknown")

    /** Pure formatting — unit-tested on the JVM. */
    fun formatCrashReport(
        threadName: String,
        throwable: Throwable,
        appVersion: String,
        timestampMs: Long,
    ): String {
        val date = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date(timestampMs))
        val writer = StringWriter()
        throwable.printStackTrace(PrintWriter(writer))
        return buildString {
            append("Verieon crash — $date\n")
            append("App version: $appVersion\n")
            append("Device: ${Build.MANUFACTURER} ${Build.MODEL} (SDK ${Build.VERSION.SDK_INT})\n")
            append("Thread: $threadName\n")
            append(writer.toString())
        }
    }

    /** Append a report, keeping the file capped (newest last). */
    fun writeCrashReport(file: File, report: String, separator: String = SEPARATOR) {
        file.parentFile?.mkdirs()
        val existing = if (file.exists()) file.readText() else ""
        var combined = existing + separator + report
        if (combined.toByteArray().size > MAX_BYTES) {
            combined = combined.takeLast(MAX_BYTES)
        }
        file.writeText(combined)
    }

    /** Whole log, or null when nothing has crashed yet. */
    fun readAll(context: Context): String? {
        val file = file(context)
        return if (file.exists()) file.readText().takeIf { it.isNotBlank() } else null
    }

    /**
     * Hotfix 2.3 — the last header line in the log ("Playback event
     * — <date> [tag]" or "Verieon crash — <date>"), or null when the
     * log is empty. Pure — unit-tested on the JVM. The Diagnostics
     * screen shows this line on its own so the last-known step is
     * visible even when the log body is long.
     */
    fun lastEventLine(log: String?): String? {
        if (log.isNullOrBlank()) return null
        return log.lineSequence()
            .filter { it.startsWith("Playback event —") || it.startsWith("Verieon crash —") }
            .lastOrNull()
    }

    /**
     * Hotfix 2.3 — the tail of the log for display (no nested scroll
     * on the screen: the section shows the last ~4000 chars, newest
     * last). Pure — unit-tested on the JVM.
     */
    fun tail(log: String?, maxChars: Int = 4000): String {
        if (log.isNullOrBlank()) return ""
        if (log.length <= maxChars) return log
        return "… earlier entries trimmed …\n" + log.takeLast(maxChars)
    }

    fun clear(context: Context) {
        runCatching { file(context).delete() }
    }
}
