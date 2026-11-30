package com.mozammil.verieon.ui.aurora

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.mozammil.verieon.data.innertube.ArtworkUrls
import com.mozammil.verieon.model.Shelf
import com.mozammil.verieon.model.ShelfItem
import com.mozammil.verieon.ui.common.Artwork
import com.mozammil.verieon.ui.common.SongOverflowMenu
import com.mozammil.verieon.ui.theme.DesignTokens

/**
 * Aurora Home (redesign Stage 2, Direction 2).
 *
 * The top recommendation is a full-bleed hero card — tall,
 * edge-to-edge artwork, large serif title, a gold Play pill
 * overlapping its bottom edge. Swiping the hero sideways crossfades
 * to the next recommendation AND the background aurora crossfades
 * with it (HomeScreen derives the background palette from the
 * hero's artwork while nothing is playing). Below: shelves as
 * frosted glass panels, quick picks as a 2×2 grid of glass tiles
 * with 96 dp artwork.
 *
 * Own code only; the hero-card idea is the Apple/Spotify editorial
 * card, recombined here with the aurora that follows it.
 */

/**
 * Hero candidates: the first items of the For-you shelves, then
 * Charts, then quick picks — deduped by videoId, capped at 5.
 * Real recommendations only, never invented: an empty input yields
 * an empty list and Home falls back to its search prompt.
 *
 * Verdict fix (30 Nov 2026): the Home browse [shelves] are the
 * last-resort source. Before this, a phone whose For-you, Charts
 * AND quick picks were all empty — but whose Home shelves had
 * loaded — showed the plain "Search for a song…" fallback instead
 * of a hero, so Aurora Home read as the old screen even though
 * playable recommendations were on screen. The hero now shows
 * whenever ANY playable item exists; only a truly empty Home
 * falls back to the search prompt.
 */
fun auroraHeroCandidates(
    forYouShelves: List<Shelf>,
    chartsShelves: List<Shelf>,
    quickPicks: List<ShelfItem>,
    shelves: List<Shelf> = emptyList(),
    maxHeroes: Int = 5,
): List<ShelfItem> {
    val seen = mutableSetOf<String>()
    val heroes = mutableListOf<ShelfItem>()
    fun add(item: ShelfItem) {
        val key = item.videoId ?: item.browseId ?: item.title
        if (seen.add(key)) heroes += item
    }
    forYouShelves.forEach { shelf -> shelf.items.take(2).forEach(::add) }
    chartsShelves.forEach { shelf -> shelf.items.take(2).forEach(::add) }
    quickPicks.forEach(::add)
    shelves.forEach { shelf -> shelf.items.take(2).forEach(::add) }
    return heroes.take(maxHeroes)
}

/**
 * Swipeable hero carousel. A horizontal drag past the threshold
 * moves to the next / previous recommendation; the card crossfades
 * over 600 ms and the page dots follow. Tapping the gold Play pill
 * plays the current hero (and queues its list via [onPlay]).
 */
@Composable
fun AuroraHeroCarousel(
    heroes: List<ShelfItem>,
    onPlay: (ShelfItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (heroes.isEmpty()) return
    var index by remember { mutableIntStateOf(0) }
    val current = heroes[index.coerceIn(0, heroes.lastIndex)]
    var dragTotal by remember { mutableIntStateOf(0) }

    Column(modifier = modifier) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .pointerInput(heroes.size) {
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            when {
                                dragTotal < -80 && index < heroes.lastIndex -> index++
                                dragTotal > 80 && index > 0 -> index--
                            }
                            dragTotal = 0
                        },
                        onDragCancel = { dragTotal = 0 },
                        onHorizontalDrag = { change, dragAmount ->
                            change.consume()
                            dragTotal += dragAmount.toInt()
                        },
                    )
                },
        ) {
            AnimatedContent(
                targetState = current,
                transitionSpec = {
                    fadeIn(
                        tween(
                            DesignTokens.AmbientCrossfadeMs,
                            easing = DesignTokens.StandardEasing,
                        ),
                    ) togetherWith fadeOut(
                        tween(
                            DesignTokens.AmbientCrossfadeMs,
                            easing = DesignTokens.StandardEasing,
                        ),
                    )
                },
                label = "auroraHero",
            ) { hero ->
                AuroraHeroCard(
                    item = hero,
                    onPlay = { onPlay(hero) },
                )
            }
            // Gold Play pill overlapping the card's bottom edge.
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .offset(y = 28.dp)
                    .size(64.dp)
                    .shadow(12.dp, CircleShape)
                    .clip(CircleShape)
                    .background(AuroraTokens.Gold, CircleShape)
                    .clickable { onPlay(current) },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = "Play ${current.title}",
                    tint = Color.Black,
                    modifier = Modifier.size(36.dp),
                )
            }
        }
        // Room for the overlapping pill, then the page dots.
        Spacer(modifier = Modifier.height(36.dp))
        if (heroes.size > 1) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
            ) {
                heroes.forEachIndexed { dotIndex, _ ->
                    Box(
                        modifier = Modifier
                            .padding(horizontal = 3.dp)
                            .size(if (dotIndex == index) 8.dp else 6.dp)
                            .clip(CircleShape)
                            .background(
                                if (dotIndex == index) {
                                    AuroraTokens.Gold
                                } else {
                                    Color.White.copy(alpha = 0.4f)
                                },
                            ),
                    )
                }
            }
        }
    }
}

/** One hero card: tall edge-to-edge art, serif title, gradient legibility. */
@Composable
private fun AuroraHeroCard(
    item: ShelfItem,
    onPlay: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(320.dp)
            .clip(RoundedCornerShape(AuroraTokens.HeroRadius))
            .clickable(onClick = onPlay),
    ) {
        AsyncImage(
            model = ArtworkUrls.heroArtworkUrl(item.thumbnailUrl, item.videoId),
            contentDescription = "Artwork for ${item.title}",
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to Color.Transparent,
                        0.55f to Color.Transparent,
                        1.0f to Color.Black.copy(alpha = 0.78f),
                    ),
                ),
        )
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 20.dp, end = 20.dp, bottom = 44.dp),
        ) {
            Text(
                text = item.title,
                // titleLarge is the serif display face, sized up for the hero.
                style = MaterialTheme.typography.titleLarge.copy(fontSize = 32.sp),
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (item.subtitle.isNotBlank()) {
                Text(
                    text = item.subtitle,
                    style = MaterialTheme.typography.bodyLarge,
                    color = Color.White.copy(alpha = 0.85f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** One quick-pick glass tile: 96 dp artwork, title, subtitle. */
@Composable
fun AuroraQuickPickTile(
    item: ShelfItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .auroraGlass()
            .clickable(onClick = onClick)
            .padding(12.dp),
    ) {
        Artwork(
            url = item.thumbnailUrl,
            videoId = item.videoId,
            cornerRadiusDp = AuroraTokens.ShelfArtRadius,
            modifier = Modifier.size(AuroraTokens.QuickPickArtSize),
        )
        Spacer(modifier = Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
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
            // Queue feature: the overflow menu on a quick-pick tile
            // (Add to queue / Play next). Song items only.
            item.toTrack()?.let { track ->
                SongOverflowMenu(track = track)
            }
        }
    }
}
