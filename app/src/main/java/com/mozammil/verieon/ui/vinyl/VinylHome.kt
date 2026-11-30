package com.mozammil.verieon.ui.vinyl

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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mozammil.verieon.data.innertube.ArtworkUrls
import com.mozammil.verieon.model.HomeShortcut
import com.mozammil.verieon.model.Shelf
import com.mozammil.verieon.model.ShelfItem
import com.mozammil.verieon.model.ShortcutKind
import com.mozammil.verieon.ui.common.Artwork
import com.mozammil.verieon.ui.common.formatPlayCount
import com.mozammil.verieon.ui.theme.DesignTokens

/**
 * Vinyl Flow Home (redesign Stage 4 — VINYL FLOW).
 *
 * Warm retro turntable, dark-first: the hero is a big spinning
 * vinyl disc — black with groove rings, the track's artwork as
 * the gold-ringed label — under a "TURNTABLE" header pill.
 * Quick picks are rows with mini vinyl icons. Shelves are
 * "record crates": circular discs in a row, title/artist below.
 * Charts come in both forms: the disc row above, plus a ranked
 * list of 68 dp cards with mono amber ranks and real server play
 * counts (hidden when the server sent none, never invented).
 *
 * Own code only.
 */

/** A vinyl disc: black with groove rings, artwork as the label. */
@Composable
fun VinylDisc(
    thumbnailUrl: String?,
    videoId: String?,
    size: Dp,
    rotation: Float,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .size(size)
            .graphicsLayer { rotationZ = rotation },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(size)
                .clip(CircleShape)
                .background(VinylTokens.VinylBlack, CircleShape)
                .border(1.dp, Color.White.copy(alpha = 0.18f), CircleShape),
        )
        // Groove rings.
        listOf(0.88f, 0.76f, 0.64f).forEach { fraction ->
            Box(
                modifier = Modifier
                    .size(size * fraction)
                    .border(1.dp, Color.White.copy(alpha = 0.08f), CircleShape),
            )
        }
        // Label: the track artwork, gold-ringed.
        Box(
            modifier = Modifier
                .size(size * 0.42f)
                .clip(CircleShape)
                .border(2.dp, VinylTokens.GoldLabel, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Artwork(
                url = thumbnailUrl,
                videoId = videoId,
                sizePx = ArtworkUrls.HERO_SIZE,
                cornerRadiusDp = size * 0.21f,
                modifier = Modifier.fillMaxSize(),
            )
        }
        // Centre hole.
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(VinylTokens.Background, CircleShape)
                .border(1.dp, VinylTokens.GoldLabel, CircleShape),
        )
    }
}

/** Slow endless spin for the Home hero disc. */
@Composable
fun vinylHeroRotation(): Float {
    val infinite = rememberInfiniteTransition(label = "vinylHeroSpin")
    val angle by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 60_000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "vinylHeroAngle",
    )
    return angle
}

/** Mini vinyl icon: black disc with a gold centre dot. */
@Composable
fun VinylMiniDisc(
    size: Dp,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(VinylTokens.VinylBlack, CircleShape)
            .border(1.dp, VinylTokens.GoldLabel.copy(alpha = 0.7f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(size * 0.32f)
                .clip(CircleShape)
                .background(VinylTokens.GoldLabel, CircleShape),
        )
    }
}

/** Uppercase amber section title with a mini vinyl dot, e.g. "CHARTS — 10". */
@Composable
fun VinylSectionLabel(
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
        VinylMiniDisc(size = 20.dp)
        Text(
            text = title.uppercase(),
            style = MaterialTheme.typography.titleLarge.copy(
                fontWeight = FontWeight.Black,
                letterSpacing = 2.sp,
            ),
            color = VinylTokens.Cream,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (count != null) {
            Text(
                text = "— $count",
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontFamily = FontFamily.Monospace,
                ),
                color = VinylTokens.AmberText,
            )
        }
    }
}

/**
 * Hero: the "TURNTABLE" header pill, the big spinning disc
 * (last-played track) with title/artist + an amber Play button,
 * then quick picks as rows with mini vinyl icons. [hero] is null
 * on a fresh install — the caller then shows its search prompt
 * instead.
 */
@Composable
fun VinylHeroBlock(
    greeting: String,
    hero: ShelfItem?,
    quickPicks: List<ShelfItem>,
    onPlayHero: (ShelfItem) -> Unit,
    onPickClick: (ShelfItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    val rotation = vinylHeroRotation()
    Column(modifier = modifier.padding(horizontal = 20.dp, vertical = 16.dp)) {
        // Header pill: mini disc + TURNTABLE.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(VinylTokens.Surface, RoundedCornerShape(24.dp))
                .border(1.dp, VinylTokens.CardBorder, RoundedCornerShape(24.dp))
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            VinylMiniDisc(size = 28.dp)
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = "TURNTABLE",
                // Header-wrap fix (30 Nov 2026): titleLarge (22sp)
                // + 4sp letter-spacing made "TURNTABLE" wider than
                // the pill at phone width, so it wrapped mid-word
                // ("TURNTAB" / "LE"). Smaller type + tighter
                // tracking + maxLines = 1 keeps it on one line.
                style = MaterialTheme.typography.titleLarge.copy(
                    fontWeight = FontWeight.Black,
                    fontSize = 18.sp,
                    letterSpacing = 2.sp,
                ),
                color = VinylTokens.AmberText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = greeting,
                style = MaterialTheme.typography.bodyMedium,
                color = VinylTokens.Cream.copy(alpha = 0.8f),
            )
        }
        Spacer(modifier = Modifier.height(20.dp))
        if (hero != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                VinylDisc(
                    thumbnailUrl = hero.thumbnailUrl,
                    videoId = hero.videoId,
                    size = 160.dp,
                    rotation = rotation,
                )
                Spacer(modifier = Modifier.width(16.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Now spinning",
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 2.sp,
                        ),
                        color = VinylTokens.AmberText,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = hero.title,
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.Bold,
                        ),
                        color = VinylTokens.Cream,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (hero.subtitle.isNotBlank()) {
                        Text(
                            text = hero.subtitle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = VinylTokens.Cream.copy(alpha = 0.8f),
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
                        .background(VinylTokens.Amber, CircleShape)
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
                style = MaterialTheme.typography.titleLarge.copy(
                    fontWeight = FontWeight.Bold,
                ),
                color = VinylTokens.Cream,
            )
            Spacer(modifier = Modifier.height(12.dp))
            quickPicks.take(6).forEach { pick ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onPickClick(pick) }
                        .padding(vertical = DesignTokens.RowVerticalPadding),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    VinylMiniDisc(size = 40.dp)
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            pick.title,
                            style = MaterialTheme.typography.bodyLarge.copy(
                                fontWeight = FontWeight.SemiBold,
                            ),
                            color = VinylTokens.Cream,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (pick.subtitle.isNotBlank()) {
                            Text(
                                pick.subtitle,
                                style = MaterialTheme.typography.bodyMedium,
                                color = VinylTokens.Cream.copy(alpha = 0.7f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * One record crate: circular discs in a row with a thin amber
 * underline that fills as the crate scrolls. No header — the
 * caller renders [VinylSectionLabel] above it.
 */
@Composable
fun VinylShelfRow(
    shelf: Shelf,
    onSongClick: (ShelfItem) -> Unit,
    onBrowseClick: (ShelfItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    // H1: an empty shelf renders nothing — no blank row.
    if (shelf.items.isEmpty()) return
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    Column(modifier = modifier) {
        LazyRow(
            state = listState,
            contentPadding = PaddingValues(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            items(
                shelf.items,
                key = { it.videoId ?: it.browseId ?: it.title },
            ) { item ->
                Column(
                    modifier = Modifier
                        .width(112.dp)
                        .clickable {
                            if (item.isSong) onSongClick(item) else onBrowseClick(item)
                        }
                        .padding(vertical = 4.dp),
                ) {
                    VinylDisc(
                        thumbnailUrl = item.thumbnailUrl,
                        videoId = item.videoId,
                        size = 112.dp,
                        rotation = 0f,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        item.title,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = VinylTokens.Cream,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (item.subtitle.isNotBlank()) {
                        Text(
                            item.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = VinylTokens.Cream.copy(alpha = 0.7f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
        // Amber underline: fills with the crate's scroll progress.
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
                    .background(VinylTokens.Amber),
            )
        }
    }
}

/** "Your crates": playlists as stacked record sleeves. */
@Composable
fun VinylYourCratesStrip(
    shortcuts: List<HomeShortcut>,
    onPlaylistClick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val playlists = shortcuts.filter { it.kind == ShortcutKind.LOCAL_PLAYLIST }
    if (playlists.isEmpty()) return
    Column(modifier = modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
        VinylSectionLabel(title = "Your crates", count = playlists.size)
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
                        modifier = Modifier.size(96.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        // Two sleeve backs, then the face with a mini disc.
                        Box(
                            modifier = Modifier
                                .size(88.dp)
                                .offset(x = 8.dp, y = (-8).dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(VinylTokens.Surface),
                        )
                        Box(
                            modifier = Modifier
                                .size(88.dp)
                                .offset(x = 4.dp, y = (-4).dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(VinylTokens.SurfaceTop),
                        )
                        Box(
                            modifier = Modifier
                                .size(88.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(VinylTokens.Surface)
                                .border(1.dp, VinylTokens.Amber, RoundedCornerShape(12.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            VinylMiniDisc(size = 48.dp)
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        shortcut.title,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = VinylTokens.Cream,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/**
 * Charts as a ranked list: a stack of 68 dp cards with 12 dp
 * gaps, mono amber rank, 56 dp disc art, title/artist on
 * separate lines. The second form of Charts — the disc row above
 * it is the record crate.
 *
 * Real server play count only — hidden when the server sent
 * none, never invented. Rank comes from the shelf order itself.
 */
@Composable
fun VinylChartsRankedList(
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
            color = VinylTokens.AmberText,
        )
        items.forEachIndexed { index, item ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(68.dp)
                    .clip(RoundedCornerShape(VinylTokens.CardRadius))
                    .background(
                        VinylTokens.Surface,
                        RoundedCornerShape(VinylTokens.CardRadius),
                    )
                    .border(
                        1.dp,
                        VinylTokens.CardBorder,
                        RoundedCornerShape(VinylTokens.CardRadius),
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
                    color = VinylTokens.AmberText,
                    modifier = Modifier.width(28.dp),
                )
                VinylDisc(
                    thumbnailUrl = item.thumbnailUrl,
                    videoId = item.videoId,
                    size = 56.dp,
                    rotation = 0f,
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        item.title,
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontWeight = FontWeight.Bold,
                        ),
                        color = VinylTokens.Cream,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (item.subtitle.isNotBlank()) {
                        Text(
                            item.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = VinylTokens.Cream.copy(alpha = 0.7f),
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
                        color = VinylTokens.AmberText,
                        maxLines = 1,
                    )
                }
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = "Play ${item.title}",
                    tint = VinylTokens.Amber,
                    modifier = Modifier.size(24.dp),
                )
            }
        }
    }
}
