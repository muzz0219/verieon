package com.mozammil.verieon.ui.orbit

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
import com.mozammil.verieon.ui.common.SongOverflowMenu
import com.mozammil.verieon.ui.common.SongRow
import com.mozammil.verieon.ui.theme.DesignTokens

/**
 * Orbit search suggestions (redesign Stage 3, Direction 1 — ORBIT).
 *
 * Suggestions as rows with a small circular artwork thumb for the
 * top result, a "Recent" clock icon for history, and a trending
 * row when the query is empty — never empty (the panel builder
 * guarantees content; see [SuggestionPanel]). A failed
 * completions call falls back to on-device recents with the
 * honest "Suggestions unavailable — showing recent" label, which
 * the caller renders above this panel.
 *
 * Own code only.
 */
@Composable
fun OrbitSuggestionPanel(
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
                color = OrbitTokens.GoldText,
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
                        tint = OrbitTokens.GoldText,
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        item,
                        style = MaterialTheme.typography.bodyLarge,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
        // Top result: songs as circular-art rows (the small
        // circular artwork thumb for the top result).
        val top = topResults
        if (top != null) {
            top.songs.take(2).forEachIndexed { index, songTrack ->
                SongRow(
                    track = songTrack,
                    onClick = { onPlayTopSong(top.songs, index) },
                    circularArt = true,
                    // Queue feature: overflow menu (Add to queue /
                    // Play next) on top results too.
                    trailingContent = { SongOverflowMenu(track = songTrack) },
                )
            }
        }
        if (panel.isEmpty && top?.songs.isNullOrEmpty()) {
            Text(
                text = "Start typing to search — or try a trending song above.",
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.7f),
                modifier = Modifier.padding(vertical = 8.dp),
            )
        }
    }
}
