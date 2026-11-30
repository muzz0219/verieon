package com.mozammil.verieon.ui.artist

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.mozammil.verieon.data.innertube.ArtworkUrls
import com.mozammil.verieon.ui.platform.CanvasAnimation
import com.mozammil.verieon.ui.player.rememberArtworkColor
import com.mozammil.verieon.ui.skin.LocalSkin
import com.mozammil.verieon.ui.common.Artwork
import com.mozammil.verieon.ui.common.EmptyState
import com.mozammil.verieon.ui.common.SectionHeader
import com.mozammil.verieon.ui.common.ShelfRow
import com.mozammil.verieon.ui.common.SkinWashBackground
import com.mozammil.verieon.ui.common.SongOverflowMenu
import com.mozammil.verieon.ui.common.SongRow

/**
 * Album page (ARCHITECTURE.md §5): cover, title, artist, track list,
 * play-all. Tap a track → play it (and queue the rest of the album).
 */
@Composable
fun AlbumScreen(
    browseId: String,
    viewModel: AlbumViewModel = hiltViewModel(),
    onArtistClick: (String) -> Unit = {},
    onAlbumClick: (String) -> Unit = {},
    onTrackClick: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val detail by viewModel.detail.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    val error by viewModel.error.collectAsState()
    val albumCanvas by viewModel.albumCanvas.collectAsState()
    val canvasStyle by viewModel.canvasStyle.collectAsState()
    val isPlaying by viewModel.isPlaying.collectAsState()

    LaunchedEffect(browseId) { viewModel.load(browseId) }

    // Organisation pass, V4/A2: the detail content sits on the skin
    // wash, never plain black. The branches take a plain Modifier —
    // this Box owns the incoming one.
    Box(modifier = modifier.fillMaxSize()) {
        SkinWashBackground()
        when {
        isLoading && detail == null -> {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        }
        error != null && detail == null -> {
            EmptyState(
                title = "Could not load this album",
                message = error ?: "Check your connection and try again.",
                actionLabel = "Retry",
                onAction = { viewModel.load(browseId) },
                modifier = Modifier.fillMaxSize(),
            )
        }
        detail != null -> {
            val album = detail!!
            val skin = LocalSkin.current
            val artworkColor = rememberArtworkColor(
                url = album.thumbnailUrl,
                default = Color(skin.accentArgb),
            )
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                item {
                    // Content #219 — album canvas: the animated
                    // canvas fills the header behind the cover and
                    // buttons (artwork colour + skin accent), gated
                    // by the toggle. Motion follows play/pause.
                    Box(modifier = Modifier.fillMaxWidth()) {
                        if (albumCanvas) {
                            CanvasAnimation(
                                isPlaying = isPlaying,
                                style = canvasStyle,
                                primaryColor = artworkColor,
                                accentColor = Color(skin.accentArgb),
                                modifier = Modifier.matchParentSize(),
                            )
                        }
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                        Artwork(
                            // Slice 2.3d: hi-res header art (540 px),
                            // same helper as the Now Playing card.
                            url = ArtworkUrls.highResArtworkUrl(album.thumbnailUrl, null),
                            modifier = Modifier.size(200.dp),
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            album.title,
                            style = MaterialTheme.typography.headlineSmall,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            album.artist,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.primary,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.clickable(
                                enabled = album.artistBrowseId != null,
                                onClick = { album.artistBrowseId?.let(onArtistClick) },
                            ),
                        )
                        if (!album.info.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                album.info,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                            )
                        }
                        Spacer(modifier = Modifier.height(16.dp))
                        Button(
                            onClick = {
                                viewModel.playAll(album.tracks)
                                onTrackClick()
                            },
                            enabled = album.tracks.isNotEmpty(),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("Play all")
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        // Slice 2.3 (D1): one tap downloads the whole album.
                        OutlinedButton(
                            onClick = { viewModel.downloadAll(album.tracks) },
                            enabled = album.tracks.isNotEmpty(),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("Download album")
                        }
                        }
                    }
                }
                if (album.tracks.isNotEmpty()) {
                    item { SectionHeader(title = "Tracks") }
                    itemsIndexed(album.tracks, key = { _, track -> track.videoId }) { index, track ->
                        SongRow(
                            track = track,
                            onClick = {
                                viewModel.playQueue(album.tracks, index)
                                onTrackClick()
                            },
                            // Organisation pass, A3: tracks align
                            // with the 20 dp shelf rows, not 16 dp.
                            modifier = Modifier.padding(horizontal = 20.dp),
                            trailingContent = { SongOverflowMenu(track = track) },
                            leadingContent = {
                                Text(
                                    text = "${index + 1}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    // Organisation pass, A4: 28 dp min
                                    // width — a 3-digit number is
                                    // borderline at 24 dp.
                                    modifier = Modifier.widthIn(min = 28.dp),
                                    textAlign = TextAlign.Center,
                                )
                            },
                        )
                    }
                } else {
                    item {
                        EmptyState(
                            title = "No tracks found",
                            message = "YouTube Music did not return a track list for this album.",
                        )
                    }
                }
                // Organisation pass, A1: skip empty shelves (same
                // as the Home fix) — no orphaned label + blank row,
                // and no stray spacer after one.
                items(album.shelves.filter { it.items.isNotEmpty() }, key = { it.title }) { shelf ->
                    ShelfRow(
                        shelf = shelf,
                        onSongClick = { item ->
                            item.toTrack()?.let { track ->
                                // Queue this shelf's songs from the
                                // tapped card (shelves mix songs with
                                // album/playlist cards, so only the
                                // song items form the queue).
                                val shelfSongs = shelf.items.mapNotNull { it.toTrack() }
                                val index = shelfSongs.indexOfFirst {
                                    it.videoId == track.videoId
                                }
                                viewModel.playQueue(shelfSongs, index)
                                onTrackClick()
                            }
                        },
                        onBrowseClick = { item ->
                            item.browseId?.let { id ->
                                if (item.isAlbum) onAlbumClick(id)
                            }
                        },
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                }
                item { Spacer(modifier = Modifier.height(16.dp)) }
            }
        }
        }
    }
}
