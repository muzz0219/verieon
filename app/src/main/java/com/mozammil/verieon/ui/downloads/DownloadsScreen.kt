package com.mozammil.verieon.ui.downloads

import android.Manifest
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Divider
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import com.mozammil.verieon.model.DownloadItem
import com.mozammil.verieon.model.DownloadStatus
import com.mozammil.verieon.ui.common.Artwork
import com.mozammil.verieon.ui.common.EmptyState
import com.mozammil.verieon.ui.common.ShufflePlayPills
import com.mozammil.verieon.ui.common.SkinWashBackground
import com.mozammil.verieon.ui.common.SongRow
import com.mozammil.verieon.ui.common.TwoLineMenuItem

/**
 * Downloads (Slice 2.3, ARCHITECTURE.md §5) — redesigned v1.1
 * (user order 2 Dec 2026): a flat Echo-style list and nothing
 * else. Downloading rows (cover + progress + live KB/s) and
 * Downloaded rows (cover + size + play/delete) are all this screen
 * shows. Every setting — Wi-Fi only, Smart downloads, Cache alerts,
 * battery exemption — moved to Settings → Downloads, so this screen
 * never asks the user to think.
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

    var notificationAsked by remember { mutableStateOf(false) }
    // v1.2 queue work (Dec 2026): the header menu + the
    // "Remove all" confirmation dialog.
    var showDownloadsMenu by remember { mutableStateOf(false) }
    var showRemoveAllDialog by remember { mutableStateOf(false) }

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
                // Honest counts (12 Dec 2026): offline alone made
                // queued/failed songs look lost (265 liked, 171
                // offline, rest waiting). Show every bucket.
                val waitingCount = downloads.count {
                    it.status == DownloadStatus.QUEUED ||
                        it.status == DownloadStatus.DOWNLOADING
                }
                val failedCount = downloads.count {
                    it.status == DownloadStatus.FAILED
                }
                Text(
                    text = buildString {
                        append("${completed.size} songs offline")
                        if (waitingCount > 0) append(" • $waitingCount waiting")
                        if (failedCount > 0) append(" • $failedCount failed")
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                // v1.2 queue work (Dec 2026): the Shuffle (grey)
                // + Play (accent) pills for the downloaded list,
                // with the header 3-dot menu (Add to queue /
                // Remove all). Only when something is downloaded.
                if (completed.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(12.dp))
                    ShufflePlayPills(
                        enabled = true,
                        onShuffle = {
                            viewModel.playShuffled(completed.map { it.track })
                        },
                        onPlay = {
                            viewModel.playAll(completed.map { it.track })
                        },
                        trailingContent = {
                            Box {
                                IconButton(onClick = { showDownloadsMenu = true }) {
                                    Icon(
                                        imageVector = Icons.Default.MoreVert,
                                        contentDescription = "More options",
                                    )
                                }
                                DropdownMenu(
                                    expanded = showDownloadsMenu,
                                    onDismissRequest = { showDownloadsMenu = false },
                                ) {
                                    TwoLineMenuItem(
                                        title = "Add to queue",
                                        subtitle = "Add to the bottom of your queue",
                                        onClick = {
                                            showDownloadsMenu = false
                                            viewModel.enqueueAll(completed.map { it.track })
                                        },
                                    )
                                    TwoLineMenuItem(
                                        title = "Remove all",
                                        subtitle = "Remove all downloads from this device",
                                        onClick = {
                                            showDownloadsMenu = false
                                            showRemoveAllDialog = true
                                        },
                                    )
                                }
                            }
                        },
                    )
                }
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
                            ) { Text("Retry now") }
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
                        "Stream cache: ${CacheStats.formatBytes(storage.streamCacheBytes)}",
                    style = MaterialTheme.typography.bodyMedium,
                )
                TextButton(
                    onClick = { viewModel.clearStreamCache() },
                ) { Text("Clear cache") }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }

        // v1.2 queue work (Dec 2026): "Remove all" is destructive,
        // so it asks first — and says plainly that it also removes
        // downloads still in progress, not just finished ones.
        if (showRemoveAllDialog) {
            AlertDialog(
                onDismissRequest = { showRemoveAllDialog = false },
                title = { Text("Remove all downloads?") },
                text = {
                    Text(
                        "This removes ${completed.size} downloaded songs from " +
                            "this device, including any still downloading. " +
                            "You can download them again later.",
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            showRemoveAllDialog = false
                            viewModel.removeAll()
                        },
                    ) { Text("Remove all") }
                },
                dismissButton = {
                    TextButton(onClick = { showRemoveAllDialog = false }) {
                        Text("Cancel")
                    }
                },
            )
        }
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
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Artwork(
            url = item.track.thumbnailUrl,
            videoId = item.track.videoId,
            cornerRadiusDp = 8.dp,
            modifier = Modifier.size(56.dp),
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.track.title,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
            )
            Text(
                text = item.track.artist,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
            Text(
                text = statusLine(item),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (item.status == DownloadStatus.DOWNLOADING && item.totalBytes > 0) {
                Spacer(modifier = Modifier.height(4.dp))
                LinearProgressIndicator(
                    progress = { item.progressFraction },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        Spacer(modifier = Modifier.width(8.dp))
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
}

private fun statusLine(item: DownloadItem): String = when (item.status) {
    DownloadStatus.DOWNLOADING ->
        if (item.totalBytes > 0) {
            val base = "Downloading — ${CacheStats.formatBytes(item.bytesDownloaded)} " +
                "of ${CacheStats.formatBytes(item.totalBytes)}"
            if (item.speedBytesPerSec > 0) {
                "$base · ${CacheStats.formatBytes(item.speedBytesPerSec)}/s"
            } else {
                base
            }
        } else {
            "Downloading — ${CacheStats.formatBytes(item.bytesDownloaded)}"
        }
    DownloadStatus.QUEUED -> item.errorMessage ?: "Waiting in line…"
    DownloadStatus.PAUSED -> "Paused — tap play to resume"
    DownloadStatus.FAILED -> friendlyDownloadError(item.errorMessage)
    DownloadStatus.COMPLETED -> item.formatLabel()
}

/**
 * A FAILED row's stored reason, made safe to show (v1.2 fix, Dec
 * 2026): rows failed before the fix still carry the raw exception
 * (a full file path, e.g. "...part.0: open failed: ENOENT") — the
 * list never shows a path. The raw text stays in Diagnostics.
 */
private fun friendlyDownloadError(raw: String?): String {
    if (raw.isNullOrBlank()) return "Download failed — retrying automatically"
    if (raw.contains("/data/") || raw.contains("ENOENT") || raw.contains(".part")) {
        return "Couldn't save the file — retrying automatically"
    }
    if (raw.contains("stalled", ignoreCase = true) ||
        raw.contains("timed out", ignoreCase = true)
    ) {
        return "Connection stalled — retrying automatically"
    }
    return raw
}
