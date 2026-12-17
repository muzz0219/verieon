package com.mozammil.verieon.ui.common

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.mozammil.verieon.model.DownloadStatus
import com.mozammil.verieon.model.Track
import com.mozammil.verieon.ui.common.plural
import com.mozammil.verieon.ui.ringtone.RingtoneTrimmerDialog
import kotlinx.coroutines.launch

/**
 * Overflow menu for a song row (Slice 2.2, ARCHITECTURE.md §11):
 * Like/Unlike + Add to playlist, with an optional "Remove from
 * playlist" item on playlist detail screens. The add-to-playlist
 * picker also creates a new playlist inline.
 */
@Composable
fun SongOverflowMenu(
    track: Track,
    onRemoveFromPlaylist: (() -> Unit)? = null,
    viewModel: SongMenuViewModel = hiltViewModel(),
) {
    val likedFlow = remember(track.videoId) { viewModel.isLiked(track.videoId) }
    val isLiked by likedFlow.collectAsState(initial = false)
    val downloadFlow = remember(track.videoId) { viewModel.downloadState(track.videoId) }
    val downloadState by downloadFlow.collectAsState(initial = null)
    var menuExpanded by remember { mutableStateOf(false) }
    var showAddDialog by remember { mutableStateOf(false) }
    var showRingtoneDialog by remember { mutableStateOf(false) }
    val context = LocalContext.current

    Box {
        IconButton(onClick = { menuExpanded = true }) {
            Icon(
                imageVector = Icons.Filled.MoreVert,
                contentDescription = "More options for ${track.title}",
            )
        }
        DropdownMenu(
            expanded = menuExpanded,
            onDismissRequest = { menuExpanded = false },
        ) {
            DropdownMenuItem(
                text = { Text(if (isLiked) "Unlike" else "Like") },
                onClick = {
                    viewModel.toggleLike(track)
                    menuExpanded = false
                },
                leadingIcon = {
                    Icon(
                        imageVector = if (isLiked) {
                            Icons.Filled.Favorite
                        } else {
                            Icons.Outlined.FavoriteBorder
                        },
                        contentDescription = null,
                        tint = if (isLiked) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                },
            )
            DropdownMenuItem(
                text = { Text("Add to playlist") },
                onClick = {
                    menuExpanded = false
                    showAddDialog = true
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Filled.PlaylistAdd,
                        contentDescription = null,
                    )
                },
            )
            // Queue feature (redesign/queue-lyrics-queue): append to
            // the REAL player queue, or play right after the current
            // track. Neither starts playback — the song just joins
            // the queue the QueueSheet shows.
            DropdownMenuItem(
                text = { Text("Add to queue") },
                onClick = {
                    viewModel.enqueue(track)
                    menuExpanded = false
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.QueueMusic,
                        contentDescription = null,
                    )
                },
            )
            DropdownMenuItem(
                text = { Text("Play next") },
                onClick = {
                    viewModel.enqueueNext(track)
                    menuExpanded = false
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = null,
                    )
                },
            )
            // Slice 2.3: download for offline listening. The label
            // follows the state — Download / Pause / Resume / Retry /
            // Remove download — so the menu never promises what a tap
            // will not do.
            DropdownMenuItem(
                text = {
                    Text(
                        when (downloadState?.status) {
                            DownloadStatus.COMPLETED -> "Remove download"
                            DownloadStatus.DOWNLOADING -> "Pause download"
                            DownloadStatus.QUEUED -> "Pause download"
                            DownloadStatus.PAUSED -> "Resume download"
                            DownloadStatus.FAILED -> "Retry download"
                            null -> "Download"
                        },
                    )
                },
                onClick = {
                    viewModel.downloadAction(track, downloadState)
                    menuExpanded = false
                },
                leadingIcon = {
                    Icon(
                        imageVector = if (
                            downloadState?.status == DownloadStatus.COMPLETED
                        ) {
                            Icons.Filled.DownloadDone
                        } else {
                            Icons.Filled.Download
                        },
                        contentDescription = null,
                    )
                },
            )
            if (onRemoveFromPlaylist != null) {
                DropdownMenuItem(
                    text = { Text("Remove from playlist") },
                    onClick = {
                        menuExpanded = false
                        onRemoveFromPlaylist()
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.Remove,
                            contentDescription = null,
                        )
                    },
                )
            }
            // YT Music parity (audit 17 Dec): Start radio + Share
            // were missing from the overflow everywhere.
            DropdownMenuItem(
                text = { Text("Start radio") },
                onClick = {
                    viewModel.startRadio(track)
                    menuExpanded = false
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Filled.Radio,
                        contentDescription = null,
                    )
                },
            )
            DropdownMenuItem(
                text = { Text("Share") },
                onClick = {
                    menuExpanded = false
                    val send = android.content.Intent(
                        android.content.Intent.ACTION_SEND,
                    ).apply {
                        type = "text/plain"
                        putExtra(
                            android.content.Intent.EXTRA_TEXT,
                            "${track.title} — ${track.artist}\n" +
                                "https://music.youtube.com/watch?v=${track.videoId}",
                        )
                    }
                    runCatching {
                        context.startActivity(
                            android.content.Intent.createChooser(send, "Share song"),
                        )
                    }
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Filled.Share,
                        contentDescription = null,
                    )
                },
            )
            // Ringtone + trimmer: opens the trimmer for this song.
            // The dialog itself resolves the local file — a
            // stream-only song gets an honest "download it first"
            // state there, never a dead or fake menu item here.
            DropdownMenuItem(
                text = { Text("Set as ringtone…") },
                onClick = {
                    menuExpanded = false
                    showRingtoneDialog = true
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Filled.MusicNote,
                        contentDescription = null,
                    )
                },
            )
        }
    }

    if (showRingtoneDialog) {
        RingtoneTrimmerDialog(
            track = track,
            onDismiss = { showRingtoneDialog = false },
        )
    }

    if (showAddDialog) {
        AddToPlaylistDialog(
            track = track,
            onDismiss = { showAddDialog = false },
            viewModel = viewModel,
        )
    }
}

@Composable
fun AddToPlaylistDialog(
    track: Track,
    onDismiss: () -> Unit,
    viewModel: SongMenuViewModel = hiltViewModel(),
) {
    val playlists by viewModel.playlists.collectAsState()
    var newName by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add to playlist") },
        text = {
            Column {
                if (playlists.isEmpty()) {
                    Text(
                        "No playlists yet — create one below.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    LazyColumn(modifier = Modifier.heightIn(max = 240.dp)) {
                        items(playlists, key = { it.id }) { playlist ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        viewModel.addToPlaylist(playlist.id, track)
                                        onDismiss()
                                    }
                                    .padding(vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    playlist.name,
                                    style = MaterialTheme.typography.bodyLarge,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    plural(playlist.trackCount, "song"),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    label = { Text("New playlist name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = newName.isNotBlank(),
                onClick = {
                    val name = newName.trim()
                    scope.launch {
                        runCatching { viewModel.createPlaylistAndAdd(name, track) }
                        onDismiss()
                    }
                },
            ) { Text("Create") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}
