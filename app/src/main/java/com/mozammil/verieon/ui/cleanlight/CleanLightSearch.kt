package com.mozammil.verieon.ui.cleanlight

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
 * Clean Light search suggestions (redesign Stage 4, Direction 6
 * — CLEAN LIGHT).
 *
 * Clean minimal rows, not cards: the top result as one large
 * square-art card with the huge bold title and the pale round
 * play button; top artists / albums / playlists as small clean
 * tiles; suggestion groups as pale-outline chips in a row, with
 * small-caps grey labels. An empty query shows a "Trending"
 * fan + a "Recent" fan (the panel builder guarantees content),
 * so there is always something to tap. A failed completions
 * call falls back to recent + trending with a small note.
 * Never an empty box.
 *
 * Own code only.
 */
@Composable
fun CleanLightSuggestionList(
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
                color = CleanLightTokens.AccentText,
                modifier = Modifier.padding(vertical = 8.dp),
            )
        }
        val top = topResults
        val topSong = top?.songs?.firstOrNull()
        if (topSong != null) {
            CleanLightTopResultCard(
                track = topSong,
                onPlay = { onPlayTopSong(top.songs, 0) },
            )
            Spacer(modifier = Modifier.height(16.dp))
        }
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
                            .clip(RoundedCornerShape(CleanLightTokens.CardRadius))
                            .background(
                                CleanLightTokens.Surface,
                                RoundedCornerShape(CleanLightTokens.CardRadius),
                            )
                            .border(
                                1.dp,
                                CleanLightTokens.Hairline,
                                RoundedCornerShape(CleanLightTokens.CardRadius),
                            )
                            .clickable(onClick = other.onClick)
                            .padding(12.dp),
                    ) {
                        Column {
                            Artwork(
                                url = other.thumbnailUrl,
                                videoId = null,
                                sizePx = ArtworkUrls.ROW_SIZE,
                                cornerRadiusDp = CleanLightTokens.ArtRadius,
                                modifier = Modifier.size(48.dp),
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                other.name,
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                ),
                                color = CleanLightTokens.Ink,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                other.kind,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = FontFamily.Monospace,
                                ),
                                color = CleanLightTokens.Muted,
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
        panel.sections.forEach { section ->
            Text(
                text = section.title.uppercase(),
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 2.sp,
                ),
                color = CleanLightTokens.Muted,
                modifier = Modifier.padding(top = 12.dp, bottom = 8.dp),
            )
            LazyRow(
                contentPadding = PaddingValues(vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                itemsIndexed(section.items) { _, suggestion ->
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(CleanLightTokens.CardRadius))
                            .background(
                                CleanLightTokens.Surface,
                                RoundedCornerShape(CleanLightTokens.CardRadius),
                            )
                            .border(
                                1.dp,
                                CleanLightTokens.Hairline,
                                RoundedCornerShape(CleanLightTokens.CardRadius),
                            )
                            .clickable { onSuggestion(suggestion) }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                    ) {
                        Text(
                            suggestion,
                            style = MaterialTheme.typography.bodyMedium,
                            color = CleanLightTokens.Ink,
                            maxLines = 1,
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
                    .clip(RoundedCornerShape(CleanLightTokens.CardRadius))
                    .background(
                        CleanLightTokens.Surface,
                        RoundedCornerShape(CleanLightTokens.CardRadius),
                    )
                    .border(
                        1.dp,
                        CleanLightTokens.Hairline,
                        RoundedCornerShape(CleanLightTokens.CardRadius),
                    )
                    .padding(16.dp),
            ) {
                Text(
                    text = "No suggestions yet — type a song, artist or album to search.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = CleanLightTokens.Muted,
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

/** The top result as a large clean card: square art, huge bold title, pale play button. */
@Composable
private fun CleanLightTopResultCard(
    track: Track,
    onPlay: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(CleanLightTokens.CardRadius))
            .background(
                CleanLightTokens.Surface,
                RoundedCornerShape(CleanLightTokens.CardRadius),
            )
            .border(
                1.dp,
                CleanLightTokens.Hairline,
                RoundedCornerShape(CleanLightTokens.CardRadius),
            ),
    ) {
        Box {
            Artwork(
                url = track.thumbnailUrl,
                videoId = track.videoId,
                sizePx = ArtworkUrls.HERO_SIZE,
                cornerRadiusDp = CleanLightTokens.CardRadius,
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
                    .background(CleanLightTokens.PlayDisc, CircleShape)
                    .clickable(onClick = onPlay),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = "Play ${track.title}",
                    tint = CleanLightTokens.OnPlayDisc,
                    modifier = Modifier.size(32.dp),
                )
            }
        }
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                track.title,
                style = MaterialTheme.typography.titleLarge.copy(
                    fontWeight = FontWeight.Black,
                    fontSize = 24.sp,
                ),
                color = CleanLightTokens.Ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (track.artist.isNotBlank()) {
                Text(
                    track.artist,
                    style = MaterialTheme.typography.bodyMedium,
                    color = CleanLightTokens.Muted,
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
                color = CleanLightTokens.AccentText,
            )
        }
    }
}
