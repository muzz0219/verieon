package com.mozammil.verieon.ui.waveform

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
 * Waveform Live Home (redesign Stage 4 — WAVEFORM LIVE).
 *
 * The hero is a full-width live waveform panel: the last-played
 * track's waveform pulses above a bold white title and a green
 * small-caps artist, with a glowing green ring play button.
 * Quick picks and shelves keep artwork but carry a waveform
 * strip under it; section titles are bold white with a green
 * small-caps kicker.
 *
 * Own code only.
 */

/** Bold section title + green small-caps kicker. */
@Composable
fun WaveformSectionLabel(
    title: String,
    count: Int? = null,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = DesignTokens.ScreenPadding, vertical = 8.dp),
    ) {
        Text(
            text = title.uppercase(),
            style = MaterialTheme.typography.labelLarge.copy(
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 2.sp,
            ),
            color = WaveformTokens.GreenText,
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge.copy(
                    fontWeight = FontWeight.Bold,
                ),
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (count != null) {
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "$count",
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = WaveformTokens.Green,
                )
            }
        }
    }
}

/**
 * Hero: greeting + a live waveform panel for the last-played
 * track (bold white title, green small-caps artist, glowing
 * ring play button), then quick picks as rows with a mini
 * waveform icon. [hero] is null on a fresh install — the caller
 * then shows its search prompt instead.
 */
@Composable
fun WaveformHeroBlock(
    greeting: String,
    hero: ShelfItem?,
    quickPicks: List<ShelfItem>,
    isPlayingHero: Boolean,
    onPlayHero: (ShelfItem) -> Unit,
    onPickClick: (ShelfItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.padding(horizontal = 20.dp, vertical = 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            MiniWaveformIcon(
                seed = "octave",
                isPlaying = true,
                modifier = Modifier.size(36.dp),
            )
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = greeting,
                style = MaterialTheme.typography.titleLarge.copy(
                    fontWeight = FontWeight.Bold,
                ),
                color = Color.White,
            )
        }
        Spacer(modifier = Modifier.height(16.dp))
        if (hero != null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(WaveformTokens.CardRadius)
                    .background(WaveformTokens.Surface, WaveformTokens.CardRadius)
                    .border(1.dp, WaveformTokens.LineFaint, WaveformTokens.CardRadius)
                    .clickable { onPlayHero(hero) }
                    .padding(16.dp),
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "NOW PLAYING",
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 2.sp,
                        ),
                        color = WaveformTokens.GreenText,
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    WaveformBars(
                        seed = hero.videoId ?: hero.title,
                        isPlaying = isPlayingHero,
                        barCount = 56,
                        height = WaveformTokens.HeroWaveHeight,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = hero.title,
                        style = MaterialTheme.typography.headlineSmall.copy(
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
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 2.sp,
                            ),
                            color = WaveformTokens.GreenText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(androidx.compose.foundation.shape.CircleShape)
                            .background(Color.Transparent, androidx.compose.foundation.shape.CircleShape)
                            .border(
                                2.dp,
                                WaveformTokens.Green,
                                androidx.compose.foundation.shape.CircleShape,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PlayArrow,
                            contentDescription = "Play ${hero.title}",
                            tint = WaveformTokens.Green,
                            modifier = Modifier.size(36.dp),
                        )
                    }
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
                color = Color.White,
            )
            Spacer(modifier = Modifier.height(12.dp))
            quickPicks.take(4).forEach { pick ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(WaveformTokens.RowRadius)
                        .background(WaveformTokens.Surface, WaveformTokens.RowRadius)
                        .clickable { onPickClick(pick) }
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    MiniWaveformIcon(
                        seed = pick.videoId ?: pick.title,
                        isPlaying = false,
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
                        tint = WaveformTokens.Green,
                        modifier = Modifier.size(24.dp),
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }
}

/** One shelf: horizontal cards with artwork + a waveform strip under it. */
@Composable
fun WaveformShelfRow(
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
                    .width(160.dp)
                    .clickable {
                        if (item.isSong) onSongClick(item) else onBrowseClick(item)
                    },
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(WaveformTokens.CardRadius)
                        .background(WaveformTokens.Panel, WaveformTokens.CardRadius)
                        .border(1.dp, WaveformTokens.LineFaint, WaveformTokens.CardRadius),
                ) {
                    Artwork(
                        url = item.thumbnailUrl,
                        videoId = item.videoId,
                        sizePx = ArtworkUrls.ROW_SIZE,
                        cornerRadiusDp = 16.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(120.dp),
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                WaveformBars(
                    seed = item.videoId ?: item.title,
                    isPlaying = false,
                    barCount = 24,
                    height = 20.dp,
                    barWidth = 2.dp,
                    gap = 2.dp,
                    barColor = WaveformTokens.Green.copy(alpha = 0.7f),
                    modifier = Modifier.fillMaxWidth(),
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
}

/**
 * Charts as a ranked list: green rank, mini-waveform icon in
 * place of artwork, title + artist, and the REAL server play
 * count only (via [formatPlayCount]) — hidden when the server
 * sent none, never invented. Rank comes from the shelf order
 * itself. The second form of Charts — the card row above it is
 * [WaveformShelfRow].
 */
@Composable
fun WaveformChartsRankedList(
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
                fontWeight = FontWeight.Bold,
                letterSpacing = 2.sp,
            ),
            color = WaveformTokens.GreenText,
        )
        items.forEachIndexed { index, item ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(68.dp)
                    .clip(WaveformTokens.RowRadius)
                    .background(WaveformTokens.Surface, WaveformTokens.RowRadius)
                    .border(1.dp, WaveformTokens.LineFaint, WaveformTokens.RowRadius)
                    .clickable { onSongClick(item) }
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "%02d".format(index + 1),
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                    ),
                    color = WaveformTokens.Green,
                    modifier = Modifier.width(32.dp),
                )
                MiniWaveformIcon(
                    seed = item.videoId ?: item.title,
                    isPlaying = false,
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
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = WaveformTokens.Green,
                        maxLines = 1,
                    )
                }
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = "Play ${item.title}",
                    tint = WaveformTokens.Green,
                    modifier = Modifier.size(24.dp),
                )
            }
        }
    }
}
