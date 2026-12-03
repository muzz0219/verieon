package com.mozammil.verieon.ui.deck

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
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mozammil.verieon.data.innertube.ArtworkUrls
import com.mozammil.verieon.domain.discovery.SuggestionPanel
import com.mozammil.verieon.model.SearchResult
import com.mozammil.verieon.model.Track
import com.mozammil.verieon.ui.common.Artwork
import com.mozammil.verieon.ui.theme.DesignTokens

/**
 * Deck search suggestions (redesign Stage 3, Direction 3 — DECK).
 *
 * Typing deals a fan of suggestion cards — the top result as a
 * large card with artwork, completions as smaller fanned cards
 * below, recent searches as a separate mini-fan. An empty query
 * shows a "Trending" fan + a "Recent" fan, so there is always a
 * hand to flick through. A failed completions call falls back to
 * recent + trending with a small "Live suggestions unavailable"
 * card. Never an empty box.
 *
 * Own code only.
 */
@Composable
fun DeckSuggestionFan(
    panel: SuggestionPanel,
    topResults: SearchResult?,
    onSuggestion: (String) -> Unit,
    onPlayTopSong: (tracks: List<Track>, index: Int) -> Unit,
    onArtistClick: (String) -> Unit,
    onAlbumClick: (String) -> Unit,
    onPlaylistClick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        if (panel.showUnavailableNote) {
            Text(
                text = "Live suggestions unavailable — showing recent",
                style = MaterialTheme.typography.bodySmall,
                color = DeckTokens.GoldText,
                modifier = Modifier.padding(vertical = 8.dp),
            )
        }
        // Top result as a large card with artwork.
        val top = topResults
        val topSong = top?.songs?.firstOrNull()
        if (topSong != null) {
            DeckTopResultCard(
                track = topSong,
                onPlay = { onPlayTopSong(top.songs, 0) },
            )
            Spacer(modifier = Modifier.height(16.dp))
        }
        // Top artists / albums / playlists as small cards.
        val topOthers = buildList {
            top?.artists?.firstOrNull()?.let { artist ->
                add(TopOtherCard(artist.name, "Artist", artist.thumbnailUrl) {
                    onArtistClick(artist.browseId)
                })
            }
            top?.albums?.firstOrNull()?.let { album ->
                add(TopOtherCard(album.title, "Album", album.thumbnailUrl) {
                    onAlbumClick(album.browseId)
                })
            }
            top?.playlists?.firstOrNull()?.let { playlist ->
                add(TopOtherCard(playlist.title, "Playlist", playlist.thumbnailUrl) {
                    onPlaylistClick(playlist.browseId)
                })
            }
        }
        if (topOthers.isNotEmpty()) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                topOthers.forEach { other ->
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(DeckTokens.CardRadius))
                            .background(DeckTokens.CardSurface, RoundedCornerShape(DeckTokens.CardRadius))
                            .border(1.dp, DeckTokens.CardBorder, RoundedCornerShape(DeckTokens.CardRadius))
                            .clickable(onClick = other.onClick)
                            .padding(12.dp),
                    ) {
                        Column {
                            Artwork(
                                url = other.thumbnailUrl,
                                videoId = null,
                                sizePx = ArtworkUrls.ROW_SIZE,
                                cornerRadiusDp = 8.dp,
                                modifier = Modifier.size(48.dp),
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                other.name,
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontWeight = FontWeight.SemiBold,
                                ),
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                other.kind,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = FontFamily.Monospace,
                                ),
                                color = DeckTokens.GoldText,
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
        // Suggestion fans, one per panel section.
        panel.sections.forEach { section ->
            Text(
                text = section.title.uppercase(),
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 2.sp,
                ),
                color = DeckTokens.GoldText,
                modifier = Modifier.padding(top = 12.dp, bottom = 8.dp),
            )
            LazyRow(
                contentPadding = PaddingValues(vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                itemsIndexed(section.items) { index, suggestion ->
                    Box(
                        modifier = Modifier
                            .width(150.dp)
                            .graphicsLayer { rotationZ = shelfCardRotation(index) }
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
                            .clickable { onSuggestion(suggestion) }
                            .padding(horizontal = 14.dp, vertical = 16.dp),
                    ) {
                        Text(
                            suggestion,
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
        if (panel.isEmpty && topSong == null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp)
                    .clip(RoundedCornerShape(DeckTokens.CardRadius))
                    .background(DeckTokens.CardSurface, RoundedCornerShape(DeckTokens.CardRadius))
                    .border(1.dp, DeckTokens.CardBorder, RoundedCornerShape(DeckTokens.CardRadius))
                    .padding(16.dp),
            ) {
                Text(
                    text = "No suggestions yet — type a song, artist or album to search.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.8f),
                )
            }
        }
    }
}

/** One small top-result card (artist / album / playlist). */
private data class TopOtherCard(
    val name: String,
    val kind: String,
    val thumbnailUrl: String?,
    val onClick: () -> Unit,
)

/** The top result as a large card: artwork, title/artist, gold Play button. */
@Composable
private fun DeckTopResultCard(
    track: Track,
    onPlay: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(DeckTokens.CardRadius))
            .background(DeckTokens.CardSurface, RoundedCornerShape(DeckTokens.CardRadius))
            .border(1.dp, DeckTokens.CardBorder, RoundedCornerShape(DeckTokens.CardRadius)),
    ) {
        Box {
            Artwork(
                url = track.thumbnailUrl,
                videoId = track.videoId,
                sizePx = ArtworkUrls.HERO_SIZE,
                cornerRadiusDp = DeckTokens.CardRadius,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(200.dp),
            )
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(12.dp)
                    .size(56.dp)
                    .shadow(8.dp, CircleShape)
                    .clip(CircleShape)
                    .background(DeckTokens.Gold, CircleShape)
                    .clickable(onClick = onPlay),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = "Play ${track.title}",
                    tint = Color.Black,
                    modifier = Modifier.size(32.dp),
                )
            }
        }
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                track.title,
                style = MaterialTheme.typography.titleLarge.copy(
                    fontWeight = FontWeight.Bold,
                ),
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (track.artist.isNotBlank()) {
                Text(
                    track.artist,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.75f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = "TOP RESULT",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = FontFamily.Monospace,
                    letterSpacing = 2.sp,
                ),
                color = DeckTokens.GoldText,
            )
        }
    }
}
