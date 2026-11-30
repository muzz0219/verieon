package com.mozammil.verieon.ui.library

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.TrendingDown
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mozammil.verieon.domain.library.AutoPlaylist
import com.mozammil.verieon.ui.common.plural

/**
 * Echo Mix overview, Verieon code (organisation pass, §13.3 item 1):
 * a 2-column grid of auto-playlist pills — Liked, Downloaded, Cached,
 * My top 50, My bottom 50 — icon + label on the skin surface, icon in the skin
 * accent. Only pills with real data behind them are shown: Liked /
 * Downloaded always exist as destinations (their counts can be 0),
 * while Cached / My top 50 / My bottom 50 appear only when the auto-playlist was
 * actually built. Exported / Local / Taste Mix are omitted — no data
 * behind them, and a placeholder pill would be a fake destination.
 */
@Composable
fun LibraryMixPills(
    likedCount: Int,
    downloadedCount: Int,
    autoPlaylists: List<AutoPlaylist>,
    accent: Color,
    // Library rebuild: the pill corners follow the active skin's
    // row radius (Orbit/Vinyl round, Neon sharp, Clean Light 4 dp,
    // Frost 16 dp, Deck 12 dp) — the Library visibly changes skin.
    cardShape: RoundedCornerShape = RoundedCornerShape(16.dp),
    // Auto-playlist visibility (Echo #79–85): hidden shelves
    // never render a pill. Liked / Downloaded hide their pills;
    // Top / Bottom / Cached are filtered out of `autoPlaylists`
    // before they reach this composable (see LibraryScreen).
    visibility: com.mozammil.verieon.model.AutoPlaylistVisibility =
        com.mozammil.verieon.model.AutoPlaylistVisibility(),
    onLikedClick: () -> Unit,
    onDownloadsClick: () -> Unit,
    onAutoClick: (AutoPlaylist) -> Unit,
    modifier: Modifier = Modifier,
) {
    val pills = buildList {
        if (visibility.showLiked) {
            add(
                MixPill(
                    title = "Liked",
                    countText = plural(likedCount, "song"),
                    icon = Icons.Filled.Favorite,
                    onClick = onLikedClick,
                ),
            )
        }
        if (visibility.showDownloaded) {
            add(
                MixPill(
                    title = "Downloaded",
                    countText = plural(downloadedCount, "song"),
                    icon = Icons.Filled.Download,
                    onClick = onDownloadsClick,
                ),
            )
        }
        autoPlaylists.firstOrNull { it.id == "cached" }?.let { auto ->
            add(
                MixPill(
                    title = "Cached",
                    countText = plural(auto.tracks.size, "song"),
                    icon = Icons.Filled.DownloadDone,
                    onClick = { onAutoClick(auto) },
                ),
            )
        }
        autoPlaylists.firstOrNull { it.id == "top" }?.let { auto ->
            add(
                MixPill(
                    title = auto.title,
                    countText = plural(auto.tracks.size, "song"),
                    icon = Icons.Filled.TrendingUp,
                    onClick = { onAutoClick(auto) },
                ),
            )
        }
        autoPlaylists.firstOrNull { it.id == "bottom" }?.let { auto ->
            add(
                MixPill(
                    title = auto.title,
                    countText = plural(auto.tracks.size, "song"),
                    icon = Icons.Filled.TrendingDown,
                    onClick = { onAutoClick(auto) },
                ),
            )
        }
    }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        for (row in pills.chunked(2)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                for (pill in row) {
                    MixPillCard(
                        pill = pill,
                        accent = accent,
                        shape = cardShape,
                        modifier = Modifier.weight(1f),
                    )
                }
                // Odd pill out: keep the grid aligned.
                if (row.size == 1) Spacer(modifier = Modifier.weight(1f))
            }
        }
    }
}

private data class MixPill(
    val title: String,
    val countText: String,
    val icon: ImageVector,
    val onClick: () -> Unit,
)

@Composable
private fun MixPillCard(
    pill: MixPill,
    accent: Color,
    shape: RoundedCornerShape = RoundedCornerShape(16.dp),
    modifier: Modifier = Modifier,
) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface,
        ),
        shape = shape,
        modifier = modifier.clickable(onClick = pill.onClick),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = pill.icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(24.dp),
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = pill.title,
                    // Polish build (30 Nov 2026): the title was
                    // bodyLarge (16 sp) — "Downloaded" clipped to
                    // "Download..." in the half-width card. 14 sp
                    // semibold + tighter card padding fits the full
                    // label, Echo-style, with the ellipsis kept as
                    // a safety net only.
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = FontWeight.SemiBold,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = pill.countText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * Footer card at the end of a Library list (organisation pass, §13.3
 * item 2 / V1): a short library never ends in a black void — the
 * list closes on a card that says where new songs come from and
 * offers a way out to Search.
 */
@Composable
fun LibraryFooterCard(
    onGoToSearch: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
        ),
        shape = RoundedCornerShape(16.dp),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = "Your library grows as you listen",
                style = MaterialTheme.typography.titleMedium,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Songs you like or play will show up here.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(12.dp))
            Button(onClick = onGoToSearch) { Text("Find a song") }
        }
    }
}
