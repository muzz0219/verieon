package com.mozammil.octave.ui.search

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import coil.compose.AsyncImage
import com.mozammil.octave.model.AlbumResult
import com.mozammil.octave.model.ArtistResult
import com.mozammil.octave.model.Track
import com.mozammil.octave.ui.common.Artwork
import com.mozammil.octave.ui.common.SectionHeader
import com.mozammil.octave.ui.common.SongOverflowMenu
import com.mozammil.octave.ui.common.SongRow

/**
 * Search: songs / artists / albums. Song rows play (via the ViewModel),
 * artist and album rows open their detail pages (Slice 2.1).
 */
@Composable
fun SearchScreen(
    viewModel: SearchViewModel = hiltViewModel(),
    initialQuery: String = "",
    onTrackClick: (Track) -> Unit,
    onArtistClick: (String) -> Unit = {},
    onAlbumClick: (String) -> Unit = {},
) {
    val query by viewModel.query.collectAsState()
    val results by viewModel.results.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    val error by viewModel.error.collectAsState()

    var text by rememberSaveable { mutableStateOf(initialQuery) }
    var autoSearched by rememberSaveable { mutableStateOf(false) }

    // Prefill from initialQuery and run it once, on first composition.
    LaunchedEffect(initialQuery) {
        if (!autoSearched && initialQuery.isNotBlank()) {
            autoSearched = true
            viewModel.search(initialQuery)
        }
    }

    fun submit() {
        if (text.isNotBlank()) viewModel.search(text)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        OutlinedTextField(
            value = text,
            onValueChange = { text = it },
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            placeholder = { Text("Search songs, artists, albums") },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { submit() }),
        )

        when {
            isLoading && results == null -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator()
                }
            }
            error != null -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(error ?: "Search failed", color = MaterialTheme.colorScheme.error)
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(onClick = { viewModel.search(query) }) {
                        Text("Retry")
                    }
                }
            }
            results == null -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "Search for songs, artists, and albums",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            results!!.songs.isEmpty() &&
                results!!.artists.isEmpty() &&
                results!!.albums.isEmpty() -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("No results found for \"$query\"")
                }
            }
            else -> {
                val result = results!!
                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    if (result.songs.isNotEmpty()) {
                        item {
                            SectionHeader(
                                title = "Songs",
                                actionLabel = "Play all",
                                onAction = { viewModel.playAll(result.songs) },
                            )
                        }
                        items(result.songs, key = { it.videoId }) { track ->
                            SongRow(
                                track = track,
                                onClick = {
                                    viewModel.playTrack(track)
                                    onTrackClick(track)
                                },
                                modifier = Modifier.padding(horizontal = 16.dp),
                                trailingContent = { SongOverflowMenu(track = track) },
                            )
                        }
                    }
                    if (result.artists.isNotEmpty()) {
                        item { SectionHeader(title = "Artists") }
                        items(result.artists, key = { it.browseId }) { artist ->
                            ArtistRow(
                                artist = artist,
                                onClick = { onArtistClick(artist.browseId) },
                            )
                        }
                    }
                    if (result.albums.isNotEmpty()) {
                        item { SectionHeader(title = "Albums") }
                        items(result.albums, key = { it.browseId }) { album ->
                            AlbumRow(
                                album = album,
                                onClick = { onAlbumClick(album.browseId) },
                            )
                        }
                    }
                    item { Spacer(modifier = Modifier.height(16.dp)) }
                }
            }
        }
    }
}

@Composable
private fun ArtistRow(artist: ArtistResult, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AsyncImage(
            model = artist.thumbnailUrl,
            contentDescription = null,
            modifier = Modifier
                .size(56.dp)
                .clip(CircleShape),
            contentScale = ContentScale.Crop,
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column {
            Text(
                artist.name,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                "Artist",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun AlbumRow(album: AlbumResult, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Artwork(url = album.thumbnailUrl, modifier = Modifier.size(56.dp))
        Spacer(modifier = Modifier.width(12.dp))
        Column {
            Text(
                album.title,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                album.artist,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
