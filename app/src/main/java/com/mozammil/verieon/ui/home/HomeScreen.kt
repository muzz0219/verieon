package com.mozammil.verieon.ui.home

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Icon
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.mozammil.verieon.data.innertube.ArtworkUrls
import com.mozammil.verieon.model.HomeShortcut
import com.mozammil.verieon.model.MoodCategory
import com.mozammil.verieon.model.Shelf
import com.mozammil.verieon.model.ShelfItem
import com.mozammil.verieon.model.ShortcutKind
import com.mozammil.verieon.ui.ambient.AmbientPalette
import com.mozammil.verieon.ui.ambient.LocalAmbientStore
import com.mozammil.verieon.ui.ambient.ambientCrossfadeMs
import com.mozammil.verieon.ui.ambient.blendArgb
import com.mozammil.verieon.ui.ambient.deriveAmbientPalette
import com.mozammil.verieon.ui.aurora.AuroraChartsSection
import com.mozammil.verieon.ui.aurora.AuroraForYouRow
import com.mozammil.verieon.ui.common.HeroCarousel
import com.mozammil.verieon.ui.aurora.AuroraHomeHeader
import com.mozammil.verieon.ui.aurora.AuroraQuickPickTile
import com.mozammil.verieon.ui.aurora.AuroraScreenBackground
import com.mozammil.verieon.ui.aurora.AuroraSectionLabel
import com.mozammil.verieon.ui.aurora.AuroraTokens
import com.mozammil.verieon.ui.aurora.auroraForYouCandidates
import com.mozammil.verieon.ui.aurora.auroraHeroCandidates
import com.mozammil.verieon.ui.cassette.CassetteChartsRankedList
import com.mozammil.verieon.ui.cassette.CassetteHeroBlock
import com.mozammil.verieon.ui.cassette.CassetteSectionLabel
import com.mozammil.verieon.ui.cassette.CassetteShelfRow
import com.mozammil.verieon.ui.cassette.CassetteYourTapesStrip
import com.mozammil.verieon.ui.concert.ConcertChartsRankedList
import com.mozammil.verieon.ui.concert.ConcertHeroBlock
import com.mozammil.verieon.ui.concert.ConcertSectionLabel
import com.mozammil.verieon.ui.concert.ConcertShelfRow
import com.mozammil.verieon.ui.concert.ConcertYourStageStrip
import com.mozammil.verieon.ui.cleanlight.CleanLightChartsRankedList
import com.mozammil.verieon.ui.cleanlight.CleanLightHeroBlock
import com.mozammil.verieon.ui.cleanlight.CleanLightPlaylistsStrip
import com.mozammil.verieon.ui.cleanlight.CleanLightSectionLabel
import com.mozammil.verieon.ui.cleanlight.CleanLightShelfRow
import com.mozammil.verieon.ui.cleanlight.CleanLightTokens
import com.mozammil.verieon.ui.frost.FrostChartsRankedList
import com.mozammil.verieon.ui.frost.FrostHeroBlock
import com.mozammil.verieon.ui.frost.FrostPlaylistsStrip
import com.mozammil.verieon.ui.frost.FrostSectionLabel
import com.mozammil.verieon.ui.frost.FrostShelfRow
import com.mozammil.verieon.ui.frost.FrostTokens
import com.mozammil.verieon.ui.deck.DeckChartsRankedList
import com.mozammil.verieon.ui.deck.DeckHeroBlock
import com.mozammil.verieon.ui.deck.DeckSectionLabel
import com.mozammil.verieon.ui.deck.DeckShelfRow
import com.mozammil.verieon.ui.deck.DeckYourDeckStrip
import com.mozammil.verieon.ui.neon.NeonChartsRankedList
import com.mozammil.verieon.ui.neon.NeonGridBackground
import com.mozammil.verieon.ui.neon.NeonHeroBlock
import com.mozammil.verieon.ui.neon.NeonSectionLabel
import com.mozammil.verieon.ui.neon.NeonShelfRow
import com.mozammil.verieon.ui.neon.NeonTokens
import com.mozammil.verieon.ui.orbit.OrbitChartsRankedList
import com.mozammil.verieon.ui.orbit.OrbitHeroBlock
import com.mozammil.verieon.ui.orbit.OrbitSectionLabel
import com.mozammil.verieon.ui.orbit.OrbitShelfRow
import com.mozammil.verieon.ui.spotify.SpotifyHeroBlock
import com.mozammil.verieon.ui.spotify.SpotifyShelfRow
import com.mozammil.verieon.ui.vinyl.VinylChartsRankedList
import com.mozammil.verieon.ui.vinyl.VinylHeroBlock
import com.mozammil.verieon.ui.vinyl.VinylSectionLabel
import com.mozammil.verieon.ui.vinyl.VinylShelfRow
import com.mozammil.verieon.ui.vinyl.VinylYourCratesStrip
import com.mozammil.verieon.ui.ytmusic.YtMusicChartsRankedList
import com.mozammil.verieon.ui.ytmusic.YtMusicHeroBlock
import com.mozammil.verieon.ui.ytmusic.YtMusicHomeContent
import com.mozammil.verieon.ui.ytmusic.YtMusicSectionLabel
import com.mozammil.verieon.ui.ytmusic.YtMusicShelfRow
import com.mozammil.verieon.ui.common.Artwork
import com.mozammil.verieon.ui.common.EmptyState
import com.mozammil.verieon.ui.common.SectionHeader
import com.mozammil.verieon.ui.common.ShelfRow
import com.mozammil.verieon.ui.common.ShelfShimmer
import com.mozammil.verieon.ui.common.SongOverflowMenu
import com.mozammil.verieon.ui.player.reduceMotionRequested
import com.mozammil.verieon.ui.player.rememberArtworkColor
import com.mozammil.verieon.ui.skin.LocalSkin
import com.mozammil.verieon.ui.theme.DesignTokens
import kotlinx.coroutines.flow.MutableStateFlow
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
 * inside a LazyColumn `item {}` block. `onSongClick` receives the
 * enclosing shelf too, so a tap can queue the whole shelf (see
 * `playFromList` in [HomeScreen]) instead of a single track.
 */
@Composable
private fun ShelfRowsBlock(
    shelves: List<Shelf>,
    maxShelves: Int = Int.MAX_VALUE,
    aurora: Boolean = false,
    orbit: Boolean = false,
    deck: Boolean = false,
    vinyl: Boolean = false,
    cassette: Boolean = false,
    concert: Boolean = false,
    neon: Boolean = false,
    ytMusic: Boolean = false,
    cleanLight: Boolean = false,
    frost: Boolean = false,
    spotify: Boolean = false,
    deckDismissedToday: Set<String> = emptySet(),
    onDeckDismiss: (ShelfItem) -> Unit = {},
    onSongClick: (Shelf, ShelfItem) -> Unit,
    onBrowseClick: (ShelfItem) -> Unit,
) {
    // H1: empty shelves never render (no orphaned heading above a
    // blank row). H2: the section gap goes only BETWEEN shelves,
    // never after the last one.
    val visibleShelves = shelves.take(maxShelves)
        .filter { it.items.isNotEmpty() }
    Column {
        visibleShelves.forEachIndexed { index, shelf ->
            when {
                orbit -> OrbitShelfRow(
                    shelf = shelf,
                    onSongClick = { item -> onSongClick(shelf, item) },
                    onBrowseClick = onBrowseClick,
                )
                concert -> ConcertShelfRow(
                    shelf = shelf,
                    onSongClick = { item -> onSongClick(shelf, item) },
                    onBrowseClick = onBrowseClick,
                )
                neon -> NeonShelfRow(
                    shelf = shelf,
                    onSongClick = { item -> onSongClick(shelf, item) },
                    onBrowseClick = onBrowseClick,
                )
                ytMusic -> YtMusicShelfRow(
                    shelf = shelf,
                    onSongClick = { item -> onSongClick(shelf, item) },
                    onBrowseClick = onBrowseClick,
                )
                deck -> DeckShelfRow(
                    shelf = shelf,
                    dismissedToday = deckDismissedToday,
                    onSongClick = { item -> onSongClick(shelf, item) },
                    onBrowseClick = onBrowseClick,
                    onDismissCard = onDeckDismiss,
                )
                vinyl -> VinylShelfRow(
                    shelf = shelf,
                    onSongClick = { item -> onSongClick(shelf, item) },
                    onBrowseClick = onBrowseClick,
                )
                cassette -> CassetteShelfRow(
                    shelf = shelf,
                    onSongClick = { item -> onSongClick(shelf, item) },
                    onBrowseClick = onBrowseClick,
                )
                cleanLight -> CleanLightShelfRow(
                    shelf = shelf,
                    onSongClick = { item -> onSongClick(shelf, item) },
                    onBrowseClick = onBrowseClick,
                )
                frost -> FrostShelfRow(
                    shelf = shelf,
                    onSongClick = { item -> onSongClick(shelf, item) },
                    onBrowseClick = onBrowseClick,
                )
                spotify -> SpotifyShelfRow(
                    shelf = shelf,
                    onSongClick = { item -> onSongClick(shelf, item) },
                    onBrowseClick = onBrowseClick,
                )
                else -> ShelfRow(
                    shelf = shelf,
                    aurora = aurora,
                    onSongClick = { item -> onSongClick(shelf, item) },
                    onBrowseClick = onBrowseClick,
                )
            }
            // Design token (Stage 1, fix #5): 24 dp between sections —
            // between shelves only, not after the last one (H2).
            if (index < visibleShelves.lastIndex) {
                Spacer(modifier = Modifier.height(DesignTokens.SectionGap))
            }
        }
    }
}

/**
 * One hero quick-pick card: 48dp artwork + title/artist, tap to play.
 * Real history/liked data only — never rendered without a track.
 */
@Composable
private fun QuickPickCard(
    item: ShelfItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(onClick = onClick)
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Hi-res via Artwork (videoId lets a missing thumb fall back
        // to the video's maxres image).
        Artwork(
            url = item.thumbnailUrl,
            videoId = item.videoId,
            modifier = Modifier.size(48.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                item.title,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (item.subtitle.isNotBlank()) {
                Text(
                    item.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        // Queue feature: the overflow menu on a quick-pick card
        // (Add to queue / Play next). Song items only — a card
        // without a videoId is not a playable song.
        item.toTrack()?.let { track ->
            SongOverflowMenu(track = track)
        }
    }
}

/**
 * Home (ARCHITECTURE.md §5): hero + real shelves from YouTube Music.
 * Tap a song → it plays AND its whole row/shelf becomes the queue
 * (tapped song first, the rest follow in order); tap an
 * artist/album/playlist card → its detail page.
 * When browse fails or returns empty, the hero + quick picks stay as
 * the fallback — Home never shows a bare error.
 *
 * Hero: time-of-day greeting + quick picks (most recent history,
 * topped up with liked tracks — real on-device data, never
 * invented). A fresh install with nothing at all shows one empty
 * state instead of instruction lines.
 *
 * Slice 2.6 sections, in order: shortcuts (only when the user has
 * at least one), "For you" (rules-based, on-device history/likes —
 * labelled as rules, never AI), charts (labelled with the country
 * the server actually served), new releases, India shelves (the
 * server's "Bollywood & Indian" page), moods & genres chips, then
 * the Home shelves. Every discovery section appears only when its
 * data loaded; a failed section is simply absent, never an error.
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
    // Separate listening sections (21 Dec 2026, boss order): each
    // opens its own screen from the Home cards below.
    onAudiobooksClick: () -> Unit = {},
    onPodcastsClick: () -> Unit = {},
    onRadioClick: () -> Unit = {},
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
    val quickPicks by viewModel.quickPicks.collectAsState()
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

    /**
     * Queue fix: a song tap queues its WHOLE enclosing list (shelf,
     * row or hero quick picks) and plays the tapped song first — the
     * rest follow in order. playTrack() built a 1-item queue, so
     * nothing ever played next. The index is found by videoId, so
     * non-song cards in the same row never shift it.
     */
    fun playFromList(items: List<ShelfItem>, item: ShelfItem) {
        val tracks = items.mapNotNull { it.toTrack() }
        val index = tracks.indexOfFirst { it.videoId == item.videoId }
            .coerceAtLeast(0)
        viewModel.playQueue(tracks, index)
        onTrackClick()
    }

    // Redesign Stage 1 — ambient system (fix for "Home background
    // too dark"): the background is a live gradient from the current
    // track's artwork palette, published by NowPlayingScreen into
    // AmbientPaletteStore. The glow crossfades over 600 ms on track
    // change (0 ms when reduced motion is requested); when Ambient
    // Mode is off, or there is no track yet, the palette is plain
    // dark and the background is flat — the fix makes Home visibly
    // alive while a song plays, never a second flat-dark screen.
    val ambientStore = LocalAmbientStore.current
    val fallbackPaletteFlow = remember { MutableStateFlow(AmbientPalette.FALLBACK) }
    val ambientPalette by (ambientStore?.palette ?: fallbackPaletteFlow)
        .collectAsState()
    val reduceMotion = reduceMotionRequested(LocalContext.current)
    val skin = LocalSkin.current
    val isAurora = skin.key == "aurora"
    val isOrbit = skin.key == "orbit"
    val isDeck = skin.key == "deck"
    val isVinyl = skin.key == "vinyl_flow"
    val isCassette = skin.key == "retro_cassette"
    val isConcert = skin.key == "concert_stage"
    val isNeon = skin.key == "neon_grid"
    val isYtMusic = skin.key == "youtube_music"
    val isCleanLight = skin.key == "clean_light"
    val isFrost = skin.key == "frost"
    val isSpotify = skin.key == "spotify_minimal"
    // Redesign Stage 3, Orbit: the ambient is a violet glow tinted
    // by the artwork palette (not the skin's gold accent).
    // Stage 4, Concert: the same, tinted with stage red.
    val glowTarget = if (skin.key == "orbit" && ambientPalette != AmbientPalette.FALLBACK) {
        Color(blendArgb(ambientPalette.glowArgb, 0xFF7C4DFF, 0.5f))
    } else if (skin.key == "concert_stage" && ambientPalette != AmbientPalette.FALLBACK) {
        Color(blendArgb(ambientPalette.glowArgb, 0xFFFF5252, 0.35f))
    } else {
        Color(ambientPalette.glowArgb)
    }
    val glowAnimated by animateColorAsState(
        targetValue = glowTarget,
        animationSpec = tween(durationMillis = ambientCrossfadeMs(reduceMotion)),
        label = "homeAmbientGlow",
    )
    val homeBackground = MaterialTheme.colorScheme.background

    // Redesign Stage 2, Aurora: the skin is the light. The hero
    // card's artwork drives the background while nothing is playing
    // (swiping the hero crossfades the whole aurora with it); once a
    // track plays, the playing track's palette takes over.
    // Redesign Stage 3, Deck: cards flicked down are hidden from
    // every deck shelf for the day (never deleted).
    var deckDismissedToday by remember {
        mutableStateOf<Set<String>>(emptySet())
    }
    val heroCandidates = remember(forYouShelves, chartsShelves, quickPicks, shelves) {
        auroraHeroCandidates(forYouShelves, chartsShelves, quickPicks, shelves)
    }
    // Hero carousel (Dec 2026): the background aurora follows the
    // centred carousel card, not just the first candidate.
    var heroIndex by remember { mutableIntStateOf(0) }
    val heroArtUrl = heroCandidates.getOrNull(heroIndex)?.let {
        ArtworkUrls.heroArtworkUrl(it.thumbnailUrl, it.videoId)
    }
    // Stage 2b, item 2: the mockup's FOR YOU row is exactly three
    // fixed frosted cards — the flattened first three real items
    // across the For-you shelves, in shelf order.
    val forYouCandidates = remember(forYouShelves) {
        auroraForYouCandidates(forYouShelves)
    }
    val heroArtColor = rememberArtworkColor(
        url = heroArtUrl,
        default = Color(skin.accentArgb),
    )
    val homePalette = remember(ambientPalette, heroArtColor, skin) {
        if (ambientPalette == AmbientPalette.FALLBACK) {
            deriveAmbientPalette(
                heroArtColor.toArgb().toLong() and 0xFFFFFFFFL,
                skin.accentArgb,
            )
        } else {
            ambientPalette
        }
    }

    // YouTube Music skin: dedicated same-to-same home (boss
    // screenshots) over the same real data; other skins below
    // are untouched. Ambient tint follows the artwork colour.
    if (isYtMusic) {
        YtMusicHomeContent(
            quickPicks = quickPicks,
            forYouShelves = forYouShelves,
            chartsShelves = chartsShelves,
            newReleasesShelves = newReleasesShelves,
            indiaShelves = indiaShelves,
            shelves = shelves,
            categories = moods.moods + moods.genres,
            isLoading = isLoading,
            // Boss order: default background RED (like YT Music home),
            // song artwork colour takes over when a song is loaded.
            ambientColor = if (ambientPalette != AmbientPalette.FALLBACK) glowAnimated else Color(0xFFC62828),
            onSongClick = { items, item -> playFromList(items, item) },
            onBrowseClick = ::onBrowseClick,
            onMoodChip = { chip ->
                val category = (moods.moods + moods.genres).firstOrNull {
                    it.name.contains(chip, ignoreCase = true) ||
                        chip.contains(it.name, ignoreCase = true)
                }
                if (category != null) {
                    onBrowsePageClick(category.browseId, category.params, category.name)
                } else {
                    onNavigateToSearch(if (chip == "Podcasts") "podcasts" else "$chip music")
                }
            },
            onCategoryClick = { category ->
                onBrowsePageClick(category.browseId, category.params, category.name)
            },
            onChartsClick = { onBrowsePageClick("FEmusic_charts", null, "Charts") },
            onSearchClick = { onNavigateToSearch("") },
            onAudiobooksClick = onAudiobooksClick,
            onPodcastsClick = onPodcastsClick,
            onRadioClick = onRadioClick,
            modifier = modifier,
        )
        return
    }

    Box(modifier = modifier.fillMaxSize()) {
        if (isAurora) {
            AuroraScreenBackground(paletteOverride = homePalette)
        } else {
            // The ambient wash: glow at the top, fading into the theme
            // background by mid-screen. At FALLBACK the glow IS the
            // background, so the gradient is flat dark.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0.0f to glowAnimated.copy(alpha = 0.32f),
                            0.45f to homeBackground,
                            1.0f to homeBackground,
                        ),
                    ),
            )
        }
        if (isNeon) {
            NeonGridBackground()
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 16.dp),
        ) {
        // Listen sections (21 Dec 2026, boss order): Audiobooks,
        // Podcasts and Live Radio are separate Home cards, each
        // opening its own screen — not mixed together, not in
        // Settings. Always visible at the very top of Home, every skin.
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
            ) {
                Text(
                    text = "Listen",
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontWeight = FontWeight.Bold,
                    ),
                )
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    listOf(
                        Triple(Icons.Filled.Headphones, "Audiobooks", onAudiobooksClick),
                        Triple(Icons.Filled.Mic, "Podcasts", onPodcastsClick),
                        Triple(Icons.Filled.Radio, "Live Radio", onRadioClick),
                    ).forEach { (icon, label, onClick) ->
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(20.dp))
                                .background(Brush.verticalGradient(listOf(
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.42f),
                                    Color(0xFF1B1B1B))))
                                .clickable { onClick() }
                                .padding(vertical = 18.dp, horizontal = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Box(Modifier.size(48.dp).clip(RoundedCornerShape(15.dp))
                                .background(MaterialTheme.colorScheme.primary),
                                contentAlignment = Alignment.Center) {
                                Icon(icon, label, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(26.dp))
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(label, color = Color.White,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                maxLines = 1)
                        }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
            }
        }

        // Hero: greeting + quick picks from real on-device history
        // and likes — no dead space at the top. With history the hero
        // is a 2×3 grid of tappable cards; with no history yet it is a
        // search prompt with a real Search button; with nothing at all
        // on the screen (fresh install, browse also empty) it is the
        // single empty state — never instruction lines.
        item {
            val everythingEmpty = quickPicks.isEmpty() &&
                shortcuts.isEmpty() &&
                forYouShelves.isEmpty() &&
                chartsShelves.isEmpty() &&
                newReleasesShelves.isEmpty() &&
                indiaShelves.isEmpty() &&
                moods.moods.isEmpty() &&
                moods.genres.isEmpty() &&
                shelves.isEmpty()
            if (isAurora) {
                // Redesign Stage 2, Aurora: the mockup header — the
                // screen title centred in serif with the Mood Dial
                // still one tap away on the left (the profile avatar
                // is the top bar's gold-ringed circle, top-right) —
                // then the full-bleed hero card (swipe to crossfade
                // to the next recommendation — the background aurora
                // follows it) and quick picks as a 2×2 grid of
                // glass tiles with 96 dp artwork.
                Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp)) {
                    AuroraHomeHeader()
                    Spacer(modifier = Modifier.height(16.dp))
                    if (everythingEmpty && !isLoading) {
                        EmptyState(
                            title = "Nothing here yet",
                            message = "Search for a song, artist or album to " +
                                "start listening — once you play something, " +
                                "your quick picks will show up here.",
                            actionLabel = "Search YouTube Music",
                            onAction = { onNavigateToSearch("") },
                        )
                        TextButton(
                            onClick = onShortcutsClick,
                            modifier = Modifier.align(Alignment.CenterHorizontally),
                        ) { Text("Add shortcuts") }
                    } else if (heroCandidates.isNotEmpty()) {
                        HeroCarousel(
                            heroes = heroCandidates,
                            onPlay = { hero -> playFromList(heroCandidates, hero) },
                            onPageChange = { heroIndex = it },
                        )
                        if (quickPicks.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(24.dp))
                            Text(
                                text = "PICK UP WHERE YOU LEFT OFF",
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    letterSpacing = 2.sp,
                                ),
                                color = AuroraTokens.GoldText,
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            quickPicks.take(4).chunked(2).forEach { rowItems ->
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    rowItems.forEach { pick ->
                                        AuroraQuickPickTile(
                                            item = pick,
                                            onClick = { playFromList(quickPicks, pick) },
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                    repeat(2 - rowItems.size) {
                                        Spacer(modifier = Modifier.weight(1f))
                                    }
                                }
                                Spacer(modifier = Modifier.height(12.dp))
                            }
                        }
                    } else {
                        Text(
                            text = "Search for a song, artist or album to start listening.",
                            style = MaterialTheme.typography.bodyLarge,
                            color = Color.White.copy(alpha = 0.8f),
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Button(onClick = { onNavigateToSearch("") }) {
                            Text("Search YouTube Music")
                        }
                    }
                }
            } else if (isOrbit) {
                // Redesign Stage 3, Orbit: the "Now orbiting" disc
                // hero (last-played track) + quick picks as a
                // 2-column lane of circular-art rows.
                if (everythingEmpty && !isLoading) {
                    Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp)) {
                        Text(
                            text = greeting(),
                            style = MaterialTheme.typography.headlineSmall.copy(
                                fontWeight = FontWeight.Bold,
                            ),
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        EmptyState(
                            title = "Nothing here yet",
                            message = "Search for a song, artist or album to " +
                                "start listening — once you play something, " +
                                "your quick picks will show up here.",
                            actionLabel = "Search YouTube Music",
                            onAction = { onNavigateToSearch("") },
                        )
                        TextButton(
                            onClick = onShortcutsClick,
                            modifier = Modifier.align(Alignment.CenterHorizontally),
                        ) { Text("Add shortcuts") }
                    }
                } else if (heroCandidates.isNotEmpty()) {
                    OrbitHeroBlock(
                        greeting = greeting(),
                        heroes = heroCandidates,
                        quickPicks = quickPicks,
                        onPlayHero = { hero -> playFromList(heroCandidates, hero) },
                        onPickClick = { pick -> playFromList(quickPicks, pick) },
                    )
                } else {
                    Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp)) {
                        Text(
                            text = greeting(),
                            style = MaterialTheme.typography.headlineSmall.copy(
                                fontWeight = FontWeight.Bold,
                            ),
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = "Search for a song, artist or album to start listening.",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Button(onClick = { onNavigateToSearch("") }) {
                            Text("Search YouTube Music")
                        }
                    }
                }
            } else if (isDeck) {
                // Redesign Stage 3, Deck: greeting + "Deal me
                // something" + the 5-card hand.
                if (everythingEmpty && !isLoading) {
                    Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp)) {
                        Text(
                            text = greeting(),
                            style = MaterialTheme.typography.headlineSmall.copy(
                                fontWeight = FontWeight.Bold,
                            ),
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        EmptyState(
                            title = "Nothing here yet",
                            message = "Search for a song, artist or album to " +
                                "start listening — once you play something, " +
                                "your quick picks will show up here.",
                            actionLabel = "Search YouTube Music",
                            onAction = { onNavigateToSearch("") },
                        )
                        TextButton(
                            onClick = onShortcutsClick,
                            modifier = Modifier.align(Alignment.CenterHorizontally),
                        ) { Text("Add shortcuts") }
                    }
                } else {
                    DeckHeroBlock(
                        greeting = greeting(),
                        heroes = heroCandidates,
                        onPlayCard = { card -> playFromList(heroCandidates, card) },
                    )
                }
            } else if (isVinyl) {
                // Redesign Stage 4, Vinyl Flow: the "TURNTABLE"
                // header pill + the big spinning disc hero (last-
                // played track) + quick picks as mini-vinyl rows.
                if (everythingEmpty && !isLoading) {
                    Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp)) {
                        Text(
                            text = greeting(),
                            style = MaterialTheme.typography.headlineSmall.copy(
                                fontWeight = FontWeight.Bold,
                            ),
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        EmptyState(
                            title = "Nothing here yet",
                            message = "Search for a song, artist or album to " +
                                "start listening — once you play something, " +
                                "your quick picks will show up here.",
                            actionLabel = "Search YouTube Music",
                            onAction = { onNavigateToSearch("") },
                        )
                        TextButton(
                            onClick = onShortcutsClick,
                            modifier = Modifier.align(Alignment.CenterHorizontally),
                        ) { Text("Add shortcuts") }
                    }
                } else if (heroCandidates.isNotEmpty()) {
                    VinylHeroBlock(
                        greeting = greeting(),
                        heroes = heroCandidates,
                        quickPicks = quickPicks,
                        onPlayHero = { hero -> playFromList(heroCandidates, hero) },
                        onPickClick = { pick -> playFromList(quickPicks, pick) },
                    )
                } else {
                    Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp)) {
                        Text(
                            text = greeting(),
                            style = MaterialTheme.typography.headlineSmall.copy(
                                fontWeight = FontWeight.Bold,
                            ),
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = "Search for a song, artist or album to start listening.",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Button(onClick = { onNavigateToSearch("") }) {
                            Text("Search YouTube Music")
                        }
                    }
                }
            } else if (isCassette) {
                // Redesign Stage 4, Retro Cassette: the "MIXTAPE
                // PLAYER" header bar + the big cassette hero
                // (last-played track) + quick picks as dashed
                // track-list rows.
                if (everythingEmpty && !isLoading) {
                    Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp)) {
                        Text(
                            text = greeting(),
                            style = MaterialTheme.typography.headlineSmall.copy(
                                fontWeight = FontWeight.Bold,
                            ),
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        EmptyState(
                            title = "Nothing here yet",
                            message = "Search for a song, artist or album to " +
                                "start listening — once you play something, " +
                                "your quick picks will show up here.",
                            actionLabel = "Search YouTube Music",
                            onAction = { onNavigateToSearch("") },
                        )
                        TextButton(
                            onClick = onShortcutsClick,
                            modifier = Modifier.align(Alignment.CenterHorizontally),
                        ) { Text("Add shortcuts") }
                    }
                } else if (heroCandidates.isNotEmpty()) {
                    CassetteHeroBlock(
                        greeting = greeting(),
                        heroes = heroCandidates,
                        quickPicks = quickPicks,
                        onPlayHero = { hero -> playFromList(heroCandidates, hero) },
                        onPickClick = { pick -> playFromList(quickPicks, pick) },
                    )
                } else {
                    Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp)) {
                        Text(
                            text = greeting(),
                            style = MaterialTheme.typography.headlineSmall.copy(
                                fontWeight = FontWeight.Bold,
                            ),
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = "Search for a song, artist or album to start listening.",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Button(onClick = { onNavigateToSearch("") }) {
                            Text("Search YouTube Music")
                        }
                    }
                }
            } else if (isConcert) {
                // Redesign Stage 4, Concert: the "LIVE • CONCERT
                // MODE" badge + greeting + the headliner poster
                // (last-played track) + the front-row quick picks.
                if (everythingEmpty && !isLoading) {
                    Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp)) {
                        Text(
                            text = greeting(),
                            style = MaterialTheme.typography.headlineSmall.copy(
                                fontWeight = FontWeight.Bold,
                            ),
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        EmptyState(
                            title = "Nothing here yet",
                            message = "Search for a song, artist or album to " +
                                "start listening — once you play something, " +
                                "your quick picks will show up here.",
                            actionLabel = "Search YouTube Music",
                            onAction = { onNavigateToSearch("") },
                        )
                        TextButton(
                            onClick = onShortcutsClick,
                            modifier = Modifier.align(Alignment.CenterHorizontally),
                        ) { Text("Add shortcuts") }
                    }
                } else if (heroCandidates.isNotEmpty()) {
                    ConcertHeroBlock(
                        greeting = greeting(),
                        heroes = heroCandidates,
                        quickPicks = quickPicks,
                        onPlayHero = { hero -> playFromList(heroCandidates, hero) },
                        onPickClick = { pick -> playFromList(quickPicks, pick) },
                    )
                } else {
                    Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp)) {
                        Text(
                            text = greeting(),
                            style = MaterialTheme.typography.headlineSmall.copy(
                                fontWeight = FontWeight.Bold,
                            ),
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = "Search for a song, artist or album to start listening.",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Button(onClick = { onNavigateToSearch("") }) {
                            Text("Search YouTube Music")
                        }
                    }
                }
            } else if (isNeon) {
                // Redesign Stage 4, Neon Grid: angular double-framed
                // hero + quick picks as angular rows.
                if (everythingEmpty && !isLoading) {
                    Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp)) {
                        Text(
                            text = greeting().uppercase(),
                            style = MaterialTheme.typography.headlineSmall.copy(
                                fontWeight = FontWeight.Bold,
                            ),
                            color = NeonTokens.Cyan,
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        EmptyState(
                            title = "Nothing here yet",
                            message = "Search for a song, artist or album to " +
                                "start listening — once you play something, " +
                                "your quick picks will show up here.",
                            actionLabel = "Search YouTube Music",
                            onAction = { onNavigateToSearch("") },
                        )
                        TextButton(
                            onClick = onShortcutsClick,
                            modifier = Modifier.align(Alignment.CenterHorizontally),
                        ) { Text("Add shortcuts") }
                    }
                } else if (heroCandidates.isNotEmpty()) {
                    NeonHeroBlock(
                        greeting = greeting(),
                        heroes = heroCandidates,
                        quickPicks = quickPicks,
                        onPlayHero = { hero -> playFromList(heroCandidates, hero) },
                        onPickClick = { pick -> playFromList(quickPicks, pick) },
                    )
                } else {
                    Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp)) {
                        Text(
                            text = greeting().uppercase(),
                            style = MaterialTheme.typography.headlineSmall.copy(
                                fontWeight = FontWeight.Bold,
                            ),
                            color = NeonTokens.Cyan,
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = "Search for a song, artist or album to start listening.",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Button(onClick = { onNavigateToSearch("") }) {
                            Text("Search YouTube Music")
                        }
                    }
                }
            } else if (isYtMusic) {
                // YouTube Music: mood chips + Quick picks rows.
                if (everythingEmpty && !isLoading) {
                    Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp)) {
                        Text(
                            text = greeting(),
                            style = MaterialTheme.typography.headlineSmall.copy(
                                fontWeight = FontWeight.Bold,
                            ),
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        EmptyState(
                            title = "Nothing here yet",
                            message = "Search for a song, artist or album to " +
                                "start listening — once you play something, " +
                                "your quick picks will show up here.",
                            actionLabel = "Search YouTube Music",
                            onAction = { onNavigateToSearch("") },
                        )
                        TextButton(
                            onClick = onShortcutsClick,
                            modifier = Modifier.align(Alignment.CenterHorizontally),
                        ) { Text("Add shortcuts") }
                    }
                } else if (heroCandidates.isNotEmpty()) {
                    YtMusicHeroBlock(
                        greeting = greeting(),
                        heroes = heroCandidates,
                        quickPicks = quickPicks,
                        onPlayHero = { hero -> playFromList(heroCandidates, hero) },
                        onPickClick = { pick -> playFromList(quickPicks, pick) },
                    )
                } else {
                    Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp)) {
                        Text(
                            text = greeting(),
                            style = MaterialTheme.typography.headlineSmall.copy(
                                fontWeight = FontWeight.Bold,
                            ),
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = "Search for a song, artist or album to start listening.",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Button(onClick = { onNavigateToSearch("") }) {
                            Text("Search YouTube Music")
                        }
                    }
                }
            } else if (isCleanLight) {
                // Redesign Stage 4, Clean Light: huge bold greeting
                // + one large square-art hero + clean quick-pick rows.
                if (everythingEmpty && !isLoading) {
                    Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp)) {
                        Text(
                            text = greeting(),
                            style = MaterialTheme.typography.headlineSmall.copy(
                                fontWeight = FontWeight.Bold,
                            ),
                            color = CleanLightTokens.Ink,
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        EmptyState(
                            title = "Nothing here yet",
                            message = "Search for a song, artist or album to " +
                                "start listening — once you play something, " +
                                "your quick picks will show up here.",
                            actionLabel = "Search YouTube Music",
                            onAction = { onNavigateToSearch("") },
                        )
                        TextButton(
                            onClick = onShortcutsClick,
                            modifier = Modifier.align(Alignment.CenterHorizontally),
                        ) { Text("Add shortcuts") }
                    }
                } else {
                    CleanLightHeroBlock(
                        greeting = greeting(),
                        heroes = heroCandidates,
                        quickPicks = quickPicks,
                        onPlayHero = { hero -> playFromList(heroCandidates, hero) },
                        onPickClick = { pick -> playFromList(quickPicks, pick) },
                    )
                }
            } else if (isFrost) {
                // Redesign Stage 4, Frost: letterspaced serif
                // greeting + one large ice-framed hero + frosted rows.
                if (everythingEmpty && !isLoading) {
                    Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp)) {
                        Text(
                            text = greeting(),
                            style = MaterialTheme.typography.headlineSmall.copy(
                                fontWeight = FontWeight.Bold,
                            ),
                            color = FrostTokens.Ink,
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        EmptyState(
                            title = "Nothing here yet",
                            message = "Search for a song, artist or album to " +
                                "start listening — once you play something, " +
                                "your quick picks will show up here.",
                            actionLabel = "Search YouTube Music",
                            onAction = { onNavigateToSearch("") },
                        )
                        TextButton(
                            onClick = onShortcutsClick,
                            modifier = Modifier.align(Alignment.CenterHorizontally),
                        ) { Text("Add shortcuts") }
                    }
                } else {
                    FrostHeroBlock(
                        greeting = greeting(),
                        heroes = heroCandidates,
                        quickPicks = quickPicks,
                        onPlayHero = { hero -> playFromList(heroCandidates, hero) },
                        onPickClick = { pick -> playFromList(quickPicks, pick) },
                    )
                }
            } else if (isSpotify) {
                // Launch (1 Dec 2026): the 11th skin — the ORIGINAL
                // Spotify Home look in our own code (see ui/spotify/):
                // greeting + 2-column quick-access tiles; the
                // shelves below render as Spotify square-card rows.
                SpotifyHeroBlock(
                    greeting = greeting(),
                    quickPicks = quickPicks,
                    onPickClick = { pick -> playFromList(quickPicks, pick) },
                    everythingEmpty = everythingEmpty,
                    isLoading = isLoading,
                    onNavigateToSearch = onNavigateToSearch,
                    onShortcutsClick = onShortcutsClick,
                )
            } else {
            Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp)) {
                Text(
                    text = greeting(),
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontWeight = FontWeight.Bold,
                    ),
                )
                if (heroCandidates.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(16.dp))
                    HeroCarousel(
                        heroes = heroCandidates,
                        onPlay = { hero -> playFromList(heroCandidates, hero) },
                        onPageChange = { heroIndex = it },
                    )
                }
                if (everythingEmpty && !isLoading) {
                    EmptyState(
                        title = "Nothing here yet",
                        message = "Search for a song, artist or album to " +
                            "start listening — once you play something, " +
                            "your quick picks will show up here.",
                        actionLabel = "Search YouTube Music",
                        onAction = { onNavigateToSearch("") },
                    )
                    TextButton(
                        onClick = onShortcutsClick,
                        modifier = Modifier.align(Alignment.CenterHorizontally),
                    ) { Text("Add shortcuts") }
                } else if (quickPicks.isNotEmpty()) {
                    Text(
                        text = "Pick up where you left off",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    quickPicks.chunked(3).forEach { rowItems ->
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            rowItems.forEach { pick ->
                                QuickPickCard(
                                    item = pick,
                                    onClick = { playFromList(quickPicks, pick) },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            repeat(3 - rowItems.size) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                } else {
                    Text(
                        text = "Search for a song, artist or album to start listening.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Button(onClick = { onNavigateToSearch("") }) {
                        Text("Search YouTube Music")
                    }
                }
            }
            }
        }

        // Shortcuts (R-SHORTCUTS): up to 6 custom destinations. Shown
        // only when the user has at least one — an empty list no longer
        // leaves a permanent "Add your playlists…" label on a full
        // home; that guidance appears only in the fresh-install empty
        // state above, with an "Add shortcuts" action.
        if (shortcuts.isNotEmpty()) {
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
                Spacer(modifier = Modifier.height(12.dp))
            }
        }

        // Redesign Stage 3, Deck: "Your deck" — playlists as a
        // stacked-deck visual (only when the user has any).
        if (isDeck) {
            item {
                DeckYourDeckStrip(
                    shortcuts = shortcuts,
                    onPlaylistClick = onPlaylistClick,
                )
            }
        }

        // Redesign Stage 4, Vinyl Flow: "Your crates" — playlists
        // as stacked record sleeves (only when the user has any).
        if (isVinyl) {
            item {
                VinylYourCratesStrip(
                    shortcuts = shortcuts,
                    onPlaylistClick = onPlaylistClick,
                )
            }
        }

        // Redesign Stage 4, Retro Cassette: "Your tapes" —
        // playlists as a stack of mini tapes (only when the user
        // has any).
        if (isCassette) {
            item {
                CassetteYourTapesStrip(
                    shortcuts = shortcuts,
                    onPlaylistClick = onPlaylistClick,
                )
            }
        }

        // Redesign Stage 4, Concert: "Your stage" — playlists as
        // gold-framed stage posters (only when the user has any).
        if (isConcert) {
            item {
                ConcertYourStageStrip(
                    shortcuts = shortcuts,
                    onPlaylistClick = onPlaylistClick,
                )
            }
        }

        // Redesign Stage 4, Clean Light: "Your playlists" — local
        // playlists as clean rows with a pale square tile.
        if (isCleanLight) {
            item {
                CleanLightPlaylistsStrip(
                    shortcuts = shortcuts,
                    onPlaylistClick = onPlaylistClick,
                )
            }
        }

        // Redesign Stage 4, Frost: "Your playlists" — local
        // playlists as frosted glass chips.
        if (isFrost) {
            item {
                FrostPlaylistsStrip(
                    shortcuts = shortcuts,
                    onPlaylistClick = onPlaylistClick,
                )
            }
        }

        // "For you" — deterministic rules over on-device history and
        // likes (NOT AI). Absent on a cold start: no fake picks.
        if (forYouShelves.isNotEmpty()) {
            item {
                if (isAurora) {
                    AuroraSectionLabel(
                        title = "For you",
                        count = forYouShelves.sumOf { it.items.size },
                    )
                    Text(
                        text = "Based on what you played and liked — " +
                            "simple rules on this device, not AI.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.7f),
                        modifier = Modifier.padding(horizontal = 20.dp),
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                } else if (isOrbit) {
                    OrbitSectionLabel(
                        title = "For you",
                        count = forYouShelves.sumOf { it.items.size },
                    )
                    Text(
                        text = "Based on what you played and liked — " +
                            "simple rules on this device, not AI.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.7f),
                        modifier = Modifier.padding(horizontal = 20.dp),
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                } else if (isDeck) {
                    DeckSectionLabel(
                        title = "For you",
                        count = forYouShelves.sumOf { it.items.size },
                    )
                    Text(
                        text = "Based on what you played and liked — " +
                            "simple rules on this device, not AI.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.7f),
                        modifier = Modifier.padding(horizontal = 20.dp),
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                } else if (isVinyl) {
                    VinylSectionLabel(
                        title = "For you",
                        count = forYouShelves.sumOf { it.items.size },
                    )
                    Text(
                        text = "Based on what you played and liked — " +
                            "simple rules on this device, not AI.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.7f),
                        modifier = Modifier.padding(horizontal = 20.dp),
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                } else if (isCassette) {
                    CassetteSectionLabel(
                        title = "For you",
                        count = forYouShelves.sumOf { it.items.size },
                    )
                    Text(
                        text = "Based on what you played and liked — " +
                            "simple rules on this device, not AI.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.7f),
                        modifier = Modifier.padding(horizontal = 20.dp),
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                } else if (isConcert) {
                    ConcertSectionLabel(
                        title = "For you",
                        count = forYouShelves.sumOf { it.items.size },
                    )
                    Text(
                        text = "Based on what you played and liked — " +
                            "simple rules on this device, not AI.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.7f),
                        modifier = Modifier.padding(horizontal = 20.dp),
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                } else if (isCleanLight) {
                    CleanLightSectionLabel(
                        title = "For you",
                        count = forYouShelves.sumOf { it.items.size },
                    )
                    Text(
                        text = "Based on what you played and liked — " +
                            "simple rules on this device, not AI.",
                        style = MaterialTheme.typography.bodySmall,
                        color = CleanLightTokens.Muted,
                        modifier = Modifier.padding(horizontal = 20.dp),
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                } else if (isFrost) {
                    FrostSectionLabel(
                        title = "For you",
                        count = forYouShelves.sumOf { it.items.size },
                    )
                    Text(
                        text = "Based on what you played and liked — " +
                            "simple rules on this device, not AI.",
                        style = MaterialTheme.typography.bodySmall,
                        color = FrostTokens.Muted,
                        modifier = Modifier.padding(horizontal = 20.dp),
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                } else if (isNeon) {
                    NeonSectionLabel(
                        title = "For you",
                        count = forYouShelves.sumOf { it.items.size },
                    )
                    Text(
                        text = "Based on what you played and liked — " +
                            "simple rules on this device, not AI.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.7f),
                        modifier = Modifier.padding(horizontal = 20.dp),
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                } else if (isYtMusic) {
                    YtMusicSectionLabel(
                        title = "For you",
                        count = forYouShelves.sumOf { it.items.size },
                    )
                    Text(
                        text = "Based on what you played and liked — " +
                            "simple rules on this device, not AI.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.7f),
                        modifier = Modifier.padding(horizontal = 20.dp),
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                } else {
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
            }
            item {
                if (isAurora) {
                    // Stage 2b, item 2: the mockup's FOR YOU is three
                    // fixed frosted glass cards (artwork + title +
                    // meta), not a scrolling lane. The rules note
                    // stays — the picks are on-device rules, never AI.
                    AuroraForYouRow(
                        items = forYouCandidates,
                        onPlay = { item -> playFromList(forYouCandidates, item) },
                    )
                    Spacer(modifier = Modifier.height(DesignTokens.SectionGap))
                } else {
                    ShelfRowsBlock(
                        shelves = forYouShelves,
                        aurora = false,
                        orbit = isOrbit,
                        deck = isDeck,
                        vinyl = isVinyl,
                        cassette = isCassette,
                        concert = isConcert,
                        neon = isNeon,
                        ytMusic = isYtMusic,
                        cleanLight = isCleanLight,
                        frost = isFrost,
                        spotify = isSpotify,
                        deckDismissedToday = deckDismissedToday,
                        onDeckDismiss = { item ->
                            deckDismissedToday = deckDismissedToday +
                                (item.videoId ?: item.title)
                        },
                        onSongClick = { shelf, item -> playFromList(shelf.items, item) },
                        onBrowseClick = ::onBrowseClick,
                    )
                }
            }
        }

        // Charts — the country is the one the server actually served.
        if (chartsShelves.isNotEmpty()) {
            item {
                if (isAurora) {
                    AuroraSectionLabel(
                        title = "Charts",
                        count = chartsShelves.sumOf { it.items.size },
                    )
                    if (chartsCountry != null) {
                        Text(
                            text = chartsCountry.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.7f),
                            modifier = Modifier.padding(horizontal = 20.dp),
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                } else if (isOrbit) {
                    OrbitSectionLabel(
                        title = "Charts",
                        count = chartsShelves.sumOf { it.items.size },
                    )
                    if (chartsCountry != null) {
                        Text(
                            text = chartsCountry.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.7f),
                            modifier = Modifier.padding(horizontal = 20.dp),
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                } else if (isDeck) {
                    DeckSectionLabel(
                        title = "Charts",
                        count = chartsShelves.sumOf { it.items.size },
                    )
                    if (chartsCountry != null) {
                        Text(
                            text = chartsCountry.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.7f),
                            modifier = Modifier.padding(horizontal = 20.dp),
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                } else if (isVinyl) {
                    VinylSectionLabel(
                        title = "Charts",
                        count = chartsShelves.sumOf { it.items.size },
                    )
                    if (chartsCountry != null) {
                        Text(
                            text = chartsCountry.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.7f),
                            modifier = Modifier.padding(horizontal = 20.dp),
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                } else if (isCassette) {
                    CassetteSectionLabel(
                        title = "Charts",
                        count = chartsShelves.sumOf { it.items.size },
                    )
                    if (chartsCountry != null) {
                        Text(
                            text = chartsCountry.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.7f),
                            modifier = Modifier.padding(horizontal = 20.dp),
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                } else if (isConcert) {
                    ConcertSectionLabel(
                        title = "Charts",
                        count = chartsShelves.sumOf { it.items.size },
                    )
                    if (chartsCountry != null) {
                        Text(
                            text = chartsCountry.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.7f),
                            modifier = Modifier.padding(horizontal = 20.dp),
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                } else if (isNeon) {
                    NeonSectionLabel(
                        title = "Charts",
                        count = chartsShelves.sumOf { it.items.size },
                    )
                    if (chartsCountry != null) {
                        Text(
                            text = chartsCountry.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.7f),
                            modifier = Modifier.padding(horizontal = 20.dp),
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                } else if (isYtMusic) {
                    YtMusicSectionLabel(
                        title = "Charts",
                        count = chartsShelves.sumOf { it.items.size },
                    )
                    if (chartsCountry != null) {
                        Text(
                            text = chartsCountry.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.7f),
                            modifier = Modifier.padding(horizontal = 20.dp),
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                } else if (isCleanLight) {
                    CleanLightSectionLabel(
                        title = "Charts",
                        count = chartsShelves.sumOf { it.items.size },
                    )
                    if (chartsCountry != null) {
                        Text(
                            text = chartsCountry.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = CleanLightTokens.Muted,
                            modifier = Modifier.padding(horizontal = 20.dp),
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                } else if (isFrost) {
                    FrostSectionLabel(
                        title = "Charts",
                        count = chartsShelves.sumOf { it.items.size },
                    )
                    if (chartsCountry != null) {
                        Text(
                            text = chartsCountry.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = FrostTokens.Muted,
                            modifier = Modifier.padding(horizontal = 20.dp),
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                } else {
                    Column(modifier = Modifier.padding(horizontal = 20.dp)) {
                        Text(
                            text = "Charts",
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontWeight = FontWeight.Bold,
                            ),
                        )
                        if (chartsCountry != null) {
                            Text(
                                text = chartsCountry.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                }
            }
            item {
                if (isAurora) {
                    // Stage 2b, item 3: CHARTS renders in both mockup
                    // forms — a ranked glass list for song shelves,
                    // tall portrait cards with gold play buttons for
                    // playlist shelves. The form is decided by the
                    // shelf's real contents (auroraChartsForm), never
                    // by a flag.
                    Column {
                        // H1/H2: skip empty shelves; gap only between.
                        val visibleCharts = chartsShelves.take(2)
                            .filter { it.items.isNotEmpty() }
                        visibleCharts.forEachIndexed { index, shelf ->
                            AuroraChartsSection(
                                shelf = shelf,
                                onSongClick = { item -> playFromList(shelf.items, item) },
                                onBrowseClick = ::onBrowseClick,
                            )
                            if (index < visibleCharts.lastIndex) {
                                Spacer(modifier = Modifier.height(DesignTokens.SectionGap))
                            }
                        }
                    }
                } else {
                    ShelfRowsBlock(
                        shelves = chartsShelves,
                        maxShelves = 2,
                        aurora = false,
                        orbit = isOrbit,
                        deck = isDeck,
                        vinyl = isVinyl,
                        cassette = isCassette,
                        concert = isConcert,
                        neon = isNeon,
                        ytMusic = isYtMusic,
                        cleanLight = isCleanLight,
                        frost = isFrost,
                        spotify = isSpotify,
                        deckDismissedToday = deckDismissedToday,
                        onDeckDismiss = { item ->
                            deckDismissedToday = deckDismissedToday +
                                (item.videoId ?: item.title)
                        },
                        onSongClick = { shelf, item -> playFromList(shelf.items, item) },
                        onBrowseClick = ::onBrowseClick,
                    )
                }
            }
            // Stage 3 fidelity pass: Charts in BOTH forms — the card
            // row above, plus this ranked list (top 5 songs of the
            // first charts shelf). Stage 4 adds Clean Light and Frost
            // ranked lists too — real server play counts only, hidden
            // when the server sent none, never invented.
            if (isOrbit || isDeck || isCleanLight || isFrost || isNeon || isYtMusic || isConcert || isVinyl || isCassette) {
                val rankedShelf = chartsShelves.firstOrNull { shelf ->
                    shelf.items.any { it.isSong }
                }
                val ranked = rankedShelf
                    ?.items?.filter { it.isSong }?.take(5).orEmpty()
                if (ranked.isNotEmpty() && rankedShelf != null) {
                    item {
                        if (isOrbit) {
                            OrbitChartsRankedList(
                                items = ranked,
                                onSongClick = { item ->
                                    playFromList(rankedShelf.items, item)
                                },
                            )
                        } else if (isDeck) {
                            DeckChartsRankedList(
                                items = ranked,
                                onSongClick = { item ->
                                    playFromList(rankedShelf.items, item)
                                },
                            )
                        } else if (isVinyl) {
                            VinylChartsRankedList(
                                items = ranked,
                                onSongClick = { item ->
                                    playFromList(rankedShelf.items, item)
                                },
                            )
                        } else if (isConcert) {
                            ConcertChartsRankedList(
                                items = ranked,
                                onSongClick = { item ->
                                    playFromList(rankedShelf.items, item)
                                },
                            )
                        } else if (isNeon) {
                            NeonChartsRankedList(
                                items = ranked,
                                onSongClick = { item ->
                                    playFromList(rankedShelf.items, item)
                                },
                            )
                        } else if (isYtMusic) {
                            YtMusicChartsRankedList(
                                items = ranked,
                                onSongClick = { item ->
                                    playFromList(rankedShelf.items, item)
                                },
                            )
                        } else if (isCassette) {
                            CassetteChartsRankedList(
                                items = ranked,
                                onSongClick = { item ->
                                    playFromList(rankedShelf.items, item)
                                },
                            )
                        } else if (isCleanLight) {
                            CleanLightChartsRankedList(
                                items = ranked,
                                onSongClick = { item ->
                                    playFromList(rankedShelf.items, item)
                                },
                            )
                        } else {
                            FrostChartsRankedList(
                                items = ranked,
                                onSongClick = { item ->
                                    playFromList(rankedShelf.items, item)
                                },
                            )
                        }
                    }
                }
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
                if (isAurora) {
                    AuroraSectionLabel(
                        title = "New releases",
                        count = newReleasesShelves.sumOf { it.items.size },
                    )
                } else if (isOrbit) {
                    OrbitSectionLabel(
                        title = "New releases",
                        count = newReleasesShelves.sumOf { it.items.size },
                    )
                } else if (isDeck) {
                    DeckSectionLabel(
                        title = "New releases",
                        count = newReleasesShelves.sumOf { it.items.size },
                    )
                } else if (isVinyl) {
                    VinylSectionLabel(
                        title = "New releases",
                        count = newReleasesShelves.sumOf { it.items.size },
                    )
                } else if (isCassette) {
                    CassetteSectionLabel(
                        title = "New releases",
                        count = newReleasesShelves.sumOf { it.items.size },
                    )
                } else if (isConcert) {
                    ConcertSectionLabel(
                        title = "New releases",
                        count = newReleasesShelves.sumOf { it.items.size },
                    )
                } else if (isNeon) {
                    NeonSectionLabel(
                        title = "New releases",
                        count = newReleasesShelves.sumOf { it.items.size },
                    )
                } else if (isYtMusic) {
                    YtMusicSectionLabel(
                        title = "New releases",
                        count = newReleasesShelves.sumOf { it.items.size },
                    )
                } else if (isCleanLight) {
                    CleanLightSectionLabel(
                        title = "New releases",
                        count = newReleasesShelves.sumOf { it.items.size },
                    )
                } else if (isFrost) {
                    FrostSectionLabel(
                        title = "New releases",
                        count = newReleasesShelves.sumOf { it.items.size },
                    )
                } else {
                    SectionHeader(title = "New releases")
                }
            }
            item {
                ShelfRowsBlock(
                    shelves = newReleasesShelves,
                    maxShelves = 1,
                    aurora = isAurora,
                    orbit = isOrbit,
                    deck = isDeck,
                    vinyl = isVinyl,
                    cassette = isCassette,
                    concert = isConcert,
                    neon = isNeon,
                    ytMusic = isYtMusic,
                    cleanLight = isCleanLight,
                    frost = isFrost,
                    spotify = isSpotify,
                    deckDismissedToday = deckDismissedToday,
                    onDeckDismiss = { item ->
                        deckDismissedToday = deckDismissedToday +
                            (item.videoId ?: item.title)
                    },
                    onSongClick = { shelf, item -> playFromList(shelf.items, item) },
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
                if (isAurora) {
                    AuroraSectionLabel(
                        title = "Bollywood & Indian",
                        count = indiaShelves.sumOf { it.items.size },
                    )
                } else if (isOrbit) {
                    OrbitSectionLabel(
                        title = "Bollywood & Indian",
                        count = indiaShelves.sumOf { it.items.size },
                    )
                } else if (isDeck) {
                    DeckSectionLabel(
                        title = "Bollywood & Indian",
                        count = indiaShelves.sumOf { it.items.size },
                    )
                } else if (isVinyl) {
                    VinylSectionLabel(
                        title = "Bollywood & Indian",
                        count = indiaShelves.sumOf { it.items.size },
                    )
                } else if (isCassette) {
                    CassetteSectionLabel(
                        title = "Bollywood & Indian",
                        count = indiaShelves.sumOf { it.items.size },
                    )
                } else if (isConcert) {
                    ConcertSectionLabel(
                        title = "Bollywood & Indian",
                        count = indiaShelves.sumOf { it.items.size },
                    )
                } else if (isNeon) {
                    NeonSectionLabel(
                        title = "Bollywood & Indian",
                        count = indiaShelves.sumOf { it.items.size },
                    )
                } else if (isYtMusic) {
                    YtMusicSectionLabel(
                        title = "Bollywood & Indian",
                        count = indiaShelves.sumOf { it.items.size },
                    )
                } else if (isCleanLight) {
                    CleanLightSectionLabel(
                        title = "Bollywood & Indian",
                        count = indiaShelves.sumOf { it.items.size },
                    )
                } else if (isFrost) {
                    FrostSectionLabel(
                        title = "Bollywood & Indian",
                        count = indiaShelves.sumOf { it.items.size },
                    )
                } else {
                    SectionHeader(title = "Bollywood & Indian")
                }
            }
            item {
                ShelfRowsBlock(
                    shelves = indiaShelves,
                    maxShelves = 2,
                    aurora = isAurora,
                    orbit = isOrbit,
                    deck = isDeck,
                    vinyl = isVinyl,
                    cassette = isCassette,
                    concert = isConcert,
                    neon = isNeon,
                    ytMusic = isYtMusic,
                    cleanLight = isCleanLight,
                    frost = isFrost,
                    spotify = isSpotify,
                    deckDismissedToday = deckDismissedToday,
                    onDeckDismiss = { item ->
                        deckDismissedToday = deckDismissedToday +
                            (item.videoId ?: item.title)
                    },
                    onSongClick = { shelf, item -> playFromList(shelf.items, item) },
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
                    if (isAurora) {
                        Text(
                            text = "MOODS & GENRES",
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 2.sp,
                            ),
                            color = AuroraTokens.GoldText,
                        )
                    } else if (isOrbit) {
                        Text(
                            text = "Moods & genres",
                            style = MaterialTheme.typography.titleLarge,
                            color = Color.White,
                        )
                    } else if (isDeck) {
                        Text(
                            text = "Moods & genres",
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontWeight = FontWeight.Bold,
                            ),
                            color = Color.White,
                        )
                    } else if (isVinyl) {
                        VinylSectionLabel(title = "Moods & genres")
                    } else if (isCassette) {
                        CassetteSectionLabel(title = "Moods & genres")
                    } else if (isConcert) {
                        Text(
                            text = "MOODS & GENRES",
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontWeight = FontWeight.Black,
                                letterSpacing = 2.sp,
                            ),
                            color = Color.White,
                        )
                    } else if (isCleanLight) {
                        Text(
                            text = "Moods & genres",
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontWeight = FontWeight.Bold,
                            ),
                            color = CleanLightTokens.Ink,
                        )
                    } else if (isFrost) {
                        Text(
                            text = "MOODS & GENRES",
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontFamily = androidx.compose.ui.text.font.FontFamily.Serif,
                                letterSpacing = 2.sp,
                            ),
                            color = FrostTokens.Ink,
                        )
                    } else if (isNeon) {
                        NeonSectionLabel(title = "Moods & genres")
                    } else if (isYtMusic) {
                        YtMusicSectionLabel(title = "Moods & genres")
                    } else {
                        Text(
                            text = "Moods & genres",
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontWeight = FontWeight.Bold,
                            ),
                        )
                    }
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

        // H1: empty shelves never render (no orphaned heading above
        // a blank row) — filtered once here for the whole loop.
        val nonEmptyShelves = shelves.filter { it.items.isNotEmpty() }
        when {
            isLoading -> {
                item { ShelfShimmer() }
                item { ShelfShimmer() }
            }
            nonEmptyShelves.isNotEmpty() -> {
                itemsIndexed(nonEmptyShelves, key = { _, shelf -> shelf.title }) { index, shelf ->
                    when {
                        isOrbit -> {
                            OrbitSectionLabel(
                                title = shelf.title,
                                count = shelf.items.size,
                            )
                            OrbitShelfRow(
                                shelf = shelf,
                                onSongClick = { item -> playFromList(shelf.items, item) },
                                onBrowseClick = ::onBrowseClick,
                            )
                        }
                        isDeck -> {
                            DeckSectionLabel(
                                title = shelf.title,
                                count = shelf.items.size,
                            )
                            DeckShelfRow(
                                shelf = shelf,
                                dismissedToday = deckDismissedToday,
                                onSongClick = { item -> playFromList(shelf.items, item) },
                                onBrowseClick = ::onBrowseClick,
                                onDismissCard = { item ->
                                    deckDismissedToday = deckDismissedToday +
                                        (item.videoId ?: item.title)
                                },
                            )
                        }
                        isVinyl -> {
                            VinylSectionLabel(
                                title = shelf.title,
                                count = shelf.items.size,
                            )
                            VinylShelfRow(
                                shelf = shelf,
                                onSongClick = { item -> playFromList(shelf.items, item) },
                                onBrowseClick = ::onBrowseClick,
                            )
                        }
                        isCassette -> {
                            CassetteSectionLabel(
                                title = shelf.title,
                                count = shelf.items.size,
                            )
                            CassetteShelfRow(
                                shelf = shelf,
                                onSongClick = { item -> playFromList(shelf.items, item) },
                                onBrowseClick = ::onBrowseClick,
                            )
                        }
                        isConcert -> {
                            ConcertSectionLabel(
                                title = shelf.title,
                                count = shelf.items.size,
                            )
                            ConcertShelfRow(
                                shelf = shelf,
                                onSongClick = { item -> playFromList(shelf.items, item) },
                                onBrowseClick = ::onBrowseClick,
                            )
                        }
                        isNeon -> {
                            NeonSectionLabel(
                                title = shelf.title,
                                count = shelf.items.size,
                            )
                            NeonShelfRow(
                                shelf = shelf,
                                onSongClick = { item -> playFromList(shelf.items, item) },
                                onBrowseClick = ::onBrowseClick,
                            )
                        }
                        isYtMusic -> {
                            YtMusicSectionLabel(
                                title = shelf.title,
                                count = shelf.items.size,
                            )
                            YtMusicShelfRow(
                                shelf = shelf,
                                onSongClick = { item -> playFromList(shelf.items, item) },
                                onBrowseClick = ::onBrowseClick,
                            )
                        }
                        isCleanLight -> {
                            CleanLightSectionLabel(
                                title = shelf.title,
                                count = shelf.items.size,
                            )
                            CleanLightShelfRow(
                                shelf = shelf,
                                onSongClick = { item -> playFromList(shelf.items, item) },
                                onBrowseClick = ::onBrowseClick,
                            )
                        }
                        isFrost -> {
                            FrostSectionLabel(
                                title = shelf.title,
                                count = shelf.items.size,
                            )
                            FrostShelfRow(
                                shelf = shelf,
                                onSongClick = { item -> playFromList(shelf.items, item) },
                                onBrowseClick = ::onBrowseClick,
                            )
                        }
                        else -> {
                            if (isAurora) {
                                AuroraSectionLabel(
                                    title = shelf.title,
                                    count = shelf.items.size,
                                )
                            }
                            ShelfRow(
                                shelf = shelf,
                                aurora = isAurora,
                                onSongClick = { item -> playFromList(shelf.items, item) },
                                onBrowseClick = ::onBrowseClick,
                            )
                        }
                    }
                    // H2: gap only between shelves, not after the last.
                    if (index < nonEmptyShelves.lastIndex) {
                        Spacer(modifier = Modifier.height(DesignTokens.SectionGap))
                    }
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

        // (No "How it works" card: the hero's single empty state above
        // is the only guidance on a fresh install — one empty state,
        // not a second instruction block at the bottom.)
        }
    }
}
