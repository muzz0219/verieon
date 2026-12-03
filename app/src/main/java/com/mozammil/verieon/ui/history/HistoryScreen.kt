package com.mozammil.verieon.ui.history

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.History
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Divider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.mozammil.verieon.domain.player.PlayerManager
import com.mozammil.verieon.ui.common.EmptyState
import com.mozammil.verieon.ui.common.SkinWashBackground
import com.mozammil.verieon.ui.common.SongOverflowMenu
import com.mozammil.verieon.ui.common.SongRow
import com.mozammil.verieon.ui.common.plural
import com.mozammil.verieon.ui.library.LibraryViewModel

/**
 * History (Slice 2.3e rework, expanded by the Library slice): a
 * dedicated screen for listening history, reached from the top-bar
 * History button (Home / Library) and from the Library History row.
 * A flat chronological list — most recent first — from the Room
 * `history` table, with play counts per row. Tap a song to play it.
 *
 * Library slice: **pause** and **clear** live here, wired to the
 * same `pause_listen_history` setting the Settings screen owns.
 * Pause stops new rows being written — [LibraryRepository.recordPlay]
 * (and recordComplete / recordSkip) return early while it is on —
 * and Clear deletes every history row after a confirm dialog. Likes,
 * playlists and downloads are untouched, and so is `ai_events`
 * (ARCHITECTURE.md §6.3: it is never pruned by the history setting).
 */
@Composable
fun HistoryScreen(
    playerManager: PlayerManager,
    onBack: () -> Unit = {},
    libraryViewModel: LibraryViewModel = hiltViewModel(),
    modifier: Modifier = Modifier,
) {
    val entries by libraryViewModel.historyEntries.collectAsState()
    val pauseHistory by libraryViewModel.pauseListenHistory.collectAsState()
    var showClearDialog by remember { mutableStateOf(false) }

    // Organisation pass, V4: the screen sits on the skin wash,
    // never plain black. This Box owns the incoming modifier.
    Box(modifier = modifier.fillMaxSize()) {
        SkinWashBackground()
        LazyColumn(
            modifier = Modifier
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
            // Organisation pass: the count aligns with the title
            // via the same Row structure as the header above — a
            // 48 dp spacer matching the back button — not a magic
            // 56 dp start padding.
            Row(verticalAlignment = Alignment.CenterVertically) {
                Spacer(modifier = Modifier.width(48.dp))
                Text(
                    text = plural(entries.size, "song"),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                ),
                shape = RoundedCornerShape(16.dp),
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Pause history",
                                style = MaterialTheme.typography.bodyLarge,
                            )
                            Text(
                                text = if (pauseHistory) {
                                    "Paused — new plays are not recorded."
                                } else {
                                    "New plays are recorded."
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = pauseHistory,
                            onCheckedChange = {
                                libraryViewModel.setPauseListenHistory(it)
                            },
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedButton(
                        enabled = entries.isNotEmpty(),
                        onClick = { showClearDialog = true },
                    ) { Text("Clear history") }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
        }
        if (entries.isEmpty()) {
            item {
                EmptyState(
                    title = "No history yet",
                    message = if (pauseHistory) {
                        "History is paused — turn it back on above and " +
                            "songs you play will show up here."
                    } else {
                        "Songs you play will show up here."
                    },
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

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            title = { Text("Clear history?") },
            text = {
                Text(
                    "This deletes all ${plural(entries.size, "song")} from " +
                        "your history. Likes, playlists and downloads " +
                        "are not affected.",
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        libraryViewModel.clearHistory()
                        showClearDialog = false
                    },
                ) { Text("Clear") }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) {
                    Text("Cancel")
                }
            },
        )
    }
}
