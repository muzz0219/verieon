package com.mozammil.verieon.ui.neon

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mozammil.verieon.data.innertube.ArtworkUrls
import com.mozammil.verieon.model.Shelf
import com.mozammil.verieon.model.ShelfItem
import com.mozammil.verieon.ui.common.Artwork
import com.mozammil.verieon.ui.common.formatPlayCount
import com.mozammil.verieon.ui.theme.DesignTokens

/**
 * Neon Grid Home (redesign Stage 4 — NEON GRID).
 *
 * No rounded cards anywhere: the hero is an angular double-framed
 * panel (cyan outer, magenta inner) with the last-played track's
 * artwork, quick picks are angular rows with a cyan left edge, and
 * shelves are horizontal rows of clipped-corner cards. Section
 * titles are mono capitals with a magenta "//" marker.
 *
 * Own code only.
 */

/** Mono section title + optional mono count, e.g. "CHARTS // 10". */
@Composable
fun NeonSectionLabel(
    title: String,
    count: Int? = null,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = DesignTokens.ScreenPadding, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = "//",
            style = MaterialTheme.typography.titleMedium.copy(
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
            ),
            color = NeonTokens.Magenta,
        )
        Text(
            text = title.uppercase(),
            style = MaterialTheme.typography.titleLarge.copy(
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                letterSpacing = 2.sp,
            ),
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (count != null) {
            Text(
                text = "— $count",
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontFamily = FontFamily.Monospace,
                ),
                color = NeonTokens.CyanText,
            )
        }
    }
}

/**
 * Hero: greeting in mono capitals + the last-played track in an
 * angular double frame (cyan outer, magenta inner) with a glowing
 * cyan play chip, then quick picks as angular rows. [hero] is null
 * on a fresh install — the caller then shows its search prompt
 * instead.
 */
@Composable
fun NeonHeroBlock(
    greeting: String,
    hero: ShelfItem?,
    quickPicks: List<ShelfItem>,
    onPlayHero: (ShelfItem) -> Unit,
    onPickClick: (ShelfItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.padding(horizontal = 20.dp, vertical = 16.dp)) {
        Text(
            text = greeting.uppercase(),
            style = MaterialTheme.typography.displaySmall.copy(
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                letterSpacing = 2.sp,
            ),
            color = NeonTokens.Cyan,
        )
        Spacer(modifier = Modifier.height(16.dp))
        if (hero != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                // Angular double frame around the artwork.
                Box(
                    modifier = Modifier
                        .size(NeonTokens.HeroArtSize)
                        .clip(NeonTokens.FrameCut)
                        .background(NeonTokens.Panel, NeonTokens.FrameCut)
                        .border(2.dp, NeonTokens.Cyan, NeonTokens.FrameCut)
                        .padding(4.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .border(1.dp, NeonTokens.Magenta, NeonTokens.CardCut)
                            .padding(4.dp),
                    ) {
                        Artwork(
                            url = hero.thumbnailUrl,
                            videoId = hero.videoId,
                            sizePx = ArtworkUrls.HERO_SIZE,
                            cornerRadiusDp = 0.dp,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
                Spacer(modifier = Modifier.width(16.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "NOW PLAYING",
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 2.sp,
                        ),
                        color = NeonTokens.MagentaText,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = hero.title,
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = Color.White,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (hero.subtitle.isNotBlank()) {
                        Text(
                            text = hero.subtitle.uppercase(),
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontFamily = FontFamily.Monospace,
                            ),
                            color = NeonTokens.CyanText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Spacer(modifier = Modifier.width(12.dp))
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(NeonTokens.FrameCut)
                        .background(NeonTokens.Cyan, NeonTokens.FrameCut)
                        .clickable { onPlayHero(hero) },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = "Play ${hero.title}",
                        tint = Color.Black,
                        modifier = Modifier.size(36.dp),
                    )
                }
            }
            Spacer(modifier = Modifier.height(24.dp))
        }
        if (quickPicks.isNotEmpty()) {
            Text(
                text = "PICK UP WHERE YOU LEFT OFF",
                style = MaterialTheme.typography.labelLarge.copy(
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 2.sp,
                ),
                color = NeonTokens.MagentaText,
            )
            Spacer(modifier = Modifier.height(12.dp))
            quickPicks.take(4).forEach { pick ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(NeonTokens.CardCut)
                        .background(NeonTokens.Surface, NeonTokens.CardCut)
                        .border(1.dp, NeonTokens.LineCyan, NeonTokens.CardCut)
                        .clickable { onPickClick(pick) }
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Artwork(
                        url = pick.thumbnailUrl,
                        videoId = pick.videoId,
                        sizePx = ArtworkUrls.ROW_SIZE,
                        cornerRadiusDp = 0.dp,
                        modifier = Modifier.size(56.dp),
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            pick.title,
                            style = MaterialTheme.typography.bodyLarge.copy(
                                fontWeight = FontWeight.SemiBold,
                            ),
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (pick.subtitle.isNotBlank()) {
                            Text(
                                pick.subtitle,
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White.copy(alpha = 0.7f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = "Play ${pick.title}",
                        tint = NeonTokens.Cyan,
                        modifier = Modifier.size(24.dp),
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }
}

/** One shelf as a horizontal row of angular cards: sharp art, mono title. */
@Composable
fun NeonShelfRow(
    shelf: Shelf,
    onSongClick: (ShelfItem) -> Unit,
    onBrowseClick: (ShelfItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    // H1: an empty shelf renders nothing — no blank row.
    if (shelf.items.isEmpty()) return
    LazyRow(
        contentPadding = PaddingValues(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        modifier = modifier,
    ) {
        items(
            shelf.items,
            key = { it.videoId ?: it.browseId ?: it.title },
        ) { item ->
            Column(
                modifier = Modifier
                    .width(NeonTokens.ShelfCardWidth)
                    .clickable {
                        if (item.isSong) onSongClick(item) else onBrowseClick(item)
                    },
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(NeonTokens.CardCut)
                        .background(NeonTokens.Panel, NeonTokens.CardCut)
                        .border(1.dp, NeonTokens.LineCyan, NeonTokens.CardCut),
                ) {
                    Artwork(
                        url = item.thumbnailUrl,
                        videoId = item.videoId,
                        sizePx = ArtworkUrls.ROW_SIZE,
                        cornerRadiusDp = 0.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(NeonTokens.ShelfArtHeight),
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    item.title,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (item.subtitle.isNotBlank()) {
                    Text(
                        item.subtitle,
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
 * Charts as a ranked list: mono cyan rank, sharp 56 dp art, title +
 * artist, and the REAL server play count only (via
 * [formatPlayCount]) — hidden when the server sent none, never
 * invented. Rank comes from the shelf order itself. The second
 * form of Charts — the card row above it is [NeonShelfRow].
 */
@Composable
fun NeonChartsRankedList(
    items: List<ShelfItem>,
    onSongClick: (ShelfItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = "TOP TRACKS",
            style = MaterialTheme.typography.bodyMedium.copy(
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                letterSpacing = 2.sp,
            ),
            color = NeonTokens.MagentaText,
        )
        items.forEachIndexed { index, item ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(68.dp)
                    .clip(NeonTokens.CardCut)
                    .background(NeonTokens.Surface, NeonTokens.CardCut)
                    .border(1.dp, NeonTokens.LineCyan, NeonTokens.CardCut)
                    .clickable { onSongClick(item) }
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "%02d".format(index + 1),
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = NeonTokens.Cyan,
                    modifier = Modifier.width(32.dp),
                )
                Artwork(
                    url = item.thumbnailUrl,
                    videoId = item.videoId,
                    sizePx = ArtworkUrls.ROW_SIZE,
                    cornerRadiusDp = 0.dp,
                    modifier = Modifier.size(56.dp),
                )
                Spacer(modifier = Modifier.width(12.dp))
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
                    if (item.subtitle.isNotBlank()) {
                        Text(
                            item.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.7f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                val count = formatPlayCount(item.playCount)
                if (count != null) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = count,
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = NeonTokens.Cyan,
                        maxLines = 1,
                    )
                }
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = "Play ${item.title}",
                    tint = NeonTokens.Cyan,
                    modifier = Modifier.size(24.dp),
                )
            }
        }
    }
}
