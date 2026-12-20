package com.mozammil.verieon.ui.ytmusic

import androidx.compose.animation.animateColorAsState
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mozammil.verieon.data.innertube.ArtworkUrls
import com.mozammil.verieon.model.MoodCategory
import com.mozammil.verieon.model.Shelf
import com.mozammil.verieon.model.ShelfItem
import com.mozammil.verieon.ui.common.Artwork
import com.mozammil.verieon.ui.common.SongOverflowMenu
import com.mozammil.verieon.ui.common.formatPlayCount
import com.mozammil.verieon.ui.theme.DesignTokens

/**
 * YouTube Music Home, same-to-same with boss screenshots
 * (17 Dec 2026), own code + Verieon branding, no YT assets:
 * black bg with artwork-ambient gradient at the top (colour
 * follows the current/hero artwork, crossfades — never fixed
 * red), mood chips, "Song mixes" + Play all with 72dp song rows
 * in peek columns, eyebrow + big-title shelves of large square
 * cards, "Top songs" rows, a big dark-grey playlist card with
 * centred art + circular play + preview rows, and "Featured
 * playlists for you". All sections are mapped from real home
 * data (quickPicks / forYou / charts / newReleases / india /
 * shelves / moods) — no fake songs.
 */

private val YT_MOOD_CHIPS = listOf(
    "Podcasts", "Feel good", "Romance", "Relax", "Energise", "Workout", "Focus", "Party",
)

@Composable
fun YtMusicSectionLabel(
    title: String,
    count: Int? = null,
    modifier: Modifier = Modifier,
    eyebrow: String? = null,
    showArrow: Boolean = false,
    onArrowClick: (() -> Unit)? = null,
    actionLabel: String? = null,
    onActionClick: (() -> Unit)? = null,
) {
    Column(modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        if (!eyebrow.isNullOrBlank()) {
            Text(
                text = eyebrow.uppercase(),
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.SemiBold, letterSpacing = 0.8.sp, fontSize = 12.sp,
                ),
                color = YtMusicTokens.TextGrey,
                maxLines = 2,
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontWeight = FontWeight.Bold, fontSize = 26.sp,
                ),
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (actionLabel != null && onActionClick != null) {
                Box(
                    modifier = Modifier.clip(RoundedCornerShape(50))
                        .border(1.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(50))
                        .clickable(onClick = onActionClick)
                        .padding(horizontal = 14.dp, vertical = 7.dp),
                ) {
                    Text(actionLabel, color = Color.White, style = MaterialTheme.typography.labelLarge)
                }
            } else if (showArrow) {
                Icon(
                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = "See all $title",
                    tint = Color.White,
                    modifier = Modifier.size(30.dp)
                        .then(if (onArrowClick != null) Modifier.clickable(onClick = onArrowClick) else Modifier),
                )
            } else if (count != null) {
                Text("$count", style = MaterialTheme.typography.bodyMedium, color = YtMusicTokens.TextGrey)
            }
        }
    }
}

/** Song row: ~72dp square thumb, title, artist • plays, ⋮ right. */
@Composable
fun YtMusicSongRow(
    title: String,
    subtitle: String,
    thumbnailUrl: String?,
    videoId: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    item: ShelfItem? = null,
    thumbSize: Int = 72,
    highlighted: Boolean = false,
) {
    Row(
        modifier = modifier.fillMaxWidth()
            .then(
                if (highlighted) Modifier.clip(RoundedCornerShape(12.dp))
                    .background(YtMusicTokens.Surface) else Modifier,
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Artwork(
            url = thumbnailUrl, videoId = videoId,
            sizePx = ArtworkUrls.ROW_SIZE, cornerRadiusDp = 6.dp,
            modifier = Modifier.size(thumbSize.dp),
        )
        Spacer(modifier = Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold, fontSize = 17.sp),
                color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            val plays = formatPlayCount(item?.playCount)
            val sub = listOf(subtitle, plays ?: "").filter { it.isNotBlank() }.joinToString(" • ")
            if (sub.isNotBlank()) {
                Text(sub, style = MaterialTheme.typography.bodyMedium, color = YtMusicTokens.TextGrey,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        val track = item?.toTrack()
        if (track != null) {
            SongOverflowMenu(track = track)
        } else {
            Icon(Icons.Filled.MoreVert, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp))
        }
    }
}

/** Rows in horizontal peek columns of 4 (next column peeks in, like the screenshots). */
@Composable
private fun YtSongColumns(
    songs: List<ShelfItem>,
    onSongClick: (ShelfItem) -> Unit,
) {
    if (songs.isEmpty()) return
    LazyRow(
        contentPadding = PaddingValues(horizontal = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        items(songs.chunked(4)) { column ->
            Column(modifier = Modifier.fillParentMaxWidth(0.94f)) {
                column.forEach { item ->
                    YtMusicSongRow(
                        title = item.title, subtitle = item.subtitle,
                        thumbnailUrl = item.thumbnailUrl, videoId = item.videoId,
                        item = item, onClick = { onSongClick(item) },
                    )
                }
            }
        }
    }
}

/** Large square cards, title + artists below (screenshot shelves). */
@Composable
fun YtMusicShelfRow(
    shelf: Shelf,
    onSongClick: (ShelfItem) -> Unit,
    onBrowseClick: (ShelfItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (shelf.items.isEmpty()) return
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        modifier = modifier.fillMaxWidth(),
    ) {
        items(shelf.items, key = { it.videoId ?: it.browseId ?: it.title }) { item ->
            YtLargeCard(item) { if (item.isSong) onSongClick(item) else onBrowseClick(item) }
        }
    }
}

@Composable
private fun YtLargeCard(item: ShelfItem, onClick: () -> Unit) {
    Column(modifier = Modifier.width(176.dp).clickable(onClick = onClick)) {
        Box {
            Artwork(
                url = item.thumbnailUrl, videoId = item.videoId,
                sizePx = ArtworkUrls.ROW_SIZE, cornerRadiusDp = 8.dp,
                modifier = Modifier.size(176.dp),
            )
            Box(
                modifier = Modifier.padding(8.dp).size(22.dp).clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.45f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(item.title, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
            color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (item.subtitle.isNotBlank()) {
            Text(item.subtitle, style = MaterialTheme.typography.bodyMedium, color = YtMusicTokens.TextGrey,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun YtLargeCardsRow(
    items: List<ShelfItem>,
    onSongClick: (ShelfItem) -> Unit,
    onBrowseClick: (ShelfItem) -> Unit,
) {
    if (items.isEmpty()) return
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        items(items, key = { it.videoId ?: it.browseId ?: it.title }) { item ->
            YtLargeCard(item) { if (item.isSong) onSongClick(item) else onBrowseClick(item) }
        }
    }
}

/** Big playlist card: dark grey, centred square art, title, count/subtitle, circular play, preview rows. */
@Composable
private fun YtBigPlaylistCard(
    playlist: ShelfItem,
    preview: List<ShelfItem>,
    onOpen: () -> Unit,
    onPlay: () -> Unit,
    onPreviewClick: (ShelfItem) -> Unit,
) {
    Column(
        modifier = Modifier.padding(horizontal = 16.dp).fillMaxWidth()
            .clip(RoundedCornerShape(16.dp)).background(YtMusicTokens.Panel)
            .padding(horizontal = 20.dp, vertical = 20.dp),
    ) {
        Artwork(
            url = playlist.thumbnailUrl, videoId = playlist.videoId,
            sizePx = ArtworkUrls.ROW_SIZE, cornerRadiusDp = 8.dp,
            modifier = Modifier.size(190.dp).align(Alignment.CenterHorizontally).clickable(onClick = onOpen),
        )
        Spacer(modifier = Modifier.height(16.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(playlist.title, style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold, fontSize = 26.sp),
                    color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
                val sub = listOf(
                    playlist.subtitle,
                    if (preview.isNotEmpty()) "${preview.size} songs" else "",
                ).filter { it.isNotBlank() }.distinct().joinToString(" • ")
                if (sub.isNotBlank()) {
                    Text(sub, style = MaterialTheme.typography.bodyLarge, color = YtMusicTokens.TextGrey,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Box(
                modifier = Modifier.size(60.dp).clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.14f)).clickable(onClick = onPlay),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Filled.PlayArrow, contentDescription = "Play ${playlist.title}",
                    tint = Color.White, modifier = Modifier.size(32.dp))
            }
        }
        if (preview.isNotEmpty()) {
            Spacer(modifier = Modifier.height(12.dp))
            preview.take(3).forEach { item ->
                YtMusicSongRow(
                    title = item.title, subtitle = item.subtitle,
                    thumbnailUrl = item.thumbnailUrl, videoId = item.videoId,
                    item = item, thumbSize = 56, onClick = { onPreviewClick(item) },
                )
            }
        }
    }
}

@Composable
fun YtMusicHomeContent(
    quickPicks: List<ShelfItem>,
    forYouShelves: List<Shelf>,
    chartsShelves: List<Shelf>,
    newReleasesShelves: List<Shelf>,
    indiaShelves: List<Shelf>,
    shelves: List<Shelf>,
    categories: List<MoodCategory>,
    isLoading: Boolean,
    ambientColor: Color,
    onSongClick: (List<ShelfItem>, ShelfItem) -> Unit,
    onBrowseClick: (ShelfItem) -> Unit,
    onMoodChip: (String) -> Unit,
    onCategoryClick: (MoodCategory) -> Unit,
    onChartsClick: () -> Unit,
    onSearchClick: () -> Unit,
    onAudiobooksClick: () -> Unit = {},
    onPodcastsClick: () -> Unit = {},
    onRadioClick: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    // Ambient top tint follows the artwork colour, crossfading on
    // song change (boss order — never a fixed red background).
    val ambient by animateColorAsState(
        targetValue = ambientColor,
        animationSpec = tween(durationMillis = 600),
        label = "ytmHomeAmbient",
    )
    val topTint = lerp(Color.Black, ambient, 0.62f)

    val forYouSongs = forYouShelves.flatMap { it.items }.filter { it.isSong }
    val shelfSongs = shelves.flatMap { it.items }.filter { it.isSong }
    val chartSongs = chartsShelves.flatMap { it.items }.filter { it.isSong }
    val indiaSongs = indiaShelves.flatMap { it.items }.filter { it.isSong }
    val songMixes = listOf(quickPicks.filter { it.isSong }, forYouSongs, shelfSongs, chartSongs, indiaSongs)
        .firstOrNull { it.size >= 4 }
        ?: listOf(quickPicks, forYouSongs, shelfSongs, chartSongs).maxByOrNull { it.size }.orEmpty()
    val topSongs = chartSongs.ifEmpty { shelfSongs }.ifEmpty { songMixes }

    // Shelf pool in screenshot order; each shelf is used once.
    val pool = mutableListOf<Pair<String, Shelf>>()
    forYouShelves.forEach { pool += "Made for you" to it }
    newReleasesShelves.forEach { pool += "Fresh this week" to it }
    indiaShelves.forEach { pool += "Music that's hot and happening" to it }
    shelves.forEach { pool += "Picked for you" to it }
    val visiblePool = pool.filter { it.second.items.isNotEmpty() }
    val firstShelf = visiblePool.getOrNull(0)
    val restShelves = visiblePool.drop(1)

    val browseItems = (indiaShelves + forYouShelves + shelves + newReleasesShelves)
        .flatMap { it.items }.filter { !it.isSong }
        .distinctBy { it.browseId ?: it.title }
    val bigPlaylist = browseItems.firstOrNull()
    val featured = browseItems.drop(1).ifEmpty { browseItems }
        .ifEmpty { (forYouShelves + shelves).flatMap { it.items } }
    val previewSongs = indiaSongs.ifEmpty { chartSongs }.ifEmpty { songMixes }

    Box(modifier = modifier.fillMaxSize().background(YtMusicTokens.Background)) {
        Box(
            modifier = Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    0f to topTint,
                    0.35f to lerp(Color.Black, ambient, 0.28f),
                    0.62f to YtMusicTokens.Background,
                    1f to YtMusicTokens.Background,
                ),
            ),
        )
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 24.dp),
        ) {
            item {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(top = 2.dp, bottom = 14.dp),
                ) {
                    items(YT_MOOD_CHIPS) { chip ->
                        Box(
                            modifier = Modifier.clip(YtMusicTokens.ChipRadius)
                                .background(Color.White.copy(alpha = 0.14f))
                                .clickable { onMoodChip(chip) }
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                        ) {
                            Text(chip, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = Color.White)
                        }
                    }
                }
            }

            // Listen sections (21 Dec 2026, boss order): separate
            // Audiobooks / Podcasts / Live Radio cards, visible in
            // EVERY skin — the YT Music home previously returned
            // early and never showed them (boss verdict v1.5.0).
            item {
                Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                    Text(
                        "Listen",
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                        color = Color.White,
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        listOf(
                            Triple("🎧", "Audiobooks", onAudiobooksClick),
                            Triple("🎙", "Podcasts", onPodcastsClick),
                            Triple("📻", "Live Radio", onRadioClick),
                        ).forEach { (icon, label, onClick) ->
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(Color.White.copy(alpha = 0.14f))
                                    .clickable { onClick() }
                                    .padding(vertical = 18.dp, horizontal = 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text(icon, style = MaterialTheme.typography.headlineMedium)
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    label,
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontWeight = FontWeight.SemiBold,
                                    ),
                                    color = Color.White,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(22.dp))
                }
            }

            if (songMixes.isNotEmpty()) {
                item {
                    YtMusicSectionLabel(
                        title = "Song mixes",
                        actionLabel = "Play all",
                        onActionClick = { songMixes.firstOrNull()?.let { onSongClick(songMixes, it) } },
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    YtSongColumns(songMixes.take(16)) { onSongClick(songMixes, it) }
                    Spacer(modifier = Modifier.height(22.dp))
                }
            } else if (!isLoading) {
                item {
                    Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                        Text("Song mixes", style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                            color = Color.White)
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("Search for a song to start listening — your mixes will show up here.",
                            color = YtMusicTokens.TextGrey, style = MaterialTheme.typography.bodyLarge)
                        Spacer(modifier = Modifier.height(12.dp))
                        Box(
                            modifier = Modifier.clip(RoundedCornerShape(50)).background(Color.White)
                                .clickable(onClick = onSearchClick)
                                .padding(horizontal = 18.dp, vertical = 10.dp),
                        ) { Text("Search", color = Color.Black, fontWeight = FontWeight.Bold) }
                    }
                    Spacer(modifier = Modifier.height(22.dp))
                }
            }

            if (firstShelf != null) {
                item {
                    YtMusicSectionLabel(title = firstShelf.second.title, eyebrow = firstShelf.first)
                    Spacer(modifier = Modifier.height(12.dp))
                    YtMusicShelfRow(
                        shelf = firstShelf.second,
                        onSongClick = { onSongClick(firstShelf.second.items, it) },
                        onBrowseClick = onBrowseClick,
                    )
                    Spacer(modifier = Modifier.height(24.dp))
                }
            }

            if (topSongs.isNotEmpty()) {
                item {
                    YtMusicSectionLabel(title = "Top songs", showArrow = true, onArrowClick = onChartsClick)
                    Spacer(modifier = Modifier.height(8.dp))
                    YtSongColumns(topSongs.take(12)) { onSongClick(topSongs, it) }
                    Spacer(modifier = Modifier.height(24.dp))
                }
            }

            if (bigPlaylist != null) {
                item {
                    YtMusicSectionLabel(
                        title = "India's biggest hits",
                        eyebrow = "Music that's hot and happening",
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    YtBigPlaylistCard(
                        playlist = bigPlaylist,
                        preview = previewSongs,
                        onOpen = { onBrowseClick(bigPlaylist) },
                        onPlay = {
                            if (previewSongs.isNotEmpty()) onSongClick(previewSongs, previewSongs.first())
                            else onBrowseClick(bigPlaylist)
                        },
                        onPreviewClick = { onSongClick(previewSongs, it) },
                    )
                    Spacer(modifier = Modifier.height(24.dp))
                }
            }

            if (featured.isNotEmpty()) {
                item {
                    YtMusicSectionLabel(title = "Featured playlists for you", showArrow = true, onArrowClick = onChartsClick)
                    Spacer(modifier = Modifier.height(12.dp))
                    YtLargeCardsRow(
                        items = featured.take(12),
                        onSongClick = { onSongClick(featured, it) },
                        onBrowseClick = onBrowseClick,
                    )
                    Spacer(modifier = Modifier.height(24.dp))
                }
            }

            restShelves.forEach { (eyebrow, shelf) ->
                item(key = "ytm-${eyebrow}-${shelf.title}") {
                    YtMusicSectionLabel(title = shelf.title, eyebrow = eyebrow)
                    Spacer(modifier = Modifier.height(12.dp))
                    YtMusicShelfRow(
                        shelf = shelf,
                        onSongClick = { onSongClick(shelf.items, it) },
                        onBrowseClick = onBrowseClick,
                    )
                    Spacer(modifier = Modifier.height(24.dp))
                }
            }

            if (categories.isNotEmpty()) {
                item {
                    YtMusicSectionLabel(title = "Moods & genres")
                    Spacer(modifier = Modifier.height(12.dp))
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(categories.take(16)) { category ->
                            Box(
                                modifier = Modifier.clip(YtMusicTokens.ChipRadius)
                                    .background(YtMusicTokens.Chip)
                                    .clickable { onCategoryClick(category) }
                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                            ) {
                                Text(category.name, color = Color.White,
                                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold))
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Back-compat hero block (kept for any other caller): chips + Song mixes rows. */
@Composable
fun YtMusicHeroBlock(
    greeting: String,
    heroes: List<ShelfItem>,
    quickPicks: List<ShelfItem>,
    onPlayHero: (ShelfItem) -> Unit,
    onPickClick: (ShelfItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.padding(vertical = 8.dp)) {
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(YT_MOOD_CHIPS) { chip ->
                Box(
                    modifier = Modifier.clip(YtMusicTokens.ChipRadius).background(YtMusicTokens.Chip)
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                ) { Text(chip, color = Color.White, fontWeight = FontWeight.SemiBold) }
            }
        }
        if (quickPicks.isNotEmpty()) {
            Spacer(modifier = Modifier.height(20.dp))
            YtMusicSectionLabel(title = "Song mixes")
            Spacer(modifier = Modifier.height(8.dp))
            YtSongColumns(quickPicks.take(8), onPickClick)
        }
    }
}

/** Charts as song rows (Top songs style), no rank numbers. */
@Composable
fun YtMusicChartsRankedList(
    items: List<ShelfItem>,
    onSongClick: (ShelfItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        items.forEach { item ->
            YtMusicSongRow(
                title = item.title, subtitle = item.subtitle,
                thumbnailUrl = item.thumbnailUrl, videoId = item.videoId,
                item = item, onClick = { onSongClick(item) },
                modifier = Modifier.padding(horizontal = 8.dp),
            )
        }
    }
}
