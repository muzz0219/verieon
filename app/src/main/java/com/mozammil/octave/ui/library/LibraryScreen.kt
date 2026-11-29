package com.mozammil.octave.ui.library

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material3.Divider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.mozammil.octave.domain.player.PlayerManager
import com.mozammil.octave.model.Track
import com.mozammil.octave.ui.MainViewModel
import com.mozammil.octave.ui.common.SongOverflowMenu
import com.mozammil.octave.ui.common.SongRow

/**
 * Library (ARCHITECTURE.md §5): Liked Songs / Playlists / Downloads /
 * History as navigable rows with live counts (Slice 2.3 — Downloads
 * is now a real count from the `downloads` table), then the live
 * queue and recent searches.
 */
@Composable
fun LibraryScreen(
    playerManager: PlayerManager,
    onSearchQuery: (String) -> Unit = {},
    onPlaylistClick: (String) -> Unit = {},
    onDownloadsClick: () -> Unit = {},
    mainViewModel: MainViewModel = hiltViewModel(),
    libraryViewModel: LibraryViewModel = hiltViewModel(),
    modifier: Modifier = Modifier,
) {
    val queue by mainViewModel.queue.collectAsState()
    val recentSearches by mainViewModel.recentSearches.collectAsState()
    val likedCount by libraryViewModel.likedCount.collectAsState()
    val playlistCount by libraryViewModel.playlistCount.collectAsState()
    val downloadCount by libraryViewModel.downloadCount.collectAsState()
    val historyCount by libraryViewModel.historyCount.collectAsState()

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp, vertical = 16.dp),
    ) {
        item {
            Text(
                text = "Library",
                style = MaterialTheme.typography.titleLarge,
            )
            Spacer(modifier = Modifier.height(16.dp))
        }

        item {
            LibraryRow(
                icon = Icons.Filled.Favorite,
                title = "Liked Songs",
                countText = "$likedCount songs",
                onClick = { onPlaylistClick("liked") },
            )
            LibraryRow(
                icon = Icons.Filled.QueueMusic,
                title = "Playlists",
                countText = "$playlistCount playlists",
                onClick = { onPlaylistClick("playlists") },
            )
            LibraryRow(
                icon = Icons.Filled.Download,
                title = "Downloads",
                countText = "$downloadCount songs",
                onClick = onDownloadsClick,
            )
            LibraryRow(
                icon = Icons.Filled.History,
                title = "History",
                countText = "$historyCount songs",
                onClick = { onPlaylistClick("history") },
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = "Up next",
                style = MaterialTheme.typography.titleMedium,
            )
            Spacer(modifier = Modifier.height(8.dp))
        }

        if (queue.isEmpty()) {
            item {
                Text(
                    text = "Your queue is empty — search for a song and tap play to start listening.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            items(queue, key = { it.videoId }) { track: Track ->
                SongRow(
                    track = track,
                    onClick = { playerManager.playTrack(track) },
                    trailingContent = { SongOverflowMenu(track = track) },
                )
                Divider()
            }
        }

        item {
            Spacer(modifier = Modifier.height(24.dp))
            Text(
                text = "Recently searched",
                style = MaterialTheme.typography.titleMedium,
            )
            Spacer(modifier = Modifier.height(8.dp))
        }

        if (recentSearches.isEmpty()) {
            item {
                Text(
                    text = "No recent searches yet. Your last 10 searches will show up here.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            items(recentSearches) { search ->
                Text(
                    text = search.query,
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSearchQuery(search.query) }
                        .padding(vertical = 10.dp),
                )
                Divider()
            }
        }
    }
}

@Composable
private fun LibraryRow(
    icon: ImageVector,
    title: String,
    countText: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
        )
        Column(modifier = Modifier.weight(1f).padding(start = 16.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(
                countText,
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
