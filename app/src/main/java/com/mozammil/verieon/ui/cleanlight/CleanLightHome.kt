package com.mozammil.verieon.ui.cleanlight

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
import androidx.compose.material.icons.filled.ChevronRight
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
 * Clean Light Home (redesign Stage 4, Direction 6 — CLEAN LIGHT).
 *
 * The reference's minimal player, translated to a dark Home:
 * a huge bold-sans greeting, one large square-artwork hero with
 * the title in huge bold type and the small grey artist line
 * under it, the pale round play button, then clean shelves of
 * square-art portrait cards with generous whitespace. Section
 * titles are huge bold sans with a small grey count. Charts
 * render in BOTH forms — the card row above, plus a ranked
 * list with real server play counts below.
 *
 * Own code only.
 */

/** Huge bold-sans section title + small grey count, e.g. "Charts — 10". */
@Composable
fun CleanLightSectionLabel(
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
            text = title,
            style = MaterialTheme.typography.titleLarge.copy(
                fontWeight = FontWeight.Bold,
                fontSize = 24.sp,
            ),
            color = CleanLightTokens.Ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (count != null) {
            Text(
                text = "— $count",
                style = MaterialTheme.typography.bodyMedium,
                color = CleanLightTokens.Muted,
            )
        }
    }
}

/**
 * Hero: huge bold greeting + one large square-artwork hero card
 * (the first quick pick — real on-device history) with the title
 * in huge bold type, the small grey artist line, and the pale
 * round play button. Quick picks below are clean rows.
 */
@Composable
fun CleanLightHeroBlock(
    greeting: String,
    hero: ShelfItem?,
    quickPicks: List<ShelfItem>,
    onPlayHero: (ShelfItem) -> Unit,
    onPickClick: (ShelfItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.padding(horizontal = 20.dp, vertical = 16.dp)) {
        Text(
            text = greeting,
            style = MaterialTheme.typography.displaySmall.copy(
                fontWeight = FontWeight.Black,
            ),
            color = CleanLightTokens.Ink,
        )
        Spacer(modifier = Modifier.height(24.dp))
        if (hero != null) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(CleanLightTokens.CardRadius))
                    .background(
                        CleanLightTokens.Surface,
                        RoundedCornerShape(CleanLightTokens.CardRadius),
                    )
                    .clickable { onPlayHero(hero) },
            ) {
                Box {
                    Artwork(
                        url = hero.thumbnailUrl,
                        videoId = hero.videoId,
                        sizePx = ArtworkUrls.HERO_SIZE,
                        cornerRadiusDp = CleanLightTokens.CardRadius,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(240.dp),
                    )
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .offset(x = (-12).dp, y = (-12).dp)
                            .size(56.dp)
                            .shadow(8.dp, CircleShape)
                            .clip(CircleShape)
                            .background(CleanLightTokens.PlayDisc, CircleShape)
                            .clickable { onPlayHero(hero) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PlayArrow,
                            contentDescription = "Play ${hero.title}",
                            tint = CleanLightTokens.OnPlayDisc,
                            modifier = Modifier.size(32.dp),
                        )
                    }
                }
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        hero.title,
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.Black,
                            fontSize = 28.sp,
                        ),
                        color = CleanLightTokens.Ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (hero.subtitle.isNotBlank()) {
                        Text(
                            hero.subtitle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = CleanLightTokens.Muted,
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
                color = CleanLightTokens.Muted,
            )
            Spacer(modifier = Modifier.height(12.dp))
            quickPicks.take(4).forEach { pick ->
                CleanLightQuickPickRow(
                    item = pick,
                    onClick = { onPickClick(pick) },
                )
                Spacer(modifier = Modifier.height(8.dp))
            }
        }
    }
}

/** One clean quick-pick row: 56 dp square art, bold title, grey artist. */
@Composable
private fun CleanLightQuickPickRow(
    item: ShelfItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(CleanLightTokens.CardRadius))
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Artwork(
            url = item.thumbnailUrl,
            videoId = item.videoId,
            sizePx = ArtworkUrls.ROW_SIZE,
            cornerRadiusDp = CleanLightTokens.ArtRadius,
            modifier = Modifier.size(56.dp),
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                item.title,
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontWeight = FontWeight.Bold,
                ),
                color = CleanLightTokens.Ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (item.subtitle.isNotBlank()) {
                Text(
                    item.subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = CleanLightTokens.Muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** One tall clean portrait card: square art on top, bold title + grey artist below. */
@Composable
fun CleanLightPortraitCard(
    item: ShelfItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(CleanLightTokens.CardRadius))
            .background(
                CleanLightTokens.Surface,
                RoundedCornerShape(CleanLightTokens.CardRadius),
            )
            .border(
                1.dp,
                CleanLightTokens.Hairline,
                RoundedCornerShape(CleanLightTokens.CardRadius),
            )
            .clickable(onClick = onClick),
    ) {
        Box {
            Artwork(
                url = item.thumbnailUrl,
                videoId = item.videoId,
                sizePx = ArtworkUrls.ROW_SIZE,
                cornerRadiusDp = CleanLightTokens.CardRadius,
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
                    .background(CleanLightTokens.PlayDisc, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = "Play ${item.title}",
                    tint = CleanLightTokens.OnPlayDisc,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                item.title,
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontWeight = FontWeight.Bold,
                ),
                color = CleanLightTokens.Ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (item.subtitle.isNotBlank()) {
                Text(
                    item.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = CleanLightTokens.Muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * One shelf as a clean horizontal row: square-art portrait
 * cards with generous 16 dp gaps and 20 dp of air at the edges.
 */
@Composable
fun CleanLightShelfRow(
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
            CleanLightPortraitCard(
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
 * Charts as a ranked list: clean 68 dp rows with 12 dp gaps,
 * grey mono rank, 56 dp square art, bold title, grey artist •
 * duration meta. The second form of Charts — the card row
 * above it is the clean portrait row.
 *
 * Play counts are REAL server data only ([ShelfItem.playCount]
 * via [formatPlayCount]). When the server sent no count, the
 * count column is hidden — a number is never invented. Rank
 * comes from the shelf order itself.
 */
@Composable
fun CleanLightChartsRankedList(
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
            color = CleanLightTokens.Muted,
        )
        items.forEachIndexed { index, item ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(CleanLightTokens.QueueRowHeight)
                    .clip(RoundedCornerShape(CleanLightTokens.CardRadius))
                    .background(
                        CleanLightTokens.Surface,
                        RoundedCornerShape(CleanLightTokens.CardRadius),
                    )
                    .border(
                        1.dp,
                        CleanLightTokens.Hairline,
                        RoundedCornerShape(CleanLightTokens.CardRadius),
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
                    color = CleanLightTokens.Muted,
                    modifier = Modifier.width(28.dp),
                )
                Artwork(
                    url = item.thumbnailUrl,
                    videoId = item.videoId,
                    sizePx = ArtworkUrls.ROW_SIZE,
                    cornerRadiusDp = CleanLightTokens.ArtRadius,
                    modifier = Modifier.size(56.dp),
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        item.title,
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontWeight = FontWeight.Bold,
                        ),
                        color = CleanLightTokens.Ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val meta = auroraRankedMeta(item)
                    if (meta.isNotBlank()) {
                        Text(
                            meta,
                            style = MaterialTheme.typography.bodySmall,
                            color = CleanLightTokens.Muted,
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
                        color = CleanLightTokens.AccentText,
                        maxLines = 1,
                    )
                }
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = "Play ${item.title}",
                    tint = CleanLightTokens.Accent,
                    modifier = Modifier.size(24.dp),
                )
            }
        }
    }
}

/** "Your playlists": local playlists as clean rows with a pale square tile. */
@Composable
fun CleanLightPlaylistsStrip(
    shortcuts: List<HomeShortcut>,
    onPlaylistClick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val playlists = shortcuts.filter { it.kind == ShortcutKind.LOCAL_PLAYLIST }
    if (playlists.isEmpty()) return
    Column(modifier = modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
        CleanLightSectionLabel(title = "Your playlists", count = playlists.size)
        playlists.forEach { shortcut ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(CleanLightTokens.CardRadius))
                    .background(
                        CleanLightTokens.Surface,
                        RoundedCornerShape(CleanLightTokens.CardRadius),
                    )
                    .border(
                        1.dp,
                        CleanLightTokens.Hairline,
                        RoundedCornerShape(CleanLightTokens.CardRadius),
                    )
                    .clickable { onPlaylistClick(shortcut.id) }
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(CleanLightTokens.ArtRadius))
                        .background(CleanLightTokens.PlayDisc),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Filled.MusicNote,
                        contentDescription = null,
                        tint = CleanLightTokens.OnPlayDisc,
                        modifier = Modifier.size(24.dp),
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    shortcut.title,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontWeight = FontWeight.Bold,
                    ),
                    color = CleanLightTokens.Ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Icon(
                    imageVector = Icons.Filled.ChevronRight,
                    contentDescription = "Open ${shortcut.title}",
                    tint = CleanLightTokens.Muted,
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}
