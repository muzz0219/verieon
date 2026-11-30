package com.mozammil.verieon.ui.library

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.PlaylistAdd
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/**
 * Library FAB (+) (organisation pass, §13.3 item 5): bottom-end on
 * every Library tab. Opens a bottom sheet with the two actions that
 * really work — Create playlist (the existing create flow, moved out
 * of the bottom of the Playlists list) and Import playlist (a real
 * YouTube Music playlist, opened through the existing
 * `browsePlaylist` route). Spotify import is deferred — it needs a
 * login, so it is a later slice, not a dead menu item here.
 */
@Composable
fun LibraryFab(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    FloatingActionButton(
        onClick = onClick,
        modifier = modifier,
    ) {
        Icon(
            imageVector = Icons.Filled.Add,
            contentDescription = "Add to library",
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryFabSheet(
    onDismiss: () -> Unit,
    onCreatePlaylist: () -> Unit,
    onImportPlaylist: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(modifier = Modifier.padding(bottom = 32.dp)) {
            FabSheetRow(
                icon = Icons.Filled.PlaylistAdd,
                title = "Create playlist",
                subtitle = "Start an empty playlist",
                onClick = onCreatePlaylist,
            )
            FabSheetRow(
                icon = Icons.Filled.Link,
                title = "Import playlist",
                subtitle = "Open a YouTube Music playlist link",
                onClick = onImportPlaylist,
            )
            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}

@Composable
private fun FabSheetRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(24.dp),
        )
        Spacer(modifier = Modifier.width(16.dp))
        Column {
            Text(text = title, style = MaterialTheme.typography.bodyLarge)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Create-playlist dialog — the same flow the old bottom-of-list
 *  field ran, now reached from the FAB. */
@Composable
fun CreatePlaylistDialog(
    onDismiss: () -> Unit,
    onCreate: (String) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Create playlist") },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Playlist name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank(),
                onClick = { onCreate(name.trim()) },
            ) { Text("Create") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

/**
 * Import-playlist dialog: paste a YouTube Music playlist link. The
 * link's `list=` id becomes a `VL…` browseId and opens through the
 * existing playlist route (`browsePlaylist`) — a real import, no
 * fake data. A link with no playlist id shows an honest error
 * instead of opening anything.
 */
@Composable
fun ImportPlaylistDialog(
    onDismiss: () -> Unit,
    onImport: (String) -> Unit,
) {
    var url by remember { mutableStateOf("") }
    var error by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Import playlist") },
        text = {
            Column {
                OutlinedTextField(
                    value = url,
                    onValueChange = {
                        url = it
                        error = false
                    },
                    label = { Text("YouTube Music playlist link") },
                    placeholder = { Text("music.youtube.com/playlist?list=…") },
                    singleLine = true,
                    isError = error,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (error) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "That link has no playlist in it — " +
                            "paste a playlist link (it contains list=…).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = url.isNotBlank(),
                onClick = {
                    val browseId = extractYoutubePlaylistId(url)
                    if (browseId == null) {
                        error = true
                    } else {
                        onImport(browseId)
                    }
                },
            ) { Text("Import") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

/**
 * Extract a YouTube Music playlist browseId from a pasted link or a
 * bare id. Accepts `list=` in any youtube.com / music.youtube.com /
 * youtu.be link, a bare `PL…` / `OLAK…` / `RD…` id (prefixed to the
 * `VL…` browseId the browse endpoint expects), and an id that
 * already starts with `VL`. Null when nothing playlist-shaped is
 * in the text.
 */
fun extractYoutubePlaylistId(text: String): String? {
    val trimmed = text.trim()
    if (trimmed.isEmpty()) return null
    val listParam = Regex("[?&]list=([A-Za-z0-9_-]+)")
        .find(trimmed)?.groupValues?.get(1)
    val rawId = listParam ?: trimmed
    if (rawId.startsWith("VL")) return rawId
    return if (Regex("^(PL|OLAK|RD|UU|LL|FL)[A-Za-z0-9_-]{4,}$").matches(rawId)) {
        "VL$rawId"
    } else {
        null
    }
}
