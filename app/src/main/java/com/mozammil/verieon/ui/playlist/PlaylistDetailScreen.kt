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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Divider
import androidx.compose.material3.DropdownMenu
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.mozammil.verieon.data.innertube.ArtworkUrls
import com.mozammil.verieon.model.Track
import com.mozammil.verieon.ui.common.Artwork
import com.mozammil.verieon.ui.common.EmptyState
import com.mozammil.verieon.ui.common.ShufflePlayPills
import com.mozammil.verieon.ui.common.SkinWashBackground
import com.mozammil.verieon.ui.common.SongOverflowMenu
import com.mozammil.verieon.ui.common.SongRow
import com.mozammil.verieon.ui.common.TwoLineMenuItem
import com.mozammil.verieon.ui.common.formatDuration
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
    // Organisation pass, V4: every list screen here sits on the
    // skin wash, never plain black. The branches take a plain
    // Modifier — this Box owns the incoming one.
    Box(modifier = modifier.fillMaxSize()) {
        SkinWashBackground()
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
            // v1.2 queue work (Dec 2026): the Shuffle / Play
            // header pills + the header menu (Add to queue /
            // Download all) above the liked list.
            onPlayAll = { viewModel.playAll(viewModel.likedSongs.value) },
            onShuffleAll = { viewModel.playShuffled(viewModel.likedSongs.value) },
            onAddAllToQueue = { viewModel.enqueueAll(viewModel.likedSongs.value) },
            onDownloadAll = { viewModel.downloadAll(viewModel.likedSongs.value) },
            modifier = Modifier,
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
            modifier = Modifier,
        )
        "playlists" -> PlaylistsScreen(
            viewModel = viewModel,
            onPlaylistClick = onPlaylistClick,
            modifier = Modifier,
        )
        else -> {
            val userId = viewModel.userPlaylistId(playlistId)
            if (userId != null) {
                UserPlaylistScreen(
                    playlistId = userId,
                    viewModel = viewModel,
                    onTrackClick = onTrackClick,
                    onPlaylistDeleted = onPlaylistDeleted,
                    modifier = Modifier,
                )
            } else if (playlistId.startsWith("VL") || playlistId.startsWith("PL")) {
                // Slice 2.6: a YouTube Music playlist page (`VL…` /
                // `PL…` browseId) opened from a Home shelf or a
                // search result — real tracks from `/browse`.
                YtPlaylistScreen(
                    browseId = playlistId,
                    viewModel = viewModel,
                    onTrackClick = onTrackClick,
                    modifier = Modifier,
                )
            } else {
                Column(
                    modifier = Modifier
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
            val playlistDetail = detail
            if (playlistDetail != null) TrackListScreen(
                title = playlistDetail.title,
                tracks = viewModel.ytPlaylistTracks,
                emptyTitle = "No songs in this playlist",
                emptyMessage = "YouTube Music returned this playlist with no tracks.",
                onTrackClick = { track, index ->
                    viewModel.playQueue(viewModel.ytPlaylistTracks.value, index)
                    onTrackClick(track)
                },
                // Organisation pass, V2: chart / YT playlists get
                // the AlbumScreen-style header (art + info + Play
                // all + Download all), rank numbers and 2-line
                // titles. Liked / History keep the plain list.
                showRank = true,
                headerArtUrl = playlistDetail.thumbnailUrl,
                info = playlistDetail.info,
                onPlayAll = { viewModel.playAll(viewModel.ytPlaylistTracks.value) },
                onDownloadAll = { viewModel.downloadAll(viewModel.ytPlaylistTracks.value) },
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
 *
 * Organisation pass, V2: when [showRank] is set (chart / YT
 * playlists) the list gets the AlbumScreen-style centred header —
 * playlist art ([headerArtUrl], falling back to the first track's
 * art) + title + [info] line + count — Play all + Download all
 * ([onPlayAll] / [onDownloadAll]), rank numbers as the rows'
 * leading content, and 2-line titles. Liked / History pass none of
 * these and keep the plain 1-line list with no ranks.
 */
@Composable
private fun TrackListScreen(
    title: String,
    tracks: StateFlow<List<Track>>,
    emptyTitle: String,
    emptyMessage: String,
    onTrackClick: (Track, Int) -> Unit,
    modifier: Modifier = Modifier,
    showRank: Boolean = false,
    headerArtUrl: String? = null,
    info: String? = null,
    onPlayAll: (() -> Unit)? = null,
    onDownloadAll: (() -> Unit)? = null,
    /**
     * v1.2 queue work (Dec 2026): the Liked Songs header pills +
     * menu. [onShuffleAll] shuffle-plays the list, [onAddAllToQueue]
     * appends it to the bottom of the queue. History passes none
     * of these and keeps the plain header.
     */
    onShuffleAll: (() -> Unit)? = null,
    onAddAllToQueue: (() -> Unit)? = null,
) {
    val trackList by tracks.collectAsState()
    var showHeaderMenu by remember { mutableStateOf(false) }
    // The header art falls back to the first track's art when the
    // playlist itself has none; this is read here (not in the
    // caller) so it updates when the tracks arrive.
    val headerArt = headerArtUrl ?: trackList.firstOrNull()?.thumbnailUrl
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp, vertical = 16.dp),
    ) {
        item {
            if (showRank) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Artwork(
                        url = ArtworkUrls.highResArtworkUrl(headerArt, null),
                        modifier = Modifier.size(200.dp),
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = title,
                        style = MaterialTheme.typography.headlineSmall,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (!info.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = info,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = plural(trackList.size, "song"),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    if (onPlayAll != null) {
                        Button(
                            onClick = onPlayAll,
                            enabled = trackList.isNotEmpty(),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("Play all")
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                    if (onDownloadAll != null) {
                        OutlinedButton(
                            onClick = onDownloadAll,
                            enabled = trackList.isNotEmpty(),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("Download all")
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                }
            } else {
                // v1.2 queue work (Dec 2026): the Liked Songs
                // header — title + header 3-dot menu, the
                // "N songs · total duration" line, then the
                // Shuffle (grey) + Play (accent) pills above the
                // list. The menu and pills only appear when their
                // actions are passed (Liked Songs); History keeps
                // the plain title + count, now with the total
                // duration too.
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.weight(1f),
                    )
                    if (onAddAllToQueue != null || onDownloadAll != null) {
                        Box {
                            IconButton(onClick = { showHeaderMenu = true }) {
                                Icon(
                                    imageVector = Icons.Default.MoreVert,
                                    contentDescription = "More options",
                                )
                            }
                            DropdownMenu(
                                expanded = showHeaderMenu,
                                onDismissRequest = { showHeaderMenu = false },
                            ) {
                                if (onAddAllToQueue != null) {
                                    TwoLineMenuItem(
                                        title = "Add to queue",
                                        subtitle = "Add to the bottom of your queue",
                                        onClick = {
                                            showHeaderMenu = false
                                            onAddAllToQueue()
                                        },
                                    )
                                }
                                if (onDownloadAll != null) {
                                    TwoLineMenuItem(
                                        title = "Download",
                                        subtitle = "Download all songs for offline playback",
                                        onClick = {
                                            showHeaderMenu = false
                                            onDownloadAll()
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                val totalSeconds = trackList.sumOf { it.durationSeconds ?: 0L }
                Text(
                    text = if (totalSeconds > 0) {
                        "${plural(trackList.size, "song")} · " +
                            formatDuration(totalSeconds)
                    } else {
                        plural(trackList.size, "song")
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if ((onPlayAll != null || onShuffleAll != null) && trackList.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(12.dp))
                    ShufflePlayPills(
                        enabled = trackList.isNotEmpty(),
                        onShuffle = { onShuffleAll?.invoke() },
                        onPlay = { onPlayAll?.invoke() },
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
            }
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
                    leadingContent = if (showRank) {
                        {
                            Text(
                                text = "${index + 1}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.widthIn(min = 28.dp),
                                textAlign = TextAlign.Center,
                            )
                        }
                    } else {
                        null
                    },
                    titleMaxLines = if (showRank) 2 else 1,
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
                    // Organisation pass, P1: the same 56 dp art tile
                    // Library playlist rows use, so the two playlist
                    // lists speak the same language. User playlists
                    // have no art of their own — Artwork renders its
                    // placeholder for a null url.
                    Artwork(url = null, modifier = Modifier.size(56.dp))
                    Spacer(modifier = Modifier.width(12.dp))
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
