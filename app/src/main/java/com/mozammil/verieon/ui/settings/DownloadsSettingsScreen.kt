package com.mozammil.verieon.ui.settings

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.mozammil.verieon.domain.downloads.BatteryOptimisation
import com.mozammil.verieon.ui.downloads.DownloadsViewModel
import com.mozammil.verieon.ui.haptics.LocalVerieonHaptics
import com.mozammil.verieon.ui.haptics.rememberVerieonHaptics
import com.mozammil.verieon.ui.theme.DesignTokens

/**
 * Downloads settings (v1.1, user order 2 Dec 2026): every download
 * setting lives here now, so the Downloads screen itself stays a
 * flat list. Moved verbatim from DownloadsScreen — Wi-Fi only,
 * Smart downloads, Cache alerts + threshold, battery exemption,
 * and the quality note. Same keys, same behaviour.
 */
@Composable
fun DownloadsSettingsScreen(
    viewModel: DownloadsViewModel = hiltViewModel(),
    settingsViewModel: SettingsViewModel = hiltViewModel(),
    onBack: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val wifiOnly by viewModel.downloadOnWifiOnly.collectAsState()
    val smartDownloads by viewModel.smartDownloads.collectAsState()
    val batteryPrompted by viewModel.batteryPrompted.collectAsState()

    var showBatteryDialog by remember { mutableStateOf(false) }

    val hapticSettings by settingsViewModel.hapticSettings.collectAsState()
    val haptics = rememberVerieonHaptics(hapticSettings)

    // Battery-optimisation onboarding (§7.3): ask once, on the first
    // visit here, when the system may kill background downloads.
    // Xiaomi/Vivo/Oppo are named in the dialog.
    LaunchedEffect(batteryPrompted) {
        if (!batteryPrompted && !viewModel.isBatteryExempt) {
            showBatteryDialog = true
        }
    }

    if (showBatteryDialog) {
        AlertDialog(
            onDismissRequest = {
                showBatteryDialog = false
                viewModel.markBatteryPrompted()
            },
            title = { Text("Keep downloads running in the background?") },
            text = {
                Text(
                    "Some phones (Xiaomi, Vivo, Oppo and others) stop " +
                        "apps running in the background, which can pause " +
                        "your downloads and playback. Allow Verieon to run " +
                        "without battery restrictions to keep downloads " +
                        "going. Downloads still work without this — just " +
                        "less reliably in the background.",
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showBatteryDialog = false
                        viewModel.markBatteryPrompted()
                        openBatterySettings(context)
                    },
                ) { Text("Allow") }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showBatteryDialog = false
                        viewModel.markBatteryPrompted()
                    },
                ) { Text("Not now") }
            },
        )
    }

    CompositionLocalProvider(LocalVerieonHaptics provides haptics) {
        Box(modifier = modifier.fillMaxSize()) {
            SettingsBackground()
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(
                        horizontal = DesignTokens.ScreenPadding,
                        vertical = 16.dp,
                    ),
                verticalArrangement = Arrangement.spacedBy(DesignTokens.SectionGap),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Filled.ArrowBack, contentDescription = "Back")
                    }
                    Text(
                        text = "Downloads",
                        style = MaterialTheme.typography.titleLarge,
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    "When downloads run, and when to warn you.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                SettingsSection(title = "Downloads") {
                    if (!viewModel.isBatteryExempt) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "Allow background downloads",
                                    style = MaterialTheme.typography.bodyLarge,
                                )
                                Text(
                                    "Your phone may stop downloads in the background.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            TextButton(onClick = { openBatterySettings(context) }) {
                                Text("Allow")
                            }
                        }
                        HubDivider()
                    }
                    SwitchRow(
                        title = "Download on Wi-Fi only",
                        icon = Icons.Filled.Wifi,
                        subtitle = "Downloads wait for Wi-Fi instead of using mobile data.",
                        checked = wifiOnly,
                        onCheckedChange = { viewModel.setDownloadOnWifiOnly(it) },
                    )
                    HubDivider()
                    SwitchRow(
                        title = "Smart downloads",
                        icon = Icons.Filled.DownloadDone,
                        subtitle = "Songs you finish 3+ times download themselves on Wi-Fi.",
                        checked = smartDownloads,
                        onCheckedChange = { viewModel.setSmartDownloads(it) },
                    )
                    Text(
                        text = "Download quality follows Audio quality in Settings — " +
                            "High downloads the best audio YouTube serves " +
                            "(usually Opus, ~160 kbps).",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "Downloads are files you own — nothing evicts them. " +
                            "Cache alerts live under Settings → Storage.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

private fun openBatterySettings(context: Context) {
    val intent = BatteryOptimisation.exemptionIntent(context)
    if (intent.resolveActivity(context.packageManager) != null) {
        context.startActivity(intent)
    } else {
        context.startActivity(BatteryOptimisation.settingsIntent())
    }
}
