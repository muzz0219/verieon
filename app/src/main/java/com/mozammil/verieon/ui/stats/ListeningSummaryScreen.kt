package com.mozammil.verieon.ui.stats

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Divider
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.mozammil.verieon.domain.ai.ListeningStats
import com.mozammil.verieon.domain.player.PlayerManager
import com.mozammil.verieon.model.Track
import com.mozammil.verieon.ui.common.EmptyState
import com.mozammil.verieon.ui.common.SongRow
import com.mozammil.verieon.ui.common.plural
import java.time.format.DateTimeFormatter

private enum class SummaryPeriod(val label: String) {
    WEEK("7 days"),
    MONTH("30 days"),
    ALL_TIME("All time"),
}

/**
 * Listening Summary (Echo REA §9.16, item 339) — listening
 * history, top songs/artists/albums and stats over selectable
 * periods. All numbers come from the local history table and the
 * on-device play log; minutes are counted from songs played to
 * the end (all-time minutes are labelled as estimated, because
 * the history table keeps counts, not per-play timings).
 */
@Composable
fun ListeningSummaryScreen(
    playerManager: PlayerManager,
    onBack: () -> Unit = {},
    viewModel: ListeningStatsViewModel = hiltViewModel(),
    modifier: Modifier = Modifier,
) {
    val loading by viewModel.loading.collectAsState()
    val allTime by viewModel.allTime.collectAsState()
    val week by viewModel.week.collectAsState()
    val month by viewModel.month.collectAsState()
    var period by remember { mutableStateOf(SummaryPeriod.MONTH) }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp, vertical = 16.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(imageVector = Icons.Filled.ArrowBack, contentDescription = "Back")
                }
                Text(text = "Listening Summary", style = MaterialTheme.typography.titleLarge)
            }
            Spacer(modifier = Modifier.height(12.dp))
        }

        if (loading) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp),
                    horizontalArrangement = Arrangement.Center,
                ) {
                    CircularProgressIndicator()
                }
            }
            return@LazyColumn
        }

        val stats = allTime
        if (stats == null || stats.totalPlays == 0) {
            item {
                EmptyState(
                    title = "No listening yet",
                    message = "Play some songs and your listening stats will show up here.",
                    icon = Icons.Filled.BarChart,
                )
            }
            return@LazyColumn
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SummaryPeriod.entries.forEach { p ->
                    FilterChip(
                        selected = period == p,
                        onClick = { period = p },
                        label = { Text(p.label) },
                    )
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }

        when (period) {
            SummaryPeriod.ALL_TIME -> {
                item {
                    StatCard(
                        cells = listOf(
                            stats.totalPlays.toString() to "total plays",
                            formatMinutes(stats.estimatedMinutes) to "listened (estimated)",
                            stats.distinctSongs.toString() to "different songs",
                        ),
                    )
                    Spacer(modifier = Modifier.height(24.dp))
                }
                topTracksSection(
                    title = "Top tracks",
                    subtitle = "All time",
                    tracks = stats.topTracks,
                    onPlay = { tracks, index -> playerManager.playQueue(tracks, index) },
                )
                topArtistsSection(title = "Top artists", subtitle = "All time", artists = stats.topArtists)
                topAlbumsSection(title = "Top albums", subtitle = "All time", albums = stats.topAlbums)
            }
            else -> {
                val periodStats = if (period == SummaryPeriod.WEEK) week else month
                if (periodStats == null || periodStats.totalPlays == 0) {
                    item {
                        EmptyState(
                            title = "Nothing in the last ${period.label.lowercase()}",
                            message = "No plays recorded in this period yet — switch to All time for your full history.",
                            icon = Icons.Filled.BarChart,
                        )
                    }
                } else {
                    item {
                        StatCard(
                            cells = listOf(
                                periodStats.totalPlays.toString() to "plays",
                                formatMinutes(periodStats.minutesListened) to "listened",
                                periodStats.distinctSongs.toString() to "different songs",
                            ),
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Minutes count songs played to the end." +
                                if (periodStats.streakDays > 0) {
                                    " Current streak: ${periodStats.streakDays} " +
                                        plural(periodStats.streakDays, "day") + "."
                                } else {
                                    ""
                                },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        periodStats.topDay?.let { (day, plays) ->
                            Text(
                                text = "Biggest day: ${day.format(DateTimeFormatter.ofPattern("d MMM yyyy"))} — $plays ${plural(plays, "play")}.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Spacer(modifier = Modifier.height(24.dp))
                    }
                    topTracksSection(
                        title = "Top tracks",
                        subtitle = "Last ${period.label.lowercase()}",
                        tracks = periodStats.topTracks,
                        onPlay = { tracks, index -> playerManager.playQueue(tracks, index) },
                    )
                    topArtistsSection(
                        title = "Top artists",
                        subtitle = "Last ${period.label.lowercase()}",
                        artists = periodStats.topArtists,
                    )
                    topAlbumsSection(
                        title = "Top albums",
                        subtitle = "Last ${period.label.lowercase()}",
                        albums = periodStats.topAlbums,
                    )
                }
            }
        }
    }
}

@Composable
private fun StatCard(cells: List<Pair<String, String>>) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
        ),
        shape = RoundedCornerShape(16.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 16.dp),
        ) {
            cells.forEachIndexed { index, (value, label) ->
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = value,
                        style = MaterialTheme.typography.headlineMedium.copy(
                            fontWeight = FontWeight.Bold,
                        ),
                    )
                    Text(
                        text = label,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (index < cells.lastIndex) Spacer(modifier = Modifier.width(8.dp))
            }
        }
    }
}

internal fun LazyListScope.topTracksSection(
    title: String,
    subtitle: String,
    tracks: List<ListeningStats.RankedTrack>,
    onPlay: (List<Track>, Int) -> Unit,
) {
    if (tracks.isEmpty()) return
    item {
        Text(text = title, style = MaterialTheme.typography.titleMedium)
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(8.dp))
    }
    itemsIndexed(tracks, key = { _, entry -> entry.track.videoId }) { index, entry ->
        SongRow(
            track = entry.track,
            onClick = { onPlay(tracks.map { it.track }, index) },
            leadingContent = {
                Text(
                    text = "${index + 1}",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.width(28.dp),
                )
            },
            subtitleExtra = plural(entry.plays, "play"),
        )
        Divider()
    }
    item { Spacer(modifier = Modifier.height(24.dp)) }
}

internal fun LazyListScope.topArtistsSection(
    title: String,
    subtitle: String,
    artists: List<ListeningStats.RankedArtist>,
) {
    if (artists.isEmpty()) return
    item {
        Text(text = title, style = MaterialTheme.typography.titleMedium)
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(8.dp))
    }
    items(artists, key = { it.name }) { (artist, plays) ->
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = artist,
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = plural(plays, "play"),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Divider()
    }
    item { Spacer(modifier = Modifier.height(24.dp)) }
}

internal fun LazyListScope.topAlbumsSection(
    title: String,
    subtitle: String,
    albums: List<ListeningStats.RankedAlbum>,
) {
    if (albums.isEmpty()) return
    item {
        Text(text = title, style = MaterialTheme.typography.titleMedium)
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(8.dp))
    }
    items(albums, key = { it.name }) { (album, plays) ->
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = album,
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = plural(plays, "play"),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Divider()
    }
    item { Spacer(modifier = Modifier.height(24.dp)) }
}
