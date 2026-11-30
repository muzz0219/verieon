package com.mozammil.verieon.ui.frost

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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mozammil.verieon.data.innertube.ArtworkUrls
import com.mozammil.verieon.model.HomeShortcut
import com.mozammil.verieon.model.Shelf
import com.mozammil.verieon.model.ShelfItem
import com.mozammil.verieon.model.ShortcutKind
import com.mozammil.verieon.ui.aurora.auroraRankedMeta
import com.mozammil.verieon.ui.common.Artwork
import com.mozammil.verieon.ui.common.formatPlayCount
import com.mozammil.verieon.ui.theme.DesignTokens

/**
 * Frost Home (redesign Stage 4, Direction 10 — FROST).
 *
 * The reference's icy glass, over dark: a letterspaced serif
 * greeting, one large ice-framed hero with a serif title and a
 * snowflake accent, then frosted-glass shelves with ice edges.
 * Section titles are letterspaced serif. Charts render in BOTH
 * forms — the frosted card row above, plus a ranked list with
 * real server play counts below.
 *
 * Own code only.
 */

/** Letterspaced serif section title. H4: an optional item [count]
 *  ("— N") so Frost labels match the other skins, which all show
 *  one. */
@Composable
fun FrostSectionLabel(
    title: String,
    count: Int? = null,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = DesignTokens.ScreenPadding, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title.uppercase(),
            style = MaterialTheme.typography.titleLarge.copy(
                fontFamily = FontFamily.Serif,
                letterSpacing = 2.sp,
                fontSize = 20.sp,
            ),
            color = FrostTokens.Ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (count != null) {
            Text(
                text = "— $count",
                style = MaterialTheme.typography.bodyMedium,
                color = FrostTokens.Muted,
                maxLines = 1,
            )
        }
    }
}

/**
 * Hero: letterspaced serif greeting + one large ice-framed
 * hero card (the first quick pick — real on-device history)
 * with the title in serif, the cool grey-blue artist line,
 * and the frosted circular play button. A snowflake sits in
 * the hero's corner. Quick picks below are frosted rows.
 */
@Composable
fun FrostHeroBlock(
    greeting: String,
    hero: ShelfItem?,
    quickPicks: List<ShelfItem>,
    onPlayHero: (ShelfItem) -> Unit,
    onPickClick: (ShelfItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.padding(horizontal = 20.dp, vertical = 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            FrostSnowflake(
                color = FrostTokens.Ice,
                modifier = Modifier.size(20.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = greeting,
                style = MaterialTheme.typography.displaySmall.copy(
                    fontFamily = FontFamily.Serif,
                    letterSpacing = 2.sp,
                ),
                color = FrostTokens.Ink,
            )
        }
        Spacer(modifier = Modifier.height(24.dp))
        if (hero != null) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(FrostTokens.CardRadius))
                    .background(
                        FrostTokens.Glass,
                        RoundedCornerShape(FrostTokens.CardRadius),
                    )
                    .border(
                        1.dp,
                        FrostTokens.FrostBorder,
                        RoundedCornerShape(FrostTokens.CardRadius),
                    )
                    .clickable { onPlayHero(hero) },
            ) {
                Box(
                    modifier = Modifier.padding(12.dp),
                ) {
                    Artwork(
                        url = hero.thumbnailUrl,
                        videoId = hero.videoId,
                        sizePx = ArtworkUrls.HERO_SIZE,
                        cornerRadiusDp = FrostTokens.ArtRadius,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(240.dp)
                            .border(
                                2.dp,
                                FrostTokens.IceFrame,
                                RoundedCornerShape(FrostTokens.ArtRadius),
                            ),
                    )
                    FrostSnowflake(
                        color = FrostTokens.Ice.copy(alpha = 0.9f),
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .offset(x = 8.dp, y = (-8).dp)
                            .size(24.dp),
                    )
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .offset(x = (-12).dp, y = (-12).dp)
                            .size(56.dp)
                            .shadow(8.dp, CircleShape)
                            .clip(CircleShape)
                            .background(FrostTokens.GlassTop, CircleShape)
                            .border(1.5.dp, FrostTokens.IceFrame, CircleShape)
                            .clickable { onPlayHero(hero) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PlayArrow,
                            contentDescription = "Play ${hero.title}",
                            tint = FrostTokens.Ice,
                            modifier = Modifier.size(32.dp),
                        )
                    }
                }
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    Text(
                        hero.title,
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontFamily = FontFamily.Serif,
                            letterSpacing = 2.sp,
                            fontSize = 26.sp,
                        ),
                        color = FrostTokens.Ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (hero.subtitle.isNotBlank()) {
                        Text(
                            hero.subtitle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = FrostTokens.Muted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(24.dp))
        }
        if (quickPicks.isNotEmpty()) {
            Text(
                text = "PICK UP WHERE YOU LEFT OFF",
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 2.sp,
                ),
                color = FrostTokens.Muted,
            )
            Spacer(modifier = Modifier.height(12.dp))
            quickPicks.take(4).forEach { pick ->
                FrostQuickPickRow(
                    item = pick,
                    onClick = { onPickClick(pick) },
                )
                Spacer(modifier = Modifier.height(8.dp))
            }
        }
    }
}

/** One frosted quick-pick row: 56 dp ice-framed art, serif title, grey-blue artist. */
@Composable
private fun FrostQuickPickRow(
    item: ShelfItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(FrostTokens.CardRadius))
            .background(
                FrostTokens.Glass,
                RoundedCornerShape(FrostTokens.CardRadius),
            )
            .border(
                1.dp,
                FrostTokens.FrostBorder,
                RoundedCornerShape(FrostTokens.CardRadius),
            )
            .clickable(onClick = onClick)
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Artwork(
            url = item.thumbnailUrl,
            videoId = item.videoId,
            sizePx = ArtworkUrls.ROW_SIZE,
            cornerRadiusDp = FrostTokens.ArtRadius,
            modifier = Modifier.size(56.dp),
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                item.title,
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.SemiBold,
                ),
                color = FrostTokens.Ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (item.subtitle.isNotBlank()) {
                Text(
                    item.subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = FrostTokens.Muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** One frosted portrait card: ice-framed art on top, serif title + grey-blue artist below. */
@Composable
fun FrostPortraitCard(
    item: ShelfItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(FrostTokens.CardRadius))
            .background(
                FrostTokens.Glass,
                RoundedCornerShape(FrostTokens.CardRadius),
            )
            .border(
                1.dp,
                FrostTokens.FrostBorder,
                RoundedCornerShape(FrostTokens.CardRadius),
            )
            .clickable(onClick = onClick),
    ) {
        Box {
            Artwork(
                url = item.thumbnailUrl,
                videoId = item.videoId,
                sizePx = ArtworkUrls.ROW_SIZE,
                cornerRadiusDp = FrostTokens.CardRadius,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(160.dp),
            )
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .offset(x = (-8).dp, y = (-8).dp)
                    .size(36.dp)
                    .shadow(8.dp, CircleShape)
                    .clip(CircleShape)
                    .background(FrostTokens.GlassTop, CircleShape)
                    .border(1.5.dp, FrostTokens.IceFrame, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = "Play ${item.title}",
                    tint = FrostTokens.Ice,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                item.title,
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.SemiBold,
                ),
                color = FrostTokens.Ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (item.subtitle.isNotBlank()) {
                Text(
                    item.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = FrostTokens.Muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** One shelf as a frosted horizontal row: glass portrait cards, 16 dp gaps. */
@Composable
fun FrostShelfRow(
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
            FrostPortraitCard(
                item = item,
                onClick = {
                    if (item.isSong) onSongClick(item) else onBrowseClick(item)
                },
                modifier = Modifier.width(160.dp),
            )
        }
    }
}

/**
 * Charts as a ranked list: frosted 68 dp rows with 12 dp gaps,
 * ice mono rank, 56 dp ice-framed art, serif title, grey-blue
 * artist • duration meta. The second form of Charts — the
 * frosted card row above it is the glass portrait row.
 *
 * Play counts are REAL server data only ([ShelfItem.playCount]
 * via [formatPlayCount]). When the server sent no count, the
 * count column is hidden — a number is never invented. Rank
 * comes from the shelf order itself.
 */
@Composable
fun FrostChartsRankedList(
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
            ),
            color = FrostTokens.Muted,
        )
        items.forEachIndexed { index, item ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(FrostTokens.QueueRowHeight)
                    .clip(RoundedCornerShape(FrostTokens.CardRadius))
                    .background(
                        FrostTokens.Glass,
                        RoundedCornerShape(FrostTokens.CardRadius),
                    )
                    .border(
                        1.dp,
                        FrostTokens.FrostBorder,
                        RoundedCornerShape(FrostTokens.CardRadius),
                    )
                    .clickable { onSongClick(item) }
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "${index + 1}",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = FrostTokens.IceText,
                    modifier = Modifier.width(28.dp),
                )
                Artwork(
                    url = item.thumbnailUrl,
                    videoId = item.videoId,
                    sizePx = ArtworkUrls.ROW_SIZE,
                    cornerRadiusDp = FrostTokens.ArtRadius,
                    modifier = Modifier.size(56.dp),
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        item.title,
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontFamily = FontFamily.Serif,
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = FrostTokens.Ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val meta = auroraRankedMeta(item)
                    if (meta.isNotBlank()) {
                        Text(
                            meta,
                            style = MaterialTheme.typography.bodySmall,
                            color = FrostTokens.Muted,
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
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = FrostTokens.IceText,
                        maxLines = 1,
                    )
                }
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = "Play ${item.title}",
                    tint = FrostTokens.Ice,
                    modifier = Modifier.size(24.dp),
                )
            }
        }
    }
}

/** "Your playlists": local playlists as frosted glass chips in a row. */
@Composable
fun FrostPlaylistsStrip(
    shortcuts: List<HomeShortcut>,
    onPlaylistClick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val playlists = shortcuts.filter { it.kind == ShortcutKind.LOCAL_PLAYLIST }
    if (playlists.isEmpty()) return
    Column(modifier = modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
        FrostSectionLabel(title = "Your playlists")
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(playlists, key = { it.id }) { shortcut ->
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(FrostTokens.CardRadius))
                        .background(
                            FrostTokens.Glass,
                            RoundedCornerShape(FrostTokens.CardRadius),
                        )
                        .border(
                            1.dp,
                            FrostTokens.FrostBorder,
                            RoundedCornerShape(FrostTokens.CardRadius),
                        )
                        .clickable { onPlaylistClick(shortcut.id) }
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Filled.MusicNote,
                        contentDescription = null,
                        tint = FrostTokens.Ice,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        shortcut.title,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontFamily = FontFamily.Serif,
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = FrostTokens.Ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
