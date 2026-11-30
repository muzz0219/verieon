package com.mozammil.verieon.diagnostics

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.mozammil.verieon.BuildConfig
import com.mozammil.verieon.data.innertube.displayLabel
import com.mozammil.verieon.model.IpVersion
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Playback Diagnostics (Slice F, ARCHITECTURE.md §6.1.1 + §9.5
 * R-STATUS / R-NET). Reached from Settings → Diagnostics. Everything
 * here is local: nothing is uploaded, nothing leaves the phone.
 *
 * - Service status (R-STATUS) with the one-line summary (T20).
 * - Per-client resolution attempts (X4: a failed resolve names
 *   which clients failed) + self-test + copy report.
 * - Remote client config state + toggle, IP version (R-NET).
 * - This build: version, signing-key fingerprint, protocol,
 *   Bluetooth codec, audio-offload state, cache stats, crash log.
 */
@Composable
fun DiagnosticsScreen(
    viewModel: DiagnosticsViewModel = hiltViewModel(),
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val resolutions by viewModel.resolutions.collectAsState()
    val serviceStatus by viewModel.serviceStatus.collectAsState()
    val checkingServices by viewModel.checkingServices.collectAsState()
    val crashLog by viewModel.crashLog.collectAsState()
    val cacheStats by viewModel.cacheStats.collectAsState()
    val bluetoothInfo by viewModel.bluetoothInfo.collectAsState()
    val selfTestMessage by viewModel.selfTestMessage.collectAsState()
    val refreshMessage by viewModel.refreshMessage.collectAsState()
    val ipVersion by viewModel.ipVersion.collectAsState()
    val remoteEnabled by viewModel.remoteClientConfigEnabled.collectAsState()

    val timeFormat = SimpleDateFormat("dd MMM HH:mm:ss", Locale.US)

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
    ) {
        Text(text = "Diagnostics", style = MaterialTheme.typography.titleLarge)
        Text(
            text = "Everything here stays on this phone. Nothing is uploaded.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(16.dp))

        // ---- Crash log (Hotfix 2.3: FIRST, not last) ----
        // The 2.2 build hid this at the very bottom inside a nested
        // scroll — the user's screenshots showed neither the heading
        // nor "No crashes recorded." A crash that leaves no stack
        // still leaves a breadcrumb here (the pre-play record), so
        // this section is now the first thing on the screen, with
        // NO inner scroll: a "Last event" line + the tail of the log.
        Text(text = "Crash log", style = MaterialTheme.typography.titleMedium)
        Spacer(modifier = Modifier.height(8.dp))
        CrashLog.lastEventLine(crashLog)?.let { lastEvent ->
            Text(
                text = "Last event: $lastEvent",
                style = MaterialTheme.typography.bodyMedium,
            )
            Spacer(modifier = Modifier.height(8.dp))
        }
        Text(
            text = CrashLog.tail(crashLog).ifBlank { "No crashes recorded." },
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(modifier = Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = {
                    crashLog?.let { log ->
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, log)
                            putExtra(Intent.EXTRA_SUBJECT, "Verieon crash log")
                        }
                        context.startActivity(
                            Intent.createChooser(intent, "Share crash log"),
                        )
                    }
                },
                enabled = crashLog != null,
            ) { Text("Share") }
            TextButton(onClick = { viewModel.clearCrashLog() }) { Text("Clear") }
        }

        Spacer(modifier = Modifier.height(24.dp))

        // ---- Service status (R-STATUS) ----
        Text(text = "Service status", style = MaterialTheme.typography.titleMedium)
        Spacer(modifier = Modifier.height(8.dp))
        serviceStatus?.let { status ->
            Text(
                text = status.summary,
                style = MaterialTheme.typography.bodyLarge,
            )
            Spacer(modifier = Modifier.height(8.dp))
            status.checks.forEach { check ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(check.name, style = MaterialTheme.typography.bodyMedium)
                        Text(
                            check.detail,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text(
                        text = when (check.state) {
                            ServiceState.UP -> "Up"
                            ServiceState.DOWN -> "Down"
                            ServiceState.UNKNOWN -> "—"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = when (check.state) {
                            ServiceState.UP -> MaterialTheme.colorScheme.primary
                            ServiceState.DOWN -> MaterialTheme.colorScheme.error
                            ServiceState.UNKNOWN ->
                                MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
            }
        } ?: Text(
            text = if (checkingServices) "Checking services…" else "Service check failed.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = { viewModel.checkServices() },
                enabled = !checkingServices,
            ) { Text(if (checkingServices) "Checking…" else "Re-check") }
            OutlinedButton(onClick = { viewModel.refreshAll() }) {
                Text("Refresh all")
            }
        }
        refreshMessage?.let {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = it,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Spacer(modifier = Modifier.height(24.dp))

        // ---- Client config + network (R-NET) ----
        Text(text = "Client config & network", style = MaterialTheme.typography.titleMedium)
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = viewModel.configDescription(),
            style = MaterialTheme.typography.bodyLarge,
        )
        Text(
            text = "The player tries these client identities in order. " +
                "A signed remote list can hot-fix a dead client without a new APK.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Remote client config", style = MaterialTheme.typography.bodyLarge)
                Text(
                    "Fetch the signed client list when one is published. " +
                        "The fetch sends nothing but the request itself.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(
                checked = remoteEnabled,
                onCheckedChange = { viewModel.setRemoteClientConfigEnabled(it) },
            )
        }
        Spacer(modifier = Modifier.height(16.dp))
        Text("Network IP version", style = MaterialTheme.typography.bodyLarge)
        Text(
            "Force IPv4 when a broken IPv6 network blocks playback. " +
                "Auto is the system default.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(8.dp))
        IpVersion.entries.forEach { version ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(
                    selected = ipVersion == version,
                    onClick = { viewModel.setIpVersion(version) },
                )
                Text(
                    text = when (version) {
                        IpVersion.AUTO -> "Auto"
                        IpVersion.IPV4 -> "IPv4 only"
                        IpVersion.IPV6 -> "IPv6 only"
                    },
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "HTTP protocol in use: ${viewModel.lastProtocol() ?: "—"}",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = "OkHttp negotiates the protocol automatically; " +
                "there is no HTTP/3 switch — it has no user-visible result.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Spacer(modifier = Modifier.height(24.dp))

        // ---- Resolutions ----
        Text(text = "Stream resolutions", style = MaterialTheme.typography.titleMedium)
        Spacer(modifier = Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { viewModel.runSelfTest() }) { Text("Run self-test") }
            OutlinedButton(onClick = { viewModel.copyReport() }) {
                Text("Copy report")
            }
        }
        Text(
            text = "Self-test resolves one well-known track through " +
                "every client. It plays nothing.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        selfTestMessage?.let {
            Spacer(modifier = Modifier.height(8.dp))
            Text(text = it, style = MaterialTheme.typography.bodyMedium)
        }
        Spacer(modifier = Modifier.height(8.dp))
        if (resolutions.isEmpty()) {
            Text(
                text = "No resolutions recorded yet — play a song first.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            resolutions.takeLast(5).reversed().forEach { record ->
                Column(modifier = Modifier.padding(vertical = 8.dp)) {
                    Text(
                        text = "${timeFormat.format(Date(record.recordedAtMs))} — " +
                            record.videoId,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        text = "Winner: ${record.winnerClient ?: "none"} " +
                            "(${record.winnerPass}" +
                            (record.winnerFormat?.let { ", ${it.displayLabel()}" }
                                .orEmpty()) + ")",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    record.attempts.forEach { attempt ->
                        Text(
                            text = "  ${attempt.client}: ${attempt.result} " +
                                "(${attempt.pass}, ${attempt.durationMs} ms)" +
                                (attempt.error?.let { " — $it" }.orEmpty()),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        // Hotfix 2.3 — the raw /player outcome for
                        // this client (success / LOGIN_REQUIRED /
                        // parse failure), when the attempt recorded one.
                        attempt.outcomeSummary()?.let { outcome ->
                            Text(
                                text = "    $outcome",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        // ---- This build ----
        Text(text = "This build", style = MaterialTheme.typography.titleMedium)
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "Verieon ${BuildConfig.VERSION_NAME} " +
                "(${BuildConfig.VERSION_CODE}) — ${viewModel.appVersion}",
            style = MaterialTheme.typography.bodyLarge,
        )
        Text(
            text = "Commit ${BuildConfig.GIT_COMMIT} · " +
                "${BuildConfig.BUILD_DATE} · slice ${BuildConfig.SLICE_NAME}",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = "Signing key: ${viewModel.signingFingerprint}",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = "Updates install over this build only when the key matches.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Spacer(modifier = Modifier.height(24.dp))

        // ---- Audio path ----
        Text(text = "Audio path", style = MaterialTheme.typography.titleMedium)
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "Bluetooth: $bluetoothInfo",
            style = MaterialTheme.typography.bodyMedium,
        )
        Text(
            text = "Offload: ${viewModel.audioOffloadInfo()}",
            style = MaterialTheme.typography.bodyMedium,
        )

        Spacer(modifier = Modifier.height(24.dp))

        // ---- Storage ----
        Text(text = "Storage", style = MaterialTheme.typography.titleMedium)
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "Cache: ${CacheStats.formatBytes(cacheStats.cacheBytes)} · " +
                "Stream cache: ${CacheStats.formatBytes(cacheStats.streamCacheBytes)} · " +
                "App files: ${CacheStats.formatBytes(cacheStats.filesBytes)} · " +
                "Downloads: ${CacheStats.formatBytes(cacheStats.downloadsBytes)}",
            style = MaterialTheme.typography.bodyMedium,
        )
        Text(
            text = "Downloads, the stream cache and the rest of the " +
                "cache, measured live. The Downloads screen breaks " +
                "these down further and clears the stream cache.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Spacer(modifier = Modifier.height(16.dp))
    }
}
