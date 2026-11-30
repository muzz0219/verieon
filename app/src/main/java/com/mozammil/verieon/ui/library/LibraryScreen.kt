package com.mozammil.verieon.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlaylistAdd
import androidx.compose.material.icons.filled.ViewList
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Divider
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.mozammil.verieon.domain.library.AutoPlaylist
import com.mozammil.verieon.domain.library.LibraryAlbum
import com.mozammil.verieon.domain.library.LibraryAlbumSort
import com.mozammil.verieon.domain.library.LibraryArtist
import com.mozammil.verieon.domain.library.LibraryArtistSort
import com.mozammil.verieon.domain.library.LibrarySongSort
import com.mozammil.verieon.domain.library.MultiSelect
import com.mozammil.verieon.domain.library.PlaylistSort
import com.mozammil.verieon.domain.library.buildAutoPlaylists
import com.mozammil.verieon.domain.library.groupLibraryAlbums
import com.mozammil.verieon.domain.library.groupLibraryArtists
import com.mozammil.verieon.domain.library.mergeLibrarySongs
import com.mozammil.verieon.domain.library.sortLibraryAlbums
import com.mozammil.verieon.domain.library.sortLibraryArtists
import com.mozammil.verieon.domain.library.sortLibrarySongs
import com.mozammil.verieon.domain.library.sortPlaylists
import com.mozammil.verieon.domain.player.PlayerManager
import com.mozammil.verieon.model.Playlist
import com.mozammil.verieon.model.Track
import com.mozammil.verieon.ui.aurora.AuroraScreenBackground
import com.mozammil.verieon.ui.aurora.AuroraTokens
import com.mozammil.verieon.ui.aurora.auroraGlass
import com.mozammil.verieon.ui.cassette.CassetteTokens
import com.mozammil.verieon.ui.cleanlight.CleanLightTokens
import com.mozammil.verieon.ui.skin.LocalSkin
import com.mozammil.verieon.ui.concert.ConcertTokens
import com.mozammil.verieon.ui.deck.DeckTokens
import com.mozammil.verieon.ui.neon.NeonTokens
import com.mozammil.verieon.ui.frost.FrostTokens
import com.mozammil.verieon.ui.orbit.OrbitTokens
import com.mozammil.verieon.ui.vinyl.VinylTokens
import com.mozammil.verieon.ui.waveform.WaveformTokens
import com.mozammil.verieon.ui.common.Artwork
import com.mozammil.verieon.ui.common.EmptyState
import com.mozammil.verieon.ui.common.SongOverflowMenu
import com.mozammil.verieon.ui.common.SongRow
import com.mozammil.verieon.ui.common.plural
import kotlinx.coroutines.launch

/**
 * Library (Library slice, after 2.6; ARCHITECTURE.md §2 "Library tabs
 * + sort + multi-select").
 *
 * Four tabs, each filtering the existing Room library data — no fake
 * counts, no placeholder tabs:
 * - **Songs** — liked ∪ played, distinct by videoId.
 * - **Albums** — grouped from the songs' real `album` field; tracks
 *   with no album stay in Songs only (no invented "Unknown album").
 * - **Artists** — grouped from the songs' real `artist` field.
 * - **Playlists** — auto-playlists (Top / Bottom / Cached, each with
 *   its reason) + your playlists + Liked / Downloads / History rows.
 *
 * Deliberately absent: **Mixes** (no mix data is stored anywhere)
 * and **Local** (local-file scanning is Stage 3.4, not built) — a tab
 * with nothing real behind it would be a placeholder, and the slice
 * forbids those.
 *
 * Sort headers use only real fields (date added, title, most played,
 * most songs, recently updated). Multi-select (Select button) offers
 * only actions that really work: Like, Add to playlist, Download,
 * Remove from library (Songs) and Delete (your playlists). List/grid
 * toggle applies to the Songs, Albums and Artists tabs.
 *
 * The old 2.1/2.3b Library sections (Recently played strip, Up next
 * queue, Recently searched) are gone: the tabs + the History route
 * cover Recently played, the queue lives in Now Playing, and recent
 * searches live on the Search screen.
 */
private enum class LibraryTab { SONGS, ALBUMS, ARTISTS, PLAYLISTS }

private enum class LibraryViewMode { LIST, GRID }

@Composable
fun LibraryScreen(
    playerManager: PlayerManager,
    onPlaylistClick: (String) -> Unit = {},
    onDownloadsClick: () -> Unit = {},
    onGoToSearch: () -> Unit = {},
    onHistoryClick: () -> Unit = {},
    libraryViewModel: LibraryViewModel = hiltViewModel(),
    modifier: Modifier = Modifier,
) {
    val likedEntries by libraryViewModel.likedEntries.collectAsState()
    val historyEntries by libraryViewModel.historyEntries.collectAsState()
    val playlists by libraryViewModel.playlists.collectAsState()
    val downloadedTracks by libraryViewModel.downloadedTracks.collectAsState()

    val songs = remember(likedEntries, historyEntries) {
        mergeLibrarySongs(likedEntries, historyEntries)
    }
    val autoPlaylists = remember(historyEntries, downloadedTracks) {
        buildAutoPlaylists(historyEntries, downloadedTracks)
    }

    var tab by remember { mutableStateOf(LibraryTab.SONGS) }
    var songSort by remember { mutableStateOf(LibrarySongSort.RECENTLY_ADDED) }
    var albumSort by remember { mutableStateOf(LibraryAlbumSort.TITLE_A_Z) }
    var artistSort by remember { mutableStateOf(LibraryArtistSort.TITLE_A_Z) }
    var playlistSort by remember { mutableStateOf(PlaylistSort.RECENTLY_UPDATED) }
    var viewMode by remember { mutableStateOf(LibraryViewMode.LIST) }
    var selecting by remember { mutableStateOf(false) }
    var selection by remember { mutableStateOf(MultiSelect()) }
    var showAddDialog by remember { mutableStateOf(false) }
    var showDeletePlaylistsDialog by remember { mutableStateOf(false) }
    var selectedAlbum by remember { mutableStateOf<LibraryAlbum?>(null) }
    var selectedArtist by remember { mutableStateOf<LibraryArtist?>(null) }
    var selectedAuto by remember { mutableStateOf<AutoPlaylist?>(null) }

    fun exitDetail() {
        selectedAlbum = null
        selectedArtist = null
        selectedAuto = null
    }

    fun switchTab(next: LibraryTab) {
        tab = next
        selecting = false
        selection = MultiSelect()
        exitDetail()
    }

    val sortedSongs = remember(songs, songSort) { sortLibrarySongs(songs, songSort) }
    val albums = remember(songs, albumSort) {
        sortLibraryAlbums(groupLibraryAlbums(songs), albumSort)
    }
    val artists = remember(songs, artistSort) {
        sortLibraryArtists(groupLibraryArtists(songs), artistSort)
    }
    val sortedPlaylists = remember(playlists, playlistSort) {
        sortPlaylists(playlists, playlistSort)
    }
    val inDetail = selectedAlbum != null || selectedArtist != null || selectedAuto != null

    // Redesign Stage 2, Aurora: the whole screen sits on the living
    // aurora. The tab content itself is unchanged.
    // Stage 3: Orbit and Deck get the same top wash as Search and
    // Settings — violet for Orbit, gold for Deck.
    // Stage 4: Vinyl gets an amber wash, Cassette an orange wash.
    // Stage 4: Clean Light gets a pale-blue wash, Frost an ice wash.
    // Verdict fix (30 Nov 2026): every OTHER skin had no treatment
    // at all — plain black — because the washes were gated on the
    // three built skins. Every skin carries its own accent colour
    // ([Skin.accentArgb]), so any skin without its own wash gets
    // the same top wash in its accent, and the tab indicator takes
    // the skin accent on all skins (gold Aurora/Deck, gold Orbit,
    // accent elsewhere).
    val skin = LocalSkin.current
    val isAurora = skin.key == "aurora"
    val isOrbit = skin.key == "orbit"
    val isDeck = skin.key == "deck"
    val tabAccent = when {
        isAurora -> AuroraTokens.Gold
        isOrbit -> OrbitTokens.Gold
        isDeck -> DeckTokens.Gold
        else -> Color(skin.accentArgb)
    }
    val isVinyl = LocalSkin.current.key == "vinyl_flow"
    val isCassette = LocalSkin.current.key == "retro_cassette"
    val isConcert = LocalSkin.current.key == "concert_stage"
    val isNeon = LocalSkin.current.key == "neon_grid"
    val isWaveform = LocalSkin.current.key == "waveform_live"
    val isCleanLight = LocalSkin.current.key == "clean_light"
    val isFrost = LocalSkin.current.key == "frost"
    Box(modifier = modifier.fillMaxSize()) {
        if (isAurora) AuroraScreenBackground()
        if (isOrbit) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0f to OrbitTokens.Violet.copy(alpha = 0.14f),
                            0.35f to Color.Transparent,
                        ),
                    ),
            )
        }
        if (isDeck) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0f to DeckTokens.Gold.copy(alpha = 0.08f),
                            0.35f to Color.Transparent,
                        ),
                    ),
            )
        }
        if (!isAurora && !isOrbit && !isDeck) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0f to Color(skin.accentArgb).copy(alpha = 0.14f),
                            0.35f to Color.Transparent,
                        ),
                    ),
            )
        }
        if (isVinyl) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0f to VinylTokens.Amber.copy(alpha = 0.10f),
                            0.35f to Color.Transparent,
                        ),
                    ),
            )
        }
        if (isCassette) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0f to CassetteTokens.Orange.copy(alpha = 0.10f),
                            0.35f to Color.Transparent,
                        ),
                    ),
            )
        }
        if (isConcert) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0f to ConcertTokens.Red.copy(alpha = 0.12f),
                            0.35f to Color.Transparent,
                        ),
                    ),
            )
        }
        if (isNeon) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0f to NeonTokens.Cyan.copy(alpha = 0.10f),
                            0.35f to Color.Transparent,
                        ),
                    ),
            )
        }
        if (isWaveform) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0f to WaveformTokens.Green.copy(alpha = 0.10f),
                            0.35f to Color.Transparent,
                        ),
                    ),
            )
        }
        if (isCleanLight) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0f to CleanLightTokens.Accent.copy(alpha = 0.10f),
                            0.35f to Color.Transparent,
                        ),
                    ),
            )
        }
        if (isFrost) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0f to FrostTokens.Ice.copy(alpha = 0.12f),
                            0.35f to Color.Transparent,
                        ),
                    ),
            )
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp, vertical = 16.dp),
        ) {
        // Slice 2.3e rework: the "Library" title lives in the pinned
        // top bar (MainActivity) — no duplicate header in content.
        // Stage 2b, item 6: under Aurora the tab row is a frosted
        // glass pill with white labels, not a flat surface strip.
        // Phone-verdict fix (30 Nov 2026, screenshot 1000251159):
        // the Material3 TabRow rendered as one solid gold rectangle
        // with no visible tab labels — the whole row was the skin
        // accent (#D4AF37) and the Songs / Albums / Artists /
        // Playlists labels were invisible. The strip is now plain
        // Rows/Boxes (four equal cells, each with the two-line
        // label and a 2 dp accent underline under the selected tab
        // only). No TabRow, no TabPosition, nothing for M3 to
        // mis-measure — the strip can only render as drawn here.
        Box(
            modifier = Modifier.then(
                if (isAurora) Modifier.auroraGlass() else Modifier,
            ),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        if (isAurora) {
                            Color.Transparent
                        } else {
                            MaterialTheme.colorScheme.surface
                        },
                    )
                    .padding(vertical = 8.dp),
            ) {
                LibraryTabCell(
                    name = "Songs",
                    count = songs.size,
                    selected = tab == LibraryTab.SONGS,
                    accent = tabAccent,
                    onClick = { switchTab(LibraryTab.SONGS) },
                    modifier = Modifier.weight(1f),
                )
                LibraryTabCell(
                    name = "Albums",
                    count = albums.size,
                    selected = tab == LibraryTab.ALBUMS,
                    accent = tabAccent,
                    onClick = { switchTab(LibraryTab.ALBUMS) },
                    modifier = Modifier.weight(1f),
                )
                LibraryTabCell(
                    name = "Artists",
                    count = artists.size,
                    selected = tab == LibraryTab.ARTISTS,
                    accent = tabAccent,
                    onClick = { switchTab(LibraryTab.ARTISTS) },
                    modifier = Modifier.weight(1f),
                )
                LibraryTabCell(
                    name = "Playlists",
                    count = playlists.size,
                    selected = tab == LibraryTab.PLAYLISTS,
                    accent = tabAccent,
                    onClick = { switchTab(LibraryTab.PLAYLISTS) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
        Spacer(modifier = Modifier.height(12.dp))

        if (inDetail) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { exitDetail() }) {
                    Icon(
                        imageVector = Icons.Filled.ArrowBack,
                        contentDescription = "Back",
                    )
                }
                Text(
                    text = selectedAlbum?.name
                        ?: selectedArtist?.name
                        ?: selectedAuto?.title ?: "",
                    // Stage 2b, item 6: serif white title under Aurora.
                    style = if (isAurora) {
                        MaterialTheme.typography.titleLarge
                    } else {
                        MaterialTheme.typography.titleMedium
                    },
                    color = if (isAurora) Color.White else Color.Unspecified,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
        } else {
            // Sort header: real sort options as chips + list/grid
            // toggle + Select. The chips change per tab.
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LazyRow(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    when (tab) {
                        LibraryTab.SONGS -> {
                            item {
                                SortChip(
                                    label = "Recently added",
                                    selected = songSort == LibrarySongSort.RECENTLY_ADDED,
                                    onClick = { songSort = LibrarySongSort.RECENTLY_ADDED },
                                )
                            }
                            item {
                                SortChip(
                                    label = "A–Z",
                                    selected = songSort == LibrarySongSort.TITLE_A_Z,
                                    onClick = { songSort = LibrarySongSort.TITLE_A_Z },
                                )
                            }
                            item {
                                SortChip(
                                    label = "Most played",
                                    selected = songSort == LibrarySongSort.MOST_PLAYED,
                                    onClick = { songSort = LibrarySongSort.MOST_PLAYED },
                                )
                            }
                        }
                        LibraryTab.ALBUMS -> {
                            item {
                                SortChip(
                                    label = "A–Z",
                                    selected = albumSort == LibraryAlbumSort.TITLE_A_Z,
                                    onClick = { albumSort = LibraryAlbumSort.TITLE_A_Z },
                                )
                            }
                            item {
                                SortChip(
                                    label = "Most songs",
                                    selected = albumSort == LibraryAlbumSort.MOST_SONGS,
                                    onClick = { albumSort = LibraryAlbumSort.MOST_SONGS },
                                )
                            }
                            item {
                                SortChip(
                                    label = "Recently added",
                                    selected = albumSort == LibraryAlbumSort.RECENTLY_ADDED,
                                    onClick = { albumSort = LibraryAlbumSort.RECENTLY_ADDED },
                                )
                            }
                        }
                        LibraryTab.ARTISTS -> {
                            item {
                                SortChip(
                                    label = "A–Z",
                                    selected = artistSort == LibraryArtistSort.TITLE_A_Z,
                                    onClick = { artistSort = LibraryArtistSort.TITLE_A_Z },
                                )
                            }
                            item {
                                SortChip(
                                    label = "Most songs",
                                    selected = artistSort == LibraryArtistSort.MOST_SONGS,
                                    onClick = { artistSort = LibraryArtistSort.MOST_SONGS },
                                )
                            }
                            item {
                                SortChip(
                                    label = "Recently added",
                                    selected = artistSort == LibraryArtistSort.RECENTLY_ADDED,
                                    onClick = { artistSort = LibraryArtistSort.RECENTLY_ADDED },
                                )
                            }
                        }
                        LibraryTab.PLAYLISTS -> {
                            item {
                                SortChip(
                                    label = "Recently updated",
                                    selected = playlistSort == PlaylistSort.RECENTLY_UPDATED,
                                    onClick = { playlistSort = PlaylistSort.RECENTLY_UPDATED },
                                )
                            }
                            item {
                                SortChip(
                                    label = "A–Z",
                                    selected = playlistSort == PlaylistSort.NAME_A_Z,
                                    onClick = { playlistSort = PlaylistSort.NAME_A_Z },
                                )
                            }
                            item {
                                SortChip(
                                    label = "Most songs",
                                    selected = playlistSort == PlaylistSort.MOST_SONGS,
                                    onClick = { playlistSort = PlaylistSort.MOST_SONGS },
                                )
                            }
                        }
                    }
                }
                IconButton(
                    onClick = {
                        viewMode = if (viewMode == LibraryViewMode.LIST) {
                            LibraryViewMode.GRID
                        } else {
                            LibraryViewMode.LIST
                        }
                    },
                ) {
                    Icon(
                        imageVector = if (viewMode == LibraryViewMode.LIST) {
                            Icons.Filled.GridView
                        } else {
                            Icons.Filled.ViewList
                        },
                        contentDescription = if (viewMode == LibraryViewMode.LIST) {
                            "Switch to grid view"
                        } else {
                            "Switch to list view"
                        },
                    )
                }
                TextButton(
                    onClick = {
                        selecting = !selecting
                        selection = MultiSelect()
                    },
                ) { Text(if (selecting) "Done" else "Select") }
            }
            Spacer(modifier = Modifier.height(8.dp))
        }

        // Multi-select batch bar — only actions that really work.
        if (selecting && !selection.isEmpty) {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                ),
                shape = RoundedCornerShape(12.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "${selection.count} selected",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(start = 8.dp),
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    if (tab == LibraryTab.SONGS) {
                        IconButton(
                            onClick = {
                                val tracks = sortedSongs
                                    .filter { selection.isSelected(it.track.videoId) }
                                    .map { it.track }
                                libraryViewModel.likeTracks(tracks)
                                selecting = false
                                selection = MultiSelect()
                            },
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Favorite,
                                contentDescription = "Like selected",
                            )
                        }
                        IconButton(onClick = { showAddDialog = true }) {
                            Icon(
                                imageVector = Icons.Filled.PlaylistAdd,
                                contentDescription = "Add selected to playlist",
                            )
                        }
                        IconButton(
                            onClick = {
                                val tracks = sortedSongs
                                    .filter { selection.isSelected(it.track.videoId) }
                                    .map { it.track }
                                libraryViewModel.downloadTracks(tracks)
                                selecting = false
                                selection = MultiSelect()
                            },
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Download,
                                contentDescription = "Download selected",
                            )
                        }
                        IconButton(
                            onClick = {
                                libraryViewModel.removeFromLibrary(selection.selected.toList())
                                selecting = false
                                selection = MultiSelect()
                            },
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Delete,
                                contentDescription = "Remove selected from library",
                            )
                        }
                    } else if (tab == LibraryTab.PLAYLISTS) {
                        IconButton(onClick = { showDeletePlaylistsDialog = true }) {
                            Icon(
                                imageVector = Icons.Filled.Delete,
                                contentDescription = "Delete selected playlists",
                            )
                        }
                    }
                    TextButton(
                        onClick = {
                            selecting = false
                            selection = MultiSelect()
                        },
                    ) { Text("Done") }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
        }

        when {
            selectedAlbum != null -> {
                val album = selectedAlbum!!
                val tracks = remember(album) {
                    sortLibrarySongs(album.tracks, LibrarySongSort.TITLE_A_Z)
                        .map { it.track }
                }
                TrackDetailList(
                    tracks = tracks,
                    subtitle = "${album.artist} • ${plural(album.trackCount, "song")}",
                    playerManager = playerManager,
                    modifier = Modifier.weight(1f),
                )
            }
            selectedArtist != null -> {
                val artist = selectedArtist!!
                val tracks = remember(artist) {
                    sortLibrarySongs(artist.tracks, LibrarySongSort.TITLE_A_Z)
                        .map { it.track }
                }
                TrackDetailList(
                    tracks = tracks,
                    subtitle = plural(artist.trackCount, "song"),
                    playerManager = playerManager,
                    modifier = Modifier.weight(1f),
                )
            }
            selectedAuto != null -> {
                val auto = selectedAuto!!
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = auto.reason,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    TrackDetailList(
                        tracks = auto.tracks,
                        subtitle = null,
                        playerManager = playerManager,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            tab == LibraryTab.SONGS -> {
                if (sortedSongs.isEmpty()) {
                    LibraryEmptyState(onGoToSearch = onGoToSearch)
                } else if (viewMode == LibraryViewMode.LIST) {
                    LazyColumn(modifier = Modifier.weight(1f)) {
                        items(sortedSongs, key = { it.track.videoId }) { song ->
                            val selected = selection.isSelected(song.track.videoId)
                            SongRow(
                                track = song.track,
                                onClick = {
                                    if (selecting) {
                                        selection = selection.toggle(song.track.videoId)
                                    } else {
                                        playerManager.playTrack(song.track)
                                    }
                                },
                                // Stage 3, Orbit: circular art in Library.
                                // Stage 4: Vinyl art is a circle too (the disc).
                                circularArt = isOrbit || isVinyl,
                                leadingContent = if (selecting) {
                                    {
                                        Checkbox(
                                            checked = selected,
                                            onCheckedChange = {
                                                selection = selection.toggle(song.track.videoId)
                                            },
                                        )
                                    }
                                } else {
                                    null
                                },
                                subtitleExtra = if (song.playCount > 0) {
                                    plural(song.playCount, "play")
                                } else {
                                    "Liked"
                                },
                                trailingContent = if (!selecting) {
                                    { SongOverflowMenu(track = song.track) }
                                } else {
                                    null
                                },
                            )
                            Divider()
                        }
                    }
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(2),
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        contentPadding = PaddingValues(vertical = 4.dp),
                    ) {
                        items(sortedSongs, key = { it.track.videoId }) { song ->
                            SongGridCard(
                                track = song.track,
                                selected = selection.isSelected(song.track.videoId),
                                selecting = selecting,
                                onClick = {
                                    if (selecting) {
                                        selection = selection.toggle(song.track.videoId)
                                    } else {
                                        playerManager.playTrack(song.track)
                                    }
                                },
                            )
                        }
                    }
                }
            }
            tab == LibraryTab.ALBUMS -> {
                if (albums.isEmpty()) {
                    LibraryEmptyState(onGoToSearch = onGoToSearch)
                } else if (viewMode == LibraryViewMode.LIST) {
                    LazyColumn(modifier = Modifier.weight(1f)) {
                        items(albums, key = { it.name }) { album ->
                            LibraryGroupRow(
                                title = album.name,
                                subtitle = "${album.artist} • ${plural(album.trackCount, "song")}",
                                artworkUrl = album.thumbnailUrl,
                                onClick = { selectedAlbum = album },
                            )
                            Divider()
                        }
                    }
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(2),
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        contentPadding = PaddingValues(vertical = 4.dp),
                    ) {
                        items(albums, key = { it.name }) { album ->
                            LibraryGroupCard(
                                title = album.name,
                                subtitle = plural(album.trackCount, "song"),
                                artworkUrl = album.thumbnailUrl,
                                onClick = { selectedAlbum = album },
                            )
                        }
                    }
                }
            }
            tab == LibraryTab.ARTISTS -> {
                if (artists.isEmpty()) {
                    LibraryEmptyState(onGoToSearch = onGoToSearch)
                } else if (viewMode == LibraryViewMode.LIST) {
                    LazyColumn(modifier = Modifier.weight(1f)) {
                        items(artists, key = { it.name }) { artist ->
                            LibraryGroupRow(
                                title = artist.name,
                                subtitle = plural(artist.trackCount, "song"),
                                artworkUrl = artist.thumbnailUrl,
                                onClick = { selectedArtist = artist },
                            )
                            Divider()
                        }
                    }
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(2),
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        contentPadding = PaddingValues(vertical = 4.dp),
                    ) {
                        items(artists, key = { it.name }) { artist ->
                            LibraryGroupCard(
                                title = artist.name,
                                subtitle = plural(artist.trackCount, "song"),
                                artworkUrl = artist.thumbnailUrl,
                                onClick = { selectedArtist = artist },
                            )
                        }
                    }
                }
            }
            else -> {
                // Playlists tab: auto-playlists first, then your
                // playlists, then the Liked / Downloads / History rows.
                PlaylistsTabContent(
                    autoPlaylists = autoPlaylists,
                    playlists = sortedPlaylists,
                    selecting = selecting,
                    selection = selection,
                    onSelectionToggle = { id -> selection = selection.toggle(id) },
                    onAutoClick = { selectedAuto = it },
                    onPlaylistClick = onPlaylistClick,
                    onDownloadsClick = onDownloadsClick,
                    onHistoryClick = onHistoryClick,
                    libraryViewModel = libraryViewModel,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        }
    }

    if (showAddDialog) {
        val tracks = sortedSongs
            .filter { selection.isSelected(it.track.videoId) }
            .map { it.track }
        AddTracksToPlaylistDialog(
            tracks = tracks,
            onDismiss = { showAddDialog = false },
            onDone = {
                showAddDialog = false
                selecting = false
                selection = MultiSelect()
            },
            libraryViewModel = libraryViewModel,
        )
    }

    if (showDeletePlaylistsDialog) {
        val ids = selection.selected
            .filter { it.startsWith("pl_") }
            .mapNotNull { it.removePrefix("pl_").toLongOrNull() }
        AlertDialog(
            onDismissRequest = { showDeletePlaylistsDialog = false },
            title = { Text("Delete ${plural(ids.size, "playlist")}?") },
            text = {
                Text("The playlists and their track lists will be deleted. " +
                    "The songs themselves stay in your library.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        libraryViewModel.deletePlaylists(ids)
                        showDeletePlaylistsDialog = false
                        selecting = false
                        selection = MultiSelect()
                    },
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { showDeletePlaylistsDialog = false }) {
                    Text("Cancel")
                }
            },
        )
    }
}

/**
 * One Library tab label: the name over its count, each on its own
 * single line.
 *
 * Verdict fix (30 Nov 2026, phone screenshot): the old label was
 * one Text, "Albums (0)" / "Playlists (0)", in a ~77 dp tab — too
 * wide, so Compose wrapped it MID-WORD ("Album s", "Playlis ts").
 * Each line here is a single word (or "(N)"), maxLines = 1 with
 * ellipsis, at label sizes that fit the tab — so a label can never
 * wrap mid-word at any phone width; worst case it ellipsizes.
 */
@Composable
private fun LibraryTabLabel(
    name: String,
    count: Int,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = name,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = "($count)",
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * One Library tab cell in the custom tab strip: the two-line label
 * over a 2 dp underline that is the skin accent under the selected
 * tab and transparent elsewhere, so every cell stays the same
 * height and the strip can never collapse into a solid block.
 */
@Composable
private fun LibraryTabCell(
    name: String,
    count: Int,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .selectable(
                selected = selected,
                onClick = onClick,
                role = Role.Tab,
            )
            .padding(horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        LibraryTabLabel(name = name, count = count)
        Spacer(modifier = Modifier.height(6.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(2.dp)
                .background(if (selected) accent else Color.Transparent),
        )
    }
}

@Composable
private fun SortChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label) },
        modifier = modifier,
    )
}

@Composable
private fun LibraryEmptyState(
    onGoToSearch: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Stage 2b, item 6: frosted glass under Aurora, flat card elsewhere.
    val isAurora = LocalSkin.current.key == "aurora"
    Card(
        colors = CardDefaults.cardColors(
            containerColor = if (isAurora) {
                Color.White.copy(alpha = 0.10f)
            } else {
                MaterialTheme.colorScheme.surfaceVariant
            },
        ),
        shape = RoundedCornerShape(16.dp),
        border = if (isAurora) {
            androidx.compose.foundation.BorderStroke(
                1.dp,
                Color.White.copy(alpha = 0.22f),
            )
        } else {
            null
        },
        modifier = modifier.fillMaxWidth(),
    ) {
        EmptyState(
            title = "Your library is empty",
            message = "Songs you like or play will live here — tap the heart " +
                "on any song, or search for something to play.",
            icon = Icons.Filled.Favorite,
            actionLabel = "Find a song",
            onAction = onGoToSearch,
        )
    }
}

@Composable
private fun SongGridCard(
    track: Track,
    selected: Boolean,
    selecting: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
    ) {
        Box {
            // Hi-res via Artwork (videoId lets a missing thumb fall
            // back to the video's maxres image) — Hotfix 2.1 pattern.
            Artwork(
                url = track.thumbnailUrl,
                videoId = track.videoId,
                cornerRadiusDp = libraryGridArtRadius(),
                modifier = Modifier.fillMaxWidth().aspectRatio(1f),
            )
            if (selecting) {
                Checkbox(
                    checked = selected,
                    onCheckedChange = null,
                    modifier = Modifier.align(Alignment.TopStart),
                )
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = track.title,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = track.artist,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun LibraryGroupRow(
    title: String,
    subtitle: String,
    artworkUrl: String?,
    videoId: String? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Hi-res via Artwork (videoId lets a missing thumb fall back
        // to the video's maxres image) — Hotfix 2.1 pattern.
        // Stage 3: Orbit = circle, Deck = card corners.
        Artwork(
            url = artworkUrl,
            videoId = videoId,
            cornerRadiusDp = libraryRowArtRadius(),
            modifier = Modifier.size(56.dp),
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Icon(
            imageVector = Icons.Filled.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun LibraryGroupCard(
    title: String,
    subtitle: String,
    artworkUrl: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
    ) {
        Artwork(
            url = artworkUrl,
            cornerRadiusDp = libraryGridArtRadius(),
            modifier = Modifier.fillMaxWidth().aspectRatio(1f),
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Track list for an album / artist / auto-playlist detail view. */
@Composable
private fun TrackDetailList(
    tracks: List<Track>,
    subtitle: String?,
    playerManager: PlayerManager,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        if (subtitle != null) {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(4.dp))
        }
        if (tracks.isNotEmpty()) {
            Button(
                onClick = { playerManager.playQueue(tracks, 0) },
                modifier = Modifier.padding(vertical = 8.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = null,
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text("Play all")
            }
        }
        LazyColumn(modifier = Modifier.weight(1f)) {
            items(tracks, key = { it.videoId }) { track ->
                SongRow(
                    track = track,
                    onClick = { playerManager.playTrack(track) },
                    trailingContent = { SongOverflowMenu(track = track) },
                    // Stage 3, Orbit: circular art in Library.
                    // Stage 4: Vinyl art is a circle too (the disc).
                    circularArt = LocalSkin.current.key == "orbit" ||
                        LocalSkin.current.key == "vinyl_flow",
                )
                Divider()
            }
        }
    }
}

@Composable
private fun PlaylistsTabContent(
    autoPlaylists: List<AutoPlaylist>,
    playlists: List<Playlist>,
    selecting: Boolean,
    selection: MultiSelect,
    onSelectionToggle: (String) -> Unit,
    onAutoClick: (AutoPlaylist) -> Unit,
    onPlaylistClick: (String) -> Unit,
    onDownloadsClick: () -> Unit,
    onHistoryClick: () -> Unit,
    libraryViewModel: LibraryViewModel,
    modifier: Modifier = Modifier,
) {
    var newName by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()

    LazyColumn(modifier = modifier) {
        if (autoPlaylists.isNotEmpty()) {
            item {
                Text(
                    text = "Auto-playlists",
                    style = MaterialTheme.typography.titleMedium,
                )
                Spacer(modifier = Modifier.height(8.dp))
            }
            items(autoPlaylists, key = { it.id }) { auto ->
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    ),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onAutoClick(auto) }
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(auto.title, style = MaterialTheme.typography.bodyLarge)
                            Text(
                                auto.reason,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                plural(auto.tracks.size, "song"),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Icon(
                            imageVector = Icons.Filled.ChevronRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            item { Spacer(modifier = Modifier.height(16.dp)) }
        }

        item {
            Text(
                text = "Your playlists",
                style = MaterialTheme.typography.titleMedium,
            )
            Spacer(modifier = Modifier.height(8.dp))
        }

        // Liked Songs, Downloads and History are real destinations,
        // not selectable rows — selection applies to your playlists.
        item {
            PlaylistTabRow(
                title = "Liked Songs",
                subtitle = "Songs you liked",
                onClick = { onPlaylistClick("liked") },
            )
            Divider()
            PlaylistTabRow(
                title = "Downloads",
                subtitle = "Songs saved offline",
                onClick = onDownloadsClick,
            )
            Divider()
            PlaylistTabRow(
                title = "History",
                subtitle = "Songs you played",
                onClick = onHistoryClick,
            )
            Divider()
        }

        if (playlists.isEmpty()) {
            item {
                Text(
                    text = "No playlists yet — create one below.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 12.dp),
                )
            }
        } else {
            items(playlists, key = { it.id }) { playlist ->
                val id = "pl_${playlist.id}"
                val selected = selection.isSelected(id)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            if (selecting) onSelectionToggle(id)
                            else onPlaylistClick(playlist.id.toString())
                        }
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (selecting) {
                        Checkbox(
                            checked = selected,
                            onCheckedChange = { onSelectionToggle(id) },
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                    }
                    Artwork(url = null, modifier = Modifier.size(56.dp))
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            playlist.name,
                            style = MaterialTheme.typography.bodyLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            plural(playlist.trackCount, "song"),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (!selecting) {
                        Icon(
                            imageVector = Icons.Filled.ChevronRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Divider()
            }
        }

        item {
            Spacer(modifier = Modifier.height(16.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    label = { Text("New playlist name") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                Spacer(modifier = Modifier.width(8.dp))
                OutlinedButton(
                    enabled = newName.isNotBlank(),
                    onClick = {
                        val name = newName.trim()
                        newName = ""
                        scope.launch {
                            libraryViewModel.createPlaylist(name)
                        }
                    },
                ) { Text("Create") }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Tip: select songs on the Songs tab, then use the " +
                    "add-to-playlist button to fill a playlist in one go.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun PlaylistTabRow(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Icon(
            imageVector = Icons.Filled.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * Batch "Add to playlist" dialog — the multi-track version of the
 * single-track [com.mozammil.verieon.ui.common.AddToPlaylistDialog]:
 * pick a playlist (or create one) and every selected song is added.
 */
@Composable
private fun AddTracksToPlaylistDialog(
    tracks: List<Track>,
    onDismiss: () -> Unit,
    onDone: () -> Unit,
    libraryViewModel: LibraryViewModel = hiltViewModel(),
) {
    val playlists by libraryViewModel.playlists.collectAsState()
    var newName by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add ${plural(tracks.size, "song")} to playlist") },
        text = {
            Column {
                if (playlists.isEmpty()) {
                    Text(
                        "No playlists yet — create one below.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    LazyColumn(modifier = Modifier.heightIn(max = 240.dp)) {
                        items(playlists, key = { it.id }) { playlist ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        libraryViewModel.addTracksToPlaylist(playlist.id, tracks)
                                        onDone()
                                    }
                                    .padding(vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    playlist.name,
                                    style = MaterialTheme.typography.bodyLarge,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    plural(playlist.trackCount, "song"),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    label = { Text("New playlist name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = newName.isNotBlank(),
                onClick = {
                    val name = newName.trim()
                    scope.launch {
                        libraryViewModel.createPlaylist(name) { id ->
                            libraryViewModel.addTracksToPlaylist(id, tracks)
                        }
                        onDone()
                    }
                },
            ) { Text("Create") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

/**
 * Stage 3: Orbit art is always a circle (28 dp on 56 dp rows);
 * Deck art is a card (12 dp corners); everything else keeps the
 * default 8 dp. Stage 4: Clean Light 4 dp; Frost 16 dp; Neon art
 * is sharp (0 dp corners); Waveform art is soft (12 dp corners).
 * Vinyl art is a circle too (the disc); Cassette art is a card
 * (8 dp corners, the tape).
 */
@Composable
private fun libraryRowArtRadius(): androidx.compose.ui.unit.Dp =
    when (LocalSkin.current.key) {
        "orbit" -> 28.dp
        "vinyl_flow" -> 28.dp
        "deck" -> 12.dp
        "retro_cassette" -> 8.dp
        "concert_stage" -> 12.dp
        "neon_grid" -> 0.dp
        "waveform_live" -> 12.dp
        "clean_light" -> 4.dp
        "frost" -> 16.dp
        else -> 8.dp
    }

/**
 * Stage 3: square grid art — a full circle for Orbit (the radius
 * exceeds half the side, so the corners round to a circle), card
 * corners for Deck. Stage 4: Clean Light 4 dp; Frost 16 dp; Neon
 * grid art is sharp (0 dp); Waveform grid art is soft (16 dp).
 * Vinyl grid art is a circle too; Cassette grid art keeps 8 dp
 * card corners.
 */
@Composable
private fun libraryGridArtRadius(): androidx.compose.ui.unit.Dp =
    when (LocalSkin.current.key) {
        "orbit" -> 200.dp
        "vinyl_flow" -> 200.dp
        "deck" -> 12.dp
        "retro_cassette" -> 8.dp
        "concert_stage" -> 12.dp
        "neon_grid" -> 0.dp
        "waveform_live" -> 16.dp
        "clean_light" -> 4.dp
        "frost" -> 16.dp
        else -> 8.dp
    }
