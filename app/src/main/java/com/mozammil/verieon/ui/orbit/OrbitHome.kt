package com.mozammil.verieon.ui.orbit

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mozammil.verieon.data.innertube.ArtworkUrls
import com.mozammil.verieon.model.Shelf
import com.mozammil.verieon.model.ShelfItem
import com.mozammil.verieon.ui.common.formatPlayCount
import com.mozammil.verieon.ui.common.Artwork
import com.mozammil.verieon.ui.theme.DesignTokens

/**
 * Orbit Home (redesign Stage 3, Direction 1 — ORBIT).
 *
 * No square cards anywhere: the hero is a "Now orbiting" disc
 * (the last-played track, slowly rotating), quick picks are a
 * 2-column lane of circular-art rows, and shelves are "orbit
 * lanes" — circular art with a thin gold underline that fills as
 * you scroll. The lane glow tints from the first card's artwork
 * through the shared ambient palette (the caller keeps the
 * background wash; this file only lays out the lanes).
 *
 * Own code only.
 */

/** Serif section title for an orbit lane. H4: an optional item
 *  [count] ("— N") so Orbit labels match the other skins, which
 *  all show one. */
@Composable
fun OrbitSectionLabel(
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
            text = title,
            // titleLarge is the serif display face.
            style = MaterialTheme.typography.titleLarge,
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (count != null) {
            Text(
                text = "— $count",
                style = MaterialTheme.typography.bodyMedium,
                color = OrbitTokens.Gold,
                maxLines = 1,
            )
        }
    }
}

/**
 * Hero: the "Now orbiting" disc (last-played track) in one row
 * with title/artist + a gold Play button, then quick picks as a
 * 2-column lane of circular-art rows (56 dp circles, 12 dp
 * vertical padding). [hero] is null on a fresh install — the
 * caller then shows its search prompt instead.
 */
@Composable
fun OrbitHeroBlock(
    greeting: String,
    hero: ShelfItem?,
    quickPicks: List<ShelfItem>,
    onPlayHero: (ShelfItem) -> Unit,
    onPickClick: (ShelfItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.padding(horizontal = 20.dp, vertical = 16.dp)) {
        // Greeting (Orbit mockup): serif gold greeting beside a
        // gold-ringed note circle — the orbit's circular motif.
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .border(1.5.dp, OrbitTokens.Gold, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.MusicNote,
                    contentDescription = null,
                    tint = OrbitTokens.Gold,
                    modifier = Modifier.size(24.dp),
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = greeting,
                // titleLarge is the serif display face.
                style = MaterialTheme.typography.titleLarge,
                color = OrbitTokens.GoldText,
            )
        }
        Spacer(modifier = Modifier.height(16.dp))
        if (hero != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                OrbitDisc(
                    item = hero,
                    size = OrbitTokens.HeroDiscSize,
                    rotating = true,
                )
                Spacer(modifier = Modifier.width(16.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Now orbiting",
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 2.sp,
                        ),
                        color = OrbitTokens.GoldText,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = hero.title,
                        style = MaterialTheme.typography.titleLarge,
                        color = Color.White,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (hero.subtitle.isNotBlank()) {
                        Text(
                            text = hero.subtitle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.8f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Spacer(modifier = Modifier.width(12.dp))
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .shadow(12.dp, CircleShape)
                        .clip(CircleShape)
                        .background(OrbitTokens.Gold, CircleShape)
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
                text = "Pick up where you left off",
                style = MaterialTheme.typography.titleLarge,
                color = Color.White,
            )
            Spacer(modifier = Modifier.height(12.dp))
            quickPicks.chunked(2).forEach { rowItems ->
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    rowItems.forEach { pick ->
                        OrbitQuickPickRow(
                            item = pick,
                            onClick = { onPickClick(pick) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    repeat(2 - rowItems.size) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }
}

/** One quick-pick row: 56 dp circle, title + artist, meta on its own line. */
@Composable
private fun OrbitQuickPickRow(
    item: ShelfItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .padding(vertical = DesignTokens.RowVerticalPadding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Artwork(
            url = item.thumbnailUrl,
            videoId = item.videoId,
            sizePx = ArtworkUrls.ROW_SIZE,
            cornerRadiusDp = 28.dp,
            modifier = Modifier.size(OrbitTokens.QuickPickArtSize),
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
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.7f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * One orbit lane: circular art (96 dp) with a thin gold underline
 * that fills as the lane scrolls. No header — the caller renders
 * [OrbitSectionLabel] above it.
 */
@Composable
fun OrbitShelfRow(
    shelf: Shelf,
    onSongClick: (ShelfItem) -> Unit,
    onBrowseClick: (ShelfItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    // H1: an empty shelf renders nothing — no blank row.
    if (shelf.items.isEmpty()) return
    val listState = rememberLazyListState()
    Column(modifier = modifier) {
        LazyRow(
            state = listState,
            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                horizontal = 20.dp,
            ),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            items(
                shelf.items,
                key = { it.videoId ?: it.browseId ?: it.title },
            ) { item ->
                Column(
                    modifier = Modifier
                        .width(96.dp)
                        .clickable {
                            if (item.isSong) onSongClick(item) else onBrowseClick(item)
                        }
                        .padding(vertical = 4.dp),
                ) {
                    Artwork(
                        url = item.thumbnailUrl,
                        videoId = item.videoId,
                        sizePx = ArtworkUrls.ROW_SIZE,
                        cornerRadiusDp = 48.dp,
                        modifier = Modifier.size(OrbitTokens.LaneArtSize),
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        item.title,
                        style = MaterialTheme.typography.bodyMedium.copy(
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
        // Gold underline: fills with the lane's scroll progress.
        val layoutInfo = listState.layoutInfo
        val totalItems = shelf.items.size
        val visibleCount = layoutInfo.visibleItemsInfo.size.coerceAtLeast(1)
        val firstIndex = listState.firstVisibleItemIndex
        val fill = if (totalItems <= visibleCount) {
            1f
        } else {
            (firstIndex.toFloat() / (totalItems - visibleCount).coerceAtLeast(1)).coerceIn(0f, 1f)
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(top = 8.dp)
                .height(2.dp)
                .background(Color.White.copy(alpha = 0.14f)),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fill)
                    .height(2.dp)
                    .background(OrbitTokens.Gold),
            )
        }
    }
}

/** A circular artwork disc; rotates slowly when [rotating]. */
@Composable
fun OrbitDisc(
    item: ShelfItem,
    size: androidx.compose.ui.unit.Dp,
    rotating: Boolean,
    modifier: Modifier = Modifier,
) {
    val rotation = if (rotating) {
        val infinite = rememberInfiniteTransition(label = "orbitDisc")
        val angle by infinite.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 60_000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "orbitDiscRotation",
        )
        angle
    } else {
        0f
    }
    Box(
        modifier = modifier
            .size(size)
            .shadow(12.dp, CircleShape)
            .clip(CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Artwork(
            url = item.thumbnailUrl,
            videoId = item.videoId,
            sizePx = ArtworkUrls.HERO_SIZE,
            cornerRadiusDp = size / 2,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { rotationZ = rotation },
        )
    }
}

/**
 * Charts as a ranked list (Stage 3 fidelity pass): mono gold rank,
 * circular art, title + artist. The second form of Charts — the
 * card row above it is the orbit lane.
 *
 * NO play counts: [ShelfItem] carries no plays/views field — the
 * server count lives on [com.mozammil.verieon.model.Track.viewCount],
 * which the shelf parser drops — so no numbers are shown or
 * invented here. Rank comes from the shelf order itself.
 */
@Composable
fun OrbitChartsRankedList(
    items: List<ShelfItem>,
    onSongClick: (ShelfItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 8.dp),
    ) {
        Text(
            text = "Top tracks",
            style = MaterialTheme.typography.titleMedium,
            color = Color.White,
            modifier = Modifier.padding(bottom = 8.dp),
        )
        items.forEachIndexed { index, item ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSongClick(item) }
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "${index + 1}",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = OrbitTokens.GoldText,
                    modifier = Modifier.width(28.dp),
                )
                Artwork(
                    url = item.thumbnailUrl,
                    videoId = item.videoId,
                    sizePx = ArtworkUrls.ROW_SIZE,
                    cornerRadiusDp = 24.dp,
                    modifier = Modifier.size(48.dp),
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
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.7f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                // Real server play count only (Stage 2b plumbing) —
                // hidden when the server sent none, never invented.
                val count = formatPlayCount(item.playCount)
                if (count != null) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = count,
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = OrbitTokens.GoldText,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}
