package com.mozammil.verieon.ui.concert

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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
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
 * Concert search suggestions (redesign Stage 4 — CONCERT STAGE).
 *
 * The top result is a gold-framed poster card with the glowing
 * amber ring play button; top artists / albums / playlists are
 * small framed cards; suggestions are spotlight rows (red/amber
 * icons per section). An empty query shows the "Trending" +
 * "Recent" sections, so there is always a setlist to pick from.
 * A failed completions call falls back to recent + trending with
 * a small "Live suggestions unavailable" line. Never an empty box.
 *
 * Own code only.
 */
@Composable
fun ConcertSuggestionPanel(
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
                color = ConcertTokens.AmberText,
                modifier = Modifier.padding(vertical = 8.dp),
            )
        }
        // Top result as a gold-framed poster card with artwork.
        val top = topResults
        val topSong = top?.songs?.firstOrNull()
        if (topSong != null) {
            ConcertTopResultCard(
                track = topSong,
                onPlay = { onPlayTopSong(top.songs, 0) },
            )
            Spacer(modifier = Modifier.height(16.dp))
        }
        // Top artists / albums / playlists as small framed cards.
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
                            .clip(RoundedCornerShape(ConcertTokens.CardRadius))
                            .background(
                                ConcertTokens.Surface,
                                RoundedCornerShape(ConcertTokens.CardRadius),
                            )
                            .border(
                                1.dp,
                                ConcertTokens.CardBorder,
                                RoundedCornerShape(ConcertTokens.CardRadius),
                            )
                            .clickable(onClick = other.onClick)
                            .padding(12.dp),
                    ) {
                        Column {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(RoundedCornerShape(ConcertTokens.PosterRadius))
                                    .border(
                                        2.dp,
                                        ConcertTokens.GoldFrame,
                                        RoundedCornerShape(ConcertTokens.PosterRadius),
                                    ),
                            ) {
                                Artwork(
                                    url = other.thumbnailUrl,
                                    videoId = null,
                                    sizePx = ArtworkUrls.ROW_SIZE,
                                    cornerRadiusDp = 10.dp,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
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
                                color = ConcertTokens.AmberText,
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
        // Spotlight rows, one section at a time.
        panel.sections.forEach { section ->
            Text(
                text = section.title.uppercase(),
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 2.sp,
                ),
                color = ConcertTokens.AmberText,
                modifier = Modifier.padding(top = 12.dp, bottom = 4.dp),
            )
            section.items.forEach { item ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSuggestion(item) }
                        .padding(vertical = DesignTokens.RowVerticalPadding),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        when {
                            section.title.startsWith("Recent") -> Icons.Filled.History
                            section.title.startsWith("Trending") -> Icons.Filled.TrendingUp
                            else -> Icons.Filled.Search
                        },
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                        tint = ConcertTokens.RedText,
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        item,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
        if (panel.isEmpty && topSong == null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp)
                    .clip(RoundedCornerShape(ConcertTokens.CardRadius))
                    .background(
                        ConcertTokens.Surface,
                        RoundedCornerShape(ConcertTokens.CardRadius),
                    )
                    .border(
                        1.dp,
                        ConcertTokens.CardBorder,
                        RoundedCornerShape(ConcertTokens.CardRadius),
                    )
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

/** The top result as a gold-framed poster card with the amber ring play button. */
@Composable
private fun ConcertTopResultCard(
    track: Track,
    onPlay: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(ConcertTokens.CardRadius))
            .background(
                ConcertTokens.Surface,
                RoundedCornerShape(ConcertTokens.CardRadius),
            )
            .border(
                1.dp,
                ConcertTokens.CardBorder,
                RoundedCornerShape(ConcertTokens.CardRadius),
            ),
    ) {
        Box {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(8.dp)
                    .clip(RoundedCornerShape(ConcertTokens.PosterRadius))
                    .background(
                        ConcertTokens.GoldFrame,
                        RoundedCornerShape(ConcertTokens.PosterRadius),
                    )
                    .padding(4.dp),
            ) {
                Artwork(
                    url = track.thumbnailUrl,
                    videoId = track.videoId,
                    sizePx = ArtworkUrls.HERO_SIZE,
                    cornerRadiusDp = 8.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(200.dp),
                )
            }
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(20.dp)
                    .size(56.dp)
                    .shadow(8.dp, CircleShape)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.55f), CircleShape)
                    .border(3.dp, ConcertTokens.Amber, CircleShape)
                    .clickable(onClick = onPlay),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = "Play ${track.title}",
                    tint = Color.White,
                    modifier = Modifier.size(32.dp),
                )
            }
        }
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Text(
                track.title,
                style = MaterialTheme.typography.titleLarge.copy(
                    fontWeight = FontWeight.Black,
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
                color = ConcertTokens.AmberText,
            )
        }
    }
}
