package com.mozammil.octave.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Divider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.mozammil.octave.domain.player.PlayerManager
import com.mozammil.octave.model.Track
import com.mozammil.octave.ui.MainViewModel
import com.mozammil.octave.ui.common.Artwork
import com.mozammil.octave.ui.common.EmptyState
import com.mozammil.octave.ui.common.SongOverflowMenu
import com.mozammil.octave.ui.common.SongRow
import com.mozammil.octave.ui.common.plural

/**
 * Library (ARCHITECTURE.md §5): Liked Songs / Playlists / Downloads /
 * History as artwork-led cards with live counts (Slice 2.3 — Downloads
 * is now a real count from the `downloads` table), then Recently
 * played, the live queue and recent searches.
 *
 * Slice 2.3b polish (phone verdict): the section rows lead with real
 * artwork — the first liked / recently-played track's thumbnail, the
 * same treatment the history rows already had — and empty sections
 * get a proper toned empty-state card with a CTA instead of bare
 * "0 songs" rows on black. Counts use [plural], so "1 songs" can
 * never appear.
 */
@Composable
fun LibraryScreen(
    playerManager: PlayerManager,
    onSearchQuery: (String) -> Unit = {},
    onPlaylistClick: (String) -> Unit = {},
    onDownloadsClick: () -> Unit = {},
    onGoToSearch: () -> Unit = {},
    onSettingsClick: () -> Unit = {},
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
    val recentLiked by libraryViewModel.recentLiked.collectAsState()
    val recentHistory by libraryViewModel.recentHistory.collectAsState()

    val everythingEmpty = likedCount == 0 && playlistCount == 0 &&
        downloadCount == 0 && historyCount == 0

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

        if (everythingEmpty) {
            item {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    ),
                    shape = RoundedCornerShape(16.dp),
                ) {
                    EmptyState(
                        title = "Your library is empty",
                        message = "Songs you like will live here — tap the heart " +
                            "on any song, or search for something to play.",
                        icon = Icons.Filled.Favorite,
                        actionLabel = "Find a song",
                        onAction = onGoToSearch,
                    )
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }

        item {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                ),
                shape = RoundedCornerShape(16.dp),
            ) {
                Column(modifier = Modifier.padding(vertical = 4.dp)) {
                    LibraryRow(
                        icon = Icons.Filled.Favorite,
                        title = "Liked Songs",
                        countText = countText(likedCount, "song"),
                        artworkUrl = recentLiked.firstOrNull()?.thumbnailUrl,
                        onClick = { onPlaylistClick("liked") },
                    )
                    Divider(modifier = Modifier.padding(horizontal = 16.dp))
                    LibraryRow(
                        icon = Icons.Filled.QueueMusic,
                        title = "Playlists",
                        countText = countText(playlistCount, "playlist"),
                        artworkUrl = null,
                        onClick = { onPlaylistClick("playlists") },
                    )
                    Divider(modifier = Modifier.padding(horizontal = 16.dp))
                    LibraryRow(
                        icon = Icons.Filled.Download,
                        title = "Downloads",
                        countText = countText(downloadCount, "song"),
                        artworkUrl = null,
                        onClick = onDownloadsClick,
                    )
                    Divider(modifier = Modifier.padding(horizontal = 16.dp))
                    LibraryRow(
                        icon = Icons.Filled.History,
                        title = "History",
                        countText = countText(historyCount, "song"),
                        artworkUrl = recentHistory.firstOrNull()?.thumbnailUrl,
                        onClick = { onPlaylistClick("history") },
                    )
                }
            }
            Spacer(modifier = Modifier.height(24.dp))
        }

        // Slice 2.3e — Settings' proper home. The pill nav's ⋮ overflow
        // popup is deleted (it floated over the mini-player); Settings
        // is now a labelled row here, a normal nav push to the Settings
        // route, which hides pill + mini-player — so it can never cover
        // the mini-player. This is the app's only Settings entry point
        // from the main tabs (ARCHITECTURE.md §5).
        item {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                ),
                shape = RoundedCornerShape(16.dp),
            ) {
                Column(modifier = Modifier.padding(vertical = 4.dp)) {
                    LibrarySettingsRow(onClick = onSettingsClick)
                }
            }
            Spacer(modifier = Modifier.height(24.dp))
        }

        item {
            Text(
                text = "Recently played",
                style = MaterialTheme.typography.titleMedium,
            )
            Spacer(modifier = Modifier.height(12.dp))
        }

        if (recentHistory.isEmpty()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    ),
                    shape = RoundedCornerShape(16.dp),
                ) {
                    EmptyState(
                        title = "No history yet",
                        message = "Songs you play will show up here.",
                        icon = Icons.Filled.History,
                        actionLabel = "Find a song",
                        onAction = onGoToSearch,
                    )
                }
                Spacer(modifier = Modifier.height(24.dp))
            }
        } else {
            item {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(end = 4.dp),
                ) {
                    items(recentHistory, key = { it.videoId }) { track ->
                        Column(
                            modifier = Modifier
                                .width(112.dp)
                                .clickable { playerManager.playTrack(track) },
                        ) {
                            Artwork(
                                url = track.thumbnailUrl,
                                modifier = Modifier.size(112.dp),
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = track.title,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = track.artist,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(24.dp))
            }
        }

        item {
            Text(
                text = "Up next",
                style = MaterialTheme.typography.titleMedium,
            )
            Spacer(modifier = Modifier.height(8.dp))
        }

        if (queue.isEmpty()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    ),
                    shape = RoundedCornerShape(16.dp),
                ) {
                    EmptyState(
                        title = "Your queue is empty",
                        message = "Search for a song and tap play to start listening.",
                        icon = Icons.Filled.QueueMusic,
                        actionLabel = "Find a song",
                        onAction = onGoToSearch,
                    )
                }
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

/** "0 songs" never shows — an empty section says so in words. */
private fun countText(count: Int, singular: String): String =
    if (count == 0) "No ${singular}s yet" else plural(count, singular)

/**
 * Settings' home (Slice 2.3e): a labelled gear row in Library, a plain
 * nav push to the Settings route. `internal` so the regression test
 * can compose it without Hilt (the full LibraryScreen needs
 * hiltViewModel()).
 */
@Composable
internal fun LibrarySettingsRow(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LibraryRow(
        icon = Icons.Filled.Settings,
        title = "Settings",
        countText = "Playback, downloads & more",
        artworkUrl = null,
        onClick = onClick,
        // Merge the row's text + icon into one accessible node, so the
        // whole row is one TalkBack target (and one test-click target),
        // the same pattern IconButton uses for its icon.
        modifier = modifier.semantics(mergeDescendants = true) {},
    )
}

@Composable
private fun LibraryRow(
    icon: ImageVector,
    title: String,
    countText: String,
    artworkUrl: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (artworkUrl.isNullOrBlank()) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
        } else {
            Artwork(url = artworkUrl, modifier = Modifier.size(56.dp))
        }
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
}
