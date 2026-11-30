package com.mozammil.verieon.ui.downloads

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Divider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import com.mozammil.verieon.diagnostics.CacheStats
import com.mozammil.verieon.domain.downloads.BatteryOptimisation
import com.mozammil.verieon.model.DownloadItem
import com.mozammil.verieon.model.DownloadStatus
import com.mozammil.verieon.ui.common.EmptyState
import com.mozammil.verieon.ui.common.SkinWashBackground
import com.mozammil.verieon.ui.common.SongRow
import com.mozammil.verieon.ui.ringtone.RingtoneTrimmerDialog
import com.mozammil.verieon.model.Track

/**
 * Downloads (Slice 2.3, ARCHITECTURE.md §5): the queue with progress,
 * pause/resume/retry, the finished list that plays offline, and the
 * storage breakdown (T25) with the cache controls (R-CACHE).
 *
 * POST_NOTIFICATIONS is asked in context — when the user starts a
 * download action here — never on launch. Without it, downloads
 * still work; only the "finished" notification is skipped.
 */
@Composable
fun DownloadsScreen(
    onNavigateToSearch: () -> Unit = {},
    onTrackClick: () -> Unit = {},
    viewModel: DownloadsViewModel = hiltViewModel(),
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val downloads by viewModel.downloads.collectAsState()
    val active by viewModel.active.collectAsState()
    val completed by viewModel.completed.collectAsState()
    val hasFailed by viewModel.hasFailed.collectAsState()
    val storage by viewModel.storage.collectAsState()
    val wifiOnly by viewModel.downloadOnWifiOnly.collectAsState()
    val smartDownloads by viewModel.smartDownloads.collectAsState()
    val cacheAlertEnabled by viewModel.cacheAlertEnabled.collectAsState()
    val cacheAlertThresholdMb by viewModel.cacheAlertThresholdMb.collectAsState()
    val cacheSizeMb by viewModel.cacheSizeMb.collectAsState()
    val batteryPrompted by viewModel.batteryPrompted.collectAsState()

    var showBatteryDialog by remember { mutableStateOf(false) }
    var notificationAsked by remember { mutableStateOf(false) }
    var ringtoneTrack by remember { mutableStateOf<Track?>(null) }

    val notificationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { /* Result is read again when the next download finishes. */ }

    fun ensureNotificationPermission() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        if (notificationAsked) return
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) {
            notificationAsked = true
            notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    // Battery-optimisation onboarding (§7.3): ask once, on the first
    // visit to the Downloads screen, when the system may kill
    // background downloads. Xiaomi/Vivo/Oppo are named in the dialog.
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

    // Organisation pass, V4: the Downloads screen had the same skin
    // gap as the detail screens — plain black. It sits on the skin
    // wash now. This Box owns the incoming modifier.
    Box(modifier = modifier.fillMaxSize()) {
        SkinWashBackground()
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp, vertical = 16.dp),
        ) {
        item {
            Text(text = "Downloads", style = MaterialTheme.typography.titleLarge)
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "${completed.size} songs offline",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(12.dp))
        }

        if (!viewModel.isOnline) {
            item {
                Text(
                    text = "You're offline — downloaded songs still play. " +
                        "Streams will say so instead of failing silently.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                Spacer(modifier = Modifier.height(12.dp))
            }
        }

        if (!viewModel.isBatteryExempt) {
            item {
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
                Spacer(modifier = Modifier.height(8.dp))
                Divider()
                Spacer(modifier = Modifier.height(12.dp))
            }
        }

        if (active.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Downloading",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    if (hasFailed) {
                        TextButton(
                            onClick = {
                                ensureNotificationPermission()
                                viewModel.retryAllFailed()
                            },
                        ) { Text("Retry all failed") }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
            }
            items(active, key = { it.track.videoId }) { item ->
                ActiveDownloadRow(
                    item = item,
                    onPause = { viewModel.pause(item.track.videoId) },
                    onResume = {
                        ensureNotificationPermission()
                        viewModel.resume(item.track.videoId)
                    },
                    onRetry = {
                        ensureNotificationPermission()
                        viewModel.retry(item.track.videoId)
                    },
                    onRemove = { viewModel.remove(item.track.videoId) },
                )
                Divider()
            }
            item { Spacer(modifier = Modifier.height(16.dp)) }
        }

        if (completed.isNotEmpty()) {
            item {
                Text(
                    text = "Downloaded",
                    style = MaterialTheme.typography.titleMedium,
                )
                Spacer(modifier = Modifier.height(8.dp))
            }
            itemsIndexed(completed, key = { _, item -> item.track.videoId }) { index, item ->
                SongRow(
                    track = item.track,
                    onClick = {
                        // Queue the whole downloads list from the
                        // tapped song, so offline playback continues.
                        viewModel.playQueue(completed.map { it.track }, index)
                        onTrackClick()
                    },
                    trailingContent = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = item.formatLabel(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            // Ringtone + trimmer: the file is local
                            // here by definition, so the dialog opens
                            // straight into the waveform.
                            IconButton(
                                onClick = { ringtoneTrack = item.track },
                            ) {
                                Icon(
                                    Icons.Filled.MusicNote,
                                    contentDescription =
                                        "Set ${item.track.title} as ringtone",
                                )
                            }
                            IconButton(
                                onClick = { viewModel.remove(item.track.videoId) },
                            ) {
                                Icon(
                                    Icons.Filled.Delete,
                                    contentDescription =
                                        "Remove download of ${item.track.title}",
                                )
                            }
                        }
                    },
                )
                Divider()
            }
            item { Spacer(modifier = Modifier.height(16.dp)) }
        }

        if (downloads.isEmpty()) {
            item {
                EmptyState(
                    title = "No downloads yet",
                    message = "Download a song from its menu (the three " +
                        "dots on any song) and it will play here with " +
                        "no network at all.",
                )
                Spacer(modifier = Modifier.height(12.dp))
                Button(onClick = onNavigateToSearch) { Text("Find songs") }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }

        item {
            Text(text = "Storage", style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Downloads: ${CacheStats.formatBytes(storage.downloadsBytes)} · " +
                    "Stream cache: ${CacheStats.formatBytes(storage.streamCacheBytes)} · " +
                    "Other cache: ${
                        CacheStats.formatBytes(
                            (storage.cacheBytes - storage.streamCacheBytes).coerceAtLeast(0),
                        )
                    }",
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(
                text = "Downloads are files you own — nothing evicts them. " +
                    "The stream cache holds songs you replayed; it clears " +
                    "itself when it passes ${cacheSizeMb} MB (oldest first).",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedButton(onClick = { viewModel.clearStreamCache() }) {
                Text("Clear stream cache")
            }
            Spacer(modifier = Modifier.height(16.dp))
        }

        item {
            SettingsToggleRow(
                title = "Download on Wi-Fi only",
                subtitle = "Downloads wait for Wi-Fi instead of using mobile data.",
                checked = wifiOnly,
                onCheckedChange = { viewModel.setDownloadOnWifiOnly(it) },
            )
            SettingsToggleRow(
                title = "Smart downloads",
                subtitle = "Songs you finish 3+ times download themselves on Wi-Fi.",
                checked = smartDownloads,
                onCheckedChange = { viewModel.setSmartDownloads(it) },
            )
            SettingsToggleRow(
                title = "Cache alerts",
                subtitle = "Tell me when the stream cache grows past a size I choose.",
                checked = cacheAlertEnabled,
                onCheckedChange = { viewModel.setCacheAlertEnabled(it) },
            )
            if (cacheAlertEnabled) {
                Text(
                    text = "Alert me over",
                    style = MaterialTheme.typography.bodyLarge,
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (mb in listOf(256L, 512L, 1024L, 2048L)) {
                        val selected = cacheAlertThresholdMb == mb
                        OutlinedButton(
                            onClick = { viewModel.setCacheAlertThresholdMb(mb) },
                        ) {
                            Text(
                                text = if (mb >= 1024) "${mb / 1024} GB" else "$mb MB",
                                color = if (selected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Download quality follows Audio quality in Settings — " +
                    "High downloads the best audio YouTube serves " +
                    "(usually Opus, ~160 kbps).",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(16.dp))
        }
        }
    }

    // Ringtone + trimmer for a downloaded song.
    ringtoneTrack?.let { track ->
        RingtoneTrimmerDialog(
            track = track,
            onDismiss = { ringtoneTrack = null },
        )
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

@Composable
private fun ActiveDownloadRow(
    item: DownloadItem,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onRetry: () -> Unit,
    onRemove: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.track.title,
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1,
                )
                Text(
                    text = statusLine(item),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            when (item.status) {
                DownloadStatus.DOWNLOADING -> IconButton(onClick = onPause) {
                    Icon(Icons.Filled.Pause, contentDescription = "Pause download")
                }
                DownloadStatus.PAUSED -> IconButton(onClick = onResume) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = "Resume download")
                }
                DownloadStatus.FAILED -> IconButton(onClick = onRetry) {
                    Icon(Icons.Filled.Refresh, contentDescription = "Retry download")
                }
                DownloadStatus.QUEUED -> IconButton(onClick = onRemove) {
                    Icon(Icons.Filled.Delete, contentDescription = "Cancel download")
                }
                DownloadStatus.COMPLETED -> Unit
            }
        }
        if (item.status == DownloadStatus.DOWNLOADING && item.totalBytes > 0) {
            Spacer(modifier = Modifier.height(4.dp))
            LinearProgressIndicator(
                progress = { item.progressFraction },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

private fun statusLine(item: DownloadItem): String = when (item.status) {
    DownloadStatus.DOWNLOADING ->
        if (item.totalBytes > 0) {
            "Downloading — ${CacheStats.formatBytes(item.bytesDownloaded)} " +
                "of ${CacheStats.formatBytes(item.totalBytes)}"
        } else {
            "Downloading — ${CacheStats.formatBytes(item.bytesDownloaded)}"
        }
    DownloadStatus.QUEUED -> item.errorMessage ?: "Waiting in line…"
    DownloadStatus.PAUSED -> "Paused — tap play to resume"
    DownloadStatus.FAILED -> item.errorMessage ?: "Download failed"
    DownloadStatus.COMPLETED -> item.formatLabel()
}

@Composable
private fun SettingsToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
    Spacer(modifier = Modifier.height(12.dp))
}
