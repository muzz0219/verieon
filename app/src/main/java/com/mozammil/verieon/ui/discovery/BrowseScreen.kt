package com.mozammil.verieon.ui.discovery

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.mozammil.verieon.model.ShelfItem
import com.mozammil.verieon.ui.common.EmptyState
import com.mozammil.verieon.ui.common.ShelfRow
import com.mozammil.verieon.ui.common.ShelfShimmer
import com.mozammil.verieon.ui.common.SkinWashBackground

/**
 * Generic browse page (Slice 2.6): charts, new releases, and
 * mood/genre category pages. Same shelf rendering as Home; a tap on
 * a song plays it, a tap on an artist/album/playlist card opens it.
 */
@Composable
fun BrowseScreen(
    browseId: String,
    params: String?,
    title: String,
    viewModel: BrowseViewModel = hiltViewModel(),
    onArtistClick: (String) -> Unit = {},
    onAlbumClick: (String) -> Unit = {},
    onPlaylistClick: (String) -> Unit = {},
    onTrackClick: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val shelves by viewModel.shelves.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    val error by viewModel.error.collectAsState()

    LaunchedEffect(browseId, params) {
        viewModel.load(browseId, params)
    }

    fun onBrowseClick(item: ShelfItem) {
        val id = item.browseId ?: return
        when {
            item.isArtist -> onArtistClick(id)
            item.isAlbum -> onAlbumClick(id)
            item.isPlaylist -> onPlaylistClick(id)
            else -> onPlaylistClick(id)
        }
    }

    // Organisation pass, V4: the screen sits on the skin wash,
    // never plain black. This Box owns the incoming modifier.
    Box(modifier = modifier.fillMaxSize()) {
        SkinWashBackground()
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 16.dp),
        ) {
        item {
            Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontWeight = FontWeight.Bold,
                    ),
                )
            }
        }
        when {
            isLoading -> {
                item { ShelfShimmer() }
                item { ShelfShimmer() }
            }
            error != null -> {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            error ?: "Could not load this page",
                            color = MaterialTheme.colorScheme.error,
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Button(onClick = { viewModel.load(browseId, params) }) {
                            Text("Retry")
                        }
                    }
                }
            }
            shelves.isEmpty() -> {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(16.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        EmptyState(
                            title = "Nothing here yet",
                            message = "YouTube Music did not return any " +
                                "shelves for this page. Try again later.",
                        )
                    }
                }
            }
            else -> {
                // Organisation pass, A1/H1: skip empty shelves —
                // no orphaned label + blank row.
                items(shelves.filter { it.items.isNotEmpty() }, key = { it.title }) { shelf ->
                    ShelfRow(
                        shelf = shelf,
                        onSongClick = { item ->
                            item.toTrack()?.let { track ->
                                // Queue this shelf's songs from the
                                // tapped card (see AlbumScreen).
                                val shelfSongs = shelf.items.mapNotNull { it.toTrack() }
                                val index = shelfSongs.indexOfFirst {
                                    it.videoId == track.videoId
                                }
                                viewModel.playQueue(shelfSongs, index)
                                onTrackClick()
                            }
                        },
                        onBrowseClick = ::onBrowseClick,
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                }
            }
        }
        }
    }
}
