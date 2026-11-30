package com.mozammil.verieon.diagnostics

import com.mozammil.verieon.data.innertube.ResolutionRecord
import com.mozammil.verieon.data.innertube.displayLabel

/**
 * Hotfix 2.3 — the "Copy report" text, extracted as pure logic so it
 * is unit-testable on the JVM (the ViewModel's `buildReport()` was
 * private and untested — which is how the crash log being missing
 * from the report went unnoticed). The report now INCLUDES the crash
 * log (last event line + tail), and each resolve attempt's raw
 * /player outcome (see [com.mozammil.verieon.data.innertube.ResolutionAttempt.outcomeSummary]).
 */
object DiagnosticsReport {

    fun build(
        versionName: String,
        versionCode: Long,
        gitCommit: String,
        buildDate: String,
        sliceName: String,
        signingFingerprint: String,
        clientConfig: String,
        httpProtocol: String?,
        servicesSummary: String?,
        resolutions: List<ResolutionRecord>,
        bluetoothInfo: String,
        offloadInfo: String,
        crashLog: String?,
    ): String = buildString {
        append("Verieon diagnostics\n")
        append("App: $versionName ($versionCode)")
        append(" — commit $gitCommit, $buildDate")
        append(", slice $sliceName\n")
        append("Signing fingerprint: $signingFingerprint\n")
        append("Client config: $clientConfig\n")
        append("HTTP protocol: ${httpProtocol ?: "—"}\n")
        servicesSummary?.let { append("Services: $it\n") }
        val latest = resolutions.lastOrNull()
        if (latest != null) {
            append("Last resolve: ${latest.videoId} via ${latest.winnerClient}")
            append(" (${latest.winnerPass}")
            latest.winnerFormat?.let { append(", ${it.displayLabel()}") }
            append(")\n")
            for (attempt in latest.attempts) {
                append("  ${attempt.client}: ${attempt.result}")
                append(" (${attempt.pass}, ${attempt.durationMs} ms)")
                attempt.error?.let { append(" — $it") }
                append("\n")
                attempt.outcomeSummary()?.let { append("    $it\n") }
            }
        } else {
            append("No resolutions recorded yet.\n")
        }
        append("Bluetooth: $bluetoothInfo\n")
        append("Offload: $offloadInfo\n")
        append("Crash log:\n")
        val lastEvent = CrashLog.lastEventLine(crashLog)
        if (lastEvent != null) {
            append("Last event: $lastEvent\n")
        }
        append(CrashLog.tail(crashLog).ifBlank { "No crashes recorded." })
        append("\n")
    }
}
