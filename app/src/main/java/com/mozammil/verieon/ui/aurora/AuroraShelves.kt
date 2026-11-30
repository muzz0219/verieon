package com.mozammil.verieon.ui.aurora

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mozammil.verieon.model.Shelf
import com.mozammil.verieon.model.ShelfItem
import com.mozammil.verieon.ui.common.Artwork
import com.mozammil.verieon.ui.common.formatPlayCount
import com.mozammil.verieon.ui.theme.DesignTokens

/**
 * Aurora shelves (redesign Stage 2b — mockup fidelity).
 *
 * The mockup's Home is not scrolling lanes of square cards: FOR YOU
 * is three fixed frosted glass cards (artwork + title + meta line),
 * and CHARTS is either a ranked glass list (song shelves) or a row
 * of tall portrait cards with gold circular play buttons (playlist
 * shelves, Deck mockup form). Which form renders is decided by the
 * shelf's real contents ([auroraChartsForm]) — never by a flag.
 *
 * Own code only. No numbers are invented: a play count appears only
 * when [ShelfItem.playCount] carries a real server count.
 */

/**
 * Home header under Aurora: the Mood Dial on the left (still
 * reachable in one tap), the screen title centred in serif, and a
 * matching spacer on the right so the title stays truly centred —
 * the profile avatar lives in the top bar, top-right, as in the
 * mockup.
 */
@Composable
fun AuroraHomeHeader(
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MoodDialButton()
        Text(
            text = "Home",
            style = MaterialTheme.typography.titleLarge.copy(fontSize = 28.sp),
            color = Color.White,
            textAlign = TextAlign.Center,
            maxLines = 1,
            modifier = Modifier.weight(1f),
        )
        // Balance the dial so "Home" stays centred.
        Spacer(modifier = Modifier.size(DesignTokens.MinTouchTarget))
    }
}

/**
 * FOR YOU, mockup form: exactly three fixed frosted glass cards in
 * one row — artwork on top, title, then the meta line (artist for
 * songs, "Mood • N songs" for mixes). Tapping a card plays it from
 * the row's queue. Fewer than three real items renders fewer cards;
 * an empty row renders nothing.
 */
@Composable
fun AuroraForYouRow(
    items: List<ShelfItem>,
    onPlay: (ShelfItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (items.isEmpty()) return
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = DesignTokens.ScreenPadding),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items.forEach { item ->
            Column(
                modifier = Modifier
                    .weight(1f)
                    .auroraGlass()
                    .clickable { onPlay(item) }
                    .padding(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Artwork(
                    url = item.thumbnailUrl,
                    videoId = item.videoId,
                    cornerRadiusDp = AuroraTokens.ShelfArtRadius,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f),
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (item.subtitle.isNotBlank()) {
                    Text(
                        text = item.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.7f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/**
 * CHARTS, both mockup forms. A song shelf renders as the ranked
 * glass list; anything else renders as the tall-card row. The
 * section label is rendered by the caller ([AuroraSectionLabel]).
 */
@Composable
fun AuroraChartsSection(
    shelf: Shelf,
    onSongClick: (ShelfItem) -> Unit,
    onBrowseClick: (ShelfItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    when (auroraChartsForm(shelf)) {
        AuroraChartsForm.RANKED -> AuroraRankedChartsList(
            items = shelf.items,
            onSongClick = onSongClick,
            modifier = modifier,
        )
        AuroraChartsForm.CARD_ROW -> AuroraChartsCardRow(
            items = shelf.items,
            onSongClick = onSongClick,
            onBrowseClick = onBrowseClick,
            modifier = modifier,
        )
    }
}

/**
 * Ranked list, Aurora mockup form: one frosted glass panel holding
 * the rows — serif rank number, title, "artist • duration" meta,
 * and the real play count at the right (hidden when the server sent
 * no count; there is no trend data, so no trend arrow is shown).
 * Tapping a row plays that song from the shelf.
 */
@Composable
private fun AuroraRankedChartsList(
    items: List<ShelfItem>,
    onSongClick: (ShelfItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = DesignTokens.ScreenPadding)
            .auroraGlass()
            .padding(vertical = 4.dp),
    ) {
        items.forEachIndexed { index, item ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSongClick(item) }
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "${index + 1}",
                    // Serif rank, gold — the mockup's large numerals.
                    style = MaterialTheme.typography.titleLarge.copy(fontSize = 28.sp),
                    color = AuroraTokens.GoldText,
                    modifier = Modifier.width(32.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val meta = auroraRankedMeta(item)
                    if (meta.isNotBlank()) {
                        Text(
                            text = meta,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.7f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                val count = formatPlayCount(item.playCount)
                if (count != null) {
                    Text(
                        text = count,
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = AuroraTokens.GoldText,
                        maxLines = 1,
                    )
                }
            }
            if (index < items.lastIndex) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .height(1.dp)
                        .background(Color.White.copy(alpha = 0.12f)),
                )
            }
        }
    }
}

/**
 * Tall portrait cards, Deck mockup form: artwork on top with a gold
 * circular play button overlapping its bottom-right corner, title
 * and meta below. A song card plays; a playlist / album / artist
 * card opens its page (the gold button does the same as the card —
 * a chart playlist has no track list on Home to play directly).
 */
@Composable
private fun AuroraChartsCardRow(
    items: List<ShelfItem>,
    onSongClick: (ShelfItem) -> Unit,
    onBrowseClick: (ShelfItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = DesignTokens.ScreenPadding),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier,
    ) {
        items(items, key = { it.videoId ?: it.browseId ?: it.title }) { item ->
            val onTap: () -> Unit =
                if (item.isSong) ({ onSongClick(item) }) else ({ onBrowseClick(item) })
            Column(
                modifier = Modifier
                    .width(150.dp)
                    .clickable(onClick = onTap),
            ) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    Artwork(
                        url = item.thumbnailUrl,
                        videoId = item.videoId,
                        cornerRadiusDp = AuroraTokens.ShelfArtRadius,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(3f / 4f),
                    )
                    // Gold circular play button, bottom-right of the
                    // artwork — the Deck mockup's chart-card mark.
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .offset(x = (-8).dp, y = (-8).dp)
                            .size(48.dp)
                            .shadow(8.dp, CircleShape)
                            .clip(CircleShape)
                            .background(AuroraTokens.Gold, CircleShape)
                            .clickable(onClick = onTap),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PlayArrow,
                            contentDescription = "Play ${item.title}",
                            tint = Color.Black,
                            modifier = Modifier.size(28.dp),
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (item.subtitle.isNotBlank()) {
                    Text(
                        text = item.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.7f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
