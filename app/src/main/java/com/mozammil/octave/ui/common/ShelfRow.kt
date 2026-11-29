package com.mozammil.octave.ui.common

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mozammil.octave.model.Shelf
import com.mozammil.octave.model.ShelfItem

/**
 * Shared horizontal shelf row (ARCHITECTURE.md §11): cards with artwork,
 * title and subtitle, scrolling sideways. A tap on a song card plays it;
 * a tap on an artist/album/playlist card navigates to its detail page.
 */
@Composable
fun ShelfRow(
    shelf: Shelf,
    onSongClick: (ShelfItem) -> Unit,
    onBrowseClick: (ShelfItem) -> Unit,
    modifier: Modifier = Modifier,
) {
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
private fun ShelfCard(item: ShelfItem, onClick: () -> Unit) {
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
            modifier = Modifier.size(160.dp),
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            item.title,
            style = MaterialTheme.typography.bodyLarge.copy(
                fontWeight = FontWeight.SemiBold,
            ),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (item.subtitle.isNotBlank()) {
            Text(
                item.subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
