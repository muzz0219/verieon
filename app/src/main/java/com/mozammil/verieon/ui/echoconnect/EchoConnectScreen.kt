package com.mozammil.verieon.ui.echoconnect

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.mozammil.verieon.data.local.EchoPairedDeviceEntity
import com.mozammil.verieon.data.local.EchoSyncLogEntity
import com.mozammil.verieon.domain.connect.DiscoveredDevice
import com.mozammil.verieon.domain.connect.EchoConnectProtocol
import com.mozammil.verieon.ui.common.SkinWashBackground
import com.mozammil.verieon.ui.skin.LocalSkin
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Echo Connect (1 Dec 2026) — Echo §9.3 #15–17, reimplemented in our
 * own code: desktop pairing, force sync + sync log, LAN sync.
 *
 * Per-skin by construction: [SkinWashBackground] paints the skin's
 * wash, cards use the theme surface, and the pairing code uses the
 * skin accent — so all ten skins render this screen in their own
 * language with no per-skin branches here.
 *
 * Nothing here is faked: the server state, the code, the paired list
 * and the log are all live reads of the manager. The "What syncs"
 * card states the honest limits in plain words.
 */
@Composable
fun EchoConnectScreen(
    onBack: () -> Unit = {},
    viewModel: EchoConnectViewModel = hiltViewModel(),
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val serverRunning by viewModel.serverRunning.collectAsState()
    val lanAddress by viewModel.lanAddress.collectAsState()
    val pairingCode by viewModel.pairingCode.collectAsState()
    val codeExpiresAt by viewModel.codeExpiresAt.collectAsState()
    val lanSyncEnabled by viewModel.lanSyncEnabled.collectAsState()
    val pairedDevices by viewModel.pairedDevices.collectAsState()
    val syncLog by viewModel.syncLog.collectAsState()
    val discoveredDevices by viewModel.discoveredDevices.collectAsState()
    val nsdError by viewModel.nsdError.collectAsState()
    val syncInProgress by viewModel.syncInProgress.collectAsState()
    val lastSyncSummary by viewModel.lastSyncSummary.collectAsState()
    val pairResult by viewModel.pairResult.collectAsState()

    val skin = LocalSkin.current
    val skinAccent = Color(skin.accentArgb)

    // 1-second ticker for the code countdown.
    var nowMs by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1_000)
            nowMs = System.currentTimeMillis()
        }
    }
    val secondsLeft = ((codeExpiresAt - nowMs) / 1_000).coerceIn(0, 60)

    var pairTarget by remember { mutableStateOf<DiscoveredDevice?>(null) }
    var showManualPair by remember { mutableStateOf(false) }

    LaunchedEffect(pairResult) {
        if (pairResult != null) {
            Toast.makeText(context, pairResult, Toast.LENGTH_LONG).show()
            viewModel.clearPairResult()
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        SkinWashBackground()
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(imageVector = Icons.Filled.ArrowBack, contentDescription = "Back")
                }
                Text(
                    text = "Echo Connect",
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }
            Text(
                text = "Pair with a desktop or another phone on this Wi-Fi and keep playlists and liked songs in sync. No cloud, no account — nothing leaves your local network.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 4.dp, top = 4.dp, bottom = 16.dp),
            )

            // --- Server status ------------------------------------------------
            SectionCard(title = "Connect server") {
                Text(
                    text = if (serverRunning) {
                        "On — listening on ${lanAddress ?: "this device"}:${EchoConnectProtocol.PORT}"
                    } else {
                        "Off — start the server to pair and sync"
                    },
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = if (serverRunning) {
                        "A desktop on the same Wi-Fi can open http://${lanAddress ?: ""}:${EchoConnectProtocol.PORT}/ in a browser to pair and control playback."
                    } else {
                        "The server only runs while you keep it on. It stops when you turn it off — Verieon never runs a background server on its own."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (serverRunning) {
                        OutlinedButton(onClick = { viewModel.stopServer() }) { Text("Stop server") }
                        if (lanAddress != null) {
                            OutlinedButton(onClick = {
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                clipboard.setPrimaryClip(
                                    ClipData.newPlainText(
                                        "Verieon Connect",
                                        "http://$lanAddress:${EchoConnectProtocol.PORT}/",
                                    ),
                                )
                                Toast.makeText(context, "Address copied", Toast.LENGTH_SHORT).show()
                            }) {
                                Icon(imageVector = Icons.Filled.ContentCopy, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Copy address")
                            }
                        }
                    } else {
                        Button(onClick = { viewModel.startServer() }) { Text("Start server") }
                    }
                }
            }

            // --- Pairing code ---------------------------------------------------
            SectionCard(title = "Pair with desktop") {
                Text(
                    text = pairingCode.chunked(3).joinToString(" "),
                    fontSize = 40.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 6.sp,
                    color = skinAccent,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "New code in ${secondsLeft}s — the code changes every 60 seconds.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = { viewModel.regenerateCode() }) {
                        Icon(imageVector = Icons.Filled.Refresh, contentDescription = "New code now")
                    }
                }
                Text(
                    text = "On the desktop, open the address above in a browser and enter this code. On another Verieon phone, open Echo Connect there and pair with this device.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            // --- LAN sync toggle + force sync ------------------------------------
            SectionCard(title = "LAN sync") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text("LAN sync", style = MaterialTheme.typography.bodyLarge)
                        Text(
                            text = "Sync playlists and liked songs with paired devices. Auto-sync runs every 5 minutes while the server is on.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = lanSyncEnabled,
                        onCheckedChange = { viewModel.setLanSyncEnabled(it) },
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
                Button(
                    onClick = { viewModel.forceSync() },
                    enabled = !syncInProgress,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    if (syncInProgress) {
                        CircularProgressIndicator(
                            modifier = Modifier
                                .padding(end = 8.dp)
                                .size(18.dp),
                        )
                        Text("Syncing…")
                    } else {
                        Text("Force sync now")
                    }
                }
                if (lastSyncSummary != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = lastSyncSummary!!,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // --- Paired devices ---------------------------------------------------
            SectionCard(title = "Paired devices (${pairedDevices.size})") {
                if (pairedDevices.isEmpty()) {
                    Text(
                        text = "No devices paired yet. Pairing happens only with the 6-digit code — nothing here is ever shown as paired until the code was actually accepted.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    for (device in pairedDevices) {
                        PairedDeviceRow(device = device, onUnpair = { viewModel.unpair(device.deviceId) })
                    }
                }
            }

            // --- Add a device ------------------------------------------------------
            SectionCard(title = "Add a device") {
                if (discoveredDevices.isNotEmpty()) {
                    Text(
                        text = "Found on this Wi-Fi:",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    for (device in discoveredDevices) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(device.name, style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    "${device.host}:${device.port}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            OutlinedButton(onClick = { pairTarget = device }) { Text("Pair") }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                } else if (nsdError != null) {
                    Text(
                        text = nsdError!!,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    Text(
                        text = "Looking for Verieon devices on this Wi-Fi…",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(onClick = { showManualPair = true }) {
                    Text("Pair by address instead")
                }
                Text(
                    text = "Enter the other device's address (shown on its Echo Connect screen) plus the 6-digit code it is showing.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }

            // --- Sync log ------------------------------------------------------------
            SectionCard(title = "Sync log") {
                if (syncLog.isEmpty()) {
                    Text(
                        text = "Nothing synced yet. Every sync, pairing and failure is logged here with its time.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    for (entry in syncLog) {
                        SyncLogRow(entry = entry)
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                    TextButton(onClick = { viewModel.clearLog() }) {
                        Icon(imageVector = Icons.Filled.Delete, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Clear log")
                    }
                }
            }

            // --- What syncs (honest scope) ---------------------------------------------
            SectionCard(title = "What syncs") {
                Text(
                    text = "Syncs both ways, no duplicates:\n• Local playlists\n• Liked songs\n• Now playing + remote control (play, pause, next, previous, seek, volume)\n\nDoes not sync:\n• Listening history — it stays on this device\n• Downloads — audio files are not copied; the other device streams or downloads its own copy\n• Podcasts — Verieon has no podcasts\n• Spotify playlists — Spotify is not connected in this build\n• Google account — Verieon has no sign-in",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Same Wi-Fi only, plain HTTP on your local network — the pairing token is a bearer secret for the LAN, not the internet.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    pairTarget?.let { target ->
        PairDialog(
            title = "Pair with ${target.name}",
            subtitle = "Enter the 6-digit code shown on ${target.name} (${target.host}:${target.port}).",
            onDismiss = { pairTarget = null },
            onPair = { code ->
                viewModel.pairWith("${target.host}:${target.port}", code)
                pairTarget = null
            },
        )
    }
    if (showManualPair) {
        PairDialog(
            title = "Pair by address",
            subtitle = "Address from the other device's Echo Connect screen, plus the code it is showing.",
            showHostField = true,
            onDismiss = { showManualPair = false },
            onPairWithHost = { host, code ->
                viewModel.pairWith(host, code)
                showManualPair = false
            },
        )
    }
}

@Composable
private fun SectionCard(title: String, content: @Composable () -> Unit) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 4.dp, top = 8.dp, bottom = 6.dp),
    )
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            content()
        }
    }
}

@Composable
private fun PairedDeviceRow(device: EchoPairedDeviceEntity, onUnpair: () -> Unit) {
    val timeFormat = remember { SimpleDateFormat("d MMM, h:mm a", Locale.getDefault()) }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(device.deviceName, style = MaterialTheme.typography.bodyLarge)
            Text(
                text = "${device.host}:${device.port} · last seen ${timeFormat.format(Date(device.lastSeenAt))}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        OutlinedButton(onClick = onUnpair) { Text("Unpair") }
    }
    Spacer(modifier = Modifier.height(8.dp))
}

@Composable
private fun SyncLogRow(entry: EchoSyncLogEntity) {
    val timeFormat = remember { SimpleDateFormat("d MMM, h:mm a", Locale.getDefault()) }
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = if (entry.success) "✓" else "✗",
                color = if (entry.success) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.error
                },
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(end = 8.dp),
            )
            Text(
                text = timeFormat.format(Date(entry.timestamp)),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = entry.trigger,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(
            text = entry.summary,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(start = 24.dp, top = 2.dp),
        )
    }
}

@Composable
private fun PairDialog(
    title: String,
    subtitle: String,
    showHostField: Boolean = false,
    onDismiss: () -> Unit,
    onPair: (String) -> Unit = {},
    onPairWithHost: ((String, String) -> Unit)? = null,
) {
    var host by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                Text(subtitle, style = MaterialTheme.typography.bodyMedium)
                if (showHostField) {
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(
                        value = host,
                        onValueChange = { host = it },
                        label = { Text("Address, e.g. 192.168.1.5") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = code,
                    onValueChange = { if (it.length <= 6 && it.all { c -> c.isDigit() }) code = it },
                    label = { Text("6-digit code") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (onPairWithHost != null) onPairWithHost(host, code) else onPair(code)
                },
                enabled = code.length == 6 && (!showHostField || host.isNotBlank()),
            ) { Text("Pair") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}
