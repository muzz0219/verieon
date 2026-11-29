package com.mozammil.octave.diagnostics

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
            append("Octave crash — $date\n")
            append("App version: $appVersion\n")
            append("Device: ${Build.MANUFACTURER} ${Build.MODEL} (SDK ${Build.VERSION.SDK_INT})\n")
            append("Thread: $threadName\n")
            append(writer.toString())
        }
    }

    /** Append a report, keeping the file capped (newest last). */
    fun writeCrashReport(file: File, report: String) {
        file.parentFile?.mkdirs()
        val existing = if (file.exists()) file.readText() else ""
        var combined = existing + SEPARATOR + report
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

    fun clear(context: Context) {
        runCatching { file(context).delete() }
    }
}
