package com.mozammil.verieon.ui.settings

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.mozammil.verieon.diagnostics.CacheStats

/**
 * Privacy / Storage / Backup & Restore sections (Echo §9.10–9.12,
 * fix/privacy-backup). The rows live inside the normal Settings
 * screen, so they inherit the active skin automatically — the
 * section card, accent title rule, search-result rows and decks
 * are the skin's own components ([SettingsSection], [SwitchRow],
 * [AudioQualityRow], [SettingsNavRow]), shared with every other
 * section. No skin gets a special case here; all ten skins render
 * these rows through the same components.
 *
 * Every destructive action asks first (AlertDialog). Every result
 * is the ViewModel's real result line — never a hardcoded "done".
 */
@Composable
fun PrivacyRows(
    settingsViewModel: SettingsViewModel,
    backupViewModel: PrivacyBackupViewModel,
) {
    val pauseListenHistory by settingsViewModel.pauseListenHistory.collectAsState()
    val pauseSearchHistory by settingsViewModel.pauseSearchHistory.collectAsState()
    val disableScreenshots by backupViewModel.disableScreenshots.collectAsState()
    val stats by backupViewModel.storageStats.collectAsState()
    val lastResult by backupViewModel.lastResult.collectAsState()
    var confirm by remember { mutableStateOf<String?>(null) }

    SwitchRow(
        title = "Pause listen history",
        subtitle = "Stop recording songs you play — history stays empty while this is on",
        checked = pauseListenHistory,
        onCheckedChange = { settingsViewModel.setPauseListenHistory(it) },
    )
    Spacer(modifier = Modifier.height(16.dp))
    SwitchRow(
        title = "Pause search history",
        subtitle = "Stop saving your searches — recent searches stay empty while this is on",
        checked = pauseSearchHistory,
        onCheckedChange = { settingsViewModel.setPauseSearchHistory(it) },
    )
    Spacer(modifier = Modifier.height(16.dp))
    ActionRow(
        title = "Clear listen history",
        subtitle = if (stats.listenHistoryCount == 0) {
            "Nothing to clear — history is empty"
        } else {
            "Delete all ${stats.listenHistoryCount} history entries"
        },
        buttonText = "Clear",
        onClick = { confirm = "listen" },
    )
    Spacer(modifier = Modifier.height(16.dp))
    ActionRow(
        title = "Clear search history",
        subtitle = if (stats.searchHistoryCount == 0) {
            "Nothing to clear — no saved searches"
        } else {
            "Delete all ${stats.searchHistoryCount} saved searches"
        },
        buttonText = "Clear",
        onClick = { confirm = "search" },
    )
    Spacer(modifier = Modifier.height(16.dp))
    SwitchRow(
        title = "Disable screenshots",
        subtitle = "Block screenshots and screen recording of the app",
        checked = disableScreenshots,
        onCheckedChange = { backupViewModel.setDisableScreenshots(it) },
    )
    // Verieon has no podcasts (Echo #267): there are no podcast
    // screens or episode lists, so "hide played episodes" would be
    // a fake toggle. It is deliberately not shown here.
    ResultLine(lastResult)
    if (confirm != null) {
        val isListen = confirm == "listen"
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = {
                Text(
                    if (isListen) "Clear listen history?" else "Clear search history?",
                    style = MaterialTheme.typography.titleMedium,
                )
            },
            text = {
                Text(
                    if (isListen) {
                        "This deletes every song in your listen history. " +
                            "Liked songs and playlists are untouched."
                    } else {
                        "This deletes every saved search. Your library is untouched."
                    },
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirm = null
                    if (isListen) backupViewModel.clearListenHistory()
                    else backupViewModel.clearSearchHistory()
                }) { Text("Clear") }
            },
            dismissButton = {
                TextButton(onClick = { confirm = null }) { Text("Keep it") }
            },
        )
    }
}

@Composable
fun StorageRows(
    backupViewModel: PrivacyBackupViewModel,
    onDownloadsClick: () -> Unit,
) {
    val stats by backupViewModel.storageStats.collectAsState()
    val maxImageCacheMb by backupViewModel.maxImageCacheMb.collectAsState()
    val cacheSizeMb by backupViewModel.cacheSizeMb.collectAsState()
    val cacheAlertEnabled by backupViewModel.cacheAlertEnabled.collectAsState()
    val exportDirUri by backupViewModel.exportDirectoryUri.collectAsState()
    val exportDirName by backupViewModel.exportDirectoryName.collectAsState()
    val lastResult by backupViewModel.lastResult.collectAsState()
    val busy by backupViewModel.busy.collectAsState()
    val cacheWarning by backupViewModel.cacheWarning.collectAsState()
    var confirmClearDownloads by remember { mutableStateOf(false) }

    val exportDirPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree(),
    ) { uri -> uri?.let { backupViewModel.setExportDirectory(it) } }

    Text(
        stats.summary(),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(modifier = Modifier.height(16.dp))
    Text("Max image cache size", style = MaterialTheme.typography.titleSmall)
    Text(
        "How much space cached artwork may use. Applies on the next app start.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(modifier = Modifier.height(8.dp))
    listOf(128, 256, 512, 1024, 2048).forEach { mb ->
        AudioQualityRow(
            title = if (mb >= 1024) "${mb / 1024} GB" else "$mb MB",
            subtitle = if (mb == 256) "Default" else "",
            selected = maxImageCacheMb == mb,
            onClick = { backupViewModel.setMaxImageCacheMb(mb) },
        )
    }
    Spacer(modifier = Modifier.height(16.dp))
    Text("Max song cache size", style = MaterialTheme.typography.titleSmall)
    Text(
        "How much space the stream cache may use. Applies on the next app start.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(modifier = Modifier.height(8.dp))
    listOf(256, 512, 1024, 2048).forEach { mb ->
        AudioQualityRow(
            title = if (mb >= 1024) "${mb / 1024} GB" else "$mb MB",
            subtitle = if (mb == 1024) "Default" else "",
            selected = cacheSizeMb == mb.toLong(),
            onClick = { backupViewModel.setCacheSizeMb(mb) },
        )
    }
    Spacer(modifier = Modifier.height(16.dp))
    SwitchRow(
        title = "Cache alerts",
        subtitle = "Tell me when the stream cache grows past its limit.",
        checked = cacheAlertEnabled,
        onCheckedChange = { backupViewModel.setCacheAlertEnabled(it) },
    )
    Spacer(modifier = Modifier.height(16.dp))
    ActionRow(
        title = "Clear image cache",
        subtitle = "Delete cached artwork (${CacheStats.formatBytes(stats.imageCacheBytes)})",
        buttonText = "Clear",
        onClick = { backupViewModel.clearImageCache() },
    )
    Spacer(modifier = Modifier.height(16.dp))
    ActionRow(
        title = "Clear song cache",
        subtitle = "Delete streamed songs (${CacheStats.formatBytes(stats.streamCacheBytes)}). Downloads are untouched.",
        buttonText = "Clear",
        onClick = { backupViewModel.clearStreamCache() },
    )
    Spacer(modifier = Modifier.height(16.dp))
    ActionRow(
        title = "Clear all downloads",
        subtitle = if (stats.downloadCount == 0) {
            "Nothing downloaded yet"
        } else {
            "Delete all ${stats.downloadCount} downloaded songs and their files"
        },
        buttonText = "Clear",
        onClick = { confirmClearDownloads = true },
    )
    Spacer(modifier = Modifier.height(16.dp))
    SettingsNavRow(
        title = "Downloaded songs",
        subtitle = "Lists downloaded tracks and their storage use",
        onClick = onDownloadsClick,
    )
    Spacer(modifier = Modifier.height(16.dp))
    ActionRow(
        title = "Export directory",
        subtitle = if (exportDirUri == null) {
            "Not set — backups ask where to save each time"
        } else {
            "Backups save to “${exportDirName ?: "chosen folder"}”"
        },
        buttonText = if (exportDirUri == null) "Choose" else "Change",
        onClick = { exportDirPicker.launch(null) },
    )
    if (exportDirUri != null) {
        TextButton(onClick = { backupViewModel.clearExportDirectory() }) {
            Text("Remove export folder")
        }
    }
    if (busy) {
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            "Working…",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    ResultLine(lastResult)
    if (cacheWarning != null) {
        AlertDialog(
            onDismissRequest = { backupViewModel.dismissCacheWarning() },
            title = { Text("Cache limit is now smaller", style = MaterialTheme.typography.titleMedium) },
            text = { Text(cacheWarning ?: "") },
            confirmButton = {
                TextButton(onClick = { backupViewModel.dismissCacheWarning() }) { Text("Got it") }
            },
        )
    }
    if (confirmClearDownloads) {
        AlertDialog(
            onDismissRequest = { confirmClearDownloads = false },
            title = { Text("Delete all downloads?", style = MaterialTheme.typography.titleMedium) },
            text = {
                Text(
                    "This deletes every downloaded song and its file " +
                        "(${stats.downloadCount} songs). Streamed songs and the library are untouched.",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmClearDownloads = false
                    backupViewModel.clearAllDownloads()
                }) { Text("Delete all") }
            },
            dismissButton = {
                TextButton(onClick = { confirmClearDownloads = false }) { Text("Keep them") }
            },
        )
    }
}

@Composable
fun BackupRestoreRows(
    backupViewModel: PrivacyBackupViewModel,
) {
    val lastResult by backupViewModel.lastResult.collectAsState()
    val busy by backupViewModel.busy.collectAsState()
    val pendingExport by backupViewModel.pendingExport.collectAsState()
    val spotifyAccountName by backupViewModel.spotifyAccountName.collectAsState()
    val driveClientId by backupViewModel.driveClientId.collectAsState()
    val driveAccountEmail by backupViewModel.driveAccountEmail.collectAsState()
    val latestDriveBackup by backupViewModel.latestDriveBackup.collectAsState()
    val driveAuthUrl by backupViewModel.driveAuthUrl.collectAsState()
    var spotifyExpanded by rememberSaveable { mutableStateOf(false) }
    var spotifyLink by rememberSaveable { mutableStateOf("") }
    var driveExpanded by rememberSaveable { mutableStateOf(false) }
    var driveClientIdText by rememberSaveable { mutableStateOf("") }
    val context = LocalContext.current

    val createBackupDoc = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri -> uri?.let { backupViewModel.writePendingExport(it) } }
    val openBackupDoc = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri -> uri?.let { backupViewModel.importLocalBackup(it) } }
    val openImportDoc = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        uri?.let { backupViewModel.importFile(it, backupViewModel.pickedFileName(it)) }
    }

    // A backup with no export folder waits for a save location.
    LaunchedEffect(pendingExport) {
        val pending = pendingExport ?: return@LaunchedEffect
        createBackupDoc.launch(pending.first)
    }
    // A Drive sign-in URL opens in the user's browser (Google
    // blocks sign-in inside an app WebView). The redirect comes
    // back to the app as verieon://drive-callback.
    LaunchedEffect(driveAuthUrl) {
        val url = driveAuthUrl ?: return@LaunchedEffect
        backupViewModel.clearDriveAuthUrl()
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        }.onFailure {
            backupViewModel.clearDriveAuthUrl()
        }
    }
    // Keep the Drive client-ID field in sync with the stored value.
    LaunchedEffect(driveClientId) {
        if (driveClientIdText.isEmpty()) driveClientIdText = driveClientId
    }

    ActionRow(
        title = "Local backup",
        subtitle = "Save liked songs, playlists, history and settings to a file",
        buttonText = "Back up",
        onClick = { backupViewModel.exportLocalBackup() },
    )
    Spacer(modifier = Modifier.height(16.dp))
    ActionRow(
        title = "Import local backup",
        subtitle = "Restore from a Verieon backup file",
        buttonText = "Import",
        onClick = { openBackupDoc.launch(arrayOf("application/json", "*/*")) },
    )
    Spacer(modifier = Modifier.height(16.dp))
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { spotifyExpanded = !spotifyExpanded }
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text("Import from Spotify", style = MaterialTheme.typography.bodyLarge)
            Text(
                if (spotifyAccountName != null) {
                    "Connected as $spotifyAccountName — paste a playlist link"
                } else {
                    "Needs Spotify connected (Account → Spotify), or use a Spotify export file"
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(
            if (spotifyExpanded) "Hide" else "Open",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.primary,
        )
    }
    if (spotifyExpanded) {
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedTextField(
            value = spotifyLink,
            onValueChange = { spotifyLink = it },
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("Paste a Spotify playlist link") },
            singleLine = true,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = { backupViewModel.importSpotifyLink(spotifyLink) },
                enabled = spotifyLink.isNotBlank() && !busy,
            ) { Text("Import link") }
            OutlinedButton(
                onClick = { openImportDoc.launch(arrayOf("*/*")) },
                enabled = !busy,
            ) { Text("Pick export file") }
        }
        Text(
            "No Spotify account? In Spotify: Settings → Privacy → Download your data, " +
                "then pick the playlist JSON here — no sign-in needed.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    Spacer(modifier = Modifier.height(16.dp))
    ActionRow(
        title = "Import from file",
        subtitle = "Import an .m3u, .csv or Spotify export file as a playlist",
        buttonText = "Pick file",
        onClick = { openImportDoc.launch(arrayOf("*/*")) },
    )
    Spacer(modifier = Modifier.height(16.dp))
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable {
                driveExpanded = !driveExpanded
                if (!driveExpanded) return@clickable
                backupViewModel.refreshLatestDriveBackup()
            }
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text("Google Drive backup", style = MaterialTheme.typography.bodyLarge)
            Text(
                when {
                    driveAccountEmail != null -> "Signed in as $driveAccountEmail"
                    driveClientId.isBlank() -> "Needs a one-time Google setup — tap for the steps"
                    else -> "Not signed in — tap to sign in"
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(
            if (driveExpanded) "Hide" else "Open",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.primary,
        )
    }
    if (driveExpanded) {
        Spacer(modifier = Modifier.height(8.dp))
        if (driveClientId.isBlank()) {
            Text(
                "Verieon has no Google developer account, so Drive backup uses YOUR " +
                    "own Google Cloud project (free, 5 minutes, once):\n" +
                    "1. Open console.cloud.google.com and create a project.\n" +
                    "2. APIs & Services → Library → enable “Google Drive API”.\n" +
                    "3. APIs & Services → Credentials → Create → OAuth client ID → Android.\n" +
                    "4. Package name: com.mozammil.verieon. Add the app's SHA-1 (from Settings → About).\n" +
                    "5. Copy the client ID below and save it — then sign in.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(8.dp))
        }
        OutlinedTextField(
            value = driveClientIdText,
            onValueChange = { driveClientIdText = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Google OAuth client ID") },
            placeholder = { Text("…apps.googleusercontent.com") },
            singleLine = true,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = { backupViewModel.setDriveClientId(driveClientIdText.trim()) },
                enabled = driveClientIdText.isNotBlank() &&
                    driveClientIdText.trim() != driveClientId,
            ) { Text("Save client ID") }
            OutlinedButton(
                onClick = { backupViewModel.startDriveSignIn() },
                enabled = driveClientId.isNotBlank() && driveAccountEmail == null && !busy,
            ) { Text("Sign in with Google") }
        }
        if (driveAccountEmail != null) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                "Latest Drive backup: ${latestDriveBackup ?: "none yet"}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { backupViewModel.driveBackupNow() },
                    enabled = !busy,
                ) { Text("Back up now") }
                OutlinedButton(
                    onClick = { backupViewModel.driveRestoreLatest() },
                    enabled = !busy,
                ) { Text("Restore latest") }
                OutlinedButton(
                    onClick = { backupViewModel.driveSignOut() },
                    enabled = !busy,
                ) { Text("Sign out") }
            }
            Text(
                "Backups live in Drive's private app folder — they never appear in your Drive files.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    if (busy) {
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            "Working…",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    ResultLine(lastResult)
}

/** One action row: title + explanation + a small button. */
@Composable
fun ActionRow(
    title: String,
    subtitle: String,
    buttonText: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        OutlinedButton(onClick = onClick) { Text(buttonText) }
    }
}

/** The ViewModel's last result line, when there is one. */
@Composable
fun ResultLine(result: String?) {
    if (result != null) {
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            result,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
