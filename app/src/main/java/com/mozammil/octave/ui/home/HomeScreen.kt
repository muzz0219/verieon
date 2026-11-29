package com.mozammil.octave.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.mozammil.octave.model.HomeShortcut
import com.mozammil.octave.model.MoodCategory
import com.mozammil.octave.model.Shelf
import com.mozammil.octave.model.ShelfItem
import com.mozammil.octave.model.ShortcutKind
import com.mozammil.octave.ui.common.SectionHeader
import com.mozammil.octave.ui.common.ShelfRow
import com.mozammil.octave.ui.common.ShelfShimmer
import java.util.Calendar

private fun greeting(): String {
    return when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
        in 5..11 -> "Good morning"
        in 12..16 -> "Good afternoon"
        in 17..21 -> "Good evening"
        else -> "Good night"
    }
}

/**
 * A vertical stack of [ShelfRow]s for one discovery section, used
 * inside a LazyColumn `item {}` block.
 */
@Composable
private fun ShelfRowsBlock(
    shelves: List<Shelf>,
    maxShelves: Int = Int.MAX_VALUE,
    onSongClick: (ShelfItem) -> Unit,
    onBrowseClick: (ShelfItem) -> Unit,
) {
    Column {
        shelves.take(maxShelves).forEach { shelf ->
            ShelfRow(
                shelf = shelf,
                onSongClick = onSongClick,
                onBrowseClick = onBrowseClick,
            )
            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

/**
 * Home (ARCHITECTURE.md §5): greeting + real shelves from YouTube Music.
 * Tap a song → play; tap an artist/album/playlist card → its detail page.
 * When browse fails or returns empty, the greeting + quick-pick chips stay
 * as the fallback — Home never shows a bare error.
 *
 * Slice 2.6 sections, in order: shortcuts, "For you" (rules-based,
 * on-device history/likes — labelled as rules, never AI), charts
 * (labelled with the country the server actually served), new
 * releases, India shelves (the server's "Bollywood & Indian" page),
 * moods & genres chips, then the Home shelves. Every discovery
 * section appears only when its data loaded; a failed section is
 * simply absent, never an error.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(
    viewModel: HomeViewModel = hiltViewModel(),
    onNavigateToSearch: (String) -> Unit,
    onArtistClick: (String) -> Unit = {},
    onAlbumClick: (String) -> Unit = {},
    onPlaylistClick: (String) -> Unit = {},
    onTrackClick: () -> Unit = {},
    onBrowsePageClick: (browseId: String, params: String?, title: String) -> Unit = { _, _, _ -> },
    onMoodsClick: () -> Unit = {},
    onShortcutsClick: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val shelves by viewModel.shelves.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    val chartsShelves by viewModel.chartsShelves.collectAsState()
    val chartsCountry by viewModel.chartsCountry.collectAsState()
    val newReleasesShelves by viewModel.newReleasesShelves.collectAsState()
    val moods by viewModel.moods.collectAsState()
    val indiaShelves by viewModel.indiaShelves.collectAsState()
    val bollywoodCategory by viewModel.bollywoodCategory.collectAsState()
    val forYouShelves by viewModel.forYouShelves.collectAsState()
    val shortcuts by viewModel.shortcuts.collectAsState()
    val chips = listOf("Lo-fi", "Bollywood", "Workout", "Focus")

    fun onBrowseClick(item: ShelfItem) {
        val browseId = item.browseId ?: return
        when {
            item.isArtist -> onArtistClick(browseId)
            item.isAlbum -> onAlbumClick(browseId)
            item.isPlaylist -> onPlaylistClick(browseId)
            else -> onPlaylistClick(browseId)
        }
    }

    fun onShortcutClick(shortcut: HomeShortcut) {
        when (shortcut.kind) {
            ShortcutKind.LOCAL_PLAYLIST -> onPlaylistClick(shortcut.id)
            ShortcutKind.BROWSE ->
                onBrowsePageClick(shortcut.id, null, shortcut.title)
            ShortcutKind.MOODS -> onMoodsClick()
            ShortcutKind.CATEGORY ->
                viewModel.resolveCategory(shortcut.id) { category ->
                    onBrowsePageClick(category.browseId, category.params, category.name)
                }
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 16.dp),
    ) {
        item {
            Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp)) {
                Text(
                    text = greeting(),
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontWeight = FontWeight.Bold,
                    ),
                )
                // Slice 2.3e rework: the big "Octave" title moved to
                // the pinned top bar (MainActivity) — the greeting +
                // tagline stay as the content header.
                Text(
                    text = "Search YouTube Music and play anything, ad-free.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        // Shortcuts (R-SHORTCUTS): up to 6 custom destinations.
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "Shortcuts",
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontWeight = FontWeight.Bold,
                    ),
                )
                TextButton(onClick = onShortcutsClick) { Text("Edit") }
            }
            if (shortcuts.isEmpty()) {
                Text(
                    text = "Add your playlists, charts and moods here " +
                        "for one-tap access.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                )
            } else {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(shortcuts, key = { it.kind.name + ":" + it.id }) { shortcut ->
                        AssistChip(
                            onClick = { onShortcutClick(shortcut) },
                            label = { Text(shortcut.title) },
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
        }

        // "For you" — deterministic rules over on-device history and
        // likes (NOT AI). Absent on a cold start: no fake picks.
        if (forYouShelves.isNotEmpty()) {
            item {
                Column(modifier = Modifier.padding(horizontal = 20.dp)) {
                    Text(
                        text = "For you",
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.Bold,
                        ),
                    )
                    Text(
                        text = "Based on what you played and liked — " +
                            "simple rules on this device, not AI.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                }
            }
            item {
                ShelfRowsBlock(
                    shelves = forYouShelves,
                    onSongClick = { item ->
                        item.toTrack()?.let { track ->
                            viewModel.playTrack(track)
                            onTrackClick()
                        }
                    },
                    onBrowseClick = ::onBrowseClick,
                )
            }
        }

        // Charts — the country is the one the server actually served.
        if (chartsShelves.isNotEmpty()) {
            item {
                Column(modifier = Modifier.padding(horizontal = 20.dp)) {
                    Text(
                        text = "Charts",
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.Bold,
                        ),
                    )
                    if (chartsCountry != null) {
                        Text(
                            text = chartsCountry!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                }
            }
            item {
                ShelfRowsBlock(
                    shelves = chartsShelves,
                    maxShelves = 2,
                    onSongClick = { item ->
                        item.toTrack()?.let { track ->
                            viewModel.playTrack(track)
                            onTrackClick()
                        }
                    },
                    onBrowseClick = ::onBrowseClick,
                )
            }
            item {
                TextButton(
                    onClick = {
                        onBrowsePageClick("FEmusic_charts", null, "Charts")
                    },
                    modifier = Modifier.padding(horizontal = 20.dp),
                ) { Text("See all charts") }
                Spacer(modifier = Modifier.height(12.dp))
            }
        }

        // New releases (H6): the newest albums & singles first.
        if (newReleasesShelves.isNotEmpty()) {
            item {
                SectionHeader(title = "New releases")
            }
            item {
                ShelfRowsBlock(
                    shelves = newReleasesShelves,
                    maxShelves = 1,
                    onSongClick = { item ->
                        item.toTrack()?.let { track ->
                            viewModel.playTrack(track)
                            onTrackClick()
                        }
                    },
                    onBrowseClick = ::onBrowseClick,
                )
            }
            item {
                TextButton(
                    onClick = {
                        onBrowsePageClick("FEmusic_new_releases", null, "New releases")
                    },
                    modifier = Modifier.padding(horizontal = 20.dp),
                ) { Text("See all new releases") }
                Spacer(modifier = Modifier.height(12.dp))
            }
        }

        // India shelves: the server's "Bollywood & Indian" page.
        if (indiaShelves.isNotEmpty()) {
            item {
                SectionHeader(title = "Bollywood & Indian")
            }
            item {
                ShelfRowsBlock(
                    shelves = indiaShelves,
                    maxShelves = 2,
                    onSongClick = { item ->
                        item.toTrack()?.let { track ->
                            viewModel.playTrack(track)
                            onTrackClick()
                        }
                    },
                    onBrowseClick = ::onBrowseClick,
                )
            }
            if (bollywoodCategory != null) {
                item {
                    TextButton(
                        onClick = {
                            val category = bollywoodCategory!!
                            onBrowsePageClick(
                                category.browseId,
                                category.params,
                                category.name,
                            )
                        },
                        modifier = Modifier.padding(horizontal = 20.dp),
                    ) { Text("See all Bollywood & Indian") }
                    Spacer(modifier = Modifier.height(12.dp))
                }
            }
        }

        // Moods & genres: quick chips + the full screen.
        val allCategories: List<MoodCategory> = moods.moods + moods.genres
        if (allCategories.isNotEmpty()) {
            item {
                Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
                    Text(
                        text = "Moods & genres",
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.Bold,
                        ),
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        allCategories.take(8).forEach { category ->
                            AssistChip(
                                onClick = {
                                    onBrowsePageClick(
                                        category.browseId,
                                        category.params,
                                        category.name,
                                    )
                                },
                                label = { Text(category.name) },
                            )
                        }
                        AssistChip(
                            onClick = onMoodsClick,
                            label = { Text("See all") },
                        )
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
            }
        }

        when {
            isLoading -> {
                item { ShelfShimmer() }
                item { ShelfShimmer() }
            }
            shelves.isNotEmpty() -> {
                items(shelves, key = { it.title }) { shelf ->
                    ShelfRow(
                        shelf = shelf,
                        onSongClick = { item ->
                            item.toTrack()?.let { track ->
                                viewModel.playTrack(track)
                                onTrackClick()
                            }
                        },
                        onBrowseClick = ::onBrowseClick,
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                }
            }
        }

        // Fallback / quick picks: always visible below the shelves (and
        // the whole screen when browse fails or returns empty).
        item {
            Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
                Text(
                    text = "Try something",
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontWeight = FontWeight.Bold,
                    ),
                )
                Spacer(modifier = Modifier.height(12.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    chips.forEach { chip ->
                        AssistChip(
                            onClick = { onNavigateToSearch(chip) },
                            label = { Text(chip) },
                        )
                    }
                }
            }
        }

        if (shelves.isEmpty() && !isLoading) {
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "How it works",
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Octave streams songs from YouTube Music through its " +
                                "public InnerTube API. Octave hosts no music itself — " +
                                "search for a song, tap it, and it plays.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}
