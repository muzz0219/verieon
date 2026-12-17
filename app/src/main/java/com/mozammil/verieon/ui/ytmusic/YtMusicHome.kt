package com.mozammil.verieon.ui.ytmusic

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mozammil.verieon.data.innertube.ArtworkUrls
import com.mozammil.verieon.model.Shelf
import com.mozammil.verieon.model.ShelfItem
import com.mozammil.verieon.ui.common.Artwork
import com.mozammil.verieon.ui.common.HeroCarousel
import com.mozammil.verieon.ui.common.formatPlayCount
import com.mozammil.verieon.ui.theme.DesignTokens

/**
 * YouTube Music Home (boss order, 17 Dec 2026): mood chips row,
 * "Quick picks" song rows (thumb left, title/artist, more icon),
 * square-card shelves with title + grey subtitle — the YT Music
 * home layout in our own code.
 */

@Composable
fun YtMusicSectionLabel(
    title: String,
    count: Int? = null,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth()
            .padding(horizontal = DesignTokens.ScreenPadding, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge.copy(
                fontWeight = FontWeight.Bold,
            ),
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (count != null) {
            Text(
                text = "$count",
                style = MaterialTheme.typography.bodyMedium,
                color = YtMusicTokens.TextGrey,
            )
        }
    }
}

private val YT_MOOD_CHIPS = listOf(
    "Relax", "Energize", "Workout", "Focus", "Commute", "Feel good", "Party", "Romance",
)

@Composable
fun YtMusicHeroBlock(
    greeting: String,
    heroes: List<ShelfItem>,
    quickPicks: List<ShelfItem>,
    onPlayHero: (ShelfItem) -> Unit,
    onPickClick: (ShelfItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.padding(vertical = 8.dp)) {
        // Mood chips — YT Music's signature home top row.
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(YT_MOOD_CHIPS) { chip ->
                Box(
                    modifier = Modifier.clip(YtMusicTokens.ChipRadius)
                        .background(YtMusicTokens.Chip)
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                ) {
                    Text(
                        chip,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = Color.White,
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = greeting,
            style = MaterialTheme.typography.titleLarge.copy(
                fontWeight = FontWeight.Bold,
            ),
            color = Color.White,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
        if (heroes.isNotEmpty()) {
            Spacer(modifier = Modifier.height(12.dp))
            Box(modifier = Modifier.padding(horizontal = 4.dp)) {
                HeroCarousel(heroes = heroes, onPlay = onPlayHero)
            }
        }
        if (quickPicks.isNotEmpty()) {
            Spacer(modifier = Modifier.height(20.dp))
            Text(
                text = "Quick picks",
                style = MaterialTheme.typography.titleLarge.copy(
                    fontWeight = FontWeight.Bold,
                ),
                color = Color.White,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
            Spacer(modifier = Modifier.height(8.dp))
            quickPicks.take(4).forEach { pick ->
                YtMusicSongRow(
                    title = pick.title,
                    subtitle = pick.subtitle,
                    thumbnailUrl = pick.thumbnailUrl,
                    videoId = pick.videoId,
                    onClick = { onPickClick(pick) },
                )
            }
        }
    }
}

/** YT Music song row: square thumb, title, grey artist • meta, ⋮. */
@Composable
fun YtMusicSongRow(
    title: String,
    subtitle: String,
    thumbnailUrl: String?,
    videoId: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth().clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Artwork(
            url = thumbnailUrl,
            videoId = videoId,
            sizePx = ArtworkUrls.ROW_SIZE,
            cornerRadiusDp = 4.dp,
            modifier = Modifier.size(56.dp),
        )
        Spacer(modifier = Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontWeight = FontWeight.SemiBold,
                ),
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle.isNotBlank()) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = YtMusicTokens.TextGrey,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Icon(
            Icons.Filled.MoreVert,
            contentDescription = null,
            tint = YtMusicTokens.TextGrey,
            modifier = Modifier.size(22.dp),
        )
    }
}

/** YT Music shelf: square cards, title + grey subtitle under. */
@Composable
fun YtMusicShelfRow(
    shelf: Shelf,
    onSongClick: (ShelfItem) -> Unit,
    onBrowseClick: (ShelfItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (shelf.items.isEmpty()) return
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        modifier = modifier,
    ) {
        items(
            shelf.items,
            key = { it.videoId ?: it.browseId ?: it.title },
        ) { item ->
            Column(
                modifier = Modifier.width(140.dp).clickable {
                    if (item.isSong) onSongClick(item) else onBrowseClick(item)
                },
            ) {
                Artwork(
                    url = item.thumbnailUrl,
                    videoId = item.videoId,
                    sizePx = ArtworkUrls.ROW_SIZE,
                    cornerRadiusDp = 8.dp,
                    modifier = Modifier.fillMaxWidth().height(140.dp),
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    item.title,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (item.subtitle.isNotBlank()) {
                    Text(
                        item.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = YtMusicTokens.TextGrey,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/** Charts as YT Music ranked rows: rank, thumb, title/artist, plays. */
@Composable
fun YtMusicChartsRankedList(
    items: List<ShelfItem>,
    onSongClick: (ShelfItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        items.forEachIndexed { index, item ->
            Row(
                modifier = Modifier.fillMaxWidth()
                    .clickable { onSongClick(item) }
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "${index + 1}",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                    ),
                    color = Color.White,
                    modifier = Modifier.width(28.dp),
                )
                Artwork(
                    url = item.thumbnailUrl,
                    videoId = item.videoId,
                    sizePx = ArtworkUrls.ROW_SIZE,
                    cornerRadiusDp = 4.dp,
                    modifier = Modifier.size(56.dp),
                )
                Spacer(modifier = Modifier.width(16.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        item.title,
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val count = formatPlayCount(item.playCount)
                    val sub = listOf(item.subtitle, count ?: "")
                        .filter { it.isNotBlank() }.joinToString(" • ")
                    if (sub.isNotBlank()) {
                        Text(
                            sub,
                            style = MaterialTheme.typography.bodyMedium,
                            color = YtMusicTokens.TextGrey,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Icon(
                    Icons.Filled.MoreVert,
                    contentDescription = null,
                    tint = YtMusicTokens.TextGrey,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
    }
}
