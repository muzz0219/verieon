package com.mozammil.verieon.ui.common

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mozammil.verieon.model.Shelf
import com.mozammil.verieon.model.ShelfItem
import com.mozammil.verieon.ui.aurora.auroraGlass

/**
 * Shared horizontal shelf row (ARCHITECTURE.md §11): cards with artwork,
 * title and subtitle, scrolling sideways. A tap on a song card plays it;
 * a tap on an artist/album/playlist card navigates to its detail page.
 *
 * Redesign Stage 2, Aurora ([aurora] = true): the shelf renders as a
 * frosted glass panel with 16 dp artwork corners and 24 dp gaps, and
 * no header — the caller renders the small-caps [AuroraSectionLabel]
 * above the panel. Non-Aurora callers are unchanged.
 */
@Composable
fun ShelfRow(
    shelf: Shelf,
    onSongClick: (ShelfItem) -> Unit,
    onBrowseClick: (ShelfItem) -> Unit,
    modifier: Modifier = Modifier,
    aurora: Boolean = false,
) {
    // H1: an empty shelf renders nothing — no orphaned header
    // above a blank row. Callers also filter, this is the guard.
    if (shelf.items.isEmpty()) return
    if (aurora) {
        Column(
            modifier = modifier
                .padding(horizontal = 20.dp)
                .auroraGlass()
                .padding(vertical = 12.dp),
        ) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(24.dp),
            ) {
                items(shelf.items, key = { it.videoId ?: it.browseId ?: it.title }) { item ->
                    ShelfCard(
                        item = item,
                        aurora = true,
                        onClick = {
                            if (item.isSong) onSongClick(item) else onBrowseClick(item)
                        },
                    )
                }
            }
        }
        return
    }
    Column(modifier = modifier) {
        SectionHeader(title = shelf.title)
        LazyRow(
            contentPadding = PaddingValues(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            items(shelf.items, key = { it.videoId ?: it.browseId ?: it.title }) { item ->
                ShelfCard(
                    item = item,
                    onClick = {
                        if (item.isSong) onSongClick(item) else onBrowseClick(item)
                    },
                )
            }
        }
    }
}

@Composable
private fun ShelfCard(
    item: ShelfItem,
    onClick: () -> Unit,
    aurora: Boolean = false,
) {
    Column(
        modifier = Modifier
            .width(160.dp)
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp),
    ) {
        // 160dp shelf card — hi-res via Artwork (videoId lets a
        // missing thumb fall back to the video's maxres image).
        Artwork(
            url = item.thumbnailUrl,
            videoId = item.videoId,
            cornerRadiusDp = if (aurora) {
                com.mozammil.verieon.ui.aurora.AuroraTokens.ShelfArtRadius
            } else {
                8.dp
            },
            modifier = Modifier.size(160.dp),
        )
        Spacer(modifier = Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    item.title,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontWeight = FontWeight.SemiBold,
                    ),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                // H3: a song subtitle can carry a glued trailing
                // count ("…Turaz219M plays") — split it out the
                // same way SongRow does, so the count never glues
                // to the name on a shelf card. Non-song cards print
                // the server subtitle verbatim.
                val subtitleText = if (item.isSong) {
                    item.toTrack()?.let { formatSongSubtitle(it) }
                        ?: item.subtitle
                } else {
                    item.subtitle
                }
                if (subtitleText.isNotBlank()) {
                    Text(
                        subtitleText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            // Queue feature: the overflow menu on a song card (Add
            // to queue / Play next). Song items only — artist /
            // album / playlist cards navigate, they are not queued.
            if (item.isSong) {
                item.toTrack()?.let { track ->
                    SongOverflowMenu(track = track)
                }
            }
        }
    }
}
