package com.mozammil.verieon.ui.search

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import coil.compose.AsyncImage
import com.mozammil.verieon.data.innertube.ArtworkUrls
import com.mozammil.verieon.domain.discovery.BrowseCardGradient
import com.mozammil.verieon.domain.discovery.SearchTab
import com.mozammil.verieon.domain.discovery.SuggestionPanelBuilder
import com.mozammil.verieon.domain.discovery.availableTabs
import com.mozammil.verieon.domain.discovery.forTab
import com.mozammil.verieon.model.AlbumResult
import com.mozammil.verieon.model.ArtistResult
import com.mozammil.verieon.model.MoodCategory
import com.mozammil.verieon.model.PlaylistResult
import com.mozammil.verieon.model.Track
import com.mozammil.verieon.model.VideoResult
import com.mozammil.verieon.model.toTrack
import com.mozammil.verieon.ui.discovery.MoodsViewModel
import com.mozammil.verieon.ui.aurora.AuroraScreenBackground
import com.mozammil.verieon.ui.aurora.AuroraTokens
import com.mozammil.verieon.ui.aurora.auroraGlass
import com.mozammil.verieon.ui.cassette.CassetteSuggestionPanel
import com.mozammil.verieon.ui.cassette.CassetteTokens
import com.mozammil.verieon.ui.concert.ConcertSuggestionPanel
import com.mozammil.verieon.ui.concert.ConcertTokens
import com.mozammil.verieon.ui.cleanlight.CleanLightSuggestionList
import com.mozammil.verieon.ui.cleanlight.CleanLightTokens
import com.mozammil.verieon.ui.deck.DeckSuggestionFan
import com.mozammil.verieon.ui.deck.DeckTokens
import com.mozammil.verieon.ui.neon.NeonSuggestionPanel
import com.mozammil.verieon.ui.neon.NeonTokens
import com.mozammil.verieon.ui.frost.FrostSuggestionList
import com.mozammil.verieon.ui.frost.FrostTokens
import com.mozammil.verieon.ui.orbit.OrbitSuggestionPanel
import com.mozammil.verieon.ui.orbit.OrbitTokens
import com.mozammil.verieon.ui.vinyl.VinylSuggestionPanel
import com.mozammil.verieon.ui.vinyl.VinylTokens
import com.mozammil.verieon.ui.waveform.WaveformSuggestionPanel
import com.mozammil.verieon.ui.waveform.WaveformTokens
import com.mozammil.verieon.ui.common.Artwork
import com.mozammil.verieon.ui.common.SectionHeader
import com.mozammil.verieon.ui.common.SongOverflowMenu
import com.mozammil.verieon.ui.common.SongRow
import com.mozammil.verieon.ui.common.cleanArtistName
import com.mozammil.verieon.ui.skin.LocalSkin
import com.mozammil.verieon.ui.theme.DesignTokens

/**
 * Browse-grid identity: every mood/genre shares ONE browseId
 * (FEmusic_moods_and_genres_category) and differs only by its
 * server-issued params. Deduping by browseId alone collapsed the
 * whole grid to the first card ("Chill") — reported on-device
 * 1 Dec 2026, probe-confirmed the same day (40 items, 40 distinct
 * params). Identity is (browseId, params): exactly what the tap
 * handler navigates to, so two cards never open the same page.
 */
internal fun dedupeBrowseCategories(
    categories: List<MoodCategory>,
): List<MoodCategory> = categories.distinctBy { it.browseId to it.params }

/**
 * Search: songs / artists / albums / playlists / videos, with tabs
 * (Slice 2.6) and a suggestions dropdown (recent searches +
 * YouTube Music's own completions + top-result rows). Song rows play
 * (via the ViewModel), video rows play and open the player on the
 * Video tab, artist, album and playlist rows open their detail pages.
 */
@Composable
fun SearchScreen(
    viewModel: SearchViewModel = hiltViewModel(),
    moodsViewModel: MoodsViewModel = hiltViewModel(),
    initialQuery: String = "",
    onTrackClick: (Track) -> Unit,
    onArtistClick: (String) -> Unit = {},
    onAlbumClick: (String) -> Unit = {},
    onPlaylistClick: (String) -> Unit = {},
    onVideoClick: (VideoResult) -> Unit = {},
    onBrowseCategoryClick: (MoodCategory) -> Unit = {},
) {
    val query by viewModel.query.collectAsState()
    val results by viewModel.results.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    val error by viewModel.error.collectAsState()
    val lyricMode by viewModel.lyricMode.collectAsState()
    val lyricLine by viewModel.lyricLine.collectAsState()
    val selectedTab by viewModel.selectedTab.collectAsState()
    val suggestions by viewModel.suggestions.collectAsState()
    val suggestionTopResults by viewModel.suggestionTopResults.collectAsState()
    val suggestionsUnavailable by viewModel.suggestionsUnavailable.collectAsState()
    val recentSearches by viewModel.recentSearches.collectAsState()
    val trending by viewModel.trending.collectAsState()
    // Browse grid (Search redesign, Echo-style): live moods &
    // genres from the server — the same loader MoodsScreen uses.
    val browseCategories by moodsViewModel.moods.collectAsState()
    val browseError by moodsViewModel.error.collectAsState()
    // Per-category cover art (1 Dec 2026): fetched lazily when a
    // browse card becomes visible, cached in the MoodsViewModel.
    val browseCovers by moodsViewModel.covers.collectAsState()

    var text by rememberSaveable { mutableStateOf(initialQuery) }
    var autoSearched by rememberSaveable { mutableStateOf(false) }
    // Find-by-lyric toggle (Slice 2.4, §7.4): when on, the text is
    // a remembered lyric line, searched on YouTube Music itself.
    var lyricSearch by rememberSaveable { mutableStateOf(false) }
    // The suggestions panel shows while the field is focused.
    var searchFocused by remember { mutableStateOf(false) }
    LaunchedEffect(searchFocused) {
        if (searchFocused) viewModel.loadTrending()
    }
    // Pre-search page: trending must be ready before the field is
    // ever focused — load once on entry (loadTrending is once-only).
    LaunchedEffect(Unit) {
        viewModel.loadTrending()
    }

    // Prefill from initialQuery and run it once, on first composition.
    LaunchedEffect(initialQuery) {
        if (!autoSearched && initialQuery.isNotBlank()) {
            autoSearched = true
            viewModel.search(initialQuery)
        }
    }

    fun submit() {
        if (text.isNotBlank()) {
            if (lyricSearch) viewModel.searchByLyric(text) else viewModel.search(text)
        }
    }

    fun submitSuggestion(suggestion: String) {
        text = suggestion
        if (lyricSearch) viewModel.searchByLyric(suggestion) else viewModel.search(suggestion)
    }

    // Suggestions NEVER empty (redesign Stage 1, fix #3): while
    // typing (2+ characters, not yet submitted) the panel shows
    // completions + top results, falling back to on-device recent
    // searches with an honest label when the completions call
    // failed; with an empty query and the field focused it shows
    // trending + recent. The panel hides once a query is submitted
    // (text == query). See SuggestionPanelBuilder for the rules.
    val typing = text.trim().length >= 2 && text.trim() != query
    val showSuggestions = searchFocused && (typing || text.isBlank())
    val panel = remember(
        text, suggestions, recentSearches, trending, suggestionsUnavailable,
    ) {
        SuggestionPanelBuilder.build(
            query = text,
            ranked = if (typing) suggestions else emptyList(),
            recents = recentSearches,
            trending = trending,
            fetchFailed = suggestionsUnavailable,
        )
    }

    // Redesign Stage 2, Aurora: the whole screen sits on the living
    // aurora, the search field is a frosted pill, suggestion groups
    // get small-caps gold labels. Search logic is unchanged.
    // Stage 3: Orbit gets the gold-ringed pill + circular-art
    // suggestions; Deck gets the fan of suggestion cards.
    // Stage 4: Clean Light gets the clean minimal field + rows;
    // Frost gets the frosted field + glass suggestions.
    val isAurora = LocalSkin.current.key == "aurora"
    val isOrbit = LocalSkin.current.key == "orbit"
    val isDeck = LocalSkin.current.key == "deck"
    val isVinyl = LocalSkin.current.key == "vinyl_flow"
    val isCassette = LocalSkin.current.key == "retro_cassette"
    val isConcert = LocalSkin.current.key == "concert_stage"
    val isNeon = LocalSkin.current.key == "neon_grid"
    val isWaveform = LocalSkin.current.key == "waveform_live"
    val isCleanLight = LocalSkin.current.key == "clean_light"
    val isFrost = LocalSkin.current.key == "frost"

    Box(modifier = Modifier.fillMaxSize()) {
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
        Column(modifier = Modifier.fillMaxSize()) {
        if (isAurora || isOrbit || isDeck || isCleanLight || isFrost || isNeon || isWaveform || isConcert || isVinyl || isCassette) {
            Text(
                text = "Search",
                style = if (isDeck || isCleanLight || isVinyl || isCassette) {
                    MaterialTheme.typography.titleLarge.copy(
                        fontSize = 40.sp,
                        fontWeight = FontWeight.Bold,
                    )
                } else if (isConcert) {
                    MaterialTheme.typography.titleLarge.copy(
                        fontSize = 40.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 2.sp,
                    )
                } else if (isFrost) {
                    MaterialTheme.typography.titleLarge.copy(
                        fontSize = 40.sp,
                        fontFamily = androidx.compose.ui.text.font.FontFamily.Serif,
                        letterSpacing = 2.sp,
                    )
                } else {
                    MaterialTheme.typography.titleLarge.copy(fontSize = 40.sp)
                },
                color = if (isAurora) Color.White else MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(
                    start = DesignTokens.ScreenPadding,
                    end = DesignTokens.ScreenPadding,
                    top = DesignTokens.ScreenPadding,
                ),
            )
        }
        OutlinedTextField(
            value = text,
            onValueChange = {
                text = it
                viewModel.fetchSuggestions(it)
            },
            modifier = Modifier
                .fillMaxWidth()
                .padding(DesignTokens.ScreenPadding)
                .onFocusChanged { searchFocused = it.hasFocus },
            placeholder = {
                Text(
                    if (lyricSearch) {
                        "Type a line you remember from the song"
                    } else {
                        "Search songs, artists, albums"
                    },
                )
            },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            // Search redesign: an X clears the field AND the results,
            // back to the browse page (Echo's bar has the same X).
            trailingIcon = {
                if (text.isNotBlank()) {
                    IconButton(onClick = {
                        text = ""
                        if (lyricSearch) {
                            lyricSearch = false
                            viewModel.exitLyricMode()
                        }
                        viewModel.clearSearch()
                    }) {
                        Icon(Icons.Filled.Clear, contentDescription = "Clear search")
                    }
                }
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { submit() }),
            shape = RoundedCornerShape(28.dp),
            colors = if (isAurora) {
                OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = Color.White.copy(alpha = 0.10f),
                    unfocusedContainerColor = Color.White.copy(alpha = 0.10f),
                    disabledContainerColor = Color.White.copy(alpha = 0.10f),
                    focusedBorderColor = AuroraTokens.Gold.copy(alpha = 0.55f),
                    unfocusedBorderColor = Color.White.copy(alpha = 0.22f),
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    cursorColor = AuroraTokens.Gold,
                    focusedLeadingIconColor = AuroraTokens.GoldText,
                    unfocusedLeadingIconColor = Color.White.copy(alpha = 0.7f),
                    focusedPlaceholderColor = Color.White.copy(alpha = 0.55f),
                    unfocusedPlaceholderColor = Color.White.copy(alpha = 0.55f),
                )
            } else if (isOrbit) {
                // Gold-ringed pill.
                OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = Color.White.copy(alpha = 0.06f),
                    unfocusedContainerColor = Color.White.copy(alpha = 0.06f),
                    disabledContainerColor = Color.White.copy(alpha = 0.06f),
                    focusedBorderColor = OrbitTokens.Gold,
                    unfocusedBorderColor = OrbitTokens.Gold.copy(alpha = 0.55f),
                    focusedTextColor = MaterialTheme.colorScheme.onSurface,
                    unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                    cursorColor = OrbitTokens.Gold,
                    focusedLeadingIconColor = OrbitTokens.Gold,
                    unfocusedLeadingIconColor = OrbitTokens.GoldText,
                    focusedPlaceholderColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                    unfocusedPlaceholderColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                )
            } else if (isDeck) {
                // Card-styled field.
                OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = DeckTokens.CardSurface,
                    unfocusedContainerColor = DeckTokens.CardSurface,
                    disabledContainerColor = DeckTokens.CardSurface,
                    focusedBorderColor = DeckTokens.Gold,
                    unfocusedBorderColor = DeckTokens.CardBorder,
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    cursorColor = DeckTokens.Gold,
                    focusedLeadingIconColor = DeckTokens.Gold,
                    unfocusedLeadingIconColor = Color.White.copy(alpha = 0.7f),
                    focusedPlaceholderColor = Color.White.copy(alpha = 0.55f),
                    unfocusedPlaceholderColor = Color.White.copy(alpha = 0.55f),
                )
            } else if (isVinyl) {
                // Sleeve-styled field: amber ring on the warm surface.
                OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = VinylTokens.Surface,
                    unfocusedContainerColor = VinylTokens.Surface,
                    disabledContainerColor = VinylTokens.Surface,
                    focusedBorderColor = VinylTokens.Amber,
                    unfocusedBorderColor = VinylTokens.CardBorder,
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    cursorColor = VinylTokens.Amber,
                    focusedLeadingIconColor = VinylTokens.Amber,
                    unfocusedLeadingIconColor = Color.White.copy(alpha = 0.7f),
                    focusedPlaceholderColor = Color.White.copy(alpha = 0.55f),
                    unfocusedPlaceholderColor = Color.White.copy(alpha = 0.55f),
                )
            } else if (isCassette) {
                // Tape-styled field: orange ring on the dark brown surface.
                OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = CassetteTokens.Surface,
                    unfocusedContainerColor = CassetteTokens.Surface,
                    disabledContainerColor = CassetteTokens.Surface,
                    focusedBorderColor = CassetteTokens.Orange,
                    unfocusedBorderColor = CassetteTokens.CardBorder,
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    cursorColor = CassetteTokens.Orange,
                    focusedLeadingIconColor = CassetteTokens.Orange,
                    unfocusedLeadingIconColor = Color.White.copy(alpha = 0.7f),
                    focusedPlaceholderColor = Color.White.copy(alpha = 0.55f),
                    unfocusedPlaceholderColor = Color.White.copy(alpha = 0.55f),
                )
            } else if (isConcert) {
                // Stage-red ringed field.
                OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = ConcertTokens.Surface,
                    unfocusedContainerColor = ConcertTokens.Surface,
                    disabledContainerColor = ConcertTokens.Surface,
                    focusedBorderColor = ConcertTokens.Red,
                    unfocusedBorderColor = ConcertTokens.Red.copy(alpha = 0.55f),
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    cursorColor = ConcertTokens.Amber,
                    focusedLeadingIconColor = ConcertTokens.Red,
                    unfocusedLeadingIconColor = ConcertTokens.AmberText,
                    focusedPlaceholderColor = Color.White.copy(alpha = 0.55f),
                    unfocusedPlaceholderColor = Color.White.copy(alpha = 0.55f),
                )
            } else if (isNeon) {
                // Angular neon field: sharp corners, cyan ring.
                OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = NeonTokens.Surface,
                    unfocusedContainerColor = NeonTokens.Surface,
                    disabledContainerColor = NeonTokens.Surface,
                    focusedBorderColor = NeonTokens.Cyan,
                    unfocusedBorderColor = NeonTokens.Cyan.copy(alpha = 0.55f),
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    cursorColor = NeonTokens.Cyan,
                    focusedLeadingIconColor = NeonTokens.Cyan,
                    unfocusedLeadingIconColor = NeonTokens.CyanText,
                    focusedPlaceholderColor = Color.White.copy(alpha = 0.55f),
                    unfocusedPlaceholderColor = Color.White.copy(alpha = 0.55f),
                )
            } else if (isWaveform) {
                // Green field with a waveform-green ring.
                OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = WaveformTokens.Surface,
                    unfocusedContainerColor = WaveformTokens.Surface,
                    disabledContainerColor = WaveformTokens.Surface,
                    focusedBorderColor = WaveformTokens.Green,
                    unfocusedBorderColor = WaveformTokens.Green.copy(alpha = 0.55f),
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    cursorColor = WaveformTokens.Green,
                    focusedLeadingIconColor = WaveformTokens.Green,
                    unfocusedLeadingIconColor = WaveformTokens.GreenText,
                    focusedPlaceholderColor = Color.White.copy(alpha = 0.55f),
                    unfocusedPlaceholderColor = Color.White.copy(alpha = 0.55f),
                )
            } else if (isCleanLight) {
                // Clean minimal field: charcoal fill, pale-blue ring.
                OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = CleanLightTokens.Surface,
                    unfocusedContainerColor = CleanLightTokens.Surface,
                    disabledContainerColor = CleanLightTokens.Surface,
                    focusedBorderColor = CleanLightTokens.Accent,
                    unfocusedBorderColor = CleanLightTokens.Hairline,
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    cursorColor = CleanLightTokens.Accent,
                    focusedLeadingIconColor = CleanLightTokens.Accent,
                    unfocusedLeadingIconColor = Color.White.copy(alpha = 0.7f),
                    focusedPlaceholderColor = Color.White.copy(alpha = 0.55f),
                    unfocusedPlaceholderColor = Color.White.copy(alpha = 0.55f),
                )
            } else if (isFrost) {
                // Frosted glass field with an ice ring.
                OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = FrostTokens.Glass,
                    unfocusedContainerColor = FrostTokens.Glass,
                    disabledContainerColor = FrostTokens.Glass,
                    focusedBorderColor = FrostTokens.Ice,
                    unfocusedBorderColor = FrostTokens.FrostBorder,
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    cursorColor = FrostTokens.Ice,
                    focusedLeadingIconColor = FrostTokens.Ice,
                    unfocusedLeadingIconColor = Color.White.copy(alpha = 0.7f),
                    focusedPlaceholderColor = Color.White.copy(alpha = 0.55f),
                    unfocusedPlaceholderColor = Color.White.copy(alpha = 0.55f),
                )
            } else {
                OutlinedTextFieldDefaults.colors()
            },
        )
        // Find-by-lyric (Slice 2.4): a remembered line goes to
        // YouTube Music search, which often matches lyric text.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = DesignTokens.ScreenPadding),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(
                onClick = {
                    lyricSearch = !lyricSearch
                    if (!lyricSearch) viewModel.exitLyricMode()
                },
            ) {
                Text(if (lyricSearch) "Searching by lyric — tap to cancel" else "Find by lyric")
            }
            if (lyricSearch) {
                Text(
                    text = "Type a line from the song, not its title.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        // Suggestions panel (Slice 2.6 + redesign Stage 1, fix #3):
        // built by SuggestionPanelBuilder, so it always has content
        // — completions + top results while typing, trending + recent
        // on an empty query, on-device recents with an honest label
        // when the completions call failed. A plain Column (not a
        // LazyColumn): the list is capped, and a scrolling list
        // inside this Column would need a bounded height.
        if (showSuggestions) {
            // S3: the "Suggestions unavailable" note renders once,
            // above the skin panel, so every skin shows the same
            // honest failure state.
            if (panel.showUnavailableNote) {
                Text(
                    "Suggestions unavailable — showing recent",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isAurora) Color.White.copy(alpha = 0.7f) else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(
                        horizontal = DesignTokens.ScreenPadding,
                        vertical = 8.dp,
                    ),
                )
            }
            when {
                isOrbit -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = DesignTokens.ScreenPadding),
                    ) {
                        OrbitSuggestionPanel(
                            panel = panel,
                            topResults = suggestionTopResults,
                            onSuggestion = ::submitSuggestion,
                            onPlayTopSong = { tracks, index ->
                                viewModel.playRadio(tracks[index])
                                onTrackClick(tracks[index])
                            },
                        )
                    }
                }
                isNeon -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = DesignTokens.ScreenPadding),
                    ) {
                        NeonSuggestionPanel(
                            panel = panel,
                            topResults = suggestionTopResults,
                            onSuggestion = ::submitSuggestion,
                            onPlayTopSong = { tracks, index ->
                                viewModel.playRadio(tracks[index])
                                onTrackClick(tracks[index])
                            },
                        )
                    }
                }
                isWaveform -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = DesignTokens.ScreenPadding),
                    ) {
                        WaveformSuggestionPanel(
                            panel = panel,
                            topResults = suggestionTopResults,
                            onSuggestion = ::submitSuggestion,
                            onPlayTopSong = { tracks, index ->
                                viewModel.playRadio(tracks[index])
                                onTrackClick(tracks[index])
                            },
                        )
                    }
                }
                isDeck -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = DesignTokens.ScreenPadding),
                    ) {
                        DeckSuggestionFan(
                            panel = panel,
                            topResults = suggestionTopResults,
                            onSuggestion = ::submitSuggestion,
                            onPlayTopSong = { tracks, index ->
                                viewModel.playRadio(tracks[index])
                                onTrackClick(tracks[index])
                            },
                            onArtistClick = onArtistClick,
                            onAlbumClick = onAlbumClick,
                            onPlaylistClick = onPlaylistClick,
                        )
                    }
                }
                isVinyl -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = DesignTokens.ScreenPadding),
                    ) {
                        VinylSuggestionPanel(
                            panel = panel,
                            topResults = suggestionTopResults,
                            onSuggestion = ::submitSuggestion,
                            onPlayTopSong = { tracks, index ->
                                viewModel.playRadio(tracks[index])
                                onTrackClick(tracks[index])
                            },
                            onArtistClick = onArtistClick,
                            onAlbumClick = onAlbumClick,
                            onPlaylistClick = onPlaylistClick,
                        )
                    }
                }
                isCassette -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = DesignTokens.ScreenPadding),
                    ) {
                        CassetteSuggestionPanel(
                            panel = panel,
                            topResults = suggestionTopResults,
                            onSuggestion = ::submitSuggestion,
                            onPlayTopSong = { tracks, index ->
                                viewModel.playRadio(tracks[index])
                                onTrackClick(tracks[index])
                            },
                            onArtistClick = onArtistClick,
                            onAlbumClick = onAlbumClick,
                            onPlaylistClick = onPlaylistClick,
                        )
                    }
                }
                isConcert -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = DesignTokens.ScreenPadding),
                    ) {
                        ConcertSuggestionPanel(
                            panel = panel,
                            topResults = suggestionTopResults,
                            onSuggestion = ::submitSuggestion,
                            onPlayTopSong = { tracks, index ->
                                viewModel.playRadio(tracks[index])
                                onTrackClick(tracks[index])
                            },
                            onArtistClick = onArtistClick,
                            onAlbumClick = onAlbumClick,
                            onPlaylistClick = onPlaylistClick,
                        )
                    }
                }
                isCleanLight -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = DesignTokens.ScreenPadding),
                    ) {
                        CleanLightSuggestionList(
                            panel = panel,
                            topResults = suggestionTopResults,
                            onSuggestion = ::submitSuggestion,
                            onPlayTopSong = { tracks, index ->
                                viewModel.playRadio(tracks[index])
                                onTrackClick(tracks[index])
                            },
                            onArtistClick = onArtistClick,
                            onAlbumClick = onAlbumClick,
                            onPlaylistClick = onPlaylistClick,
                        )
                    }
                }
                isFrost -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = DesignTokens.ScreenPadding),
                    ) {
                        FrostSuggestionList(
                            panel = panel,
                            topResults = suggestionTopResults,
                            onSuggestion = ::submitSuggestion,
                            onPlayTopSong = { tracks, index ->
                                viewModel.playRadio(tracks[index])
                                onTrackClick(tracks[index])
                            },
                            onArtistClick = onArtistClick,
                            onAlbumClick = onAlbumClick,
                            onPlaylistClick = onPlaylistClick,
                        )
                    }
                }
                else -> {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = DesignTokens.ScreenPadding)
                    // Stage 2b, item 6: under Aurora the suggestion
                    // groups sit in one frosted glass panel.
                    .then(
                        if (isAurora) {
                            Modifier.auroraGlass()
                                .padding(DesignTokens.CardPadding)
                        } else {
                            Modifier
                        },
                    ),
            ) {
                panel.sections.forEach { section ->
                    Text(
                        section.title,
                        style = if (isAurora) {
                            MaterialTheme.typography.labelLarge.copy(
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 2.sp,
                            )
                        } else {
                            MaterialTheme.typography.titleSmall
                        },
                        color = if (isAurora) {
                            AuroraTokens.GoldText
                        } else {
                            Color.Unspecified
                        },
                        modifier = Modifier.padding(top = 12.dp, bottom = 4.dp),
                    )
                    section.items.forEach { item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { submitSuggestion(item) }
                                .padding(vertical = DesignTokens.RowVerticalPadding),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                Icons.Filled.Search,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                item,
                                style = MaterialTheme.typography.bodyLarge,
                                // Explicit onSurface (Hotfix 2.2, Job 5):
                                // the suggestion text went missing in the
                                // dropdown while every explicit-colour text
                                // around it rendered, so this row no longer
                                // depends on the default content colour.
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
                if (typing) {
                    val top = suggestionTopResults
                    if (top != null) {
                        // Queue the whole top-results song list, starting
                        // at the tapped row (take(2) is a prefix, so the
                        // index matches the full list).
                        top.songs.take(2).forEachIndexed { index, track ->
                            SongRow(
                                track = track,
                                onClick = {
                                    viewModel.playRadio(track)
                                    onTrackClick(track)
                                },
                                // Queue feature: overflow menu (Add to
                                // queue / Play next) on top results too.
                                trailingContent = { SongOverflowMenu(track = track) },
                            )
                        }
                        top.artists.take(1).forEach { artist ->
                            ArtistRow(
                                artist = artist,
                                onClick = { onArtistClick(artist.browseId) },
                            )
                        }
                        top.albums.take(1).forEach { album ->
                            AlbumRow(
                                album = album,
                                onClick = { onAlbumClick(album.browseId) },
                            )
                        }
                        top.playlists.take(1).forEach { playlist ->
                            PlaylistRow(
                                playlist = playlist,
                                onClick = { onPlaylistClick(playlist.browseId) },
                            )
                        }
                    }
                }
                if (panel.isEmpty && suggestionTopResults == null) {
                    // Fresh install, no history, no trending yet: one
                    // honest line instead of an empty box.
                    Text(
                        "No recent searches yet — start typing to search " +
                            "for a song, artist or album.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 12.dp),
                    )
                }
            }
                }
            }
        }

        when {
            isLoading && results == null -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator()
                }
            }
            error != null -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(DesignTokens.ScreenPadding),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(error ?: "Search failed", color = MaterialTheme.colorScheme.error)
                    Spacer(modifier = Modifier.height(12.dp))
                    // S5: Retry is a no-op on a blank query — only
                    // show it when there is something to retry.
                    if (query.isNotBlank()) {
                        Button(onClick = { viewModel.search(query) }) {
                            Text("Retry")
                        }
                    }
                }
            }
            results == null -> {
                // Pre-search page (Echo's search page: history +
                // trending below the bar): the old branch was two
                // centred hint lines over a big black void. Fill it
                // with real content — Trending now (real Charts song
                // titles) + Recent searches (on-device) — each row
                // submits that search on tap. A fresh install with
                // neither keeps the honest hint instead of a void.
                val preSearchTrending =
                    trending.take(SuggestionPanelBuilder.MAX_TRENDING)
                val preSearchRecents =
                    recentSearches.take(SuggestionPanelBuilder.MAX_RECENT)
                if (preSearchTrending.isEmpty() && preSearchRecents.isEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(DesignTokens.ScreenPadding),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text(
                            "Search for songs, artists, albums, and playlists",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            "Know a line from the song but not its title? " +
                                "Tap \"Find by lyric\" above and type the line.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else {
                    Column(modifier = Modifier.fillMaxSize()) {
                        LazyColumn(
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(bottom = 96.dp),
                        ) {
                            // Browse grid (Search redesign, Echo-style):
                            // colourful genre/mood cards from the LIVE
                            // moods & genres response — never hardcoded.
                            // Tapping a card opens its real browse page.
                            // Identity is (browseId, params): see
                            // dedupeBrowseCategories — every mood/genre
                            // shares one browseId.
                            val browseAll = dedupeBrowseCategories(
                                browseCategories.moods + browseCategories.genres,
                            )
                            if (browseAll.isNotEmpty()) {
                                item {
                                    SectionHeader(title = "Browse")
                                }
                                items(
                                    browseAll.chunked(2),
                                    key = { row ->
                                        row.joinToString("|") { "${it.browseId}:${it.params}" }
                                    },
                                ) { row ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(
                                                horizontal = DesignTokens.ScreenPadding,
                                                vertical = 4.dp,
                                            ),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        row.forEach { category ->
                                            BrowseCard(
                                                category = category,
                                                onClick = {
                                                    onBrowseCategoryClick(category)
                                                },
                                                modifier = Modifier.weight(1f),
                                                coverUrl = browseCovers["${category.browseId}:${category.params}"],
                                                onVisible = { moodsViewModel.loadCover(category) },
                                            )
                                        }
                                        // Odd last row: keep the grid aligned.
                                        if (row.size == 1) {
                                            Spacer(modifier = Modifier.weight(1f))
                                        }
                                    }
                                }
                                item { Spacer(modifier = Modifier.height(8.dp)) }
                            } else if (browseError != null) {
                                item {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(
                                                horizontal = DesignTokens.ScreenPadding,
                                                vertical = 8.dp,
                                            ),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                    ) {
                                        Text(
                                            browseError ?: "Could not load browse",
                                            color = MaterialTheme.colorScheme.error,
                                        )
                                        Spacer(modifier = Modifier.height(8.dp))
                                        Button(onClick = { moodsViewModel.load() }) {
                                            Text("Retry")
                                        }
                                    }
                                }
                            }
                            if (preSearchTrending.isNotEmpty()) {
                                item {
                                    SectionHeader(title = "Trending now")
                                }
                                items(preSearchTrending, key = { "trend:$it" }) { item ->
                                    PreSearchRow(
                                        text = item,
                                        icon = Icons.Filled.TrendingUp,
                                        onClick = { submitSuggestion(item) },
                                    )
                                }
                            }
                            if (preSearchRecents.isNotEmpty()) {
                                item {
                                    SectionHeader(title = "Recent searches")
                                }
                                items(preSearchRecents, key = { "recent:$it" }) { item ->
                                    PreSearchRow(
                                        text = item,
                                        icon = Icons.Filled.History,
                                        onClick = { submitSuggestion(item) },
                                    )
                                }
                            }
                            item {
                                Text(
                                    "Know a line from the song but not its title? " +
                                        "Tap \"Find by lyric\" above and type the line.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(
                                        horizontal = DesignTokens.ScreenPadding,
                                        vertical = 12.dp,
                                    ),
                                )
                            }
                        }
                    }
                }
            }
            results!!.songs.isEmpty() &&
                results!!.artists.isEmpty() &&
                results!!.albums.isEmpty() &&
                results!!.playlists.isEmpty() -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(DesignTokens.ScreenPadding),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        if (lyricMode) {
                            "Couldn't find a song matching that lyric line. " +
                                "Try a different line — or check the spelling."
                        } else {
                            "No results found for \"$query\""
                        },
                    )
                }
            }
            else -> {
                val fullResult = results!!
                // Clamp the tab: a new search may not have the tab
                // the user was on (e.g. Playlists with no playlists).
                val tabs = fullResult.availableTabs()
                val tab = if (selectedTab in tabs) selectedTab else SearchTab.ALL
                val result = fullResult.forTab(tab)
                Column(modifier = Modifier.fillMaxSize()) {
                    // Filter chips (Search redesign, Echo-style):
                    // pills, no counts — a chip never claims results
                    // the search did not return (tabs come from
                    // availableTabs(), same rule as before).
                    SearchFilterChips(
                        tabs = tabs,
                        selected = tab,
                        onSelect = { viewModel.selectTab(it) },
                    )
                    if (result.songs.isEmpty() &&
                        result.artists.isEmpty() &&
                        result.albums.isEmpty() &&
                        result.playlists.isEmpty() &&
                        result.videos.isEmpty()
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(DesignTokens.ScreenPadding),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("No ${tab.label.lowercase()} found for \"$query\"")
                        }
                    } else {
                        // The results list scrolls: it needs weight(1f)
                        // inside this Column to get a bounded height.
                        // S2: bottom content padding so the last rows
                        // never sit flush under the mini-player / nav.
                        LazyColumn(
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(bottom = 96.dp),
                        ) {
                            if (lyricMode && lyricLine != null) {
                                item {
                                    // "Lyric match?" chip (§7.4 S3): these
                                    // results came from a lyric search.
                                    Text(
                                        text = "Lyric match?",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(
                                            horizontal = DesignTokens.ScreenPadding,
                                            vertical = 4.dp,
                                        ),
                                    )
                                }
                            }
                            // Top result (1 Dec 2026): YouTube's own
                            // best match, first — the card the old
                            // parser dropped. Shown once, on All and
                            // Songs; skipped when the same song is
                            // already in the songs list.
                            val top = result.topResult
                            if ((tab == SearchTab.ALL || tab == SearchTab.SONGS) &&
                                top != null &&
                                result.songs.none { it.videoId == top.videoId }
                            ) {
                                item {
                                    SectionHeader(title = "Top result")
                                }
                                item {
                                    TopResultCard(
                                        track = top,
                                        onClick = {
                                            viewModel.playRadio(top)
                                            onTrackClick(top)
                                        },
                                        modifier = Modifier.padding(
                                            horizontal = DesignTokens.ScreenPadding,
                                        ),
                                    )
                                }
                            }
                            if (result.songs.isNotEmpty()) {
                                item {
                                    SectionHeader(
                                        title = "Songs",
                                        actionLabel = "Play all",
                                        onAction = { viewModel.playAll(result.songs) },
                                    )
                                }
                                itemsIndexed(result.songs, key = { _, track -> track.videoId }) { index, track ->
                                    SongRow(
                                        track = track,
                                        onClick = {
                                            viewModel.playRadio(track)
                                            onTrackClick(track)
                                        },
                                        modifier = Modifier.padding(horizontal = DesignTokens.ScreenPadding),
                                        trailingContent = { SongOverflowMenu(track = track) },
                                        // The remembered line, under each
                                        // result, so the user sees why it
                                        // matched (§7.4 S3).
                                        subtitleExtra = lyricLine
                                            ?.takeIf { lyricMode }
                                            ?.let { lyricMatchSnippet(it) },
                                    )
                                }
                            }
                            // Videos (Dec 2026): real video results from
                            // the same search, right after Songs. A video
                            // row plays through the shared player and
                            // opens the player on the Video tab, which
                            // resolves and plays that video.
                            if (result.videos.isNotEmpty()) {
                                item { SectionHeader(title = "Videos") }
                                items(result.videos, key = { it.videoId }) { video ->
                                    SongRow(
                                        track = video.toTrack(),
                                        onClick = {
                                            viewModel.playVideo(video)
                                            onVideoClick(video)
                                        },
                                        modifier = Modifier.padding(horizontal = DesignTokens.ScreenPadding),
                                        trailingContent = { SongOverflowMenu(track = video.toTrack()) },
                                    )
                                }
                            }
                            if (result.artists.isNotEmpty()) {
                                item { SectionHeader(title = "Artists") }
                                items(result.artists, key = { it.browseId }) { artist ->
                                    ArtistRow(
                                        artist = artist,
                                        onClick = { onArtistClick(artist.browseId) },
                                    )
                                }
                            }
                            if (result.albums.isNotEmpty()) {
                                item { SectionHeader(title = "Albums") }
                                items(result.albums, key = { it.browseId }) { album ->
                                    AlbumRow(
                                        album = album,
                                        onClick = { onAlbumClick(album.browseId) },
                                    )
                                }
                            }
                            if (result.playlists.isNotEmpty()) {
                                item { SectionHeader(title = "Playlists") }
                                items(result.playlists, key = { it.browseId }) { playlist ->
                                    PlaylistRow(
                                        playlist = playlist,
                                        onClick = { onPlaylistClick(playlist.browseId) },
                                    )
                                }
                            }
                            item { Spacer(modifier = Modifier.height(16.dp)) }
                        }
                    }
                }
            }
        }
        }
    }
}

/**
 * One pre-search row (Echo's search page: trending + history rows):
 * leading icon + text, tap submits that search. Same row language
 * as the suggestion panel (icon + text + 12 dp vertical padding).
 */
@Composable
private fun PreSearchRow(
    text: String,
    icon: ImageVector,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(
                horizontal = DesignTokens.ScreenPadding,
                vertical = DesignTokens.RowVerticalPadding,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            icon,
            contentDescription = null,
            modifier = Modifier.size(20.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun ArtistRow(artist: ArtistResult, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = DesignTokens.ScreenPadding, vertical = DesignTokens.RowVerticalPadding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Hi-res: the raw artist thumb is usually only 60–120 px;
        // the same image serves at 540 px (ArtworkUrls rewrite).
        AsyncImage(
            model = ArtworkUrls.highResArtworkUrl(artist.thumbnailUrl, null),
            contentDescription = null,
            modifier = Modifier
                .size(56.dp)
                .clip(CircleShape),
            contentScale = ContentScale.Crop,
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                artist.name,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                "Artist",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun AlbumRow(album: AlbumResult, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = DesignTokens.ScreenPadding, vertical = DesignTokens.RowVerticalPadding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Artwork(url = album.thumbnailUrl, modifier = Modifier.size(56.dp))
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                album.title,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                // S1: same glued-count risk as SongRow — an album
                // artist can carry a trailing count ("…219M plays").
                cleanArtistName(album.artist),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun PlaylistRow(playlist: PlaylistResult, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = DesignTokens.ScreenPadding, vertical = DesignTokens.RowVerticalPadding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Artwork(url = playlist.thumbnailUrl, modifier = Modifier.size(56.dp))
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                playlist.title,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                // e.g. "YouTube Music • 50 songs", as returned.
                if (playlist.subtitle.isNotBlank()) {
                    "Playlist • ${playlist.subtitle}"
                } else {
                    "Playlist"
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * Per-skin filter-chip look (Search redesign): the selected chip
 * wears the skin's accent, the unselected chip its surface — the
 * shape follows the skin too (Neon stays sharp, the rest rounded).
 * A skin changes everything, never just colours.
 */
/**
 * Filter-chip colours per skin. [unselectedText] must match the
 * unselected fill: white on the skins whose fill is a dark token
 * surface (Deck, Vinyl, Cassette, Concert, Neon, Waveform, Clean
 * Light), theme onSurface where the fill is translucent over the
 * screen background (Orbit, Frost, default) — in light mode the
 * old single onSurface text went black-on-dark-chip on the
 * dark-fill skins, and white would go white-on-light on the
 * translucent ones. Aurora's fill is translucent over the dark
 * aurora canvas, so its unselected text stays white.
 */
private data class ChipStyle(
    val selectedFill: Color,
    val selectedText: Color,
    val unselectedFill: Color,
    val unselectedText: Color,
    val unselectedBorder: Color,
    val corner: Dp,
)

@Composable
private fun searchChipStyle(): ChipStyle {
    return when (LocalSkin.current.key) {
        "aurora" -> ChipStyle(
            AuroraTokens.Gold, Color.Black,
            Color.White.copy(alpha = 0.10f), Color.White,
            Color.White.copy(alpha = 0.22f), 20.dp,
        )
        "orbit" -> ChipStyle(
            OrbitTokens.Gold, Color.Black,
            MaterialTheme.colorScheme.surface,
            MaterialTheme.colorScheme.onSurface,
            OrbitTokens.Gold.copy(alpha = 0.55f), 20.dp,
        )
        "deck" -> ChipStyle(
            DeckTokens.Gold, Color.Black,
            DeckTokens.CardSurface, Color.White,
            DeckTokens.CardBorder, DeckTokens.CardRadius,
        )
        "vinyl_flow" -> ChipStyle(
            VinylTokens.Amber, Color.Black,
            VinylTokens.Surface, Color.White,
            VinylTokens.CardBorder, VinylTokens.CardRadius,
        )
        "retro_cassette" -> ChipStyle(
            CassetteTokens.Orange, Color.Black,
            CassetteTokens.Surface, Color.White,
            CassetteTokens.CardBorder, CassetteTokens.CardRadius,
        )
        "concert_stage" -> ChipStyle(
            ConcertTokens.Red, Color.White,
            ConcertTokens.Surface, Color.White,
            ConcertTokens.CardBorder, 12.dp,
        )
        "neon_grid" -> ChipStyle(
            NeonTokens.Cyan, Color.Black,
            NeonTokens.Surface, Color.White,
            NeonTokens.Cyan.copy(alpha = 0.55f), 4.dp,
        )
        "waveform_live" -> ChipStyle(
            WaveformTokens.Green, Color.Black,
            WaveformTokens.Surface, Color.White,
            WaveformTokens.Green.copy(alpha = 0.55f), 12.dp,
        )
        "clean_light" -> ChipStyle(
            CleanLightTokens.Accent, Color.Black,
            CleanLightTokens.Surface, Color.White,
            CleanLightTokens.Hairline, 16.dp,
        )
        "frost" -> ChipStyle(
            FrostTokens.Ice, Color.Black,
            FrostTokens.Glass, MaterialTheme.colorScheme.onSurface,
            FrostTokens.FrostBorder, 16.dp,
        )
        else -> ChipStyle(
            MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.onPrimary,
            MaterialTheme.colorScheme.surface, MaterialTheme.colorScheme.onSurface,
            MaterialTheme.colorScheme.outline, 20.dp,
        )
    }
}

/**
 * Filter chips (Search redesign, Echo-style): a horizontally
 * scrolling row of pills — All / Songs / Artists / Albums /
 * Playlists / Videos — with a check on the selected one and NO
 * counts. A chip only appears when the search actually returned
 * results for it (tabs come from availableTabs()).
 */
@Composable
private fun SearchFilterChips(
    tabs: List<SearchTab>,
    selected: SearchTab,
    onSelect: (SearchTab) -> Unit,
) {
    val style = searchChipStyle()
    LazyRow(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(
            horizontal = DesignTokens.ScreenPadding,
            vertical = 8.dp,
        ),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(tabs, key = { it.name }) { tabOption ->
            val isSelected = tabOption == selected
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(style.corner))
                    .background(
                        if (isSelected) style.selectedFill else style.unselectedFill,
                    )
                    .border(
                        1.dp,
                        if (isSelected) style.selectedFill else style.unselectedBorder,
                        RoundedCornerShape(style.corner),
                    )
                    .clickable { onSelect(tabOption) }
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (isSelected) {
                    Icon(
                        Icons.Filled.Check,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = style.selectedText,
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                }
                Text(
                    tabOption.label,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = if (isSelected) {
                        style.selectedText
                    } else {
                        style.unselectedText
                    },
                )
            }
        }
    }
}

/**
 * One browse card (Search redesign, Echo-style): a colourful
 * gradient block with the real category name. The gradient is
 * YouTube's own per-category colour ([MoodCategory.stripeColor],
 * 1 Dec 2026) when the server sent one, else the name-derived
 * [BrowseCardGradient]. When the category page's first item has a
 * real thumbnail ([coverUrl], fetched lazily on visibility), the
 * photo covers the card with the name over a bottom scrim — the
 * cover the user asked for, never a faked photo.
 */
@Composable
private fun BrowseCard(
    category: MoodCategory,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    coverUrl: String? = null,
    onVisible: () -> Unit = {},
) {
    LaunchedEffect(category) { onVisible() }
    val (startArgb, endArgb) = BrowseCardGradient.gradientFor(category.name, category.stripeColor)
    val corner = when (LocalSkin.current.key) {
        "neon_grid" -> 4.dp
        "retro_cassette", "concert_stage", "waveform_live" -> 12.dp
        else -> 16.dp
    }
    Box(
        modifier = modifier
            .aspectRatio(1.8f)
            .clip(RoundedCornerShape(corner))
            .background(
                Brush.linearGradient(
                    listOf(Color(startArgb), Color(endArgb)),
                ),
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.BottomStart,
    ) {
        if (coverUrl != null) {
            AsyncImage(
                model = coverUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            // Bottom scrim so the name stays readable over the photo.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0f to Color.Transparent,
                            0.55f to Color.Black.copy(alpha = 0.55f),
                        ),
                    ),
            )
        }
        Text(
            category.name,
            style = MaterialTheme.typography.titleMedium.copy(
                fontWeight = FontWeight.Bold,
                shadow = Shadow(
                    color = Color.Black.copy(alpha = 0.45f),
                    offset = Offset(0f, 2f),
                    blurRadius = 6f,
                ),
            ),
            color = Color.White,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(14.dp),
        )
    }
}

/**
 * The Top result card (1 Dec 2026): YouTube's single best match
 * with its real cover art, bigger than a list row — the way YTM
 * and Echo present it. Tapping plays it like any song row.
 */
@Composable
private fun TopResultCard(
    track: Track,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.5f))
            .border(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f), RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AsyncImage(
            model = track.thumbnailUrl,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(72.dp)
                .clip(RoundedCornerShape(10.dp)),
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                track.title,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.Bold,
                ),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                if (track.artist.isBlank()) "Song" else "Song • ${track.artist}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
