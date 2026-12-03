package com.mozammil.verieon.ui.home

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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.mozammil.verieon.domain.discovery.HomeShortcuts
import com.mozammil.verieon.model.HomeShortcut
import com.mozammil.verieon.ui.common.EmptyState

/**
 * Home shortcuts config (R-SHORTCUTS, Slice 2.6): shows the current
 * row (up to 6) with remove buttons, and offers the user's own
 * playlists plus the built-in browse destinations to add. Adding
 * at the cap or a duplicate is silently ignored — the button
 * disables instead.
 */
@Composable
fun ShortcutsScreen(
    viewModel: ShortcutsViewModel = hiltViewModel(),
    modifier: Modifier = Modifier,
) {
    val shortcuts by viewModel.shortcuts.collectAsState()
    val playlists by viewModel.playlists.collectAsState()
    val isFull = shortcuts.size >= HomeShortcuts.MAX_SHORTCUTS

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp, vertical = 16.dp),
    ) {
        item {
            Text(
                text = "Home shortcuts",
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontWeight = FontWeight.Bold,
                ),
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "${shortcuts.size} of ${HomeShortcuts.MAX_SHORTCUTS} — " +
                    "one-tap destinations at the top of Home.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(16.dp))
        }

        if (shortcuts.isEmpty()) {
            item {
                EmptyState(
                    title = "No shortcuts yet",
                    message = "Add your playlists, charts and moods " +
                        "below — they will show at the top of Home.",
                )
                Spacer(modifier = Modifier.height(16.dp))
            }
        } else {
            items(shortcuts, key = { it.kind.name + ":" + it.id }) { shortcut ->
                ShortcutRow(
                    shortcut = shortcut,
                    trailingLabel = "Remove",
                    onAction = { viewModel.removeShortcut(shortcut) },
                )
            }
            item { Spacer(modifier = Modifier.height(16.dp)) }
        }

        item {
            Text(
                text = "Add from your playlists",
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.Bold,
                ),
            )
            Spacer(modifier = Modifier.height(8.dp))
        }
        if (playlists.isEmpty()) {
            item {
                Text(
                    text = "No playlists yet — create one in the Library first.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(16.dp))
            }
        } else {
            items(playlists, key = { it.id }) { playlist ->
                val shortcut = viewModel.playlistShortcut(playlist)
                val added = viewModel.isAdded(shortcut, shortcuts)
                ShortcutRow(
                    shortcut = shortcut,
                    trailingLabel = if (added) "Added" else "Add",
                    actionEnabled = !added && !isFull,
                    onAction = { viewModel.addShortcut(shortcut) },
                )
            }
            item { Spacer(modifier = Modifier.height(16.dp)) }
        }

        item {
            Text(
                text = "Add from browse",
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.Bold,
                ),
            )
            Spacer(modifier = Modifier.height(8.dp))
        }
        items(
            viewModel.builtInDestinations,
            key = { it.kind.name + ":" + it.id },
        ) { shortcut ->
            val added = viewModel.isAdded(shortcut, shortcuts)
            ShortcutRow(
                shortcut = shortcut,
                trailingLabel = if (added) "Added" else "Add",
                actionEnabled = !added && !isFull,
                onAction = { viewModel.addShortcut(shortcut) },
            )
        }
    }
}

@Composable
private fun ShortcutRow(
    shortcut: HomeShortcut,
    trailingLabel: String,
    actionEnabled: Boolean = true,
    onAction: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                shortcut.title,
                style = MaterialTheme.typography.bodyLarge,
            )
            Text(
                when (shortcut.kind) {
                    com.mozammil.verieon.model.ShortcutKind.LOCAL_PLAYLIST -> "Your playlist"
                    com.mozammil.verieon.model.ShortcutKind.BROWSE -> "Browse page"
                    com.mozammil.verieon.model.ShortcutKind.MOODS -> "Moods & genres"
                    com.mozammil.verieon.model.ShortcutKind.CATEGORY -> "Mood / genre"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        IconButton(onClick = onAction, enabled = actionEnabled) {
            Icon(
                imageVector = if (trailingLabel == "Remove") {
                    Icons.Filled.Close
                } else {
                    Icons.Filled.Add
                },
                contentDescription = trailingLabel,
            )
        }
    }
}
