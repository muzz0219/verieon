package com.mozammil.verieon

import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.lifecycleScope
import androidx.navigation.NavHostController
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.mozammil.verieon.BuildConfig
import com.mozammil.verieon.data.local.PreferencesStore
import com.mozammil.verieon.domain.backup.DriveAuthCallbackStore
import com.mozammil.verieon.ui.common.VerieonBottomSheet
import com.mozammil.verieon.ui.MainViewModel
import com.mozammil.verieon.ui.avatar.AvatarPickerDialog
import com.mozammil.verieon.ui.avatar.AvatarViewById
import com.mozammil.verieon.ui.navigation.OctaveNavHost
import com.mozammil.verieon.ui.navigation.Screen
import com.mozammil.verieon.ui.player.MiniPlayer
import com.mozammil.verieon.ui.player.NowPlayingScreen
import com.mozammil.verieon.ui.splash.SplashScreen
import com.mozammil.verieon.ui.theme.OctaveTheme
import com.mozammil.verieon.ui.ambient.AmbientPaletteStore
import com.mozammil.verieon.ui.ambient.AmbientPalettePublisher
import com.mozammil.verieon.ui.ambient.LocalAmbientStore
import com.mozammil.verieon.ui.aurora.AuroraHeading
import com.mozammil.verieon.ui.aurora.AuroraTokens
import com.mozammil.verieon.ui.cassette.CassetteHeading
import com.mozammil.verieon.ui.cassette.CassetteTokens
import com.mozammil.verieon.ui.concert.ConcertHeading
import com.mozammil.verieon.ui.concert.ConcertTokens
import com.mozammil.verieon.ui.cleanlight.CleanLightHeading
import com.mozammil.verieon.ui.cleanlight.CleanLightTokens
import com.mozammil.verieon.ui.deck.DeckHeading
import com.mozammil.verieon.ui.deck.DeckTokens
import com.mozammil.verieon.ui.frost.FrostHeading
import com.mozammil.verieon.ui.frost.FrostTokens
import com.mozammil.verieon.ui.neon.NeonHeading
import com.mozammil.verieon.ui.neon.NeonTokens
import com.mozammil.verieon.ui.orbit.OrbitHeading
import com.mozammil.verieon.ui.orbit.OrbitTokens
import com.mozammil.verieon.ui.vinyl.VinylHeading
import com.mozammil.verieon.ui.vinyl.VinylTokens
import com.mozammil.verieon.ui.waveform.WaveformHeading
import com.mozammil.verieon.ui.waveform.WaveformTokens
import com.mozammil.verieon.ui.skin.LocalSkin
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    /**
     * Ambient palette store (redesign Stage 1): the single source
     * of truth for "what colour is the music right now". Provided
     * to the whole tree via [LocalAmbientStore]; NowPlayingScreen
     * publishes into it, Home reads it.
     */
    @Inject
    lateinit var ambientStore: AmbientPaletteStore

    /**
     * Privacy (Echo #266, fix/privacy-backup): the screenshot block
     * is a live window flag, driven by the stored setting.
     */
    @Inject
    lateinit var preferencesStore: PreferencesStore

    /** Drive sign-in landing (Echo #283): stashes the OAuth code. */
    @Inject
    lateinit var driveCallbackStore: DriveAuthCallbackStore

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Privacy (Echo #266): FLAG_SECURE blocks screenshots and
        // screen recording while the setting is on. Applied live —
        // flipping the toggle takes effect without a restart.
        // (Collecting starts before the first frame; a corrupt
        // prefs file degrades to OFF via the store's safe read.)
        lifecycleScope.launch {
            preferencesStore.disableScreenshots.collect { disabled ->
                if (disabled) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                }
            }
        }
        // Drive sign-in landing (Echo #283): the browser returns via
        // verieon://drive-callback — stash the code for the Backup
        // ViewModel and route to Settings, where it is exchanged.
        handleDriveCallback(intent)
        // Hotfix 2.3 — start the playback service at app launch
        // (Echo: the service is created eagerly, not on first play).
        // The service builds the MediaSession in onCreate, so the
        // session — and Media3's foreground protection once playback
        // starts — exists before the first frame renders. A failure
        // here must never break launch: playback still works, the
        // session just appears later via a controller connection.
        runCatching {
            startService(
                Intent(this, com.mozammil.verieon.domain.player.PlaybackService::class.java),
            )
        }
        setContent {
            val viewModel: MainViewModel = hiltViewModel()
            val accentKey by viewModel.accentColor.collectAsState()
            // Redesign Stage 1: the active skin themes the whole app
            // (background / surface) and is provided to every screen
            // via LocalSkin, so a tap in Settings → Appearance
            // applies immediately everywhere.
            val skin by viewModel.skin.collectAsState()
            // Slice 2.3 (N2): a download notification tap carries
            // octave_route=downloads — open that screen on start.
            // Integrations: verieon:// deep links (listen-together /
            // playlist) land here the same way.
            LaunchedEffect(Unit) {
                intent?.getStringExtra("octave_route")?.let { route ->
                    viewModel.pendingRoute.value = route
                }
                deepLinkRoute(intent)?.let { route ->
                    viewModel.pendingRoute.value = route
                }
            }
            OctaveTheme(accentKey = accentKey, skin = skin) {
                androidx.compose.runtime.CompositionLocalProvider(
                    LocalSkin provides skin,
                    LocalAmbientStore provides ambientStore,
                ) {
                    OctaveAppContent(viewModel = viewModel)
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        // Drive sign-in landing while the app is already alive.
        handleDriveCallback(intent)
        // The activity is already alive (notification tap while the
        // app runs): hand the route to the same flow the composable
        // collects, so it navigates exactly like a cold start.
        intent.getStringExtra("octave_route")?.let { route ->
            androidx.lifecycle.ViewModelProvider(this)[MainViewModel::class.java]
                .pendingRoute.value = route
        }
        deepLinkRoute(intent)?.let { route ->
            androidx.lifecycle.ViewModelProvider(this)[MainViewModel::class.java]
                .pendingRoute.value = route
        }
    }
}

/**
 * Drive sign-in landing (Echo #283, fix/privacy-backup): stash a
 * `verieon://drive-callback?code=…&state=…` code for the Backup
 * ViewModel to exchange. Called from onCreate + onNewIntent.
 */
private fun MainActivity.handleDriveCallback(intent: Intent?) {
    val uri = intent?.data ?: return
    if (uri.scheme != "verieon" || uri.host != "drive-callback") return
    uri.getQueryParameter("code")?.let { code ->
        driveCallbackStore.offer(code, uri.getQueryParameter("state"))
    }
}

/**
 * Verieon deep links (integrations, 30 Nov 2026):
 * `verieon://listen-together/<CODE>` → the Listen Together room;
 * `verieon://playlist/<CODE>` → the playlist import screen with
 * the share code prefilled. Anything else is not a Verieon link.
 *
 * Privacy / Backup (fix/privacy-backup, 1 Dec 2026):
 * `verieon://drive-callback?code=…&state=…` → Settings, where the
 * Backup ViewModel exchanges the code (the code itself is stashed
 * by [handleDriveCallback], not carried in the route).
 */
internal fun deepLinkRoute(intent: Intent?): String? {
    val uri = intent?.data ?: return null
    if (uri.scheme != "verieon") return null
    if (uri.host == "drive-callback") return Screen.Settings.route
    val code = uri.lastPathSegment?.takeIf { it.isNotBlank() } ?: return null
    return when (uri.host) {
        "listen-together" -> "listen/$code"
        "playlist" -> "playlist_import?code=$code"
        else -> null
    }
}

/**
 * One activity, one nav graph. The bottom navigation is a floating pill
 * (ARCHITECTURE.md §5, §11): an opaque pill container floating above
 * the bottom edge, icons only — Home / Search / Library, nothing else.
 * The mini-player is DOCKED into that same pill (Slice 2.3e rework):
 * one bottom chrome element, the player row above the tabs, no gap,
 * no second floating card — so no menu can ever overlap it.
 *
 * Player as bottom sheet (Stage 2 follow-up, ARCHITECTURE.md §2/§5):
 * there is no `player` nav route any more. Tapping the mini-player
 * — or any track row, anywhere — opens the player as a full-height
 * `ModalBottomSheet` hosted here ([NowPlayingScreen] is the sheet
 * content, unchanged apart from its hosting). While the sheet is
 * open the pill + top bar slide away with it (the chrome hides), so
 * the sheet owns the screen; Back collapses the sheet back to the
 * mini-player and never exits the app (the sheet's own back/drag
 * handling plus the in-player back arrow, which animates the sheet
 * closed before clearing the state). The queue lives inside the
 * sheet — the same Up-next sheet the player already had.
 * Pill + mini-player hide on the Settings screen too.
 *
 * Settings placement (Slice 2.3e rework, REA-verified Echo flow —
 * `echo-interface-rea.md` §1.1): NO pill overflow (the ⋮ popup that
 * floated over the mini-player is deleted and stays deleted), NO
 * Library row (the f572571 placement is removed by this rework).
 * Instead: a pinned top bar on Home / Library (title left, History +
 * Stats actions, circular gear at the far right) → gear opens a
 * full-width bottom sheet (App group: Settings + About + Updates) →
 * the full Settings route. Verieon has no sign-in, so the gear is
 * always a gear — no account photo, no Account group in the sheet.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun OctaveAppContent(viewModel: MainViewModel) {
    val navController: NavHostController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    val isSettingsRoute = currentRoute == Screen.Settings.route

    val currentTrack by viewModel.currentTrack.collectAsState()
    // Verdict safeguard (30 Nov 2026): the skin flow is traced
    // end to end — Settings writes the key to DataStore, MainViewModel
    // exposes it as a StateFlow, setContent provides it via LocalSkin,
    // and NowPlayingScreen switches on LocalSkin.current inside this
    // same composition (ModalBottomSheet content inherits locals) —
    // so the player DOES follow the active skin, and the Deck-selected
    // / Aurora-shown screenshots are sequencing between taps. Even
    // so, the sheet content is keyed on the skin: a skin change
    // while the sheet is open rebuilds the player from scratch, so
    // it can never render a stale skin.
    val skinKey by viewModel.skin.collectAsState()
    // Choosable avatar (organisation pass, 30 Nov 2026): the
    // bottom-left Profile tab shows the chosen avatar instead of
    // the plain person icon, in every skin.
    val avatarId by viewModel.avatarId.collectAsState()
    val avatarChosen by viewModel.avatarChosen.collectAsState()
    // The name the user typed when picking their avatar (Style B, 30 Nov 2026).
    val userName by viewModel.userName.collectAsState()
    // Player as bottom sheet (Stage 2 follow-up): the sheet state
    // lives on the activity-scoped MainViewModel, so the
    // mini-player, every track row (via OctaveNavHost) and this
    // host all open/collapse the same sheet. While it is open the
    // pill + top bar slide away — the sheet owns the screen.
    val playerSheetExpanded by viewModel.playerSheetState.expanded.collectAsState()
    val showChrome = !isSettingsRoute && !playerSheetExpanded
    val showMiniPlayer = showChrome && currentTrack != null

    // The sheet's own state: skipPartiallyExpanded so it opens
    // fully expanded, never half. Programmatic collapse (the
    // in-player back arrow) animates hide() first and clears the
    // state only when the slide-down finishes — the sheet never
    // vanishes mid-animation. Drag-down / scrim / system Back go
    // through onDismissRequest, which the sheet already animated.
    val playerBottomSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val sheetScope = rememberCoroutineScope()
    fun collapsePlayerSheet() {
        sheetScope.launch { playerBottomSheetState.hide() }.invokeOnCompletion {
            if (!playerBottomSheetState.isVisible) viewModel.playerSheetState.collapse()
        }
    }

    // Top bar (Echo parity, §1.2): only on the top-level screens
    // that have one — Home and Library. Search has its own search
    // bar; detail screens have their own headers.
    val isHomeRoute = currentRoute == Screen.Home.route
    val isLibraryRoute = currentRoute == Screen.Library.route
    val showTopBar = showChrome && (isHomeRoute || isLibraryRoute)
    val topBarTitle = if (isLibraryRoute) "Library" else "Verieon"

    // Settings bottom sheet (Echo parity, §1.1): a full-width modal
    // sheet above nav + mini-player, never a floating popup.
    var showSettingsSheet by rememberSaveable { mutableStateOf(false) }

    // Slice 2.3 (N2): a pending deep-link route (from a download
    // notification tap) navigates once, then clears.
    val pendingRoute by viewModel.pendingRoute.collectAsState()
    LaunchedEffect(pendingRoute) {
        val route = pendingRoute ?: return@LaunchedEffect
        navController.navigate(route) { launchSingleTop = true }
        viewModel.pendingRoute.value = null
    }

    // Splash (Rule 0.7): shown on cold start only, over the app content
    // so Home starts loading behind it. The splash hides when its own
    // animation clock completes (~4.0 s: phases 0–2.5 s + 1.5 s hold) —
    // the hide is driven by animation completion, never a separate
    // delay, so it cannot race the credit fade-in (the 2.3b bug).
    //
    // Hotfix 2.1: plain remember, NOT rememberSaveable. A saved
    // showSplash=false restored after a process death (relaunch from
    // Recents after a crash) skipped the intro entirely — the user's
    // "name gets skipped most of the time" complaint. Every fresh
    // process now plays the full intro; warm resume stays instant
    // because the composition is alive and showSplash is already false.
    var showSplash by remember { mutableStateOf(true) }

    // Bottom space for the floating chrome so content never slides
    // underneath it. Library rebuild (30 Nov 2026): the chrome is
    // TWO separate floating pills again (Echo-like) — the frosted
    // mini-player pill (~48 dp, polish build) above the rounded nav
    // bar (~64 dp), with a 4 dp gap and a 12 dp bottom margin.
    // Playing: 12 + 64 + 4 + 48 + 10 clearance = 138 dp.
    // Not playing: 12 + 64 + 12 clearance = 88 dp.
    val bottomPadding = when {
        showMiniPlayer -> 138.dp
        showChrome -> 88.dp
        else -> 0.dp
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // Redesign Stage 2b, item 11: the always-on ambient
        // publisher. Home must follow the playing song even when the
        // player sheet was never opened — this publishes the current
        // track's palette from the app root, unconditionally.
        AmbientPalettePublisher()

        OctaveNavHost(
            navController = navController,
            playerManager = viewModel.playerManager,
            onOpenPlayer = { viewModel.playerSheetState.open() },
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    top = if (showTopBar) 64.dp else 0.dp,
                    bottom = bottomPadding,
                ),
        )

        // Library rebuild (30 Nov 2026): the Library top bar gets
        // Echo's people icon, opening the avatar picker as a manual
        // action (local state only — never dismissAvatarPicker(),
        // which marks the first-run choice done).
        var showAvatarPicker by remember { mutableStateOf(false) }
        if (showTopBar) {
            OctaveTopBar(
                title = topBarTitle,
                onHistoryClick = { navController.navigate(Screen.History.route) },
                onStatsClick = { navController.navigate(Screen.Stats.route) },
                onSettingsClick = { showSettingsSheet = true },
                onPeopleClick = if (isLibraryRoute) {
                    { showAvatarPicker = true }
                } else {
                    null
                },
                modifier = Modifier.align(Alignment.TopCenter),
            )
        }

        // Polish build (30 Nov 2026): the mini-player is a
        // SEPARATE floating frosted pill above the nav (Echo-like),
        // not docked into the nav Surface. Its bottom sits 4 dp
        // above the nav bar — tight enough that the two read as
        // one chrome system, not two floating cards: 12 (bottom
        // margin) + 64 (nav) + 4 gap.
        if (showMiniPlayer) {
            MiniPlayer(
                viewModel = viewModel,
                onClick = { viewModel.playerSheetState.open() },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 80.dp),
            )
        }

        if (showChrome) {
            FloatingPillNav(
                currentRoute = currentRoute,
                onTabClick = { screen ->
                    navController.navigate(screen.route) {
                        popUpTo(Screen.Home.route) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                },
                // Redesign Stage 2b, item 5: the mockup's 4th tab.
                // Verieon has no sign-in, so there is no profile
                // screen to navigate to — the tab opens the App
                // sheet (Settings + About + Updates), the app's
                // account/about hub and the closest existing
                // destination. It is an action, never a selected tab.
                onProfileClick = { showSettingsSheet = true },
                // Organisation pass (30 Nov 2026): the Profile tab
                // shows the chosen avatar, not the plain person icon.
                profileAvatar = {
                    AvatarViewById(id = avatarId, size = 28.dp)
                },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth(0.92f)
                    .padding(bottom = 12.dp),
            )
        }

        // Manual avatar-picker open from the Library top bar (see
        // above): local state only, so it can open any number of
        // times and never touches the first-run choice flag.
        if (showAvatarPicker) {
            AvatarPickerDialog(
                currentId = avatarId,
                currentName = userName,
                onConfirm = { id, name ->
                    viewModel.setAvatarAndName(id, name)
                    showAvatarPicker = false
                },
                onDismiss = { showAvatarPicker = false },
            )
        }

        if (showSettingsSheet) {
            SettingsBottomSheet(
                onDismiss = { showSettingsSheet = false },
                onSettingsClick = {
                    showSettingsSheet = false
                    navController.navigate(Screen.Settings.route)
                },
                onAboutClick = {
                    // About lives inside the Settings screen
                    // (Settings → About section, with the same
                    // version + credit) — one destination, no
                    // separate About screen yet.
                    showSettingsSheet = false
                    navController.navigate(Screen.Settings.route)
                },
                onUpdatesClick = {
                    showSettingsSheet = false
                    navController.navigate(Screen.Updates.route)
                },
            )
        }

        // First-run avatar picker (organisation pass, 30 Nov 2026):
        // shown once, after the splash, on the first run ever. Both
        // exits mark the choice done — picking stores the avatar,
        // dismissing stores the default — and PreferencesStore never
        // writes avatarChosen back to false, so this popup can never
        // appear again, ever.
        if (!avatarChosen && !showSplash) {
            AvatarPickerDialog(
                currentId = avatarId,
                currentName = userName,
                onConfirm = { id, name -> viewModel.setAvatarAndName(id, name) },
                onDismiss = { viewModel.dismissAvatarPicker() },
            )
        }

        // Player as bottom sheet (Stage 2 follow-up): the full
        // player, hosted here — not a nav route. NowPlayingScreen
        // is the sheet content (thin switch over the three styles,
        // unchanged); its back arrow collapses the sheet with the
        // slide-down animation above. Drag-down, scrim tap and
        // system Back dismiss through onDismissRequest — Back never
        // exits the app from the player, it returns to the
        // mini-player. The queue / lyrics / karaoke / Timer / EQ
        // sheets the player already opens stay nested inside it.
        if (playerSheetExpanded) {
            ModalBottomSheet(
                onDismissRequest = { viewModel.playerSheetState.collapse() },
                sheetState = playerBottomSheetState,
            ) {
                androidx.compose.runtime.key(skinKey.key) {
                    NowPlayingScreen(
                        onBack = { collapsePlayerSheet() },
                    )
                }
            }
        }

        if (showSplash) {
            SplashScreen(
                onFinished = { showSplash = false },
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/**
 * Pinned top bar (Slice 2.3e rework, Echo §1.2): screen title left,
 * History + Stats actions, circular gear at the far right. Transparent
 * — the content scrolls underneath it; the NavHost carries matching
 * top padding so the first row never hides under it.
 *
 * `internal` (not private) so the regression test can compose it.
 */
@Composable
internal fun OctaveTopBar(
    title: String,
    onHistoryClick: () -> Unit,
    onStatsClick: () -> Unit,
    onSettingsClick: () -> Unit,
    // Library rebuild (30 Nov 2026): Echo's people icon, Library
    // only — opens the avatar picker. Null (Home) hides the icon.
    onPeopleClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    // Redesign Stage 2b, item 10: under Aurora the "Verieon" title is
    // the gold serif wordmark (AuroraHeading), never plain text.
    // Other skins keep the plain title until their own stages build
    // their heading (item 12 — each skin gets its own treatment).
    // The title is "Verieon" on Home and "Library" on Library; only
    // the Home wordmark is restyled — the Library title stays plain
    // text so the screen name never reads as the brand.
    val isAurora = LocalSkin.current.key == "aurora"
    val isOrbit = LocalSkin.current.key == "orbit"
    val isDeck = LocalSkin.current.key == "deck"
    val isVinyl = LocalSkin.current.key == "vinyl_flow"
    val isCassette = LocalSkin.current.key == "retro_cassette"
    val isConcert = LocalSkin.current.key == "concert_stage"
    val isNeon = LocalSkin.current.key == "neon_grid"
    val isCleanLight = LocalSkin.current.key == "clean_light"
    val isWaveform = LocalSkin.current.key == "waveform_live"
    val isFrost = LocalSkin.current.key == "frost"
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (isAurora && title == "Verieon") {
            AuroraHeading(modifier = Modifier.weight(1f))
        } else if (isOrbit && title == "Verieon") {
            OrbitHeading(modifier = Modifier.weight(1f))
        } else if (isDeck && title == "Verieon") {
            DeckHeading(modifier = Modifier.weight(1f))
        } else if (isVinyl && title == "Verieon") {
            VinylHeading(modifier = Modifier.weight(1f))
        } else if (isCassette && title == "Verieon") {
            CassetteHeading(modifier = Modifier.weight(1f))
        } else if (isConcert && title == "Verieon") {
            ConcertHeading(modifier = Modifier.weight(1f))
        } else if (isNeon && title == "Verieon") {
            NeonHeading(modifier = Modifier.weight(1f))
        } else if (isCleanLight && title == "Verieon") {
            CleanLightHeading(modifier = Modifier.weight(1f))
        } else if (isWaveform && title == "Verieon") {
            WaveformHeading(modifier = Modifier.weight(1f))
        } else if (isFrost && title == "Verieon") {
            FrostHeading(modifier = Modifier.weight(1f))
        } else {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge.copy(
                    fontWeight = FontWeight.Bold,
                ),
                modifier = Modifier.weight(1f),
            )
        }
        IconButton(onClick = onHistoryClick) {
            Icon(
                imageVector = Icons.Filled.History,
                contentDescription = "History",
            )
        }
        IconButton(onClick = onStatsClick) {
            Icon(
                imageVector = Icons.Filled.BarChart,
                contentDescription = "Stats",
            )
        }
        // Echo's people icon (Library only): the avatar picker.
        if (onPeopleClick != null) {
            IconButton(onClick = onPeopleClick) {
                Icon(
                    imageVector = Icons.Filled.People,
                    contentDescription = "Profile",
                )
            }
        }
        // Circular gear, far right — the app's single Settings entry
        // point (Verieon has no sign-in, so always a gear, never an
        // account photo). The border makes the circle read as a
        // button, not a stray icon. Under Aurora it is the mockup's
        // circular profile avatar (gold ring, person mark) — same
        // destination (the Settings / About sheet), same
        // contentDescription so the regression test still holds.
        Surface(
            modifier = Modifier.size(40.dp),
            shape = CircleShape,
            tonalElevation = 4.dp,
            border = BorderStroke(
                1.dp,
                if (isAurora) {
                    AuroraTokens.GoldBorder
                } else {
                    MaterialTheme.colorScheme.outlineVariant
                },
            ),
            color = if (isAurora) {
                Color.White.copy(alpha = 0.10f)
            } else {
                MaterialTheme.colorScheme.surface
            },
        ) {
            IconButton(onClick = onSettingsClick) {
                Icon(
                    imageVector = if (isAurora) {
                        Icons.Filled.Person
                    } else {
                        Icons.Filled.Settings
                    },
                    contentDescription = "Settings",
                    tint = if (isAurora) AuroraTokens.GoldText else Color.Unspecified,
                )
            }
        }
    }
}

/**
 * The Settings/Account sheet (Slice 2.3e rework, Echo §1.1): a
 * full-width bottom sheet with a drag handle — a modal layer above
 * nav + mini-player, never a floating popup. App group only: no
 * Account group until sign-in exists (4.2a) — no fake login rows.
 *
 * `internal` (not private) so the regression test can compose it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SettingsBottomSheet(
    onDismiss: () -> Unit,
    onSettingsClick: () -> Unit,
    onAboutClick: () -> Unit,
    onUpdatesClick: () -> Unit,
) {
    // Polish build (30 Nov 2026): every sheet goes through the
    // shared VerieonBottomSheet — explicit full-expand state,
    // drag handle, spring entrance — so this sheet can never
    // again pop in with "no motion, nothing".
    VerieonBottomSheet(onDismissRequest = onDismiss) {
        SettingsSheetContent(
            onSettingsClick = onSettingsClick,
            onAboutClick = onAboutClick,
            onUpdatesClick = onUpdatesClick,
        )
    }
}

/** The sheet's rows, without the sheet — testable without a dialog. */
@Composable
internal fun SettingsSheetContent(
    onSettingsClick: () -> Unit,
    onAboutClick: () -> Unit,
    onUpdatesClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .padding(bottom = 32.dp),
    ) {
        Text(
            text = "App",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(vertical = 8.dp),
        )
        SettingsSheetRow(
            icon = Icons.Filled.Settings,
            title = "Settings",
            description = "Playback, downloads & more",
            onClick = onSettingsClick,
        )
        SettingsSheetRow(
            icon = Icons.Filled.Info,
            title = "About",
            description = "Verieon, tuned by Mozammil Siddiqui",
            trailingText = "v${BuildConfig.VERSION_NAME}",
            onClick = onAboutClick,
        )
        SettingsSheetRow(
            icon = Icons.Filled.SystemUpdate,
            title = "Updates",
            description = "Check for a new version",
            onClick = onUpdatesClick,
        )
    }
}

@Composable
private fun SettingsSheetRow(
    icon: ImageVector,
    title: String,
    description: String,
    trailingText: String? = null,
    onClick: () -> Unit,
) {
    // The whole row is the tap target (merged semantics: the title
    // text and the click live on one node, like IconButton does for
    // its icon — also what the regression test clicks).
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {}
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(start = 16.dp),
        ) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(
                text = description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (trailingText != null) {
            Text(
                text = trailingText,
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
 * The floating pill nav: Home / Search / Library, plus Profile.
 *
 * Slice 2.3e: the ⋮ overflow + Settings DropdownMenu that used to live
 * here is deleted. Its popup floated over the mini-player on the user's
 * phone and no offset could fix a broken pattern, so the pattern is
 * gone: this composable must never contain a DropdownMenu, Popup or
 * overflow button again (see PillNavRegressionTest — a red test blocks
 * anyone re-adding it). Settings lives in the top-bar gear → bottom
 * sheet → Settings page (REA §1.1).
 *
 * Redesign Stage 2b, item 5: the mockup's 4th tab, Profile, opens
 * the App sheet (Settings + About + Updates) — Verieon has no
 * sign-in, so there is no profile screen to navigate to, and the
 * sheet is the closest existing destination. It is an action tab:
 * it never shows as selected and never navigates.
 *
 * Library rebuild (30 Nov 2026): the mini-player is NO LONGER
 * docked into this pill — it is a separate floating frosted pill
 * above the nav (Echo-like), hosted by MainActivity, with a clear
 * 8 dp gap. This composable is tabs only: Home / Search / Library
 * + the Profile action. The old [miniPlayerContent] parameter is
 * deleted; see PillNavRegressionTest for the updated contract.
 *
 * `internal` (not private) so the regression test can compose it.
 */
@Composable
internal fun FloatingPillNav(
    currentRoute: String?,
    onTabClick: (Screen) -> Unit,
    onProfileClick: () -> Unit = {},
    // Organisation pass (30 Nov 2026): the chosen avatar, rendered
    // in the bottom-left Profile slot instead of the plain icon.
    // Null keeps the plain person icon (e.g. the regression test).
    profileAvatar: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val tabs = listOf(
        Triple(Screen.Home, "Home", Icons.Filled.Home),
        Triple(Screen.Search, "Search", Icons.Filled.Search),
        Triple(Screen.Library, "Library", Icons.Filled.LibraryMusic),
    )

    // Redesign Stage 2, Aurora: the pill nav (with the docked
    // mini-player above its tabs) is the same frosted glass as the
    // mini-player pill — translucent over the aurora, not opaque.
    // Stage 3: Orbit gets a near-black surface with a gold hairline
    // border; Deck gets a felt surface with a gold hairline border.
    // Stage 4: Vinyl gets its warm dark surface with an amber
    // hairline; Cassette its dark brown surface with an orange
    // hairline.
    // Stage 4: the four new skins use their own surface + a hairline
    // border in their accent colour, so the pill follows the skin.
    val isAurora = LocalSkin.current.key == "aurora"
    val isOrbit = LocalSkin.current.key == "orbit"
    val isDeck = LocalSkin.current.key == "deck"
    val isVinyl = LocalSkin.current.key == "vinyl_flow"
    val isCassette = LocalSkin.current.key == "retro_cassette"
    val isConcert = LocalSkin.current.key == "concert_stage"
    val isNeon = LocalSkin.current.key == "neon_grid"
    val isCleanLight = LocalSkin.current.key == "clean_light"
    val isWaveform = LocalSkin.current.key == "waveform_live"
    val isFrost = LocalSkin.current.key == "frost"
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(32.dp),
        color = if (isAurora) {
            Color.White.copy(alpha = 0.10f)
        } else if (isOrbit) {
            OrbitTokens.Background
        } else if (isDeck) {
            DeckTokens.Felt
        } else if (isVinyl) {
            VinylTokens.Background
        } else if (isCassette) {
            CassetteTokens.Background
        } else if (isConcert) {
            ConcertTokens.Background
        } else if (isNeon) {
            NeonTokens.Surface
        } else if (isCleanLight) {
            CleanLightTokens.Surface
        } else if (isWaveform) {
            WaveformTokens.Surface
        } else if (isFrost) {
            FrostTokens.Surface
        } else {
            MaterialTheme.colorScheme.surface
        },
        // Organisation pass (30 Nov 2026, audit V3): the chrome gets
        // lighter — elevation 8 → 4 dp, accent border alpha
        // 0.55 → 0.35 — so the floating nav stops reading as a heavy
        // slab. (Library rebuild: the mini-player is a separate pill
        // above this bar, no longer docked into it.)
        tonalElevation = 4.dp,
        shadowElevation = 4.dp,
        border = BorderStroke(
            1.dp,
            if (isAurora) {
                Color.White.copy(alpha = 0.22f)
            } else if (isOrbit || isDeck) {
                OrbitTokens.Gold.copy(alpha = 0.35f)
            } else if (isVinyl) {
                VinylTokens.Amber.copy(alpha = 0.35f)
            } else if (isCassette) {
                CassetteTokens.Orange.copy(alpha = 0.35f)
            } else if (isConcert) {
                ConcertTokens.Red.copy(alpha = 0.35f)
            } else if (isNeon) {
                NeonTokens.Cyan.copy(alpha = 0.35f)
            } else if (isCleanLight) {
                CleanLightTokens.Hairline
            } else if (isWaveform) {
                WaveformTokens.Green.copy(alpha = 0.35f)
            } else if (isFrost) {
                FrostTokens.Ice.copy(alpha = 0.35f)
            } else {
                MaterialTheme.colorScheme.outlineVariant
            },
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
                tabs.forEach { (screen, label, icon) ->
                    PillNavItem(
                        icon = icon,
                        label = label,
                        selected = currentRoute == screen.route ||
                            (currentRoute?.startsWith(screen.route) == true),
                        onClick = { onTabClick(screen) },
                        isOrbit = isOrbit,
                        isDeck = isDeck,
                        isConcert = isConcert,
                        modifier = Modifier.weight(1f),
                    )
                }
                // Profile (Stage 2b, item 5): the mockup's 4th tab.
                // An action, never selected — it opens the App sheet.
                // Organisation pass (30 Nov 2026): shows the chosen
                // avatar instead of the plain person icon.
                PillNavItem(
                    icon = Icons.Filled.Person,
                    label = "Profile",
                    selected = false,
                    onClick = onProfileClick,
                    avatarContent = profileAvatar,
                    modifier = Modifier.weight(1f),
                )
            }
    }
}
@Composable
private fun PillNavItem(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    isOrbit: Boolean = false,
    isDeck: Boolean = false,
    isConcert: Boolean = false,
    // Organisation pass (30 Nov 2026): when set, this renders in
    // place of [icon] — the chosen avatar in the Profile slot.
    avatarContent: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    // Selected tab gets a filled capsule so the active destination is
    // obvious at a glance (Slice 2.1b pill polish).
    // Stage 3: Orbit and Deck speak their own nav language — labels
    // under the icons (both mockups show them), gold for the active
    // tab, grey for the rest. Orbit's active icon sits in a gold
    // ring (circular language); Deck's sits on a gold-bordered chip
    // (card language). Stage 4: Concert does the same with a red
    // spotlight ring. Aurora and the default keep the icon-only
    // capsule exactly as before.
    if (isOrbit || isDeck || isConcert) {
        val accent = if (isConcert) ConcertTokens.Red else OrbitTokens.Gold
        Column(
            modifier = modifier,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            IconButton(
                onClick = onClick,
                modifier = Modifier.then(
                    if (selected && (isOrbit || isConcert)) {
                        Modifier
                            .border(1.5.dp, accent, CircleShape)
                            .padding(2.dp)
                    } else if (selected) {
                        Modifier
                            .background(
                                DeckTokens.CardSurface,
                                RoundedCornerShape(12.dp),
                            )
                            .border(1.dp, accent, RoundedCornerShape(12.dp))
                            .padding(horizontal = 6.dp)
                    } else {
                        Modifier
                    },
                ),
            ) {
                // The avatar keeps the tab's content description so
                // the pill regression test still finds "Profile".
                if (avatarContent != null) {
                    Box(
                        modifier = Modifier.semantics {
                            contentDescription = label
                        },
                        contentAlignment = Alignment.Center,
                    ) { avatarContent() }
                } else {
                    Icon(
                        imageVector = icon,
                        contentDescription = label,
                        tint = if (selected) {
                            accent
                        } else {
                            Color.White.copy(alpha = 0.55f)
                        },
                    )
                }
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                color = if (selected) {
                    accent
                } else {
                    Color.White.copy(alpha = 0.55f)
                },
            )
        }
        return
    }
    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center,
    ) {
        IconButton(
            onClick = onClick,
            modifier = Modifier
                .then(
                    if (selected) {
                        Modifier
                            .background(
                                color = MaterialTheme.colorScheme.primaryContainer,
                                shape = RoundedCornerShape(20.dp),
                            )
                            .padding(horizontal = 8.dp)
                    } else Modifier
                ),
        ) {
            if (avatarContent != null) {
                Box(
                    modifier = Modifier.semantics {
                        contentDescription = label
                    },
                    contentAlignment = Alignment.Center,
                ) { avatarContent() }
            } else {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = if (selected) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
        }
    }
}
