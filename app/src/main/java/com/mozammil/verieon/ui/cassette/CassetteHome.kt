package com.mozammil.verieon.ui.cassette

import androidx.compose.foundation.Canvas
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
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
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
import com.mozammil.verieon.ui.theme.DesignTokens
import kotlin.math.cos
import kotlin.math.sin

/**
 * Retro Cassette Home (redesign Stage 4 — RETRO CASSETTE).
 *
 * 80s mixtape, dark-first: the hero is a big orange cassette —
 * cream "SIDE A" label, dark window with two spinning reels, the
 * tape strip between them — under a "MIXTAPE PLAYER" header pill.
 * Quick picks are dashed track-list rows. Shelves are "tape
 * racks": mini cassettes in a row, title/artist below. Charts
 * come in both forms: the tape row above, plus a dashed
 * track-list panel with numbered tracks and real server play
 * counts (hidden when the server sent none, never invented).
 *
 * Own code only.
 */

/** One reel: a cream gear that spins with [rotation] degrees. */
@Composable
fun CassetteReel(
    rotation: Float,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier.graphicsLayer { rotationZ = rotation }) {
        val radius = size.minDimension / 2f
        val centre = Offset(size.width / 2f, size.height / 2f)
        // Outer gear ring.
        drawCircle(
            color = Color(0xFFF7E8C9),
            radius = radius,
            style = Stroke(width = 2.dp.toPx()),
        )
        // Six spokes.
        for (i in 0 until 6) {
            val angle = (i * 60f) * (Math.PI / 180.0)
            val end = Offset(
                x = centre.x + (radius * 0.92f * cos(angle)).toFloat(),
                y = centre.y + (radius * 0.92f * sin(angle)).toFloat(),
            )
            drawLine(
                color = Color(0xFFF7E8C9),
                start = centre,
                end = end,
                strokeWidth = 2.dp.toPx(),
            )
        }
        // Hub.
        drawCircle(color = Color(0xFFF7E8C9), radius = radius * 0.28f)
        drawCircle(
            color = Color(0xFF1A1208),
            radius = radius * 0.14f,
        )
    }
}

/**
 * The tape itself: orange shell, cream "SIDE A" label strip,
 * dark window with two reels and the tape strip, bottom strip
 * with holes, corner screws. [reelRotation] spins both reels
 * (0 = still, for the Home hero and shelf minis).
 */
@Composable
fun CassetteTape(
    sideLabel: String,
    reelRotation: Float,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(CassetteTokens.ShellOrange, RoundedCornerShape(16.dp))
            .border(1.dp, CassetteTokens.Cream.copy(alpha = 0.4f), RoundedCornerShape(16.dp)),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Label strip: SIDE A + ruled lines.
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(CassetteTokens.Cream, RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp))
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = sideLabel,
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.Black,
                            letterSpacing = 2.sp,
                        ),
                        color = Color(0xFF3A2410),
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        repeat(3) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(1.dp)
                                    .background(Color(0xFF3A2410).copy(alpha = 0.35f)),
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            // Window: two reels + tape strip.
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .height(64.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFF1A1208), RoundedCornerShape(8.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(24.dp),
                ) {
                    CassetteReel(
                        rotation = reelRotation,
                        modifier = Modifier.size(44.dp),
                    )
                    // The tape strip between the reels.
                    Box(
                        modifier = Modifier
                            .width(56.dp)
                            .height(20.dp)
                            .background(Color(0xFF6B4A26)),
                    )
                    CassetteReel(
                        rotation = -reelRotation,
                        modifier = Modifier.size(44.dp),
                    )
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            // Bottom strip: holes + VOL. 02 stamp.
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                repeat(4) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF1A1208).copy(alpha = 0.8f), CircleShape),
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                }
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    text = "VOL. 02",
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = CassetteTokens.Cream.copy(alpha = 0.85f),
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
        }
        // Corner screws.
        listOf(
            Alignment.TopStart to Modifier.padding(8.dp),
            Alignment.TopEnd to Modifier.padding(8.dp),
            Alignment.BottomStart to Modifier.padding(8.dp),
            Alignment.BottomEnd to Modifier.padding(8.dp),
        ).forEach { (alignment, padding) ->
            Box(
                modifier = Modifier
                    .align(alignment)
                    .then(padding)
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF3A2410).copy(alpha = 0.6f), CircleShape),
            )
        }
    }
}

/** Mini tape for shelves and quick picks: shell + window + reels. */
@Composable
fun CassetteMiniTape(
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(CassetteTokens.ShellOrange, RoundedCornerShape(8.dp))
            .border(1.dp, CassetteTokens.Cream.copy(alpha = 0.4f), RoundedCornerShape(8.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(14.dp)
                    .background(CassetteTokens.Cream),
                contentAlignment = Alignment.CenterStart,
            ) {
                Text(
                    text = "SIDE A",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.Black,
                        letterSpacing = 1.sp,
                    ),
                    color = Color(0xFF3A2410),
                    modifier = Modifier.padding(start = 6.dp),
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Box(
                modifier = Modifier
                    .size(width = 96.dp, height = 28.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color(0xFF1A1208), RoundedCornerShape(4.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CassetteReel(rotation = 0f, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(20.dp))
                    CassetteReel(rotation = 0f, modifier = Modifier.size(20.dp))
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}

/** Uppercase orange section title with an orange rule, e.g. "CHARTS — 10". */
@Composable
fun CassetteSectionLabel(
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
                color = CassetteTokens.Cream,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (count != null) {
                Text(
                    text = "— $count",
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontFamily = FontFamily.Monospace,
                    ),
                    color = CassetteTokens.OrangeText,
                )
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Box(
            modifier = Modifier
                .width(48.dp)
                .height(3.dp)
                .background(CassetteTokens.Orange, RoundedCornerShape(2.dp)),
        )
    }
}

/**
 * Hero: the "MIXTAPE PLAYER" header pill, the big cassette
 * (last-played track) with title/artist + an orange Play button,
 * then quick picks as dashed track-list rows. [hero] is null on
 * a fresh install — the caller then shows its search prompt
 * instead.
 */
@Composable
fun CassetteHeroBlock(
    greeting: String,
    hero: ShelfItem?,
    quickPicks: List<ShelfItem>,
    onPlayHero: (ShelfItem) -> Unit,
    onPickClick: (ShelfItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.padding(horizontal = 20.dp, vertical = 16.dp)) {
        // Header pill: mini tape + MIXTAPE PLAYER.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(CassetteTokens.Orange, RoundedCornerShape(12.dp))
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "MIXTAPE PLAYER",
                style = MaterialTheme.typography.titleLarge.copy(
                    fontWeight = FontWeight.Black,
                    letterSpacing = 2.sp,
                ),
                color = CassetteTokens.Cream,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = greeting,
                style = MaterialTheme.typography.bodyMedium,
                color = CassetteTokens.Cream.copy(alpha = 0.9f),
            )
        }
        Spacer(modifier = Modifier.height(16.dp))
        if (hero != null) {
            CassetteTape(
                sideLabel = "SIDE A",
                reelRotation = 0f,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.height(16.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = hero.title,
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.Black,
                        ),
                        color = CassetteTokens.Cream,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (hero.subtitle.isNotBlank()) {
                        Text(
                            text = hero.subtitle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = CassetteTokens.Cream.copy(alpha = 0.8f),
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
                        .background(CassetteTokens.Orange, CircleShape)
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
                color = CassetteTokens.Cream,
            )
            Spacer(modifier = Modifier.height(12.dp))
            quickPicks.take(6).forEachIndexed { index, pick ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onPickClick(pick) }
                        .padding(vertical = DesignTokens.RowVerticalPadding),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "${index + 1}.",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = CassetteTokens.OrangeText,
                        modifier = Modifier.width(28.dp),
                    )
                    CassetteMiniTape(modifier = Modifier.size(width = 64.dp, height = 44.dp))
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            pick.title,
                            style = MaterialTheme.typography.bodyLarge.copy(
                                fontWeight = FontWeight.SemiBold,
                            ),
                            color = CassetteTokens.Cream,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (pick.subtitle.isNotBlank()) {
                            Text(
                                pick.subtitle,
                                style = MaterialTheme.typography.bodyMedium,
                                color = CassetteTokens.Cream.copy(alpha = 0.7f),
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
 * One tape rack: mini cassettes in a row with artwork on the
 * label strip, title/artist below. No header — the caller
 * renders [CassetteSectionLabel] above it.
 */
@Composable
fun CassetteShelfRow(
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
                    }
                    .padding(vertical = 4.dp),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(CassetteTokens.ShellOrange, RoundedCornerShape(8.dp))
                        .border(
                            1.dp,
                            CassetteTokens.Cream.copy(alpha = 0.4f),
                            RoundedCornerShape(8.dp),
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        // Artwork on the label strip.
                        Artwork(
                            url = item.thumbnailUrl,
                            videoId = item.videoId,
                            sizePx = ArtworkUrls.ROW_SIZE,
                            cornerRadiusDp = 0.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(72.dp),
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Box(
                            modifier = Modifier
                                .size(width = 120.dp, height = 28.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(Color(0xFF1A1208), RoundedCornerShape(4.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CassetteReel(rotation = 0f, modifier = Modifier.size(20.dp))
                                Spacer(modifier = Modifier.width(20.dp))
                                CassetteReel(rotation = 0f, modifier = Modifier.size(20.dp))
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    item.title,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = CassetteTokens.Cream,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (item.subtitle.isNotBlank()) {
                    Text(
                        item.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = CassetteTokens.Cream.copy(alpha = 0.7f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/** "Your tapes": playlists as a stack of mini tapes. */
@Composable
fun CassetteYourTapesStrip(
    shortcuts: List<HomeShortcut>,
    onPlaylistClick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val playlists = shortcuts.filter { it.kind == ShortcutKind.LOCAL_PLAYLIST }
    if (playlists.isEmpty()) return
    Column(modifier = modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
        CassetteSectionLabel(title = "Your tapes", count = playlists.size)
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
                        // Two tape backs, then the face.
                        Box(
                            modifier = Modifier
                                .size(width = 88.dp, height = 60.dp)
                                .offset(x = 6.dp, y = (-6).dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(CassetteTokens.Surface),
                        )
                        Box(
                            modifier = Modifier
                                .size(width = 88.dp, height = 60.dp)
                                .offset(x = 3.dp, y = (-3).dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(CassetteTokens.SurfaceTop),
                        )
                        CassetteMiniTape(
                            modifier = Modifier.size(width = 88.dp, height = 60.dp),
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        shortcut.title,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = CassetteTokens.Cream,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/**
 * Charts as a dashed track-list panel: numbered tracks, title in
 * caps, mono duration + real server play count on the right.
 * The second form of Charts — the tape row above it is the rack.
 *
 * Real server play count only — hidden when the server sent
 * none, never invented. Rank comes from the shelf order itself.
 */
@Composable
fun CassetteChartsRankedList(
    items: List<ShelfItem>,
    onSongClick: (ShelfItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 8.dp)
            .border(
                1.dp,
                CassetteTokens.DashedBorder,
                RoundedCornerShape(CassetteTokens.CardRadius),
            )
            .padding(16.dp),
    ) {
        Text(
            text = "TRACK LIST • CHARTS",
            style = MaterialTheme.typography.bodyMedium.copy(
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
            ),
            color = CassetteTokens.OrangeText,
        )
        Spacer(modifier = Modifier.height(12.dp))
        items.forEachIndexed { index, item ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSongClick(item) }
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "${index + 1}.",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = CassetteTokens.OrangeText,
                    modifier = Modifier.width(28.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        item.title.uppercase(),
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontWeight = FontWeight.Bold,
                        ),
                        color = CassetteTokens.Cream,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (item.subtitle.isNotBlank()) {
                        Text(
                            item.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = CassetteTokens.Cream.copy(alpha = 0.7f),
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
                        color = CassetteTokens.OrangeText,
                        maxLines = 1,
                    )
                }
            }
            if (index < items.lastIndex) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(CassetteTokens.DashedBorder.copy(alpha = 0.5f)),
                )
            }
        }
    }
}
