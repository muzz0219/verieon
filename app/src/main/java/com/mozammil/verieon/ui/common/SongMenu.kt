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
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Remove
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
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.mozammil.verieon.model.DownloadStatus
import com.mozammil.verieon.model.Track
import com.mozammil.verieon.ui.common.plural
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
    // Content #253 / #254 — block artist / dislike song states.
    val artistBlockedFlow = remember(track) { viewModel.isArtistBlocked(track) }
    val isArtistBlocked by artistBlockedFlow.collectAsState(initial = false)
    val dislikedFlow = remember(track.videoId) { viewModel.isDisliked(track.videoId) }
    val isDisliked by dislikedFlow.collectAsState(initial = false)
    var menuExpanded by remember { mutableStateOf(false) }
    var showAddDialog by remember { mutableStateOf(false) }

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
            // Content #253 — block this artist: their songs stop
            // appearing in Home, search and recommendations. The
            // match is by name here (song rows carry no channel ID).
            DropdownMenuItem(
                text = { Text(if (isArtistBlocked) "Unblock artist" else "Block artist") },
                onClick = {
                    if (isArtistBlocked) viewModel.unblockArtist(track)
                    else viewModel.blockArtist(track)
                    menuExpanded = false
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Filled.Delete,
                        contentDescription = null,
                    )
                },
            )
            // Content #254 — dislike this song: it leaves Smart Queue
            // picks and recommendations. Undo from Settings → Content.
            DropdownMenuItem(
                text = { Text(if (isDisliked) "Remove dislike" else "Dislike song") },
                onClick = {
                    if (isDisliked) viewModel.undislikeSong(track)
                    else viewModel.dislikeSong(track)
                    menuExpanded = false
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Filled.Close,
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
        }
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
