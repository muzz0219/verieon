package com.mozammil.verieon.ui.playlist

import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Divider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.mozammil.verieon.model.Track
import com.mozammil.verieon.ui.common.EmptyState
import com.mozammil.verieon.ui.common.SongOverflowMenu
import com.mozammil.verieon.ui.common.SongRow
import com.mozammil.verieon.ui.common.plural
import kotlinx.coroutines.flow.StateFlow

/**
 * Playlist detail (Slice 2.2, ARCHITECTURE.md §5): real data.
 * Liked Songs / History list their tracks; Playlists lists the user's
 * playlists with create; a user playlist shows its tracks with
 * play-all, download-all (Slice 2.3), add/remove, rename and delete.
 * A YouTube Music playlist (`VL…`/`PL…` browseId, Slice 2.6) shows
 * its tracks from `/browse`, with play-all.
 */
@Composable
fun PlaylistDetailScreen(
    playlistId: String,
    onPlaylistClick: (String) -> Unit = {},
    onTrackClick: (Track) -> Unit = {},
    onPlaylistDeleted: () -> Unit = {},
    viewModel: PlaylistViewModel = hiltViewModel(),
    modifier: Modifier = Modifier,
) {
    when (playlistId) {
        "liked" -> TrackListScreen(
            title = "Liked Songs",
            tracks = viewModel.likedSongs,
            emptyTitle = "No liked songs yet",
            emptyMessage = "Tap the heart on the player or the Like option " +
                "on any song to save it here.",
            onTrackClick = { track, index ->
                viewModel.playQueue(viewModel.likedSongs.value, index)
                onTrackClick(track)
            },
            modifier = modifier,
        )
        "history" -> TrackListScreen(
            title = "History",
            tracks = viewModel.history,
            emptyTitle = "No listening history yet",
            emptyMessage = "Songs you play will show up here, newest first.",
            onTrackClick = { track, index ->
                viewModel.playQueue(viewModel.history.value, index)
                onTrackClick(track)
            },
            modifier = modifier,
        )
        "playlists" -> PlaylistsScreen(
            viewModel = viewModel,
            onPlaylistClick = onPlaylistClick,
            modifier = modifier,
        )
        else -> {
            val userId = viewModel.userPlaylistId(playlistId)
            if (userId != null) {
                UserPlaylistScreen(
                    playlistId = userId,
                    viewModel = viewModel,
                    onTrackClick = onTrackClick,
                    onPlaylistDeleted = onPlaylistDeleted,
                    modifier = modifier,
                )
            } else if (playlistId.startsWith("VL") || playlistId.startsWith("PL")) {
                // Slice 2.6: a YouTube Music playlist page (`VL…` /
                // `PL…` browseId) opened from a Home shelf or a
                // search result — real tracks from `/browse`.
                YtPlaylistScreen(
                    browseId = playlistId,
                    viewModel = viewModel,
                    onTrackClick = onTrackClick,
                    modifier = modifier,
                )
            } else {
                Column(
                    modifier = modifier
                        .fillMaxSize()
                        .padding(horizontal = 20.dp, vertical = 16.dp),
                ) {
                    Text(text = "Playlist", style = MaterialTheme.typography.titleLarge)
                    Spacer(modifier = Modifier.height(8.dp))
                    EmptyState(
                        title = "Unknown playlist",
                        message = "This playlist could not be opened. " +
                            "Try opening it again from Home or Search.",
                    )
                }
            }
        }
    }
}

@Composable
private fun YtPlaylistScreen(
    browseId: String,
    viewModel: PlaylistViewModel,
    onTrackClick: (Track) -> Unit,
    modifier: Modifier = Modifier,
) {
    val detail by viewModel.ytPlaylist.collectAsState()
    val isLoading by viewModel.ytPlaylistLoading.collectAsState()
    val isError by viewModel.ytPlaylistError.collectAsState()

    LaunchedEffect(browseId) {
        viewModel.loadYtPlaylist(browseId)
    }

    when {
        isLoading && detail == null -> {
            Box(
                modifier = modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator()
            }
        }
        isError -> {
            Column(
                modifier = modifier
                    .fillMaxSize()
                    .padding(horizontal = 20.dp, vertical = 16.dp),
            ) {
                Text(text = "Playlist", style = MaterialTheme.typography.titleLarge)
                Spacer(modifier = Modifier.height(8.dp))
                EmptyState(
                    title = "Could not load this playlist",
                    message = "YouTube Music did not return this playlist. " +
                        "Check your connection and try again.",
                )
                Spacer(modifier = Modifier.height(12.dp))
                Button(onClick = { viewModel.loadYtPlaylist(browseId) }) {
                    Text("Retry")
                }
            }
        }
        detail != null -> {
            TrackListScreen(
                title = detail!!.title,
                tracks = viewModel.ytPlaylistTracks,
                emptyTitle = "No songs in this playlist",
                emptyMessage = "YouTube Music returned this playlist with no tracks.",
                onTrackClick = { track, index ->
                    viewModel.playQueue(viewModel.ytPlaylistTracks.value, index)
                    onTrackClick(track)
                },
                modifier = modifier,
            )
        }
    }
}

/**
 * Shared track list for Liked Songs / History / YouTube Music
 * playlists. The tap callback gets the tapped track AND its index,
 * so the caller can queue the whole list from that song instead of
 * playing one track with nothing after it.
 */
@Composable
private fun TrackListScreen(
    title: String,
    tracks: StateFlow<List<Track>>,
    emptyTitle: String,
    emptyMessage: String,
    onTrackClick: (Track, Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val trackList by tracks.collectAsState()
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp, vertical = 16.dp),
    ) {
        item {
            Text(text = title, style = MaterialTheme.typography.titleLarge)
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = plural(trackList.size, "song"),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(8.dp))
        }
        if (trackList.isEmpty()) {
            item {
                EmptyState(title = emptyTitle, message = emptyMessage)
            }
        } else {
            itemsIndexed(trackList, key = { _, track -> track.videoId }) { index, track ->
                SongRow(
                    track = track,
                    onClick = { onTrackClick(track, index) },
                    trailingContent = { SongOverflowMenu(track = track) },
                )
                Divider()
            }
        }
    }
}

@Composable
private fun PlaylistsScreen(
    viewModel: PlaylistViewModel,
    onPlaylistClick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val playlists by viewModel.playlists.collectAsState()
    var showCreateDialog by remember { mutableStateOf(false) }
    var newName by remember { mutableStateOf("") }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp, vertical = 16.dp),
    ) {
        item {
            Text(text = "Playlists", style = MaterialTheme.typography.titleLarge)
            Spacer(modifier = Modifier.height(12.dp))
            Button(onClick = { showCreateDialog = true }) {
                Text("New playlist")
            }
            Spacer(modifier = Modifier.height(8.dp))
        }
        if (playlists.isEmpty()) {
            item {
                EmptyState(
                    title = "No playlists yet",
                    message = "Create your first playlist, then add songs " +
                        "to it from any song's menu.",
                )
            }
        } else {
            items(playlists, key = { it.id }) { playlist ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onPlaylistClick(playlist.id.toString()) }
                        .padding(vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            playlist.name,
                            style = MaterialTheme.typography.bodyLarge,
                        )
                        Text(
                            plural(playlist.trackCount, "song"),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Icon(
                        imageVector = Icons.Filled.ChevronRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Divider()
            }
        }
    }

    if (showCreateDialog) {
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            title = { Text("New playlist") },
            text = {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    label = { Text("Playlist name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(
                    enabled = newName.isNotBlank(),
                    onClick = {
                        viewModel.createPlaylist(newName.trim())
                        newName = ""
                        showCreateDialog = false
                    },
                ) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = false }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun UserPlaylistScreen(
    playlistId: Long,
    viewModel: PlaylistViewModel,
    onTrackClick: (Track) -> Unit,
    onPlaylistDeleted: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val playlistFlow = remember(playlistId) { viewModel.playlist(playlistId) }
    val playlist by playlistFlow.collectAsState(initial = null)
    val tracksFlow = remember(playlistId) { viewModel.playlistTracks(playlistId) }
    val tracks by tracksFlow.collectAsState(initial = emptyList())

    // Go back once the playlist is deleted (the flow then emits null).
    var playlistLoaded by remember { mutableStateOf(false) }
    LaunchedEffect(playlist) {
        if (playlist != null) {
            playlistLoaded = true
        } else if (playlistLoaded) {
            onPlaylistDeleted()
        }
    }

    var showRenameDialog by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var renameText by remember { mutableStateOf("") }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp, vertical = 16.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = playlist?.name ?: "Playlist",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f),
                )
                IconButton(
                    onClick = {
                        renameText = playlist?.name ?: ""
                        showRenameDialog = true
                    },
                ) {
                    Icon(
                        imageVector = Icons.Filled.Edit,
                        contentDescription = "Rename playlist",
                    )
                }
                IconButton(onClick = { showDeleteDialog = true }) {
                    Icon(
                        imageVector = Icons.Filled.Delete,
                        contentDescription = "Delete playlist",
                    )
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = plural(tracks.size, "song"),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(12.dp))
            Button(
                onClick = { viewModel.playAll(tracks) },
                enabled = tracks.isNotEmpty(),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Play all")
            }
            Spacer(modifier = Modifier.height(8.dp))
            // Slice 2.3 (D1): one tap downloads the whole playlist
            // for offline listening (Wi-Fi-only still applies).
            OutlinedButton(
                onClick = { viewModel.downloadAll(tracks) },
                enabled = tracks.isNotEmpty(),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Download all")
            }
            Spacer(modifier = Modifier.height(8.dp))
        }
        if (tracks.isEmpty()) {
            item {
                EmptyState(
                    title = "No songs in this playlist yet",
                    message = "Add songs from any song's menu — " +
                        "tap the three dots, then Add to playlist.",
                )
            }
        } else {
            itemsIndexed(tracks, key = { _, track -> track.videoId }) { index, track ->
                SongRow(
                    track = track,
                    onClick = {
                        viewModel.playQueue(tracks, index)
                        onTrackClick(track)
                    },
                    trailingContent = {
                        SongOverflowMenu(
                            track = track,
                            onRemoveFromPlaylist = {
                                viewModel.removeFromPlaylist(playlistId, track.videoId)
                            },
                        )
                    },
                )
                Divider()
            }
        }
    }

    if (showRenameDialog) {
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            title = { Text("Rename playlist") },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    label = { Text("Playlist name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(
                    enabled = renameText.isNotBlank(),
                    onClick = {
                        viewModel.renamePlaylist(playlistId, renameText.trim())
                        showRenameDialog = false
                    },
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showRenameDialog = false }) { Text("Cancel") }
            },
        )
    }

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text("Delete playlist?") },
            text = {
                Text(
                    "“${playlist?.name ?: "This playlist"}” will be deleted. " +
                        "Liked songs and history are not affected.",
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deletePlaylist(playlistId)
                        showDeleteDialog = false
                    },
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) { Text("Cancel") }
            },
        )
    }
}
