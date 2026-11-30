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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.mozammil.verieon.domain.ai.ListeningStats
import com.mozammil.verieon.domain.player.PlayerManager
import com.mozammil.verieon.ui.common.EmptyState
import com.mozammil.verieon.ui.common.plural
import java.time.format.DateTimeFormatter

/**
 * Verieon Wrapped (Echo REA §9.16, item 340) — "your year in
 * sound": the year's top artists, songs and albums, total minutes
 * and plays, biggest day and longest streak, all from the local
 * play log. When the year has fewer than
 * [ListeningStats.WRAPPED_MIN_PLAYS] plays, the screen says so
 * plainly with the real count so far — a recap is never invented
 * from thin history.
 */
@Composable
fun WrappedScreen(
    playerManager: PlayerManager,
    onBack: () -> Unit = {},
    viewModel: ListeningStatsViewModel = hiltViewModel(),
    modifier: Modifier = Modifier,
) {
    val loading by viewModel.loading.collectAsState()
    val wrapped by viewModel.wrapped.collectAsState()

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
                Text(text = "Wrapped", style = MaterialTheme.typography.titleLarge)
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

        val stats = wrapped
        if (stats == null) {
            item {
                EmptyState(
                    title = "No listening yet",
                    message = "Play some songs and your year in sound will build up here.",
                    icon = Icons.Filled.MusicNote,
                )
            }
            return@LazyColumn
        }

        if (!stats.enoughData) {
            item {
                EmptyState(
                    title = "Your ${stats.year} Wrapped is still forming",
                    message = "Only ${stats.totalPlays} ${plural(stats.totalPlays, "play")} " +
                        "so far this year — Wrapped needs at least " +
                        "${ListeningStats.WRAPPED_MIN_PLAYS} plays before it " +
                        "can tell your story. Keep listening.",
                    icon = Icons.Filled.MusicNote,
                )
            }
            return@LazyColumn
        }

        item {
            Text(
                text = "Your ${stats.year} in sound",
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontWeight = FontWeight.Bold,
                ),
            )
            Text(
                text = "Built from the songs you actually played this year — nothing else.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(16.dp))
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                ),
                shape = RoundedCornerShape(16.dp),
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    WrappedBigNumber(
                        value = formatMinutes(stats.minutesListened),
                        label = "listened this year",
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.weight(1f)) {
                            WrappedBigNumber(
                                value = stats.totalPlays.toString(),
                                label = "plays",
                                small = true,
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            WrappedBigNumber(
                                value = stats.distinctSongs.toString(),
                                label = "different songs",
                                small = true,
                            )
                        }
                    }
                    if (stats.streakDays > 0) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "Longest streak: ${stats.streakDays} ${plural(stats.streakDays, "day")} in a row.",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    stats.firstListenDay?.let { day ->
                        Text(
                            text = "First listen of the year: ${day.format(DateTimeFormatter.ofPattern("d MMM yyyy"))}.",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    stats.topDay?.let { (day, plays) ->
                        Text(
                            text = "Biggest day: ${day.format(DateTimeFormatter.ofPattern("d MMM yyyy"))} — $plays ${plural(plays, "play")}.",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(24.dp))
        }

        topTracksSection(
            title = "Your top tracks of ${stats.year}",
            subtitle = "Tap one to play it",
            tracks = stats.topTracks.take(5),
            onPlay = { tracks, index -> playerManager.playQueue(tracks, index) },
        )
        topArtistsSection(
            title = "Your top artists of ${stats.year}",
            subtitle = "By plays",
            artists = stats.topArtists.take(5),
        )
        topAlbumsSection(
            title = "Your top albums of ${stats.year}",
            subtitle = "By plays",
            albums = stats.topAlbums.take(5),
        )
    }
}

@Composable
private fun WrappedBigNumber(value: String, label: String, small: Boolean = false) {
    Text(
        text = value,
        style = if (small) {
            MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold)
        } else {
            MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.Bold)
        },
    )
    Text(
        text = label,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
