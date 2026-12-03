package com.mozammil.verieon.diagnostics

import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import com.mozammil.verieon.BuildConfig
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * The "Coming next" roadmap (R-ROADMAP). Shared by [UpdatesScreen]
 * and the Upcoming Update screen — one list, one source of truth.
 * These are planned features, labelled as such on screen; they are
 * not release notes for a shipped build.
 */
val COMING_NEXT_ITEMS = listOf(
    "Downloads — offline songs, smart cache, one-tap playlist download",
    "Checkpoint build — the first update installed through this screen",
    "Lyrics — synced lyrics, translation, karaoke",
    "Sleep timer, wake-up alarm, full equalizer, A-B loop",
    // Slice 2.6 shipped: charts, India shelves, For you,
    // home shortcuts, search tabs + suggestions.
    "Library tabs, sort, multi-select, auto-playlists",
)

/**
 * Updates screen (Slice F, §12.1 + R-ROADMAP — ARCHITECTURE.md §9.5).
 * Check for updates, download, verify the signature, install —
 * plus "Coming next": what lands in the next build.
 *
 * The version check reads `/v1/config` from the Verieon backend
 * (integrations, 30 Nov 2026): latest/minimum version and the
 * download URL are set in the admin panel. If the link is not
 * published yet, the screen says so instead of pretending.
 *
 * Update / About (Echo §9.13): auto update check (#291, a daily
 * scheduled check that notifies — see [AutoUpdateCheckScheduler]),
 * clear downloaded updates (#288), and the Upcoming Update screen
 * (#289). All rows use MaterialTheme, so every one of the 10 skins
 * themes this screen through the skin-driven colour scheme.
 */
@Composable
fun UpdatesScreen(
    viewModel: UpdatesViewModel = hiltViewModel(),
    onUpcomingClick: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val checkResult by viewModel.checkResult.collectAsState()
    val checking by viewModel.checking.collectAsState()
    val downloading by viewModel.downloading.collectAsState()
    val installReady by viewModel.installReady.collectAsState()
    val message by viewModel.message.collectAsState()
    val autoUpdateCheck by viewModel.autoUpdateCheck.collectAsState()
    val updateAvailable by viewModel.updateAvailable.collectAsState()
    val updateAvailableVersion by viewModel.updateAvailableVersion.collectAsState()
    val updateLastCheckedAt by viewModel.updateLastCheckedAt.collectAsState()
    val downloadedUpdateBytes by viewModel.downloadedUpdateBytes.collectAsState()
    var showClearConfirm by remember { mutableStateOf(false) }

    // Watch for the DownloadManager finishing our download, then
    // verify the signature before any install prompt (T26).
    DisposableEffect(Unit) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, intent: Intent) {
                val id = intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1)
                viewModel.onDownloadComplete(id)
            }
        }
        ContextCompat.registerReceiver(
            context,
            receiver,
            IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        onDispose { context.unregisterReceiver(receiver) }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
    ) {
        Text(text = "Updates", style = MaterialTheme.typography.titleLarge)
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "Verieon ${BuildConfig.VERSION_NAME} " +
                "(${BuildConfig.VERSION_CODE}) — commit ${BuildConfig.GIT_COMMIT}, " +
                "${BuildConfig.BUILD_DATE}, slice ${BuildConfig.SLICE_NAME}",
            style = MaterialTheme.typography.bodyLarge,
        )
        Spacer(modifier = Modifier.height(16.dp))

        Button(
            onClick = { viewModel.checkForUpdate() },
            enabled = !checking && !downloading,
        ) {
            Text(if (checking) "Checking…" else "Check for updates")
        }
        Spacer(modifier = Modifier.height(8.dp))
        when (val result = checkResult) {
            is AppUpdater.CheckResult.Available -> {
                Text(
                    text = "Update available: ${result.update.versionName}",
                    style = MaterialTheme.typography.bodyLarge,
                )
                if (result.update.notes.isNotBlank()) {
                    Text(
                        text = result.update.notes,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                if (result.update.apkUrl.isBlank()) {
                    Text(
                        text = "A new version is ready, but its download " +
                            "link isn't published yet — check back soon.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    Button(
                        onClick = { viewModel.download(result.update) },
                        enabled = !downloading,
                    ) {
                        Text(if (downloading) "Downloading…" else "Download update")
                    }
                }
                if (installReady) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Button(onClick = { viewModel.installNow() }) {
                        Text("Install update")
                    }
                }
            }
            is AppUpdater.CheckResult.UpToDate -> {
                Text(
                    text = "You are on the latest version.",
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
            AppUpdater.CheckResult.NoUpdateInfo -> {
                Text(
                    text = "No update info yet — the server didn't return " +
                        "a version. Try again in a bit.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            is AppUpdater.CheckResult.Failed -> {
                Text(
                    text = "Update check failed: ${result.reason}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            null -> {
                if (updateAvailable) {
                    Text(
                        text = "Update available: $updateAvailableVersion — " +
                            "tap “Check for updates” for details.",
                        style = MaterialTheme.typography.bodyLarge,
                    )
                } else {
                    Text(
                        text = "Tap “Check for updates” to look for a new build. " +
                            "An update installs over this app and keeps your library.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        message?.let {
            Spacer(modifier = Modifier.height(8.dp))
            Text(text = it, style = MaterialTheme.typography.bodyMedium)
        }
        updateLastCheckedAt?.let { checkedAt ->
            Spacer(modifier = Modifier.height(8.dp))
            val format = SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.US)
            Text(
                text = "Last checked: ${format.format(Date(checkedAt))}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Spacer(modifier = Modifier.height(24.dp))

        // ---- Auto update check (#291) ----
        Text(text = "Automatic checks", style = MaterialTheme.typography.titleMedium)
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Auto update check",
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(
                    text = "Check once a day in the background and notify " +
                        "you when a newer build is ready. The Settings " +
                        "row shows a badge until you update.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(
                checked = autoUpdateCheck,
                onCheckedChange = { viewModel.setAutoUpdateCheck(it) },
            )
        }

        Spacer(modifier = Modifier.height(24.dp))

        // ---- Clear downloaded updates (#288) ----
        Text(text = "Downloaded updates", style = MaterialTheme.typography.titleMedium)
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Clear downloaded updates",
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(
                    text = if (downloadedUpdateBytes > 0) {
                        "A downloaded update is on this phone " +
                            "(${UpdatesViewModel.formatSize(downloadedUpdateBytes)}). " +
                            "Delete it to free the space — you can download it again later."
                    } else {
                        "No update file downloaded yet."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            OutlinedButton(
                onClick = { showClearConfirm = true },
                enabled = downloadedUpdateBytes > 0,
            ) {
                Text("Clear")
            }
        }
        if (showClearConfirm) {
            AlertDialog(
                onDismissRequest = { showClearConfirm = false },
                title = { Text("Clear downloaded updates?") },
                text = {
                    Text(
                        "Delete the downloaded update file " +
                            "(${UpdatesViewModel.formatSize(downloadedUpdateBytes)})? " +
                            "You can download it again any time.",
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        showClearConfirm = false
                        viewModel.clearDownloadedUpdates()
                    }) { Text("Delete") }
                },
                dismissButton = {
                    TextButton(onClick = { showClearConfirm = false }) { Text("Cancel") }
                },
            )
        }

        Spacer(modifier = Modifier.height(24.dp))

        // ---- Coming next (R-ROADMAP) ----
        Text(text = "Coming next", style = MaterialTheme.typography.titleLarge)
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "What lands in the next build, in order:",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(8.dp))
        COMING_NEXT_ITEMS.forEach { item ->
            Text(
                text = "•  $item",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(vertical = 2.dp),
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "See upcoming update →",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.clickable(onClick = onUpcomingClick),
        )
        Spacer(modifier = Modifier.height(16.dp))
    }
}
