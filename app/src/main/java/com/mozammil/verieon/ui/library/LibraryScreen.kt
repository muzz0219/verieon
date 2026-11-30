package com.mozammil.verieon.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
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
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import com.mozammil.verieon.model.filterAutoPlaylists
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
import com.mozammil.verieon.ui.aurora.AuroraTokens
import com.mozammil.verieon.ui.aurora.auroraGlass
import com.mozammil.verieon.ui.skin.LocalSkin
import com.mozammil.verieon.ui.deck.DeckTokens
import com.mozammil.verieon.ui.orbit.OrbitTokens
import com.mozammil.verieon.ui.common.Artwork
import com.mozammil.verieon.ui.common.EmptyState
import com.mozammil.verieon.ui.common.SongOverflowMenu
import com.mozammil.verieon.ui.common.SkinWashBackground
import com.mozammil.verieon.ui.common.SongRow
import com.mozammil.verieon.ui.common.cleanArtistName
import com.mozammil.verieon.ui.common.plural
import com.mozammil.verieon.ui.haptics.ScrollEdgeHapticsEffect
import com.mozammil.verieon.ui.haptics.rememberVerieonHaptics
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Library (Library slice, after 2.6; ARCHITECTURE.md §2 "Library tabs
 * + sort + multi-select").
 *
 * Four tabs in Echo's order — Playlists first (the overview
 * landing page), then Songs / Albums / Artists — each filtering the
 * existing Room library data, no fake counts, no placeholder tabs:
 * - **Playlists** — Echo overview: source toggle (In App Library /
 *   Spotify → import), quick cards (Liked / Downloaded / Cached /
 *   My top 50 / My bottom 50), a 2-column playlist grid with
 *   4-art collage tiles, an Artists section, then Liked /
 *   Downloads / History rows.
 * - **Songs** — liked ∪ played, distinct by videoId.
 * - **Albums** — grouped from the songs' real `album` field; tracks
 *   with no album stay in Songs only (no invented "Unknown album").
 * - **Artists** — grouped from the songs' real `artist` field.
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    playerManager: PlayerManager,
    onPlaylistClick: (String) -> Unit = {},
    onDownloadsClick: () -> Unit = {},
    onGoToSearch: () -> Unit = {},
    onHistoryClick: () -> Unit = {},
    // Library rebuild (30 Nov 2026): the Spotify side of the source
    // toggle and the FAB's Import action both open the real import
    // screen (PlaylistImport route) — never a dead button.
    onImportPlaylistClick: () -> Unit = {},
    libraryViewModel: LibraryViewModel = hiltViewModel(),
    modifier: Modifier = Modifier,
) {
    val likedEntries by libraryViewModel.likedEntries.collectAsState()
    val historyEntries by libraryViewModel.historyEntries.collectAsState()
    val playlists by libraryViewModel.playlists.collectAsState()
    val downloadedTracks by libraryViewModel.downloadedTracks.collectAsState()
    // Organisation pass: song filter + grid size + per-tab sort
    // direction, all owned by the ViewModel (direction + grid size
    // persist in DataStore; the filter is session-only).
    val songFilter by libraryViewModel.songFilter.collectAsState()
    val gridSize by libraryViewModel.gridSize.collectAsState()
    val songsSortDescending by libraryViewModel.songsSortDescending.collectAsState()
    val albumsSortDescending by libraryViewModel.albumsSortDescending.collectAsState()
    val artistsSortDescending by libraryViewModel.artistsSortDescending.collectAsState()
    val playlistsSortDescending by libraryViewModel.playlistsSortDescending.collectAsState()
    // Playing-track highlight (organisation pass, §13.3 item 2).
    val currentTrack by playerManager.currentTrack.collectAsState()
    val playingNow by playerManager.isPlaying.collectAsState()
    // Auto-playlist visibility (Echo #79–85) + haptics (#101–106).
    val autoVisibility by libraryViewModel.autoPlaylistVisibility.collectAsState()
    val hapticSettings by libraryViewModel.hapticSettings.collectAsState()
    val hapticsEngine = rememberVerieonHaptics(hapticSettings)

    val songs = remember(likedEntries, historyEntries) {
        mergeLibrarySongs(likedEntries, historyEntries)
    }
    val autoPlaylists = remember(historyEntries, downloadedTracks, autoVisibility) {
        filterAutoPlaylists(
            buildAutoPlaylists(historyEntries, downloadedTracks),
            autoVisibility,
        )
    }

    var tab by remember { mutableStateOf(LibraryTab.PLAYLISTS) }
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
    // Organisation pass, §13.3 item 5: FAB (+) sheet + its dialogs.
    var showFabSheet by remember { mutableStateOf(false) }
    var showCreateDialog by remember { mutableStateOf(false) }
    // Organisation pass, §13.3 item 7: pull-to-refresh state. Room
    // flows are live — there is nothing to re-fetch over the network.
    // The pull is a re-sync beat: the spinner shows while the UI
    // settles on the latest Room data.
    var isRefreshing by remember { mutableStateOf(false) }
    val refreshScope = rememberCoroutineScope()

    fun onRefreshSongs() {
        if (isRefreshing) return
        isRefreshing = true
        refreshScope.launch {
            delay(600)
            isRefreshing = false
        }
    }

    // Organisation pass, §13.3 item 6: long-press enters
    // multi-select, with haptic feedback (Echo #104 — gated by the
    // haptics settings, so turning long-press haptics off silences it).
    fun onSongLongPress(videoId: String) {
        hapticsEngine.longPress()
        if (!selecting) {
            selecting = true
            selection = MultiSelect().toggle(videoId)
        } else {
            selection = selection.toggle(videoId)
        }
    }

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
    // Library Artists fix (1 Dec 2026): an artist card must
    // never render "0 songs" — grouping already yields >= 1
    // track per artist, and this filter is the belt to those
    // braces, so a future grouping change can never show a
    // zero-count artist row.
    val artists = remember(songs, artistSort) {
        sortLibraryArtists(groupLibraryArtists(songs), artistSort)
            .filter { it.trackCount > 0 }
    }
    val sortedPlaylists = remember(playlists, playlistSort) {
        sortPlaylists(playlists, playlistSort)
    }
    // Organisation pass: song filter (real filters over the merged
    // list) + sort direction. Each sort has a natural direction
    // (A–Z ascending, everything else newest/most first); the
    // persisted per-tab flag flips it by reversing the list. The
    // domain sort functions are untouched.
    val downloadedIds = remember(downloadedTracks) {
        downloadedTracks.map { it.videoId }.toSet()
    }
    val filteredSongs = remember(sortedSongs, songFilter, downloadedIds) {
        when (songFilter) {
            LibrarySongFilter.ALL -> sortedSongs
            LibrarySongFilter.LIKED -> sortedSongs.filter { it.likedAt != null }
            LibrarySongFilter.PLAYED -> sortedSongs.filter { it.playedAt != null }
            LibrarySongFilter.DOWNLOADED -> sortedSongs.filter { it.track.videoId in downloadedIds }
        }
    }
    val displayedSongs = remember(filteredSongs, songSort, songsSortDescending) {
        applySortDirection(
            filteredSongs,
            songsSortDescending,
            songSort.naturalDescending,
        )
    }
    val displayedAlbums = remember(albums, albumSort, albumsSortDescending) {
        applySortDirection(albums, albumsSortDescending, albumSort.naturalDescending)
    }
    val displayedArtists = remember(artists, artistSort, artistsSortDescending) {
        applySortDirection(artists, artistsSortDescending, artistSort.naturalDescending)
    }
    val displayedPlaylists = remember(sortedPlaylists, playlistSort, playlistsSortDescending) {
        applySortDirection(
            sortedPlaylists,
            playlistsSortDescending,
            playlistSort.naturalDescending,
        )
    }
    val gridColumns = if (gridSize == LibraryGridSize.BIG) 2 else 3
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
    // Library rebuild (30 Nov 2026): the bottom chrome is two
    // floating pills again (mini-player ~48 dp + nav ~64 dp + 4 dp
    // gap + 12 dp margin = 128 dp playing, 88 dp not playing), and
    // the FAB (56 dp) floats 16 dp above the chrome. Every list
    // gets bottom padding = chrome + 16 + FAB, so the last row
    // scrolls fully clear of the FAB, the mini-player and the nav.
    // Polish build (30 Nov 2026): the FAB used to sit mid-screen
    // and cover the "Most songs" sort chip — the old
    // fabBottomPadding (104 / 168 dp) counted the whole chrome
    // height, but this Box already ends at the top of the chrome:
    // the NavHost pads its bottom by the chrome height (152→138
    // dp playing, 88 dp not), so the FAB only needs 16 dp above
    // the Box bottom to float 16 dp above the chrome, Echo-style.
    val listBottomPadding = if (currentTrack != null) 210.dp else 172.dp
    val fabBottomPadding = 16.dp
    Box(modifier = modifier.fillMaxSize()) {
        // The shared skin wash (ui/common/SkinWash.kt) — Aurora its
        // living background, every other skin exactly one top wash
        // in its accent, full height, never flat black.
        SkinWashBackground()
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
                // Echo order: Playlists first (the overview
                // landing page), then Songs / Albums / Artists.
                LibraryTabCell(
                    name = "Playlists",
                    // Organisation pass (fix L2): the tab shows user
                    // playlists AND auto-playlists, so the count is
                    // both — not user playlists alone.
                    count = playlists.size + autoPlaylists.size,
                    selected = tab == LibraryTab.PLAYLISTS,
                    accent = tabAccent,
                    onClick = { switchTab(LibraryTab.PLAYLISTS) },
                    modifier = Modifier.weight(1f),
                )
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
        } else if (tab == LibraryTab.PLAYLISTS) {
            // Playlists tab: the sort header + Select live inside
            // the overview content (EchoSortHeader in
            // PlaylistsTabContent) — nothing stays up here.
        } else {
            // Songs: filter chips above the sort header (§13.3
            // item 2) — real filters over the merged list.
            if (tab == LibraryTab.SONGS) {
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    item {
                        SortChip(
                            label = "All",
                            selected = songFilter == LibrarySongFilter.ALL,
                            onClick = { libraryViewModel.setSongFilter(LibrarySongFilter.ALL) },
                        )
                    }
                    item {
                        SortChip(
                            label = "Liked",
                            selected = songFilter == LibrarySongFilter.LIKED,
                            onClick = { libraryViewModel.setSongFilter(LibrarySongFilter.LIKED) },
                        )
                    }
                    item {
                        SortChip(
                            label = "Played",
                            selected = songFilter == LibrarySongFilter.PLAYED,
                            onClick = { libraryViewModel.setSongFilter(LibrarySongFilter.PLAYED) },
                        )
                    }
                    item {
                        SortChip(
                            label = "Downloaded",
                            selected = songFilter == LibrarySongFilter.DOWNLOADED,
                            onClick = { libraryViewModel.setSongFilter(LibrarySongFilter.DOWNLOADED) },
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
            }
            // Echo sort header (Library rebuild, 30 Nov 2026,
            // defect 1): ONE horizontally scrollable row with the
            // sort chips + a separate direction arrow — the old
            // single row packed chips + arrow + grid toggle +
            // "Big grid" + Select (~226 dp fixed) into ~320 dp and
            // clipped at phone width. The grid toggle, grid size
            // and Select now live on a second row that always fits.
            EchoSortHeader(
                descending = when (tab) {
                    LibraryTab.SONGS -> songsSortDescending
                    LibraryTab.ALBUMS -> albumsSortDescending
                    LibraryTab.ARTISTS -> artistsSortDescending
                    LibraryTab.PLAYLISTS -> playlistsSortDescending
                },
                onToggleDirection = {
                    when (tab) {
                        LibraryTab.SONGS ->
                            libraryViewModel.setSongsSortDescending(!songsSortDescending)
                        LibraryTab.ALBUMS ->
                            libraryViewModel.setAlbumsSortDescending(!albumsSortDescending)
                        LibraryTab.ARTISTS ->
                            libraryViewModel.setArtistsSortDescending(!artistsSortDescending)
                        LibraryTab.PLAYLISTS ->
                            libraryViewModel.setPlaylistsSortDescending(!playlistsSortDescending)
                    }
                },
                viewMode = viewMode,
                onToggleViewMode = {
                    viewMode = if (viewMode == LibraryViewMode.LIST) {
                        LibraryViewMode.GRID
                    } else {
                        LibraryViewMode.LIST
                    }
                },
                gridSize = gridSize,
                onToggleGridSize = {
                    libraryViewModel.setGridSize(
                        if (gridSize == LibraryGridSize.BIG) {
                            LibraryGridSize.SMALL
                        } else {
                            LibraryGridSize.BIG
                        },
                    )
                },
                selecting = selecting,
                onToggleSelecting = {
                    selecting = !selecting
                    selection = MultiSelect()
                },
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
                    LibraryTab.PLAYLISTS -> Unit
                }
            }
            // "N songs" count in secondary colour (§13.3 item 2/3).
            Text(
                text = when (tab) {
                    LibraryTab.SONGS -> plural(displayedSongs.size, "song")
                    LibraryTab.ALBUMS -> plural(displayedAlbums.size, "album")
                    LibraryTab.ARTISTS -> plural(displayedArtists.size, "artist")
                    LibraryTab.PLAYLISTS -> ""
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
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
                    subtitle = "${cleanArtistName(album.artist)} • " +
                        plural(album.trackCount, "song"),
                    emptyTitle = "No songs in this album yet",
                    emptyMessage = "Songs from this album will appear here " +
                        "once you like or play them.",
                    playerManager = playerManager,
                    bottomPadding = listBottomPadding,
                    currentTrackId = currentTrack?.videoId,
                    isPlaying = playingNow,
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
                    emptyTitle = "No songs by this artist yet",
                    emptyMessage = "Songs by this artist will appear here " +
                        "once you like or play them.",
                    playerManager = playerManager,
                    bottomPadding = listBottomPadding,
                    currentTrackId = currentTrack?.videoId,
                    isPlaying = playingNow,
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
                        emptyTitle = "Nothing here yet",
                        emptyMessage = auto.reason,
                        playerManager = playerManager,
                        currentTrackId = currentTrack?.videoId,
                        isPlaying = playingNow,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            tab == LibraryTab.SONGS -> {
                if (songs.isEmpty()) {
                    LibraryEmptyState(onGoToSearch = onGoToSearch)
                } else if (displayedSongs.isEmpty()) {
                    // The filter matched nothing — honest empty state,
                    // not a void. (Only reachable with a filter on:
                    // e.g. Downloaded with no downloads yet.)
                    EmptyState(
                        title = "Nothing here yet",
                        message = when (songFilter) {
                            LibrarySongFilter.LIKED ->
                                "No liked songs yet — tap the heart on any song."
                            LibrarySongFilter.PLAYED ->
                                "No played songs yet — play something first."
                            LibrarySongFilter.DOWNLOADED ->
                                "No downloads yet — download a song to keep it offline."
                            LibrarySongFilter.ALL -> "Your library is empty."
                        },
                        actionLabel = "Find a song",
                        onAction = onGoToSearch,
                        modifier = Modifier.weight(1f),
                    )
                } else if (viewMode == LibraryViewMode.LIST) {
                    PullToRefreshBox(
                        isRefreshing = isRefreshing,
                        onRefresh = { onRefreshSongs() },
                        modifier = Modifier.weight(1f),
                    ) {
                        LazyColumn(
                            contentPadding = PaddingValues(bottom = listBottomPadding),
                        ) {
                            items(displayedSongs, key = { it.track.videoId }) { song ->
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
                                isActive = song.track.videoId == currentTrack?.videoId,
                                isPlaying = song.track.videoId == currentTrack?.videoId &&
                                    playingNow,
                                onLongClick = { onSongLongPress(song.track.videoId) },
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
                            // Footer card (§13.3 item 2 / V1): a short
                            // list never ends in a black void.
                            item {
                                Spacer(modifier = Modifier.height(16.dp))
                                LibraryFooterCard(onGoToSearch = onGoToSearch)
                            }
                        }
                    }
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(gridColumns),
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        contentPadding = PaddingValues(
                            top = 4.dp,
                            bottom = listBottomPadding,
                        ),
                    ) {
                        items(displayedSongs, key = { it.track.videoId }) { song ->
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
                                onLongClick = { onSongLongPress(song.track.videoId) },
                            )
                        }
                        item(span = { GridItemSpan(gridColumns) }) {
                            Spacer(modifier = Modifier.height(4.dp))
                            LibraryFooterCard(onGoToSearch = onGoToSearch)
                        }
                    }
                }
            }
            tab == LibraryTab.ALBUMS -> {
                if (albums.isEmpty()) {
                    LibraryEmptyState(onGoToSearch = onGoToSearch)
                } else if (viewMode == LibraryViewMode.LIST) {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(bottom = listBottomPadding),
                    ) {
                        items(displayedAlbums, key = { it.name }) { album ->
                            LibraryGroupRow(
                                title = album.name,
                                subtitle = "${cleanArtistName(album.artist)} • " +
                                    plural(album.trackCount, "song"),
                                artworkUrl = album.thumbnailUrl,
                                onClick = { selectedAlbum = album },
                            )
                            Divider()
                        }
                        item {
                            Spacer(modifier = Modifier.height(16.dp))
                            LibraryFooterCard(onGoToSearch = onGoToSearch)
                        }
                    }
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(gridColumns),
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        contentPadding = PaddingValues(
                            top = 4.dp,
                            bottom = listBottomPadding,
                        ),
                    ) {
                        items(displayedAlbums, key = { it.name }) { album ->
                            LibraryGroupCard(
                                title = album.name,
                                subtitle = plural(album.trackCount, "song"),
                                artworkUrl = album.thumbnailUrl,
                                onClick = { selectedAlbum = album },
                            )
                        }
                        item(span = { GridItemSpan(gridColumns) }) {
                            Spacer(modifier = Modifier.height(4.dp))
                            LibraryFooterCard(onGoToSearch = onGoToSearch)
                        }
                    }
                }
            }
            tab == LibraryTab.ARTISTS -> {
                if (artists.isEmpty()) {
                    LibraryEmptyState(onGoToSearch = onGoToSearch)
                } else if (viewMode == LibraryViewMode.LIST) {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(bottom = listBottomPadding),
                    ) {
                        items(displayedArtists, key = { it.name }) { artist ->
                            LibraryGroupRow(
                                title = artist.name,
                                subtitle = plural(artist.trackCount, "song"),
                                artworkUrl = artist.thumbnailUrl,
                                onClick = { selectedArtist = artist },
                            )
                            Divider()
                        }
                        item {
                            Spacer(modifier = Modifier.height(16.dp))
                            LibraryFooterCard(onGoToSearch = onGoToSearch)
                        }
                    }
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(gridColumns),
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        contentPadding = PaddingValues(
                            top = 4.dp,
                            bottom = listBottomPadding,
                        ),
                    ) {
                        items(displayedArtists, key = { it.name }) { artist ->
                            LibraryGroupCard(
                                title = artist.name,
                                subtitle = plural(artist.trackCount, "song"),
                                artworkUrl = artist.thumbnailUrl,
                                onClick = { selectedArtist = artist },
                            )
                        }
                        item(span = { GridItemSpan(gridColumns) }) {
                            Spacer(modifier = Modifier.height(4.dp))
                            LibraryFooterCard(onGoToSearch = onGoToSearch)
                        }
                    }
                }
            }
            else -> {
                // Playlists tab → Echo Mix overview (§13.3 item 1):
                // auto-playlist pills, then "Your playlists" with its
                // own sort header, then the Liked / Downloads /
                // History rows.
                PlaylistsTabContent(
                    autoPlaylists = autoPlaylists,
                    autoVisibility = autoVisibility,
                    hapticsEngine = hapticsEngine,
                    playlists = displayedPlaylists,
                    artists = displayedArtists,
                    songsCount = songs.size,
                    albumsCount = albums.size,
                    likedCount = songs.count { it.likedAt != null },
                    downloadedCount = downloadedTracks.size,
                    selecting = selecting,
                    selection = selection,
                    onSelectionToggle = { id -> selection = selection.toggle(id) },
                    onAutoClick = { selectedAuto = it },
                    onPlaylistClick = onPlaylistClick,
                    onDownloadsClick = onDownloadsClick,
                    onHistoryClick = onHistoryClick,
                    onArtistClick = { selectedArtist = it },
                    onSeeAllArtists = { switchTab(LibraryTab.ARTISTS) },
                    onSpotifyClick = onImportPlaylistClick,
                    playlistSort = playlistSort,
                    onPlaylistSortChange = { playlistSort = it },
                    playlistsDescending = playlistsSortDescending,
                    onTogglePlaylistsDirection = {
                        libraryViewModel.setPlaylistsSortDescending(!playlistsSortDescending)
                    },
                    onToggleSelecting = {
                        selecting = !selecting
                        selection = MultiSelect()
                    },
                    accent = tabAccent,
                    // Per-skin card shape (Library rebuild): the
                    // quick-card corners follow the active skin's
                    // row radius — Orbit/Vinyl round, Neon sharp,
                    // Clean Light 4 dp, Frost 16 dp, Deck 12 dp.
                    cardShape = RoundedCornerShape(libraryRowArtRadius()),
                    bottomPadding = listBottomPadding,
                    libraryViewModel = libraryViewModel,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        }
        // FAB (+) bottom-end (§13.3 item 5) — 16 dp above the
        // bottom chrome (mini-player + nav pill), so it never
        // overlaps content or the chrome.
        LibraryFab(
            onClick = { showFabSheet = true },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 16.dp, bottom = fabBottomPadding),
        )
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

    // FAB sheet + dialogs (§13.3 item 5).
    if (showFabSheet) {
        LibraryFabSheet(
            onDismiss = { showFabSheet = false },
            onCreatePlaylist = {
                showFabSheet = false
                showCreateDialog = true
            },
            onImportPlaylist = {
                showFabSheet = false
                onImportPlaylistClick()
            },
        )
    }

    if (showCreateDialog) {
        CreatePlaylistDialog(
            onDismiss = { showCreateDialog = false },
            onCreate = { name ->
                showCreateDialog = false
                libraryViewModel.createPlaylist(name)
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

/**
 * Echo's sort header (Library rebuild, 30 Nov 2026 — defect 1).
 * Row 1: the sort chips in a horizontally scrollable row
 * (`weight(1f)`) + ONE separate direction arrow button (fixed
 * 48 dp). Row 2: the list/grid toggle, the grid size (only while
 * gridded) and Select — never in the same row as the chips. Both
 * rows always fit at any phone width; the chips scroll instead of
 * clipping. `showViewControls` is false for the Playlists section,
 * which has no list/grid toggle (its grid is always a grid).
 */
@Composable
private fun EchoSortHeader(
    descending: Boolean,
    onToggleDirection: () -> Unit,
    selecting: Boolean,
    onToggleSelecting: () -> Unit,
    viewMode: LibraryViewMode = LibraryViewMode.LIST,
    onToggleViewMode: () -> Unit = {},
    gridSize: LibraryGridSize = LibraryGridSize.BIG,
    onToggleGridSize: () -> Unit = {},
    showViewControls: Boolean = true,
    chips: LazyListScope.() -> Unit,
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LazyRow(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                chips()
            }
            IconButton(onClick = onToggleDirection) {
                Icon(
                    imageVector = if (descending) {
                        Icons.Filled.ArrowDownward
                    } else {
                        Icons.Filled.ArrowUpward
                    },
                    contentDescription = if (descending) {
                        "Sort descending — tap for ascending"
                    } else {
                        "Sort ascending — tap for descending"
                    },
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (showViewControls) {
                IconButton(onClick = onToggleViewMode) {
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
                if (viewMode == LibraryViewMode.GRID) {
                    TextButton(onClick = onToggleGridSize) {
                        Text(
                            if (gridSize == LibraryGridSize.BIG) {
                                "Big grid"
                            } else {
                                "Small grid"
                            },
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.weight(1f))
            TextButton(onClick = onToggleSelecting) {
                Text(if (selecting) "Done" else "Select")
            }
        }
    }
}

/**
 * Echo's source toggle (Library rebuild, 30 Nov 2026): a segmented
 * pill — "In App Library" active in teal, "Spotify" beside it.
 * The Spotify side is never a dead button: it opens the playlist
 * import screen, which explains honestly that Spotify links cannot
 * be imported directly and takes a YouTube Music playlist link.
 */
@Composable
private fun EchoSourceToggle(
    onSpotifyClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(MaterialTheme.colorScheme.surface),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(24.dp))
                .background(Color(0xFF0D9488))
                .padding(vertical = 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "In App Library",
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                ),
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Box(
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(24.dp))
                .clickable(onClick = onSpotifyClick)
                .padding(vertical = 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "Spotify",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * A 4-art collage tile for a playlist card (Library rebuild,
 * 30 Nov 2026): a 2x2 grid built from the playlist's first four
 * track artworks, like Echo's playlist tiles. Fewer than four
 * artworks leaves the remaining cells as the plain surface (the
 * `Artwork` placeholder); no artworks at all shows a music-note
 * tile. The tile shape follows the active skin's grid radius.
 */
@Composable
private fun PlaylistCollageTile(
    artworkUrls: List<String?>,
    modifier: Modifier = Modifier,
) {
    val radius = libraryGridArtRadius()
    val shape = RoundedCornerShape(radius)
    val urls = artworkUrls.take(4)
    if (urls.isEmpty()) {
        Box(
            modifier = modifier
                .clip(shape)
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Filled.PlaylistAdd,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(32.dp),
            )
        }
        return
    }
    if (urls.size == 1) {
        Artwork(
            url = urls[0],
            cornerRadiusDp = radius,
            modifier = modifier,
        )
        return
    }
    Column(modifier = modifier.clip(shape)) {
        Row(modifier = Modifier.weight(1f)) {
            Artwork(
                url = urls.getOrNull(0),
                cornerRadiusDp = 0.dp,
                modifier = Modifier.weight(1f).fillMaxSize(),
            )
            Artwork(
                url = urls.getOrNull(1),
                cornerRadiusDp = 0.dp,
                modifier = Modifier.weight(1f).fillMaxSize(),
            )
        }
        Row(modifier = Modifier.weight(1f)) {
            Artwork(
                url = urls.getOrNull(2),
                cornerRadiusDp = 0.dp,
                modifier = Modifier.weight(1f).fillMaxSize(),
            )
            Artwork(
                url = urls.getOrNull(3),
                cornerRadiusDp = 0.dp,
                modifier = Modifier.weight(1f).fillMaxSize(),
            )
        }
    }
}

/**
 * One user-playlist card in the Echo 2-column grid: collage tile,
 * name, real song count. In multi-select the card shows a checkbox
 * instead of navigating.
 */
@Composable
private fun PlaylistGridCard(
    playlist: Playlist,
    artworkUrls: List<String?>,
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
            PlaylistCollageTile(
                artworkUrls = artworkUrls,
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
            text = playlist.name,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = plural(playlist.trackCount, "song"),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SongGridCard(
    track: Track,
    selected: Boolean,
    selecting: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (onLongClick != null) {
                    Modifier.combinedClickable(
                        onClick = onClick,
                        onLongClick = onLongClick,
                    )
                } else {
                    Modifier.clickable(onClick = onClick)
                },
            ),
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
            text = cleanArtistName(track.artist),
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
    // Library rebuild: the overview Artists section passes a
    // circular radius (200 dp) for Echo's photo cards; the
    // Albums/Artists tab grids keep the skin's grid radius.
    artRadius: androidx.compose.ui.unit.Dp? = null,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
    ) {
        Artwork(
            url = artworkUrl,
            cornerRadiusDp = artRadius ?: libraryGridArtRadius(),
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
    bottomPadding: androidx.compose.ui.unit.Dp = 0.dp,
    modifier: Modifier = Modifier,
    emptyTitle: String = "Nothing here yet",
    emptyMessage: String = "Songs will appear here once you like or play them.",
    currentTrackId: String? = null,
    isPlaying: Boolean = false,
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
        if (tracks.isEmpty()) {
            // Organisation pass (fix L4): an empty detail list gets
            // an honest empty state, never a subtitle over blank space.
            EmptyState(
                title = emptyTitle,
                message = emptyMessage,
            )
        } else {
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
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(bottom = bottomPadding),
            ) {
                items(tracks, key = { it.videoId }) { track ->
                    val isCurrent = track.videoId == currentTrackId
                    SongRow(
                        track = track,
                        onClick = { playerManager.playTrack(track) },
                        trailingContent = { SongOverflowMenu(track = track) },
                        // Stage 3, Orbit: circular art in Library.
                        // Stage 4: Vinyl art is a circle too (the disc).
                        circularArt = LocalSkin.current.key == "orbit" ||
                            LocalSkin.current.key == "vinyl_flow",
                        isActive = isCurrent,
                        isPlaying = isCurrent && isPlaying,
                    )
                    Divider()
                }
            }
        }
    }
}

/**
 * Playlists tab → Echo Mix overview (organisation pass, §13.3
 * item 1): a 2-column grid of auto-playlist pills (Liked,
 * Downloaded, Cached, Top, Bottom), then a "Your playlists"
 * section with its own sort header (sort-type chips + direction
 * arrow), then the user playlists, then the Liked / Downloads /
 * History rows. When there are no user playlists the honest line
 * is "Your playlists will show up here" — never a void. The old
 * bottom-of-list create field is gone: creating lives on the FAB.
 */
@Composable
private fun PlaylistsTabContent(
    autoPlaylists: List<AutoPlaylist>,
    // Auto-playlist visibility (Echo #79–85): hidden shelves
    // never render a pill or a bottom row.
    autoVisibility: com.mozammil.verieon.model.AutoPlaylistVisibility,
    hapticsEngine: com.mozammil.verieon.ui.haptics.VerieonHaptics,
    playlists: List<Playlist>,
    artists: List<LibraryArtist>,
    // Library Artists fix (1 Dec 2026): the overview's honest
    // totals line ("• 49 songs • 12 artists • 8 albums") needs
    // the real merged-library totals, not a tab count.
    songsCount: Int,
    albumsCount: Int,
    likedCount: Int,
    downloadedCount: Int,
    selecting: Boolean,
    selection: MultiSelect,
    onSelectionToggle: (String) -> Unit,
    onAutoClick: (AutoPlaylist) -> Unit,
    onPlaylistClick: (String) -> Unit,
    onDownloadsClick: () -> Unit,
    onHistoryClick: () -> Unit,
    onArtistClick: (LibraryArtist) -> Unit,
    onSeeAllArtists: () -> Unit,
    onSpotifyClick: () -> Unit,
    playlistSort: PlaylistSort,
    onPlaylistSortChange: (PlaylistSort) -> Unit,
    playlistsDescending: Boolean,
    onTogglePlaylistsDirection: () -> Unit,
    onToggleSelecting: () -> Unit,
    accent: Color,
    cardShape: RoundedCornerShape,
    bottomPadding: androidx.compose.ui.unit.Dp,
    libraryViewModel: LibraryViewModel,
    modifier: Modifier = Modifier,
) {
    // Scroll-edge haptics (Echo #105) on the Playlists list.
    val listState = rememberLazyListState()
    ScrollEdgeHapticsEffect(listState, hapticsEngine)
    LazyColumn(
        state = listState,
        modifier = modifier,
        contentPadding = PaddingValues(bottom = bottomPadding),
    ) {
        // Echo source toggle: In App Library (active, teal) vs
        // Spotify (opens the real import screen).
        item {
            EchoSourceToggle(onSpotifyClick = onSpotifyClick)
            // Library Artists fix (1 Dec 2026): the library's
            // honest totals line, Echo-style ("• 49 songs") —
            // real merged-library totals, shown only when the
            // library actually has songs.
            if (songsCount > 0) {
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "• ${plural(songsCount, "song")} • " +
                        "${plural(artists.size, "artist")} • " +
                        plural(albumsCount, "album"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
        item {
            LibraryMixPills(
                likedCount = likedCount,
                downloadedCount = downloadedCount,
                autoPlaylists = autoPlaylists,
                accent = accent,
                cardShape = cardShape,
                visibility = autoVisibility,
                onLikedClick = { onPlaylistClick("liked") },
                onDownloadsClick = onDownloadsClick,
                onAutoClick = onAutoClick,
            )
            Spacer(modifier = Modifier.height(20.dp))
        }

        item {
            // Echo section header with the real count.
            Text(
                text = "Playlists — ${plural(playlists.size, "playlist")}",
                style = MaterialTheme.typography.titleMedium,
            )
            Spacer(modifier = Modifier.height(8.dp))
            EchoSortHeader(
                descending = playlistsDescending,
                onToggleDirection = onTogglePlaylistsDirection,
                selecting = selecting,
                onToggleSelecting = onToggleSelecting,
                showViewControls = false,
            ) {
                item {
                    SortChip(
                        label = "Date added",
                        selected = playlistSort == PlaylistSort.RECENTLY_UPDATED,
                        onClick = {
                            onPlaylistSortChange(PlaylistSort.RECENTLY_UPDATED)
                        },
                    )
                }
                item {
                    SortChip(
                        label = "A–Z",
                        selected = playlistSort == PlaylistSort.NAME_A_Z,
                        onClick = { onPlaylistSortChange(PlaylistSort.NAME_A_Z) },
                    )
                }
                item {
                    SortChip(
                        label = "Most songs",
                        selected = playlistSort == PlaylistSort.MOST_SONGS,
                        onClick = { onPlaylistSortChange(PlaylistSort.MOST_SONGS) },
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
        }

        if (playlists.isEmpty()) {
            item {
                Text(
                    text = "Your playlists will show up here",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 12.dp),
                )
            }
        } else {
            // Echo 2-column playlist grid: collage tile, name, real
            // song count. The tile's first four artworks come from
            // the playlist's own tracks (Room flow, collected per
            // visible card); an empty playlist shows a note tile.
            items(playlists.chunked(2), key = { it.first().id }) { row ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    for (playlist in row) {
                        val id = "pl_${playlist.id}"
                        val selected = selection.isSelected(id)
                        val tracks by libraryViewModel
                            .playlistTracks(playlist.id)
                            .collectAsState(initial = emptyList())
                        PlaylistGridCard(
                            playlist = playlist,
                            artworkUrls = tracks.take(4)
                                .map { it.thumbnailUrl },
                            selected = selected,
                            selecting = selecting,
                            onClick = {
                                if (selecting) onSelectionToggle(id)
                                else onPlaylistClick(playlist.id.toString())
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (row.size == 1) Spacer(modifier = Modifier.weight(1f))
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }

        // Echo Artists section on the overview: photo cards with
        // the real song count, first six, See all → Artists tab.
        // Library Artists fix (1 Dec 2026): the header carries
        // the real count, same pattern as "Playlists — N
        // playlists" above, so every scroll section is headed
        // and counted the same way.
        if (artists.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Artists — ${plural(artists.size, "artist")}",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = onSeeAllArtists) {
                        Text("See all")
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
            }
            items(artists.take(6).chunked(2), key = { it.first().name }) { row ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    for (artist in row) {
                        LibraryGroupCard(
                            title = artist.name,
                            subtitle = plural(artist.trackCount, "song"),
                            artworkUrl = artist.thumbnailUrl,
                            artRadius = 200.dp,
                            onClick = { onArtistClick(artist) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (row.size == 1) Spacer(modifier = Modifier.weight(1f))
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }

        // Liked Songs, Downloads and History are real destinations,
        // not selectable rows — selection applies to your playlists.
        // The Liked / Downloads rows follow the same visibility
        // toggles as their pills (Echo #79–80); History has no
        // visibility toggle and always stays.
        item {
            Spacer(modifier = Modifier.height(8.dp))
            if (autoVisibility.showLiked) {
                PlaylistTabRow(
                    title = "Liked Songs",
                    subtitle = "Songs you liked",
                    onClick = { onPlaylistClick("liked") },
                )
                Divider()
            }
            if (autoVisibility.showDownloaded) {
                PlaylistTabRow(
                    title = "Downloads",
                    subtitle = "Songs saved offline",
                    onClick = onDownloadsClick,
                )
                Divider()
            }
            PlaylistTabRow(
                title = "History",
                subtitle = "Songs you played",
                onClick = onHistoryClick,
            )
            Divider()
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

/**
 * Sort direction (organisation pass, §13.3 item 2/3). Each sort has
 * a natural direction: A–Z is ascending, everything else is
 * newest/most first. The persisted per-tab flag flips it — the
 * screen reverses the domain-sorted list when the flag disagrees
 * with the natural direction, so the domain sort functions stay
 * untouched.
 */
private fun <T> applySortDirection(
    list: List<T>,
    descending: Boolean,
    naturalDescending: Boolean,
): List<T> = if (descending == naturalDescending) list else list.reversed()

private val LibrarySongSort.naturalDescending: Boolean
    get() = when (this) {
        LibrarySongSort.RECENTLY_ADDED -> true
        LibrarySongSort.TITLE_A_Z -> false
        LibrarySongSort.MOST_PLAYED -> true
    }

private val LibraryAlbumSort.naturalDescending: Boolean
    get() = when (this) {
        LibraryAlbumSort.TITLE_A_Z -> false
        LibraryAlbumSort.MOST_SONGS -> true
        LibraryAlbumSort.RECENTLY_ADDED -> true
    }

private val LibraryArtistSort.naturalDescending: Boolean
    get() = when (this) {
        LibraryArtistSort.TITLE_A_Z -> false
        LibraryArtistSort.MOST_SONGS -> true
        LibraryArtistSort.RECENTLY_ADDED -> true
    }

private val PlaylistSort.naturalDescending: Boolean
    get() = when (this) {
        PlaylistSort.RECENTLY_UPDATED -> true
        PlaylistSort.NAME_A_Z -> false
        PlaylistSort.MOST_SONGS -> true
    }
