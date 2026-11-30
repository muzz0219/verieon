package com.mozammil.verieon.ui.aurora

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mozammil.verieon.model.Shelf
import com.mozammil.verieon.model.ShelfItem
import com.mozammil.verieon.ui.common.Artwork
import com.mozammil.verieon.ui.common.SongOverflowMenu

/**
 * Aurora Home (redesign Stage 2, Direction 2).
 *
 * The top recommendation is the shared [HeroCarousel] (see
 * ui/common/HeroCarousel.kt) — Echo-style swipeable portrait
 * cards with peeking neighbours; swiping it crossfades the
 * background aurora with the centred card (HomeScreen derives
 * the background palette from the centred hero's artwork while
 * nothing is playing). Below: shelves as frosted glass panels,
 * quick picks as a 2×2 grid of glass tiles with 96 dp artwork.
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
