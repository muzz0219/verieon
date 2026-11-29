package com.mozammil.octave.ui.library

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Divider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.mozammil.octave.model.Track
import com.mozammil.octave.domain.player.PlayerManager
import com.mozammil.octave.ui.MainViewModel

@Composable
fun LibraryScreen(
    playerManager: PlayerManager,
    onSearchQuery: (String) -> Unit = {},
    mainViewModel: MainViewModel = hiltViewModel(),
    modifier: Modifier = Modifier,
) {
    val queue by mainViewModel.queue.collectAsState()
    val recentSearches by mainViewModel.recentSearches.collectAsState()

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
            Spacer(modifier = Modifier.height(20.dp))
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
            items(queue) { track: Track ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { playerManager.playTrack(track) }
                        .padding(vertical = 8.dp),
                ) {
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    Text(
                        text = track.artist,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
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
