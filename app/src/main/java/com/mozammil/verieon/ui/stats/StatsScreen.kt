package com.mozammil.verieon.ui.stats

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Divider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.mozammil.verieon.domain.player.PlayerManager
import com.mozammil.verieon.ui.common.EmptyState
import com.mozammil.verieon.ui.common.SongRow
import com.mozammil.verieon.ui.common.plural
import com.mozammil.verieon.ui.library.LibraryViewModel

/**
 * Stats (Slice 2.3e rework): a minimal, REAL stats screen from the
 * Room `history` table — nothing faked, nothing placeholder. Top
 * tracks and top artists ranked by play count, all-time. Selectable
 * periods + Wrapped live in 3.1, which expands this screen (see
 * ARCHITECTURE.md §13). Tap a top track to play it.
 */
@Composable
fun StatsScreen(
    playerManager: PlayerManager,
    onBack: () -> Unit = {},
    // 1 Dec 2026 (user order): Diagnostics lives here now — the
    // top-bar ⋮ overflow is gone (it crowded the "Verieon" wordmark
    // to "Ve..."), and the Stats icon sits next to Listen Together.
    onDiagnosticsClick: () -> Unit = {},
    libraryViewModel: LibraryViewModel = hiltViewModel(),
    modifier: Modifier = Modifier,
) {
    val entries by libraryViewModel.historyEntries.collectAsState()

    // All-time ranking, computed in memory from the history rows —
    // no new query, no new table.
    val topTracks = remember(entries) {
        entries.sortedByDescending { it.playCount }.take(10)
    }
    val topArtists = remember(entries) {
        entries.groupBy { it.track.artist }
            .map { (artist, list) -> artist to list.sumOf { it.playCount } }
            .sortedByDescending { (_, plays) -> plays }
            .take(10)
    }
    val totalPlays = remember(entries) { entries.sumOf { it.playCount } }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp, vertical = 16.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.Filled.ArrowBack,
                        contentDescription = "Back",
                    )
                }
                Text(
                    text = "Stats",
                    style = MaterialTheme.typography.titleLarge,
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
        }

        // Diagnostics lives on this screen now (see the param note
        // above): the crash log + its share action, one tap away.
        // It sits above the empty state on purpose — a fresh user
        // with no plays yet still needs the log.
        item {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                ),
                shape = RoundedCornerShape(16.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onDiagnosticsClick)
                        .padding(horizontal = 20.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Filled.BugReport,
                        contentDescription = null,
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Diagnostics",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold,
                            ),
                        )
                        Text(
                            text = "View and share the app log",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    Icon(
                        imageVector = Icons.Filled.ChevronRight,
                        contentDescription = null,
                    )
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
        }

        if (entries.isEmpty()) {
            item {
                EmptyState(
                    title = "No stats yet",
                    message = "Play some songs and your top tracks and " +
                        "artists will show up here.",
                    icon = Icons.Filled.BarChart,
                )
            }
            return@LazyColumn
        }

        item {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                ),
                shape = RoundedCornerShape(16.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 16.dp),
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = totalPlays.toString(),
                            style = MaterialTheme.typography.headlineMedium.copy(
                                fontWeight = FontWeight.Bold,
                            ),
                        )
                        Text(
                            text = "total plays",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = entries.size.toString(),
                            style = MaterialTheme.typography.headlineMedium.copy(
                                fontWeight = FontWeight.Bold,
                            ),
                        )
                        Text(
                            text = "different songs",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(24.dp))
        }

        item {
            Text(
                text = "Top tracks",
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                text = "All time",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(8.dp))
        }
        itemsIndexed(topTracks, key = { _, entry -> entry.track.videoId }) { index, entry ->
            val rank = index + 1
            SongRow(
                track = entry.track,
                // Queue the top-10 list from the tapped rank.
                onClick = {
                    playerManager.playQueue(topTracks.map { it.track }, index)
                },
                leadingContent = {
                    Text(
                        text = "$rank",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.width(28.dp),
                    )
                },
                subtitleExtra = plural(entry.playCount, "play"),
            )
            Divider()
        }

        item {
            Spacer(modifier = Modifier.height(24.dp))
            Text(
                text = "Top artists",
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                text = "All time",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(8.dp))
        }
        items(topArtists, key = { it.first }) { (artist, plays) ->
            val rank = topArtists.indexOfFirst { it.first == artist } + 1
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "$rank",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.width(28.dp),
                )
                Text(
                    text = artist,
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = plural(plays, "play"),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Divider()
        }
    }
}
