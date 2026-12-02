package com.mozammil.verieon.ui.concert

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.ui.graphics.Color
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
import com.mozammil.verieon.ui.common.Artwork
import com.mozammil.verieon.ui.common.formatPlayCount
import com.mozammil.verieon.ui.common.HeroCarousel
import com.mozammil.verieon.ui.theme.DesignTokens

/**
 * Concert Home (redesign Stage 4 — CONCERT STAGE).
 *
 * The hero is a gold-framed stage poster (the last-played track)
 * under a "LIVE • CONCERT MODE" badge, with the greeting in big
 * condensed white caps and quick picks as a front-row list of
 * gold-framed rows. Shelves are poster rows: gold-framed portrait
 * cards with a red play chip. Section titles are uppercase
 * condensed white with a red rule and a small mono amber count.
 * Charts render in BOTH forms — the poster row above, plus the
 * ranked list below with REAL server play counts (hidden when the
 * server sent none, never invented).
 *
 * Own code only.
 */

/** Uppercase condensed section title + red rule + mono amber count. */
@Composable
fun ConcertSectionLabel(
    title: String,
    count: Int? = null,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = DesignTokens.ScreenPadding, vertical = 8.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = title.uppercase(),
                style = MaterialTheme.typography.titleLarge.copy(
                    fontWeight = FontWeight.Black,
                    letterSpacing = 2.sp,
                ),
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (count != null) {
                Text(
                    text = "— $count",
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontFamily = FontFamily.Monospace,
                    ),
                    color = ConcertTokens.AmberText,
                )
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Box(
            modifier = Modifier
                .size(width = 48.dp, height = 3.dp)
                .background(ConcertTokens.Red),
        )
    }
}

/**
 * Hero: the "LIVE • CONCERT MODE" badge, the greeting in big
 * condensed caps, the headliner poster (last-played track) in its
 * gold frame with the glowing amber ring play button, then quick
 * picks as a front-row list of gold-framed rows. [hero] is null on
 * a fresh install — the caller then shows its search prompt
 * instead.
 */
@Composable
fun ConcertHeroBlock(
    greeting: String,
    heroes: List<ShelfItem>,
    quickPicks: List<ShelfItem>,
    onPlayHero: (ShelfItem) -> Unit,
    onPickClick: (ShelfItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.padding(horizontal = 20.dp, vertical = 16.dp)) {
        // "LIVE • CONCERT MODE" badge — the reference header.
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(ConcertTokens.Red, CircleShape),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "LIVE • CONCERT MODE",
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 2.sp,
                ),
                color = ConcertTokens.RedText,
            )
        }
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = greeting,
            style = MaterialTheme.typography.headlineLarge.copy(
                fontWeight = FontWeight.Black,
                letterSpacing = 1.sp,
            ),
            color = MaterialTheme.colorScheme.onBackground,
        )
        Spacer(modifier = Modifier.height(16.dp))
        if (heroes.isNotEmpty()) {
            HeroCarousel(
                heroes = heroes,
                onPlay = onPlayHero,
            )
            Spacer(modifier = Modifier.height(16.dp))
        }
        if (quickPicks.isNotEmpty()) {
            Text(
                text = "FRONT ROW — PICK UP WHERE YOU LEFT OFF",
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 2.sp,
                ),
                color = ConcertTokens.AmberText,
            )
            Spacer(modifier = Modifier.height(12.dp))
            quickPicks.take(4).forEach { pick ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(ConcertTokens.CardRadius))
                        .background(
                            ConcertTokens.Surface,
                            RoundedCornerShape(ConcertTokens.CardRadius),
                        )
                        .border(
                            1.dp,
                            ConcertTokens.CardBorder,
                            RoundedCornerShape(ConcertTokens.CardRadius),
                        )
                        .clickable { onPickClick(pick) }
                        .padding(horizontal = 12.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(RoundedCornerShape(ConcertTokens.PosterRadius))
                            .border(
                                2.dp,
                                ConcertTokens.GoldFrame,
                                RoundedCornerShape(ConcertTokens.PosterRadius),
                            ),
                    ) {
                        Artwork(
                            url = pick.thumbnailUrl,
                            videoId = pick.videoId,
                            sizePx = ArtworkUrls.ROW_SIZE,
                            cornerRadiusDp = 10.dp,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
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
                        tint = ConcertTokens.Amber,
                        modifier = Modifier.size(24.dp),
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }
}

/**
 * The headliner poster: artwork in an ornate gold frame (outer
 * gold border + inner cream hairline), title + artist below, and
 * the glowing amber ring play button overlapping the bottom edge.
 */
@Composable
fun ConcertPosterCard(
    item: ShelfItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.clickable(onClick = onClick)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(ConcertTokens.PosterRadius))
                .background(
                    ConcertTokens.GoldFrame,
                    RoundedCornerShape(ConcertTokens.PosterRadius),
                )
                .padding(6.dp),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        1.dp,
                        ConcertTokens.Cream.copy(alpha = 0.7f),
                        RoundedCornerShape(8.dp),
                    )
                    .padding(3.dp),
            ) {
                Artwork(
                    url = item.thumbnailUrl,
                    videoId = item.videoId,
                    sizePx = ArtworkUrls.HERO_SIZE,
                    cornerRadiusDp = 8.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(240.dp),
                )
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 0.dp),
        ) {
            Column(modifier = Modifier.padding(top = 12.dp, end = 76.dp)) {
                Text(
                    item.title,
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontWeight = FontWeight.Black,
                        letterSpacing = 1.sp,
                    ),
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (item.subtitle.isNotBlank()) {
                    Text(
                        item.subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            // Glowing amber ring play button, overlapping the poster.
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(y = (-28).dp)
                    .size(64.dp)
                    .shadow(12.dp, CircleShape)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.55f), CircleShape)
                    .border(3.dp, ConcertTokens.Amber, CircleShape)
                    .clickable(onClick = onClick),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = "Play ${item.title}",
                    tint = Color.White,
                    modifier = Modifier.size(32.dp),
                )
            }
        }
    }
}

/**
 * One shelf as a poster row: gold-framed portrait cards (160 dp
 * wide) with a red play chip at the bottom-right of the artwork.
 * No header — the caller renders [ConcertSectionLabel] above it.
 */
@Composable
fun ConcertShelfRow(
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
                    .width(136.dp)
                    .clickable {
                        if (item.isSong) onSongClick(item) else onBrowseClick(item)
                    },
            ) {
                Box {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(ConcertTokens.PosterRadius))
                            .background(
                                ConcertTokens.GoldFrame,
                                RoundedCornerShape(ConcertTokens.PosterRadius),
                            )
                            .padding(4.dp),
                    ) {
                        Artwork(
                            url = item.thumbnailUrl,
                            videoId = item.videoId,
                            sizePx = ArtworkUrls.ROW_SIZE,
                            cornerRadiusDp = 8.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(128.dp),
                        )
                    }
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .offset(x = (-8).dp, y = (-8).dp)
                            .size(28.dp)
                            .shadow(8.dp, CircleShape)
                            .clip(CircleShape)
                            .background(ConcertTokens.Red, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PlayArrow,
                            contentDescription = "Play ${item.title}",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    item.title,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontWeight = FontWeight.Bold,
                    ),
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (item.subtitle.isNotBlank()) {
                    Text(
                        item.subtitle,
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

/** "Your stage": playlists as gold-framed stage posters. */
@Composable
fun ConcertYourStageStrip(
    shortcuts: List<HomeShortcut>,
    onPlaylistClick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val playlists = shortcuts.filter { it.kind == ShortcutKind.LOCAL_PLAYLIST }
    if (playlists.isEmpty()) return
    Column(modifier = modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
        ConcertSectionLabel(title = "Your stage", count = playlists.size)
        LazyRow(
            contentPadding = PaddingValues(vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            items(playlists, key = { it.id }) { shortcut ->
                Column(
                    modifier = Modifier
                        .width(120.dp)
                        .clickable { onPlaylistClick(shortcut.id) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        modifier = Modifier
                            .size(96.dp)
                            .clip(RoundedCornerShape(ConcertTokens.PosterRadius))
                            .background(
                                ConcertTokens.GoldFrame,
                                RoundedCornerShape(ConcertTokens.PosterRadius),
                            )
                            .padding(4.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    ConcertTokens.SurfaceTop,
                                    RoundedCornerShape(8.dp),
                                )
                                .border(
                                    1.dp,
                                    ConcertTokens.Red.copy(alpha = 0.6f),
                                    RoundedCornerShape(8.dp),
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Filled.MusicNote,
                                contentDescription = null,
                                tint = ConcertTokens.Amber,
                                modifier = Modifier.size(32.dp),
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        shortcut.title,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/**
 * Charts as a ranked list: red mono rank, gold-framed art, title
 * + artist, and the REAL server play count — hidden when the
 * server sent none, never invented. The second form of Charts —
 * the poster row above it is the card row.
 */
@Composable
fun ConcertChartsRankedList(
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
            color = ConcertTokens.AmberText,
        )
        items.forEachIndexed { index, item ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(68.dp)
                    .clip(RoundedCornerShape(ConcertTokens.CardRadius))
                    .background(
                        ConcertTokens.Surface,
                        RoundedCornerShape(ConcertTokens.CardRadius),
                    )
                    .border(
                        1.dp,
                        ConcertTokens.CardBorder,
                        RoundedCornerShape(ConcertTokens.CardRadius),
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
                    color = ConcertTokens.RedText,
                    modifier = Modifier.width(28.dp),
                )
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(RoundedCornerShape(ConcertTokens.PosterRadius))
                        .border(
                            2.dp,
                            ConcertTokens.GoldFrame,
                            RoundedCornerShape(ConcertTokens.PosterRadius),
                        ),
                ) {
                    Artwork(
                        url = item.thumbnailUrl,
                        videoId = item.videoId,
                        sizePx = ArtworkUrls.ROW_SIZE,
                        cornerRadiusDp = 10.dp,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        item.title,
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontWeight = FontWeight.Bold,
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
                // Real server play count only — hidden when the
                // server sent none, never invented.
                val count = formatPlayCount(item.playCount)
                if (count != null) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = count,
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = ConcertTokens.AmberText,
                        maxLines = 1,
                    )
                }
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = "Play ${item.title}",
                    tint = ConcertTokens.Red,
                    modifier = Modifier.size(24.dp),
                )
            }
        }
    }
}
