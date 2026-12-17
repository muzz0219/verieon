package com.mozammil.verieon.ui.ytmusic

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mozammil.verieon.domain.discovery.SuggestionPanel
import com.mozammil.verieon.model.SearchResult
import com.mozammil.verieon.model.Track
import com.mozammil.verieon.ui.theme.DesignTokens

/**
 * YouTube Music
 * LIVE).
 *
 * Suggestions as rows with a white icon (history / trending /
 * search) and grey section labels; the top result
 * is a row with a mini waveform icon instead of artwork, as in
 * the mockup's Up Next rows. Never empty — the panel builder
 * guarantees content (see [SuggestionPanel]); a failed
 * completions call falls back to on-device recents with the
 * honest "Suggestions unavailable — showing recent" label, which
 * the caller renders above this panel.
 *
 * Own code only.
 */
@Composable
fun YtMusicSuggestionPanel(
    panel: SuggestionPanel,
    topResults: SearchResult?,
    onSuggestion: (String) -> Unit,
    onPlayTopSong: (tracks: List<Track>, index: Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        panel.sections.forEach { section ->
            Text(
                section.title.uppercase(),
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 2.sp,
                ),
                color = YtMusicTokens.TextGrey,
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
                        tint = Color.White,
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
        // Top result: songs as YT Music rows.
        val top = topResults
        if (top != null) {
            top.songs.take(2).forEachIndexed { index, songTrack ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onPlayTopSong(top.songs, index) }
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    com.mozammil.verieon.ui.common.Artwork(
                        url = songTrack.thumbnailUrl,
                        videoId = songTrack.videoId,
                        cornerRadiusDp = 4.dp,
                        modifier = Modifier.size(56.dp),
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            songTrack.title,
                            style = MaterialTheme.typography.bodyLarge.copy(
                                fontWeight = FontWeight.SemiBold,
                            ),
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (songTrack.artist.isNotBlank()) {
                            Text(
                                songTrack.artist,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    letterSpacing = 1.sp,
                                ),
                                color = YtMusicTokens.TextGrey,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = "Play ${songTrack.title}",
                        tint = Color.White,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
        }
        if (panel.isEmpty && top?.songs.isNullOrEmpty()) {
            Text(
                text = "Start typing to search — or try a trending song above.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 8.dp),
            )
        }
    }
}
