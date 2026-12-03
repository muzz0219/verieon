package com.mozammil.verieon.ui.spotify

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mozammil.verieon.model.Shelf
import com.mozammil.verieon.model.ShelfItem
import com.mozammil.verieon.ui.common.Artwork
import com.mozammil.verieon.ui.common.EmptyState

/**
 * Spotify Minimal home (launch, 1 Dec 2026) — the ORIGINAL Spotify
 * Home look, reimplemented in our own code (REA: the look is
 * studied, the code is ours; no Spotify code exists to copy).
 *
 * The reference: #121212 canvas, a bold time-of-day greeting, a
 * 2-column grid of quick-access tiles (48 dp art + label on a
 * #2A2A2A card), then shelves with a bold white title and square
 * cards (140 dp art, title, grey subtitle). Green #1DB954 is the
 * only accent — it shows on the play affordances, nowhere else.
 */

/**
 * Spotify hero: greeting + 2-column quick-access tiles from real
 * history/likes. With nothing at all on the screen it is the
 * single empty state — never instruction lines.
 */
@Composable
fun SpotifyHeroBlock(
    greeting: String,
    quickPicks: List<ShelfItem>,
    onPickClick: (ShelfItem) -> Unit,
    everythingEmpty: Boolean,
    isLoading: Boolean,
    onNavigateToSearch: (String) -> Unit,
    onShortcutsClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 16.dp),
    ) {
        Text(
            text = greeting,
            style = MaterialTheme.typography.headlineSmall.copy(
                fontWeight = FontWeight.Bold,
                fontSize = 24.sp,
            ),
            color = MaterialTheme.colorScheme.onBackground,
        )
        Spacer(modifier = Modifier.height(16.dp))
        if (everythingEmpty && !isLoading) {
            EmptyState(
                title = "Nothing here yet",
                message = "Search for a song, artist or album to " +
                    "start listening — once you play something, " +
                    "your quick picks will show up here.",
                actionLabel = "Search YouTube Music",
                onAction = { onNavigateToSearch("") },
            )
            TextButton(
                onClick = onShortcutsClick,
                modifier = Modifier.align(Alignment.CenterHorizontally),
            ) { Text("Add shortcuts") }
        } else if (quickPicks.isNotEmpty()) {
            quickPicks.take(6).chunked(2).forEach { rowItems ->
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    rowItems.forEach { pick ->
                        SpotifyQuickTile(
                            item = pick,
                            onClick = { onPickClick(pick) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    repeat(2 - rowItems.size) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
            }
        } else {
            Text(
                text = "Search for a song, artist or album to start listening.",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(16.dp))
            Button(
                onClick = { onNavigateToSearch("") },
                colors = ButtonDefaults.buttonColors(
                    containerColor = SpotifyTokens.Green,
                    contentColor = Color.Black,
                ),
            ) {
                Text("Search YouTube Music")
            }
        }
    }
}

/** One Spotify quick-access tile: 48 dp art + label on #2A2A2A. */
@Composable
private fun SpotifyQuickTile(
    item: ShelfItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(SpotifyTokens.Card)
            .clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Artwork(
            url = item.thumbnailUrl,
            videoId = item.videoId,
            cornerRadiusDp = 6.dp,
            modifier = Modifier.size(48.dp),
        )
        Text(
            text = item.title,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontWeight = FontWeight.SemiBold,
            ),
            color = SpotifyTokens.TextWhite,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
        )
    }
}

/**
 * One Spotify shelf: bold white title, then a horizontal row of
 * square cards (140 dp art, title, grey subtitle). A tap on a song
 * card plays it; a tap on an artist/album/playlist card navigates
 * to its detail page.
 */
@Composable
fun SpotifyShelfRow(
    shelf: Shelf,
    onSongClick: (ShelfItem) -> Unit,
    onBrowseClick: (ShelfItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (shelf.items.isEmpty()) return
    Column(modifier = modifier) {
        Text(
            text = shelf.title,
            style = MaterialTheme.typography.titleMedium.copy(
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp,
            ),
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
        Spacer(modifier = Modifier.height(12.dp))
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            items(shelf.items, key = { it.videoId ?: it.browseId ?: it.title }) { item ->
                Column(
                    modifier = Modifier
                        .width(140.dp)
                        .clickable(
                            onClick = {
                                if (item.isSong) onSongClick(item) else onBrowseClick(item)
                            },
                        ),
                ) {
                    Artwork(
                        url = item.thumbnailUrl,
                        videoId = item.videoId,
                        cornerRadiusDp = 8.dp,
                        modifier = Modifier.size(140.dp),
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (item.subtitle.isNotBlank()) {
                        Text(
                            text = item.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}
