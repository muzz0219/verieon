package com.mozammil.octave.ui.history

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.History
import androidx.compose.material3.Divider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.mozammil.octave.domain.player.PlayerManager
import com.mozammil.octave.ui.common.EmptyState
import com.mozammil.octave.ui.common.SongOverflowMenu
import com.mozammil.octave.ui.common.SongRow
import com.mozammil.octave.ui.common.plural
import com.mozammil.octave.ui.library.LibraryViewModel

/**
 * History (Slice 2.3e rework): a dedicated screen for listening
 * history, reached from the top-bar History button (Home / Library)
 * and from the Library History row. A flat chronological list —
 * most recent first — from the Room `history` table, with play
 * counts per row. Tap a song to play it. Pause / clear history
 * comes later (Library slice / 3.4) — not this slice.
 *
 * The list UI is the same detail-list pattern PlaylistDetailScreen
 * already used for the "history" pseudo-playlist; this route is
 * that UI extracted into its own destination.
 */
@Composable
fun HistoryScreen(
    playerManager: PlayerManager,
    onBack: () -> Unit = {},
    libraryViewModel: LibraryViewModel = hiltViewModel(),
    modifier: Modifier = Modifier,
) {
    val entries by libraryViewModel.historyEntries.collectAsState()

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
                    text = "History",
                    style = MaterialTheme.typography.titleLarge,
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = plural(entries.size, "song"),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 56.dp),
            )
            Spacer(modifier = Modifier.height(8.dp))
        }
        if (entries.isEmpty()) {
            item {
                EmptyState(
                    title = "No history yet",
                    message = "Songs you play will show up here.",
                    icon = Icons.Filled.History,
                )
            }
        } else {
            itemsIndexed(entries, key = { _, entry -> entry.track.videoId }) { index, entry ->
                SongRow(
                    track = entry.track,
                    // Queue the whole history list from the tapped
                    // song, most recent first as shown.
                    onClick = {
                        playerManager.playQueue(entries.map { it.track }, index)
                    },
                    subtitleExtra = plural(entry.playCount, "play"),
                    trailingContent = { SongOverflowMenu(track = entry.track) },
                )
                Divider()
            }
        }
    }
}
