package com.mozammil.octave.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.mozammil.octave.model.ShelfItem
import com.mozammil.octave.ui.common.ShelfRow
import com.mozammil.octave.ui.common.ShelfShimmer
import java.util.Calendar

private fun greeting(): String {
    return when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
        in 5..11 -> "Good morning"
        in 12..16 -> "Good afternoon"
        in 17..21 -> "Good evening"
        else -> "Good night"
    }
}

/**
 * Home (ARCHITECTURE.md §5): greeting + real shelves from YouTube Music.
 * Tap a song → play; tap an artist/album/playlist card → its detail page.
 * When browse fails or returns empty, the greeting + quick-pick chips stay
 * as the fallback — Home never shows a bare error.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(
    viewModel: HomeViewModel = hiltViewModel(),
    onNavigateToSearch: (String) -> Unit,
    onArtistClick: (String) -> Unit = {},
    onAlbumClick: (String) -> Unit = {},
    onPlaylistClick: (String) -> Unit = {},
    onTrackClick: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val shelves by viewModel.shelves.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    val chips = listOf("Lo-fi", "Bollywood", "Workout", "Focus")

    fun onBrowseClick(item: ShelfItem) {
        val browseId = item.browseId ?: return
        when {
            item.isArtist -> onArtistClick(browseId)
            item.isAlbum -> onAlbumClick(browseId)
            item.isPlaylist -> onPlaylistClick(browseId)
            else -> onPlaylistClick(browseId)
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 16.dp),
    ) {
        item {
            Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp)) {
                Text(
                    text = greeting(),
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontWeight = FontWeight.Bold,
                    ),
                )
                Text(
                    text = "Octave",
                    style = MaterialTheme.typography.displayMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Search YouTube Music and play anything, ad-free.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        when {
            isLoading -> {
                item { ShelfShimmer() }
                item { ShelfShimmer() }
            }
            shelves.isNotEmpty() -> {
                items(shelves, key = { it.title }) { shelf ->
                    ShelfRow(
                        shelf = shelf,
                        onSongClick = { item ->
                            item.toTrack()?.let { track ->
                                viewModel.playTrack(track)
                                onTrackClick()
                            }
                        },
                        onBrowseClick = ::onBrowseClick,
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                }
            }
        }

        // Fallback / quick picks: always visible below the shelves (and
        // the whole screen when browse fails or returns empty).
        item {
            Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
                Text(
                    text = "Try something",
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontWeight = FontWeight.Bold,
                    ),
                )
                Spacer(modifier = Modifier.height(12.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    chips.forEach { chip ->
                        AssistChip(
                            onClick = { onNavigateToSearch(chip) },
                            label = { Text(chip) },
                        )
                    }
                }
            }
        }

        if (shelves.isEmpty() && !isLoading) {
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "How it works",
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Octave streams songs from YouTube Music through its " +
                                "public InnerTube API. Octave hosts no music itself — " +
                                "search for a song, tap it, and it plays.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}
