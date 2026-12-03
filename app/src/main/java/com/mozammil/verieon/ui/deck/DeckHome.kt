package com.mozammil.verieon.ui.deck

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import com.mozammil.verieon.data.innertube.ArtworkUrls
import com.mozammil.verieon.model.HomeShortcut
import com.mozammil.verieon.model.Shelf
import com.mozammil.verieon.model.ShelfItem
import com.mozammil.verieon.model.ShortcutKind
import com.mozammil.verieon.ui.common.HeroCarousel
import com.mozammil.verieon.ui.common.formatPlayCount
import com.mozammil.verieon.ui.common.Artwork
import com.mozammil.verieon.ui.theme.DesignTokens

/**
 * Deck Home (redesign Stage 3, Direction 3 — DECK).
 *
 * Greeting in bold sans + a "Deal me something" gold button — one
 * tap deals a fresh 5-card hand (a shuffle of For-you picks) into
 * a horizontal fan you can flick through. Shelves are horizontal
 * card decks: tall portrait cards, slightly rotated alternately,
 * straightening on scroll-stop. Section titles in bold sans with
 * a small mono count ("CHARTS — 10"). "Your deck" shows playlists
 * as a stacked-deck visual.
 *
 * Own code only.
 */

/** Bold-sans section title + mono count, e.g. "CHARTS — 10". */
@Composable
fun DeckSectionLabel(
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
                color = DeckTokens.GoldText,
            )
        }
    }
}

/**
 * Hero: greeting + the shared HeroCarousel (Dec 2026) — the
 * Echo-style swipeable portrait cards replaced the 5-card hand at
 * the top of Home. The hand's flick-to-dismiss stays alive in the
 * Deck shelves (DeckShelfRow), but the top of Home is the carousel
 * in every skin. [heroes] are the real recommendations (the same
 * hero candidates Aurora uses). Slimmed (Dec 2026): the greeting
 * is one step smaller (headlineMedium) — still one line, less bulk.
 */
@Composable
fun DeckHeroBlock(
    greeting: String,
    heroes: List<ShelfItem>,
    onPlayCard: (ShelfItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.padding(horizontal = 20.dp, vertical = 16.dp)) {
        Text(
            text = greeting,
            style = MaterialTheme.typography.headlineMedium.copy(
                fontWeight = FontWeight.Bold,
            ),
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(modifier = Modifier.height(16.dp))
        if (heroes.isNotEmpty()) {
            HeroCarousel(
                heroes = heroes,
                onPlay = onPlayCard,
            )
        } else {
            Text(
                text = "Search for a song, artist or album to start listening.",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** One tall portrait card: artwork on top, title/artist below, gold Play corner button. */
@Composable
fun DeckPortraitCard(
    item: ShelfItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(DeckTokens.CardRadius))
            .background(DeckTokens.CardSurface, RoundedCornerShape(DeckTokens.CardRadius))
            .border(1.dp, DeckTokens.CardBorder, RoundedCornerShape(DeckTokens.CardRadius))
            .clickable(onClick = onClick),
    ) {
        Box {
            Artwork(
                url = item.thumbnailUrl,
                videoId = item.videoId,
                sizePx = ArtworkUrls.ROW_SIZE,
                cornerRadiusDp = DeckTokens.CardRadius,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(116.dp),
            )
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .offset(x = (-8).dp, y = (-8).dp)
                    .size(30.dp)
                    .shadow(8.dp, androidx.compose.foundation.shape.CircleShape)
                    .clip(androidx.compose.foundation.shape.CircleShape)
                    .background(DeckTokens.Gold, androidx.compose.foundation.shape.CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = "Play ${item.title}",
                    tint = Color.Black,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        Column(modifier = Modifier.padding(12.dp)) {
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
    }
}

/**
 * One shelf as a horizontal card deck: tall portrait cards,
 * rotated alternately (-1.5° / +1.5°), straightening on
 * scroll-stop. Dismissed cards are hidden for the day.
 */
@Composable
fun DeckShelfRow(
    shelf: Shelf,
    dismissedToday: Set<String>,
    onSongClick: (ShelfItem) -> Unit,
    onBrowseClick: (ShelfItem) -> Unit,
    onDismissCard: (ShelfItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()
    val scrolling = listState.isScrollInProgress
    val visibleItems = shelf.items.filterNot {
        (it.videoId ?: it.title) in dismissedToday
    }
    // H1: an empty shelf (or one fully dismissed for the day)
    // renders nothing — no blank row.
    if (visibleItems.isEmpty()) return
    LazyRow(
        state = listState,
        contentPadding = PaddingValues(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        modifier = modifier,
    ) {
        itemsIndexed(
            visibleItems,
            key = { _, item -> item.videoId ?: item.browseId ?: item.title },
        ) { index, item ->
            val targetRotation = if (scrolling) shelfCardRotation(index) else 0f
            val rotation by animateFloatAsState(
                targetValue = targetRotation,
                animationSpec = spring(
                    stiffness = DECK_SPRING_STIFFNESS,
                    dampingRatio = deckDampingRatio(),
                ),
                label = "deckShelfTilt",
            )
            DeckFlickCard(
                surface = FlickSurface.CARD,
                enabledActions = setOf(FlickAction.PLAY, FlickAction.DISMISS),
                itemTitle = item.title,
                onCommit = { action ->
                    when (action) {
                        FlickAction.PLAY -> {
                            if (item.isSong) onSongClick(item) else onBrowseClick(item)
                        }
                        FlickAction.DISMISS -> onDismissCard(item)
                        else -> Unit
                    }
                },
                axis = FlickAxis.VERTICAL,
                modifier = Modifier
                    .width(136.dp)
                    .graphicsLayer { rotationZ = rotation },
            ) {
                DeckPortraitCard(
                    item = item,
                    onClick = {
                        if (item.isSong) onSongClick(item) else onBrowseClick(item)
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

/** "Your deck": playlists as a stacked-deck visual. */
@Composable
fun DeckYourDeckStrip(
    shortcuts: List<HomeShortcut>,
    onPlaylistClick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val playlists = shortcuts.filter { it.kind == ShortcutKind.LOCAL_PLAYLIST }
    if (playlists.isEmpty()) return
    Column(modifier = modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
        DeckSectionLabel(title = "Your deck", count = playlists.size)
        LazyRow(
            contentPadding = PaddingValues(vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            itemsIndexed(playlists, key = { _, s -> s.id }) { _, shortcut ->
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
                        // Three offset card backs, then the face.
                        Box(
                            modifier = Modifier
                                .size(88.dp)
                                .offset(x = 8.dp, y = (-8).dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(DeckTokens.CardSurface),
                        )
                        Box(
                            modifier = Modifier
                                .size(88.dp)
                                .offset(x = 4.dp, y = (-4).dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(DeckTokens.CardSurfaceTop),
                        )
                        Box(
                            modifier = Modifier
                                .size(88.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(DeckTokens.CardSurface)
                                .border(1.dp, DeckTokens.Gold, RoundedCornerShape(12.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Filled.MusicNote,
                                contentDescription = null,
                                tint = DeckTokens.Gold,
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
 * Charts as a ranked list (Stage 3 fidelity pass): a stack of
 * 68 dp cards with 12 dp gaps, mono gold rank, 56 dp art,
 * title/artist on separate lines. The second form of Charts —
 * the card row above it is the tall-portrait deck.
 *
 * NO play counts: [ShelfItem] carries no plays/views field — the
 * server count lives on [com.mozammil.verieon.model.Track.viewCount],
 * which the shelf parser drops — so no numbers are shown or
 * invented here. Rank comes from the shelf order itself.
 */
@Composable
fun DeckChartsRankedList(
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
            color = DeckTokens.GoldText,
        )
        items.forEachIndexed { index, item ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(68.dp)
                    .clip(RoundedCornerShape(DeckTokens.CardRadius))
                    .background(
                        DeckTokens.CardSurface,
                        RoundedCornerShape(DeckTokens.CardRadius),
                    )
                    .border(
                        1.dp,
                        DeckTokens.CardBorder,
                        RoundedCornerShape(DeckTokens.CardRadius),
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
                    color = DeckTokens.GoldText,
                    modifier = Modifier.width(28.dp),
                )
                Artwork(
                    url = item.thumbnailUrl,
                    videoId = item.videoId,
                    sizePx = ArtworkUrls.ROW_SIZE,
                    cornerRadiusDp = 12.dp,
                    modifier = Modifier.size(56.dp),
                )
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
                        color = DeckTokens.GoldText,
                        maxLines = 1,
                    )
                }
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = "Play ${item.title}",
                    tint = DeckTokens.Gold,
                    modifier = Modifier.size(24.dp),
                )
            }
        }
    }
}
