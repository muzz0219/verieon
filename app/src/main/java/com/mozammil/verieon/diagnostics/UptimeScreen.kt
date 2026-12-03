package com.mozammil.verieon.diagnostics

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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel

/**
 * Uptime screen (Echo §9.14 #298 — also Echo #260).
 *
 * Echo shows service uptime information; Verieon already has the
 * same check as the "Service status" block inside Diagnostics
 * (Slice F, R-STATUS — live reachability probes of YouTube Music,
 * LRCLib and the remote config, plus per-client resolve history).
 * This screen is that check on its own destination, reachable
 * from About — no second implementation, same
 * [DiagnosticsViewModel] and [ServiceStatusChecker] underneath.
 * Reachability is a short-timeout GET that only answers
 * "reachable" vs "down"; it is not a health check of any API,
 * and the screen says so.
 *
 * MaterialTheme throughout, so every one of the 10 skins themes
 * this screen through the skin-driven colour scheme.
 */
@Composable
fun UptimeScreen(
    viewModel: DiagnosticsViewModel = hiltViewModel(),
    modifier: Modifier = Modifier,
) {
    val serviceStatus by viewModel.serviceStatus.collectAsState()
    val checkingServices by viewModel.checkingServices.collectAsState()

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
    ) {
        Text(text = "Service status", style = MaterialTheme.typography.titleLarge)
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "Whether the services Verieon depends on are reachable " +
                "right now. This only checks reachability — it is not a " +
                "health check of any API.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(16.dp))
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
                    horizontalArrangement = androidx.compose.foundation.layout.Arrangement.SpaceBetween,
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
        Spacer(modifier = Modifier.height(16.dp))
        Button(
            onClick = { viewModel.checkServices() },
            enabled = !checkingServices,
        ) {
            Text(if (checkingServices) "Checking…" else "Re-check")
        }
        Spacer(modifier = Modifier.height(16.dp))
    }
}
