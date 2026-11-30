package com.mozammil.verieon.ui.artist

import android.view.SurfaceView
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.mozammil.verieon.data.innertube.ArtworkUrls
import com.mozammil.verieon.model.ShelfItem
import com.mozammil.verieon.ui.common.Artwork
import com.mozammil.verieon.ui.common.EmptyState
import com.mozammil.verieon.ui.common.SectionHeader
import com.mozammil.verieon.ui.common.ShelfRow
import com.mozammil.verieon.ui.common.SkinWashBackground
import com.mozammil.verieon.ui.common.SongOverflowMenu
import com.mozammil.verieon.ui.common.SongRow

/**
 * Artist page (ARCHITECTURE.md §5): banner header, top songs, then
 * Albums / Singles & EPs / … shelves. Tap a song → play; tap a card →
 * its detail page.
 */
@Composable
fun ArtistScreen(
    browseId: String,
    viewModel: ArtistViewModel = hiltViewModel(),
    onArtistClick: (String) -> Unit = {},
    onAlbumClick: (String) -> Unit = {},
    onPlaylistClick: (String) -> Unit = {},
    onTrackClick: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val detail by viewModel.detail.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    val error by viewModel.error.collectAsState()
    val isBlocked by viewModel.isBlocked.collectAsState()
    val backgroundVideoUrl by viewModel.backgroundVideoUrl.collectAsState()
    val showSubscriberCount by viewModel.showSubscriberCount.collectAsState()

    LaunchedEffect(browseId) { viewModel.load(browseId) }

    fun onBrowseClick(item: ShelfItem) {
        val id = item.browseId ?: return
        when {
            item.isArtist -> onArtistClick(id)
            item.isAlbum -> onAlbumClick(id)
            item.isPlaylist -> onPlaylistClick(id)
            else -> onPlaylistClick(id)
        }
    }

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
                title = "Could not load this artist",
                message = error ?: "Check your connection and try again.",
                actionLabel = "Retry",
                onAction = { viewModel.load(browseId) },
                modifier = Modifier.fillMaxSize(),
            )
        }
        isBlocked && detail != null -> {
            // Content #253 — a blocked artist's page shows a notice,
            // not their songs. Unblocking restores the page.
            val artist = detail!!
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Spacer(modifier = Modifier.height(48.dp))
                Text(
                    artist.name,
                    style = MaterialTheme.typography.headlineMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    "You blocked this artist. Their songs will not appear " +
                        "in Home, search, or recommendations.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(24.dp))
                OutlinedButton(onClick = { viewModel.unblockArtist() }) {
                    Text("Unblock artist")
                }
            }
        }
        detail != null -> {
            val artist = detail!!
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                item {
                    Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp)) {
                        // Content #218 — muted looping background video
                        // behind the header when one resolved; the
                        // static banner otherwise.
                        if (backgroundVideoUrl != null) {
                            ArtistBackgroundVideo(
                                url = backgroundVideoUrl!!,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(200.dp),
                            )
                        } else {
                            Artwork(
                                // Slice 2.3d: hi-res header art (540 px),
                                // same helper as the Now Playing card.
                                url = ArtworkUrls.highResArtworkUrl(artist.thumbnailUrl, null),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(200.dp),
                            )
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            artist.name,
                            style = MaterialTheme.typography.headlineMedium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (!artist.monthlyListeners.isNullOrBlank()) {
                            Text(
                                artist.monthlyListeners,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        // Content #215 — subscriber count exactly as
                        // the server phrased it; hidden when the
                        // server sent none (never invented).
                        if (showSubscriberCount &&
                            !artist.subscriberCount.isNullOrBlank()
                        ) {
                            Text(
                                artist.subscriberCount,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        OutlinedButton(onClick = { viewModel.blockArtist() }) {
                            Text("Block artist")
                        }
                        if (!artist.description.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                artist.description,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
                if (artist.topSongs.isNotEmpty()) {
                    item {
                        SectionHeader(
                            title = "Top songs",
                            actionLabel = "Play all",
                            onAction = {
                                viewModel.playAll(artist.topSongs)
                                onTrackClick()
                            },
                        )
                    }
                    itemsIndexed(artist.topSongs, key = { _, track -> track.videoId }) { index, track ->
                        SongRow(
                            track = track,
                            onClick = {
                                viewModel.playQueue(artist.topSongs, index)
                                onTrackClick()
                            },
                            // Organisation pass, A3: top songs align
                            // with the 20 dp shelf rows, not 16 dp.
                            modifier = Modifier.padding(horizontal = 20.dp),
                            trailingContent = { SongOverflowMenu(track = track) },
                        )
                    }
                }
                // Organisation pass, A1: skip empty shelves (same
                // as the Home fix) — no orphaned label + blank row,
                // and no stray spacer after one.
                items(artist.shelves.filter { it.items.isNotEmpty() }, key = { it.title }) { shelf ->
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
                    Spacer(modifier = Modifier.height(8.dp))
                }
                item { Spacer(modifier = Modifier.height(16.dp)) }
            }
        }
        }
    }
}

/**
 * Muted looping background video for the artist header (Content
 * #218). A plain [SurfaceView] — no media3-ui dependency. The
 * player is released when the page leaves composition; the video is
 * muted, so it never touches the audio player. Any resolve failure
 * leaves the static banner (the caller passes null then).
 */
@Composable
private fun ArtistBackgroundVideo(
    url: String,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val player = remember(url) {
        ExoPlayer.Builder(context).build().apply {
            repeatMode = Player.REPEAT_MODE_ONE
            volume = 0f
            setMediaItem(MediaItem.fromUri(url))
            playWhenReady = true
            prepare()
        }
    }
    DisposableEffect(player) {
        onDispose { player.release() }
    }
    AndroidView(
        factory = { ctx -> SurfaceView(ctx) },
        update = { view -> player.setVideoSurfaceView(view) },
        modifier = modifier,
    )
}
