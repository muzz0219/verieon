package com.mozammil.verieon

import android.app.Activity
import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.core.content.ContextCompat
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import com.mozammil.verieon.data.account.AccountRepository
import com.mozammil.verieon.data.innertube.ArtworkUrls
import com.mozammil.verieon.data.innertube.UpdateInfo
import com.mozammil.verieon.diagnostics.AppUpdater
import com.mozammil.verieon.diagnostics.UpdatePopupGate
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.lifecycleScope
import androidx.navigation.NavHostController
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import coil.compose.AsyncImage
import com.mozammil.verieon.BuildConfig
import com.mozammil.verieon.model.AppFont
import com.mozammil.verieon.model.Track
import com.mozammil.verieon.model.densityScaleFor
import com.mozammil.verieon.data.local.PreferencesStore
import com.mozammil.verieon.domain.backup.DriveAuthCallbackStore
import com.mozammil.verieon.diagnostics.CrashLog
import com.mozammil.verieon.ui.common.SkinWashBackground
import com.mozammil.verieon.ui.common.VerieonBottomSheet
import com.mozammil.verieon.ui.MainViewModel
import com.mozammil.verieon.ui.appearance.CustomFontStore
import com.mozammil.verieon.ui.theme.DisplayFont
import com.mozammil.verieon.ui.theme.VerieonSans
import com.mozammil.verieon.ui.avatar.AvatarPickerDialog
import com.mozammil.verieon.ui.avatar.AvatarViewById
import com.mozammil.verieon.ui.navigation.OctaveNavHost
import com.mozammil.verieon.ui.navigation.Screen
import com.mozammil.verieon.ui.player.MiniPlayer
import com.mozammil.verieon.ui.player.NowPlayingScreen
import com.mozammil.verieon.ui.player.PlayerTab
import com.mozammil.verieon.ui.platform.DynamicIslandPill
import com.mozammil.verieon.ui.splash.SplashGate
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
import com.mozammil.verieon.ui.ytmusic.YtMusicHeading
import com.mozammil.verieon.ui.ytmusic.YtMusicTokens
import com.mozammil.verieon.ui.skin.LocalSkin
import com.mozammil.verieon.ui.skin.SkinChooser
import com.mozammil.verieon.ui.spotify.SpotifyTokens
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.delay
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

    /** Account system (fix/account-system): receives the Google OAuth redirect. */
    @Inject
    lateinit var accountRepository: AccountRepository

    /**
     * Privacy (Echo #266, fix/privacy-backup): the screenshot block
     * is a live window flag, driven by the stored setting.
     */
    @Inject
    lateinit var preferencesStore: PreferencesStore

    /** Drive sign-in landing (Echo #283): stashes the OAuth code. */
    @Inject
    lateinit var driveCallbackStore: DriveAuthCallbackStore

    /**
     * In-app updater (1 Dec 2026): the fresh-start update popup.
     * Injected here (not via MainViewModel) because the popup lives
     * in the activity's own composition, next to the splash and the
     * first-run avatar picker.
     */
    @Inject
    lateinit var appUpdater: AppUpdater

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Account system: the browser redirects Google sign-in here
        // (com.mozammil.verieon:/oauth2redirect?code=…). Hand the
        // code to the repository, which exchanges it for tokens.
        handleOAuthIntent(intent)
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
        // YouTube links (20 Dec 2026): a tapped/shared YouTube link
        // cold-starts here — play the song in Verieon's player.
        handleYouTubeIntent(intent)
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
            // Appearance core (Dec 2026): theme mode, pure black,
            // dynamic colour, monochrome, font, density, refresh
            // rate, default tab, slim nav — all live from DataStore.
            val themeMode by viewModel.themeMode.collectAsState()
            val followSystem by viewModel.followSystemTheme.collectAsState()
            val pureBlack by viewModel.pureBlack.collectAsState()
            val pureBlackMiniPlayer by viewModel.pureBlackMiniPlayer.collectAsState()
            val dynamicColor by viewModel.dynamicColor.collectAsState()
            val monochrome by viewModel.monochromeTheme.collectAsState()
            val appFont by viewModel.appFont.collectAsState()
            val customFontName by viewModel.customFontName.collectAsState()
            val slimNav by viewModel.slimNavBar.collectAsState()
            val densityKey by viewModel.densityScale.collectAsState()
            val highRefreshRate by viewModel.highRefreshRate.collectAsState()
            val context = LocalContext.current
            // The font families for the chosen app font. CUSTOM reads
            // the imported file; a missing/unreadable file falls back
            // to the Verieon look (see CustomFontStore).
            val (bodyFont, displayFont) = remember(appFont, customFontName) {
                when (appFont) {
                    AppFont.SYSTEM -> FontFamily.Default to FontFamily.Default
                    AppFont.SERIF -> DisplayFont to DisplayFont
                    AppFont.CUSTOM -> {
                        val custom = CustomFontStore.loadFontFamily(context)
                        if (custom != null) custom to custom else {
                            FontFamily.Default to DisplayFont
                        }
                    }
                    AppFont.VERIEON -> VerieonSans to DisplayFont
                }
            }
            // High refresh rate (Dec 2026): prefer the display's
            // fastest mode while on; off caps at the 60 Hz mode.
            // Re-applies whenever the setting changes.
            LaunchedEffect(highRefreshRate) {
                (context as? Activity)?.let { applyRefreshRate(it, highRefreshRate) }
            }
            // Density scale (Dec 2026): multiplies dp density and
            // font scale together, so 85% is a genuinely more
            // compact UI, not just smaller text.
            val baseDensity = LocalDensity.current
            val densityScale = densityScaleFor(densityKey)
            val scaledDensity = remember(baseDensity, densityScale) {
                Density(
                    density = baseDensity.density * densityScale,
                    fontScale = baseDensity.fontScale * densityScale,
                )
            }
            // Slice 2.3 (N2): a download notification tap carries
            // octave_route=downloads — open that screen on start.
            // Integrations: verieon:// deep links (listen-together /
            // playlist) land here the same way.
            LaunchedEffect(Unit) {
                allowedOctaveRoute(intent?.getStringExtra("octave_route"))?.let { route ->
                    viewModel.pendingRoute.value = route
                }
                deepLinkRoute(intent)?.let { route ->
                    viewModel.pendingRoute.value = route
                }
            }
            OctaveTheme(
                accentKey = accentKey,
                skin = skin,
                themeMode = themeMode,
                followSystem = followSystem,
                pureBlack = pureBlack,
                dynamicColor = dynamicColor,
                monochrome = monochrome,
                bodyFontFamily = bodyFont,
                displayFontFamily = displayFont,
            ) {
                androidx.compose.runtime.CompositionLocalProvider(
                    LocalSkin provides skin,
                    LocalAmbientStore provides ambientStore,
                    LocalDensity provides scaledDensity,
                ) {
                    OctaveAppContent(
                        viewModel = viewModel,
                        appUpdater = appUpdater,
                        pureBlackMiniPlayer = pureBlackMiniPlayer,
                        slimNavBar = slimNav,
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleOAuthIntent(intent)
        // Drive sign-in landing while the app is already alive.
        handleDriveCallback(intent)
        // The activity is already alive (notification tap while the
        // app runs): hand the route to the same flow the composable
        // collects, so it navigates exactly like a cold start.
        allowedOctaveRoute(intent.getStringExtra("octave_route"))?.let { route ->
            androidx.lifecycle.ViewModelProvider(this)[MainViewModel::class.java]
                .pendingRoute.value = route
        }
        deepLinkRoute(intent)?.let { route ->
            androidx.lifecycle.ViewModelProvider(this)[MainViewModel::class.java]
                .pendingRoute.value = route
        }
        // YouTube link tapped/shared while the app is alive.
        handleYouTubeIntent(intent)
    }

    /**
     * YouTube links (20 Dec 2026, boss bug report): VIEW intents
     * for youtube.com/watch, youtu.be, music.youtube.com (manifest
     * filters) and SEND shares carrying a link as text. The video
     * ID goes to [MainViewModel.playYouTubeVideo]; anything that is
     * not a YouTube song link is ignored.
     */
    private fun handleYouTubeIntent(intent: Intent?) {
        intent ?: return
        // Website share page: verieon://song/<videoId> plays that song.
        val data = intent.data
        if (data?.scheme == "verieon" && data.host == "song") {
            val id = data.lastPathSegment
            if (id != null && id.matches(Regex("[A-Za-z0-9_-]{6,20}"))) {
                androidx.lifecycle.ViewModelProvider(this)[MainViewModel::class.java]
                    .playYouTubeVideo(id)
            }
            return
        }
        val videoId = com.mozammil.verieon.ui.YouTubeLink.videoIdFrom(intent)
            ?: intent.getStringExtra(Intent.EXTRA_TEXT)?.let { text ->
                Regex("""https?://[^\s]+""").find(text)?.value?.let { link ->
                    runCatching {
                        com.mozammil.verieon.ui.YouTubeLink
                            .videoIdFrom(android.net.Uri.parse(link))
                    }.getOrNull()
                }
            }
            ?: return
        androidx.lifecycle.ViewModelProvider(this)[MainViewModel::class.java]
            .playYouTubeVideo(videoId)
    }

    /**
     * Account system (fix/account-system): a Google sign-in redirect
     * (`com.mozammil.verieon:/oauth2redirect`) carries the code the
     * repository exchanges for tokens. Anything else is ignored.
     */
    private fun handleOAuthIntent(intent: Intent?) {
        val uri = intent?.data ?: return
        if (uri.scheme != "com.mozammil.verieon") return
        if (uri.path != "/oauth2redirect") return
        accountRepository.handleOAuthRedirectAsync(uri)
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
 * Integrations hub (1 Dec 2026): `verieon://spotify-callback?code=…
 * &state=…` → the Account screen with the code/state as nav args,
 * so a Spotify sign-in that opened in an external browser still
 * completes. The in-app WebView path never reaches here.
 * Privacy / Backup (fix/privacy-backup, 1 Dec 2026):
 * `verieon://drive-callback?code=…&state=…` → Settings, where the
 * Backup ViewModel exchanges the code (the code itself is stashed
 * by [handleDriveCallback], not carried in the route).
 */
/** Only notification routes may arrive via the exported octave_route
 * extra; anything else (settings/account/...) from another app is dropped. */
internal fun allowedOctaveRoute(route: String?): String? =
    route?.takeIf { it == Screen.Downloads.route || it == Screen.Updates.route }

internal fun deepLinkRoute(intent: Intent?): String? {
    val uri = intent?.data ?: return null
    if (uri.scheme != "verieon") return null
    if (uri.host == "spotify-callback") {
        return Screen.accountRoute(
            uri.getQueryParameter("code"),
            uri.getQueryParameter("state"),
        )
    }
    if (uri.host == "drive-callback") return Screen.Settings.route
    val code = uri.lastPathSegment?.takeIf { it.isNotBlank() } ?: return null
    // Use the encoding route builders: a raw code containing
    // '/', '?' or '&' would otherwise break out of its nav
    // argument (or build an invalid route that crashes navigate).
    return when (uri.host) {
        "listen-together" -> Screen.listenRoomRoute(code)
        "playlist" -> Screen.playlistImportRoute(code)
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
 * `echo-interface-rea.md` §1.1, reworked Dec 2026 per the user's
 * order): NO pill overflow (the ⋮ popup that floated over the
 * mini-player is deleted and stays deleted), NO Library row (the
 * f572571 placement is removed by this rework), and NO bottom sheet
 * from the avatar — the old App sheet (Settings + About + Updates)
 * is deleted. 1 Dec 2026 (user order): NO Settings entry in the
 * top bar either — the avatar circle is gone, so the wordmark gets
 * the freed space. The ONLY Settings entry is the pill's Profile
 * tab, which shows the chosen avatar and opens the full Settings
 * route directly. About and Updates stay reachable from inside
 * Settings itself.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun OctaveAppContent(
    viewModel: MainViewModel,
    // In-app updater (1 Dec 2026): the fresh-start update popup
    // lives in this composable, so the AppUpdater is passed in from
    // the activity (this is a top-level composable — the activity's
    // @Inject fields are not in scope here).
    appUpdater: AppUpdater,
    // Appearance core (Dec 2026): pure-black mini-player pill and
    // the slimmer nav bar — both live from DataStore.
    pureBlackMiniPlayer: Boolean = false,
    slimNavBar: Boolean = false,
) {
    val navController: NavHostController = rememberNavController()
    // Nav-tab logging (1 Dec 2026): the Diagnostics log needs a
    // Context; this is a top-level composable, so the activity is
    // reached through LocalContext, not this@MainActivity.
    val context = LocalContext.current
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    val isSettingsRoute = currentRoute == Screen.Settings.route
    // Music Flow (Dec 2026) is full-screen like the player sheet:
    // the pill, mini-player and top bar hide while it is open.
    val isMusicFlowRoute = currentRoute == Screen.MusicFlow.route

    // Appearance core (#71, Dec 2026): the default open tab. Applied
    // once, on cold start — navigating away from Home to the chosen
    // tab. Changing the setting takes effect on the next launch.
    val defaultOpenTab by viewModel.defaultOpenTab.collectAsState()
    var defaultTabApplied by remember { mutableStateOf(false) }
    LaunchedEffect(defaultOpenTab) {
        if (!defaultTabApplied) {
            defaultTabApplied = true
            val route = defaultOpenTab.route
            if (route != Screen.Home.route) {
                navController.navigate(route) {
                    popUpTo(Screen.Home.route) { inclusive = true }
                    launchSingleTop = true
                }
            }
        }
    }

    val currentTrack by viewModel.currentTrack.collectAsState()
    val isPlaying by viewModel.isPlaying.collectAsState()
    // fix/features-platform — Dynamic Island: when on, the
    // now-playing pill lives at the top and REPLACES the bottom
    // mini-player (same player underneath, only the chrome moves).
    val dynamicIslandEnabled by viewModel.dynamicIslandEnabled.collectAsState()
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
    val skinChosen by viewModel.skinChosen.collectAsState()
    // The name the user typed when picking their avatar (Style B, 30 Nov 2026).
    val userName by viewModel.userName.collectAsState()
    // Player as bottom sheet (Stage 2 follow-up): the sheet state
    // lives on the activity-scoped MainViewModel, so the
    // mini-player, every track row (via OctaveNavHost) and this
    // host all open/collapse the same sheet. While it is open the
    // pill + top bar slide away — the sheet owns the screen.
    val playerSheetExpanded by viewModel.playerSheetState.expanded.collectAsState()
    val showChrome = !isSettingsRoute && !playerSheetExpanded && !isMusicFlowRoute
    // fix/features-platform — Dynamic Island replaces the
    // mini-player while it is on (never both pills at once).
    // Launch (1 Dec 2026): the mini player shows ONLY while a song
    // is actually playing — when paused it hides and the nav bar's
    // centre button shows the paused song's cover instead (the
    // approved nav behaviour), so the song never disappears.
    // Spotify exception (2 Dec 2026, phone verdict): the Spotify
    // skin has NO centre button, so on pause the song vanished
    // completely — nothing showed it anywhere. In Spotify the bar
    // stays while a track is loaded, paused or playing.
    val isSpotifySkin = LocalSkin.current.key == "spotify_minimal"
    val isYtMusicSkin = LocalSkin.current.key == "youtube_music"
    val showMiniPlayer = showChrome && currentTrack != null &&
        (isPlaying || isSpotifySkin || isYtMusicSkin) && !dynamicIslandEnabled
    val showDynamicIsland = showChrome && currentTrack != null && dynamicIslandEnabled
    // Music Flow master switch (Dec 2026): the App-sheet row hides when off.
    val musicFlowEnabled by viewModel.musicFlowEnabled.collectAsState()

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

    // Slice 2.3 (N2): a pending deep-link route (from a download
    // notification tap) navigates once, then clears.
    val pendingRoute by viewModel.pendingRoute.collectAsState()
    LaunchedEffect(pendingRoute) {
        val route = pendingRoute ?: return@LaunchedEffect
        // Routes can arrive from exported-intent extras / deep
        // links: an unknown route must never crash the app.
        runCatching {
            navController.navigate(route) { launchSingleTop = true }
        }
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
    //
    // 1 Dec 2026 (user order): the intro must play ONCE per process,
    // never on every reopen — a new MainActivity in the same process
    // (Recents reopen while music plays) replayed it, because the
    // flag was activity-scoped. SplashGate.consume() is process-
    // scoped: true only on the first call in this process.
    var showSplash by remember { mutableStateOf(SplashGate.consume()) }

    // Bottom space for the floating chrome so content never slides
    // underneath it. Library rebuild (30 Nov 2026): the chrome is
    // TWO separate floating pills again (Echo-like) — the frosted
    // mini-player pill (~56 dp, his thickness pick 2 Dec 2026)
    // above the rounded nav bar, with an 8 dp gap and a 12 dp
    // bottom margin.
    // Bar size D (2 Dec 2026, his pick) + the Echo capsule
    // (2 Dec 2026): the pill is ~54 dp tall — 4 dp row padding +
    // 24 dp icon box + 2 dp spacer + ~15 dp label + 2 dp capsule
    // padding + 2 dp column padding. The old flat 34 dp was the
    // pre-D thin bar; keeping it made the mini player sit 20 dp
    // too low and OVERLAP the nav (his 2 Dec screenshot).
    // Playing: 12 + 54 + 8 + 56 + 10 clearance = 140 dp. Not
    // playing: 12 + 54 + 12 clearance = 78 dp. Shrunk + playing
    // is 12 + 56 + 12 = 80 dp (see the shrink-gap fix below).
    val navHeightDp = 54.dp
    // bottomPadding is computed below, after navShrunk — it must
    // shrink with the bar.

    // Launch (1 Dec 2026): the approved nav bar shrinks on scroll
    // down (narrower, labels hide, centre button smaller) and goes
    // wide again on scroll up. A NestedScrollConnection on the root
    // Box sees the scroll before the content consumes it (onPreScroll
    // runs parent-first), so the bar reacts to any screen's list.
    var navShrunk by remember { mutableStateOf(false) }
    val navNestedScroll = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                if (available.y < -6f) navShrunk = true
                else if (available.y > 6f) navShrunk = false
                return Offset.Zero
            }
        }
    }

    // Shrink-gap fix (2 Dec 2026, his screenshot): when scrolled
    // down the chrome is a single 56 dp row at the bottom, but the
    // content still reserved the full 140 dp — a dead black band
    // sat above the bar. When shrunk, reserve only the row +
    // margin (80 dp); scrolling back up restores the full 140 dp.
    // Animated with the same 250 ms tween as miniPlayerBottom so
    // the content glides instead of jumping.
    val bottomPaddingTarget = when {
        isYtMusicSkin && showMiniPlayer -> 128.dp
        isYtMusicSkin && showChrome -> 64.dp
        showMiniPlayer && navShrunk -> 12.dp + 56.dp + 12.dp
        showMiniPlayer -> 12.dp + navHeightDp + 8.dp + 56.dp + 10.dp
        showChrome -> 12.dp + navHeightDp + 12.dp
        else -> 0.dp
    }
    val bottomPadding by animateDpAsState(
        targetValue = bottomPaddingTarget,
        animationSpec = tween(durationMillis = 250),
        label = "bottomPadding",
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            // Light-mode fix (v1.2): paint the theme background at
            // the app root. Before this the root had no fill, so
            // screens without their own opaque background (Search,
            // Settings) sat on the window's black background while
            // the theme's onBackground text went dark in light mode
            // — dark-on-black. Every screen now sits on the
            // skin-tinted light background in light mode and the
            // skin background in dark mode.
            .background(MaterialTheme.colorScheme.background)
            .nestedScroll(navNestedScroll),
    ) {
        // Redesign Stage 2b, item 11: the always-on ambient
        // publisher. Home must follow the playing song even when the
        // player sheet was never opened — this publishes the current
        // track's palette from the app root, unconditionally.
        AmbientPalettePublisher()

        // Boss verdict 21 Dec 2026: YTM red/song colour was
        // Home-only, every other screen grey. The ambient wash
        // now sits at the app root under every screen (screens
        // with their own opaque background — Home, player —
        // paint over it; Search/Library/settings/detail screens
        // show the same red-default / song-colour gradient).
        if (isYtMusicSkin) {
            SkinWashBackground()
        }

        OctaveNavHost(
            navController = navController,
            playerManager = viewModel.playerManager,
            onOpenPlayer = { viewModel.playerSheetState.open() },
            // Videos search tab (Dec 2026): a video result opens
            // the player sheet on the Video tab.
            onOpenPlayerVideo = { viewModel.playerSheetState.open(PlayerTab.VIDEO) },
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
                onPeopleClick = if (isLibraryRoute) {
                    { showAvatarPicker = true }
                } else {
                    null
                },
                // Echo parity (§6, 30 Nov 2026): the people icon is
                // Home-only — it opens the Listen Together lobby.
                // Library keeps its own people icon (avatar picker).
                onListenTogetherClick = if (isHomeRoute) {
                    { navController.navigate(Screen.Listen.route) }
                } else {
                    null
                },
                avatarId = avatarId,
                onProfileClick = {
                    navController.navigate(Screen.Settings.route) {
                        launchSingleTop = true
                    }
                },
                modifier = Modifier.align(Alignment.TopCenter),
            )
        }

        // Polish build (30 Nov 2026): the mini-player is a
        // SEPARATE floating frosted pill above the nav (Echo-like),
        // not docked into the nav Surface. Its bottom sits 8 dp
        // above the nav bar: 12 (bottom margin) + 64 (nav) + 8 gap
        // (72 dp with the slim nav bar).
        // Echo-style shrink (2 Dec 2026, his video): scrolling
        // down drops the mini player to the bottom row and narrows
        // it (compact) so the Home + Search circles fit beside
        // it — the same row Echo shows. Scrolling up restores the
        // full pill above the nav.
        val miniPlayerBottom by animateDpAsState(
            targetValue = if (isYtMusicSkin) 64.dp else if (navShrunk) 12.dp else 12.dp + navHeightDp + 8.dp,
            animationSpec = tween(durationMillis = 250),
            label = "miniPlayerBottom",
        )
        if (showMiniPlayer) {
            MiniPlayer(
                viewModel = viewModel,
                onClick = { viewModel.playerSheetState.open() },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = if (isYtMusicSkin) 0.dp else 16.dp)
                    .padding(bottom = miniPlayerBottom),
                // Appearance core (#37): pure-black mini-player.
                pureBlack = pureBlackMiniPlayer,
                compact = navShrunk && !isYtMusicSkin,
            )
        }

        // fix/features-platform — Dynamic Island: the now-playing
        // pill at the top (artwork dot + title + play/pause +
        // next), showing the actual playing song. Below the top
        // bar on Home/Library, below the status bar elsewhere.
        // Tapping it opens the full player, like the mini-player.
        if (showDynamicIsland) {
            val islandTrack = currentTrack
            if (islandTrack != null) {
                DynamicIslandPill(
                    track = islandTrack,
                    isPlaying = isPlaying,
                    onTogglePlayPause = { viewModel.togglePlayPause() },
                    onNext = { viewModel.next() },
                    onOpenPlayer = { viewModel.playerSheetState.open() },
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth(0.94f)
                        .then(if (showTopBar) Modifier else Modifier.statusBarsPadding())
                        .padding(top = if (showTopBar) 72.dp else 8.dp),
                )
            }
        }

        if (showChrome) {
            // Echo-style shrink (2 Dec 2026): the bar no longer
            // narrows on scroll — it collapses to two circles, so
            // the width stays 0.92 in both states.
            FloatingPillNav(
                currentRoute = currentRoute,
                onTabClick = { screen ->
                    // 1 Dec 2026 (Library-tap report): log every pill
                    // tap with the route it started from, so the
                    // Diagnostics log proves what the tap did — the
                    // code reads correct at every layer, so the next
                    // occurrence needs device evidence, not guessing.
                    CrashLog.recordEvent(
                        context,
                        "nav_tab",
                        "tab=${screen.route} from=$currentRoute",
                    )
                    if (screen == Screen.Home) {
                        // Home from anywhere — notably the Connected
                        // services page, where the tap registered
                        // (ripple) but navigate() + popUpTo +
                        // restoreState did nothing on the phone
                        // (1 Dec 2026). Pop straight back to the
                        // Home entry already in the stack, saving
                        // the popped pages' state exactly like
                        // popUpTo { saveState = true } does. Only
                        // when Home is not in the stack at all
                        // (deep-link launch) fall back to navigate().
                        if (!navController.popBackStack(
                                Screen.Home.route,
                                inclusive = false,
                                saveState = true,
                            )
                        ) {
                            navController.navigate(Screen.Home.route) {
                                launchSingleTop = true
                            }
                        }
                    } else {
                        // 1 Dec 2026 (Library-tap report): a Library
                        // tap left Connected services on screen —
                        // the navigate() below did nothing visible,
                        // the same family as the Home-button bug.
                        // Pop to the tab when it is already in the
                        // stack, exactly like the Home branch; only
                        // navigate when it is not there yet.
                        if (!navController.popBackStack(
                                screen.route,
                                inclusive = false,
                                saveState = true,
                            )
                        ) {
                            navController.navigate(screen.route) {
                                popUpTo(Screen.Home.route) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        }
                    }
                },
                // Redesign Stage 2b, item 5: the mockup's 4th tab.
                // Dec 2026 (user order): the Profile tab opens the
                // full Settings route directly — the old App sheet
                // (Settings + About + Updates) is deleted. It is an
                // action, never a selected tab.
                onProfileClick = {
                    navController.navigate(Screen.Settings.route) {
                        launchSingleTop = true
                    }
                },
                // Organisation pass (30 Nov 2026): the Profile tab
                // shows the chosen avatar, not the plain person icon.
                profileAvatar = {
                    AvatarViewById(id = avatarId, size = 28.dp)
                },
                // Appearance core (#68): the slimmer nav bar.
                slim = slimNavBar,
                // Launch (1 Dec 2026): the approved nav behaviour —
                // the gold centre button merges into the mini player
                // while playing, and shows the paused song's cover
                // while paused. Tapping it resumes / plays.
                isPlaying = isPlaying,
                currentTrack = currentTrack,
                onCenterClick = { viewModel.togglePlayPause() },
                shrunk = navShrunk && !isYtMusicSkin,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth(if (isYtMusicSkin) 1f else 0.92f)
                    .padding(bottom = if (isYtMusicSkin) 0.dp else 12.dp),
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

        // First-run avatar picker (organisation pass, 30 Nov 2026):
        // shown once, after the splash, on the first run ever. Both
        // exits mark the choice done — picking stores the avatar,
        // dismissing stores the default — and PreferencesStore never
        // writes avatarChosen back to false, so this popup can never
        // appear again, ever.
        // First-time mandatory skin chooser (boss order, 17 Dec
        // 2026): after the splash, before everything else, the app
        // does not proceed until Spotify Minimal or YouTube Music
        // is picked. No skip; Back is trapped. Rest of the skins
        // stay optional in Settings.
        if (skinChosen == false && !showSplash) {
            BackHandler(enabled = true) {}
            SkinChooser(onChoose = { viewModel.setSkin(it) })
        }

        if (!avatarChosen && !showSplash && skinChosen == true) {
            AvatarPickerDialog(
                currentId = avatarId,
                currentName = userName,
                onConfirm = { id, name -> viewModel.setAvatarAndName(id, name) },
                onDismiss = { viewModel.dismissAvatarPicker() },
            )
        }

        // Update popup (1 Dec 2026, user order): when a new build
        // drops, ONE center popup on fresh-start open — what is new
        // and what got fixed, with an "Update now" button. Back,
        // outside-tap or Later dismisses it; it comes back only on
        // the next fresh start, never on a reopen in this process.
        var updatePopup by remember { mutableStateOf<UpdateInfo?>(null) }
        var forcedUpdate by remember { mutableStateOf<UpdateInfo?>(null) }
        var updateDownloadId by remember { mutableStateOf(-1L) }
        var updateDownloading by remember { mutableStateOf(false) }
        var updateProgress by remember { mutableStateOf(0) }
        var updateError by remember { mutableStateOf<String?>(null) }
        // Poll the popup download so progress is visible in-app
        // (boss 17 Dec: popup closed with no sign the download had
        // started, so he had to go to Settings). The popup now
        // stays open with a progress bar until the install prompt.
        LaunchedEffect(updateDownloading, updateDownloadId) {
            while (updateDownloading && updateDownloadId != -1L) {
                val state = appUpdater.downloadState(updateDownloadId)
                if (state != null) {
                    updateProgress = state.percent
                    when (state.status) {
                        DownloadManager.STATUS_SUCCESSFUL -> {
                            updateDownloading = false
                            updateProgress = 100
                            if (appUpdater.downloadedApkIsTrusted()) {
                                updatePopup = null
                                appUpdater.promptInstall()
                            } else {
                                updateError = "Downloaded file could not be verified. Tap Retry."
                            }
                        }
                        DownloadManager.STATUS_FAILED -> {
                            updateDownloading = false
                            updateError = "Download failed. Check connection and tap Retry."
                        }
                    }
                }
                delay(500)
            }
        }
        LaunchedEffect(showSplash, avatarChosen, skinChosen) {
            // Wait until the splash is done and the first-run avatar
            // picker is out of the way. The gate allows one check
            // per process and is consumed only here, so an early
            // return never spends it.
            if (showSplash || !avatarChosen || skinChosen != true) return@LaunchedEffect
            if (!UpdatePopupGate.consume()) return@LaunchedEffect
            // A failed check (network not up yet at launch) must
            // not spend the gate: retry a few times, then release
            // it so a later fresh composition can try again.
            var result = runCatching { appUpdater.checkForUpdate() }.getOrNull()
            var attempts = 0
            while ((result == null ||
                    result is AppUpdater.CheckResult.Failed) && attempts < 3
            ) {
                attempts++
                delay(5_000)
                result = runCatching { appUpdater.checkForUpdate() }.getOrNull()
            }
            if (result == null || result is AppUpdater.CheckResult.Failed) {
                CrashLog.recordEvent(
                    context,
                    "update_check",
                    "update check failed after retries: $result",
                )
                UpdatePopupGate.release()
                return@LaunchedEffect
            }
            val available = result as? AppUpdater.CheckResult.Available
                ?: return@LaunchedEffect
            // No download link published yet → no popup (the Updates
            // screen says so instead); a dead Update now button is
            // worse than no popup.
            if (available.update.apkUrl.isBlank()) return@LaunchedEffect
            // 3+ releases behind → forced: the app blocks until the
            // update is installed (user order 2 Dec 2026). Anything
            // less gets the normal dismissible popup.
            if (AppUpdater.isForcedUpdate(BuildConfig.VERSION_CODE, available.update)) {
                forcedUpdate = available.update
            } else {
                updatePopup = available.update
            }
        }
        // Watch for the popup's download finishing, then verify the
        // signature before any install prompt (same T26 rule as the
        // Updates screen — a file signed with any other key is
        // refused by downloadedApkIsTrusted()).
        DisposableEffect(Unit) {
            val receiver = object : BroadcastReceiver() {
                override fun onReceive(c: Context, intent: Intent) {
                    val id = intent.getLongExtra(
                        DownloadManager.EXTRA_DOWNLOAD_ID,
                        -1,
                    )
                    if (id != updateDownloadId || updateDownloadId == -1L) return
                    updateDownloading = false
                    if (appUpdater.downloadedApkIsTrusted()) {
                        appUpdater.promptInstall()
                    }
                }
            }
            ContextCompat.registerReceiver(
                context,
                receiver,
                IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE),
                ContextCompat.RECEIVER_NOT_EXPORTED,
            )
            onDispose { context.unregisterReceiver(receiver) }
        }
        // The download can finish while the app is backgrounded or
        // killed — the receiver above only lives while this screen
        // does. On every return to the foreground, a finished
        // update download prompts the install directly in-app, so
        // nobody has to tap the download notification (user order
        // 2 Dec 2026). A trusted APK already on disk while the
        // forced screen shows prompts the install the same way.
        DisposableEffect(Unit) {
            val observer = LifecycleEventObserver { _, event ->
                if (event != Lifecycle.Event.ON_RESUME) return@LifecycleEventObserver
                if (updateDownloadId != -1L &&
                    appUpdater.isDownloadComplete(updateDownloadId)
                ) {
                    updateDownloading = false
                    if (appUpdater.downloadedApkIsTrusted()) {
                        appUpdater.promptInstall()
                    }
                } else if (forcedUpdate != null &&
                    appUpdater.downloadedApkIsTrusted()
                ) {
                    appUpdater.promptInstall()
                }
            }
            val lifecycle = (context as? ComponentActivity)?.lifecycle
            lifecycle?.addObserver(observer)
            onDispose { lifecycle?.removeObserver(observer) }
        }
        // A trusted update APK already on disk when the forced
        // screen appears → offer the install at once.
        LaunchedEffect(forcedUpdate) {
            if (forcedUpdate != null && appUpdater.downloadedApkIsTrusted()) {
                appUpdater.promptInstall()
            }
        }
        val pendingUpdate = updatePopup
        if (pendingUpdate != null && !showSplash && avatarChosen && skinChosen == true) {
            AlertDialog(
                onDismissRequest = { if (!updateDownloading) updatePopup = null },
                title = { Text("Verieon ${pendingUpdate.versionName} is here") },
                text = {
                    Column {
                        Text("What's new in this update:")
                        Spacer(modifier = Modifier.height(8.dp))
                        if (pendingUpdate.changelog.isNotEmpty()) {
                            pendingUpdate.changelog.forEach { line ->
                                Text("• $line")
                            }
                        } else {
                            Text("Bug fixes and improvements.")
                        }
                        if (updateDownloading) {
                            Spacer(modifier = Modifier.height(16.dp))
                            LinearProgressIndicator(
                                progress = { updateProgress / 100f },
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text("Downloading update… $updateProgress%")
                        }
                        updateError?.let { error ->
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(error)
                        }
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            // Start the download right here and keep
                            // the popup open showing progress; the
                            // install prompt opens by itself when
                            // the download finishes.
                            updateError = null
                            updateProgress = 0
                            runCatching {
                                updateDownloadId =
                                    appUpdater.downloadUpdate(pendingUpdate)
                                updateDownloading = true
                            }.onFailure {
                                updateDownloading = false
                                updateError =
                                    "Download could not start. Tap Retry."
                            }
                        },
                        enabled = !updateDownloading,
                    ) {
                        Text(
                            when {
                                updateDownloading -> "Downloading… $updateProgress%"
                                updateError != null -> "Retry"
                                else -> "Update now"
                            },
                        )
                    }
                },
                dismissButton = {
                    if (!updateDownloading) {
                        TextButton(onClick = { updatePopup = null }) {
                            Text("Later")
                        }
                    }
                },
            )
        }
        // Forced update (user order 2 Dec 2026): 3+ releases
        // behind → full-screen, no dismiss, no back, no Later.
        // The app stays on this screen until the update is
        // installed (installing restarts the app on the new build).
        val forced = forcedUpdate
        if (forced != null && !showSplash && avatarChosen && skinChosen == true) {
            BackHandler(enabled = true) {}
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFF0B0B0F)),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    modifier = Modifier.padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = "Update required",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "Verieon ${forced.versionName} is out and this version is " +
                            "too old to keep using. Update to keep listening.",
                        color = Color.White.copy(alpha = 0.8f),
                    )
                    if (forced.changelog.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(16.dp))
                        forced.changelog.forEach { line ->
                            Text(
                                text = "• $line",
                                color = Color.White.copy(alpha = 0.8f),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(24.dp))
                    if (updateDownloading) {
                        LinearProgressIndicator(
                            progress = { updateProgress / 100f },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Downloading update… $updateProgress%",
                            color = Color.White.copy(alpha = 0.8f),
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                    }
                    updateError?.let { error ->
                        Text(
                            text = error,
                            color = Color.White.copy(alpha = 0.8f),
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                    }
                    Button(
                        onClick = {
                            updateError = null
                            updateProgress = 0
                            runCatching {
                                updateDownloadId =
                                    appUpdater.downloadUpdate(forced)
                                updateDownloading = true
                            }.onFailure {
                                updateDownloading = false
                                updateError =
                                    "Download could not start. Tap Retry."
                            }
                        },
                        enabled = !updateDownloading,
                    ) {
                        Text(
                            when {
                                updateDownloading -> "Downloading… $updateProgress%"
                                updateError != null -> "Retry"
                                else -> "Update now"
                            },
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "The download shows in the notification. " +
                            "The install opens here by itself when it finishes. " +
                            "If the install asks, allow “Install unknown apps” " +
                            "for Verieon once.",
                        color = Color.White.copy(alpha = 0.6f),
                    )
                }
            }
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
                        // Videos search tab (Dec 2026): the sheet
                        // opens on the tab the opener requested
                        // (Video for a video result, Song otherwise).
                        initialTab = viewModel.playerSheetState.requestedTab.collectAsState().value,
                        // Music Flow tab (Dec 2026): collapse the
                        // sheet, then open the reel route.
                        onOpenMusicFlow = {
                            collapsePlayerSheet()
                            navController.navigate(Screen.MusicFlow.route) {
                                launchSingleTop = true
                            }
                        },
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
 * History + Stats actions, the people icon (Listen Together on Home,
 * avatar picker on Library). Transparent — the content scrolls
 * underneath it; the NavHost carries matching top padding so the
 * first row never hides under it. 1 Dec 2026 (user order): NO
 * Settings entry here — the avatar circle is removed (its gear
 * read as a sun, and it crowded the wordmark). Settings lives ONLY
 * in the pill's Profile tab (the chosen avatar).
 *
 * `internal` (not private) so the regression test can compose it.
 */
@Composable
internal fun OctaveTopBar(
    title: String,
    onHistoryClick: () -> Unit,
    onStatsClick: () -> Unit,
    // Library rebuild (30 Nov 2026): Echo's people icon, Library
    // only — opens the avatar picker. Null (Home) hides the icon.
    onPeopleClick: (() -> Unit)? = null,
    // Echo parity (§6, 30 Nov 2026): Listen Together lives in the
    // top bar — Home only. Echo's home screen shows the same people
    // icon there (its "Show in top bar" toggle, default ON). Null
    // (Library) hides the icon.
    onListenTogetherClick: (() -> Unit)? = null,
    // YT Music top bar: the user's OWN chosen profile avatar
    // (never a copied screenshot initial like "M").
    avatarId: String = "",
    onProfileClick: (() -> Unit)? = null,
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
    val isYtMusic = LocalSkin.current.key == "youtube_music"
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
        } else if (isYtMusic && title == "Verieon") {
            YtMusicHeading(modifier = Modifier.weight(1f))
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
        if (isYtMusic && title == "Verieon") {
            // Top row: bell, sparkle, user's profile avatar
            // (bell -> History, sparkle -> Stats, avatar -> Profile).
            IconButton(onClick = onHistoryClick) {
                Icon(Icons.Filled.Notifications, contentDescription = "History", tint = Color.White)
            }
            IconButton(onClick = onStatsClick) {
                Icon(Icons.Filled.AutoAwesome, contentDescription = "Stats", tint = Color.White)
            }
            Box(
                modifier = Modifier.size(34.dp).clip(CircleShape)
                    .clickable { (onProfileClick ?: onPeopleClick)?.invoke() },
                contentAlignment = Alignment.Center,
            ) {
                AvatarViewById(id = avatarId, size = 34.dp)
            }
        } else {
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
        }
        // Echo's people icon (Library only): the avatar picker.
        if (onPeopleClick != null && !(isYtMusic && title == "Verieon")) {
            IconButton(onClick = onPeopleClick) {
                Icon(
                    imageVector = Icons.Filled.People,
                    contentDescription = "Profile",
                )
            }
        }
        // Echo parity (§6, 30 Nov 2026): Listen Together, immediately
        // left of the Settings gear — the same people icon Echo shows
        // in its home top bar. Same plain action-icon treatment as
        // History / Stats, so it follows every skin like the rest of
        // the top bar. No live room badge: leaving the Listen screen
        // drops the socket (session → Idle by design), so on Home the
        // user is never "in a room" — the icon is the entry point,
        // the room state lives on the Listen screen itself.
        if (onListenTogetherClick != null && !(isYtMusic && title == "Verieon")) {
            IconButton(onClick = onListenTogetherClick) {
                Icon(
                    imageVector = Icons.Filled.People,
                    contentDescription = "Listen Together",
                )
            }
        }
        // 1 Dec 2026 (user order): NO Settings entry in the top bar.
        // The avatar circle is gone — the gear in it read as a sun,
        // and the circle crowded the wordmark. Settings lives ONLY in
        // the pill's Profile tab (the chosen avatar), so the top bar
        // keeps just History, Stats and the people icon, and the
        // wordmark gets the freed space. Never re-add a Settings
        // button here (see PillNavRegressionTest).
        // 1 Dec 2026 (user order): the ⋮ overflow is GONE. It held
        // only Diagnostics, and it crowded the top bar so hard the
        // "Verieon" wordmark cut off to "Ve..." on his phone — the
        // heading needs ~135 dp and the icons left it ~80 dp.
        // Diagnostics now lives on the Stats screen (the
        // bar-chart icon next to Listen Together), one tap away, so
        // the wordmark gets the freed 48 dp and fits whole.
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
 * anyone re-adding it). Settings lives ONLY in the pill Profile tab
 * (the chosen avatar) → full Settings route, directly (Dec 2026,
 * user order — the old App bottom sheet is deleted; 1 Dec 2026: the
 * top-bar avatar circle is removed, so the wordmark gets the space).
 *
 * Redesign Stage 2b, item 5: the mockup's 4th tab, Profile, opens
 * the full Settings route directly — Verieon has no sign-in, so
 * there is no profile screen to navigate to. It is an action tab:
 * it never shows as selected and never navigates to a tab.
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
/**
 * The bottom nav bar — the APPROVED combined design (launch, 1 Dec
 * 2026; the user's word: "Perfect").
 *
 * ONE layout for all skins (his order 19:00); the COLOURS follow
 * the skin (his correction 19:04) — the accent comes from the
 * skin's own palette, the surface/border from the skin's tokens.
 * The combination: v1 D (centre button) + v3 E (neon sign) + v4 C
 * (floating dot) — a short centred floating pill, a raised gold
 * centre play button, the active tab glowing like neon with a tiny
 * glowing dot above it. NO wave effect anywhere. THIN: ~34 px tall
 * (16 dp icons, 8 sp labels, ~3 dp padding).
 *
 * Behaviour (three states):
 * - IDLE (nothing loaded): the big gold centre button sits in the
 *   bar.
 * - PLAYING: the gold button MERGES into the mini player (the mini
 *   player's play/pause IS the gold button); the bar shows just
 *   the 4 tabs.
 * - PAUSED: the mini player hides, but the song does NOT disappear
 *   — the centre button shows the paused song's cover art (gold
 *   ring, cover inside, white play triangle over it); tapping it
 *   resumes that song.
 * SCROLL: scrolling down shrinks the bar (narrower, labels hide,
 * centre button smaller); scrolling up makes it wide again — the
 * width animates at the call site, [shrunk] hides the labels and
 * shrinks the centre button.
 *
 * The centre button sits OUTSIDE the bar's Surface (in an
 * overlapping Box) so its raised part is never clipped by the
 * pill's shape. The Profile tab shows ONLY the chosen avatar —
 * no gear / sun icon anywhere.
 *
 * The ONE exception: the Spotify Minimal skin renders Spotify's
 * own nav ([SpotifyPillNav]) — Home / Search / Your Library,
 * white active, grey inactive, no centre button, no neon — by
 * explicit user order ("Spotify wala skin pura 100% hmko copy
 * chahiye original Spotify ka"). The Profile avatar stays a 4th
 * tab there too, so Settings stays reachable in every skin.
 */
internal fun FloatingPillNav(
    currentRoute: String?,
    onTabClick: (Screen) -> Unit,
    onProfileClick: () -> Unit = {},
    // Organisation pass (30 Nov 2026): the chosen avatar, rendered
    // in the bottom-left Profile slot instead of the plain icon.
    // Null keeps the plain person icon (e.g. the regression test).
    profileAvatar: (@Composable () -> Unit)? = null,
    // Appearance core (#68, Dec 2026): the slimmer nav bar — less
    // vertical padding. The launch bar is thin in all cases; the
    // flag now only picks 2 dp vs 4 dp of row padding.
    slim: Boolean = false,
    // Launch (1 Dec 2026): the three nav states. Defaults keep the
    // regression test compiling unchanged (idle, no track, wide).
    isPlaying: Boolean = false,
    currentTrack: Track? = null,
    onCenterClick: () -> Unit = {},
    shrunk: Boolean = false,
    modifier: Modifier = Modifier,
) {
    // YouTube Music skin: full-width black bar, filled icons +
    // labels (Home/Search/Library/Profile — Verieon tabs, YTM look).
    if (LocalSkin.current.key == "youtube_music") {
        YtMusicPillNav(
            currentRoute = currentRoute,
            onTabClick = onTabClick,
            onProfileClick = onProfileClick,
            profileAvatar = profileAvatar,
            modifier = modifier,
        )
        return
    }
    // Spotify Minimal is the one exception to the one-nav rule.
    if (LocalSkin.current.key == "spotify_minimal") {
        SpotifyPillNav(
            currentRoute = currentRoute,
            onTabClick = onTabClick,
            onProfileClick = onProfileClick,
            profileAvatar = profileAvatar,
            modifier = modifier,
            shrunk = shrunk,
            isPlaying = isPlaying,
            hasTrack = currentTrack != null,
        )
        return
    }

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
    val skinKey = LocalSkin.current.key
    val isAurora = skinKey == "aurora"
    val isOrbit = skinKey == "orbit"
    val isDeck = skinKey == "deck"
    val isVinyl = skinKey == "vinyl_flow"
    val isCassette = skinKey == "retro_cassette"
    val isConcert = skinKey == "concert_stage"
    val isNeon = skinKey == "neon_grid"
    val isCleanLight = skinKey == "clean_light"
    val isYtMusic = skinKey == "youtube_music"
    val isFrost = skinKey == "frost"
    // The active tab glows in the skin's accent.
    val accent = Color(LocalSkin.current.accentArgb)

    // Centre button size + raise animate with the scroll state.
    // Bar size D (52 dp, 2 Dec 2026, his pick): centre 50 dp,
    // 40 dp shrunk.
    val centerSize by animateDpAsState(
        targetValue = if (shrunk) 40.dp else 50.dp,
        animationSpec = tween(durationMillis = 200),
        label = "navCenterSize",
    )
    val centerRaise by animateDpAsState(
        targetValue = if (shrunk) (-5).dp else (-10).dp,
        animationSpec = tween(durationMillis = 200),
        label = "navCenterRaise",
    )

    // Echo capsule (2 Dec 2026): the pill's surface + hairline
    // border, shared by the full pill and the shrunk circles.
    val pillSurface = if (isAurora) {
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
    } else if (isYtMusic) {
        YtMusicTokens.Surface
    } else if (isFrost) {
        FrostTokens.Surface
    } else {
        MaterialTheme.colorScheme.surface
    }
    val pillBorder = if (isAurora) {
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
    } else if (isYtMusic) {
        YtMusicTokens.Accent.copy(alpha = 0.35f)
    } else if (isFrost) {
        FrostTokens.Ice.copy(alpha = 0.35f)
    } else {
        MaterialTheme.colorScheme.outlineVariant
    }

    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center,
    ) {
        // Echo-style shrink (2 Dec 2026, his video): scrolling
        // down removes the pill entirely — only Home + Search
        // stay, as floating circles flanking the mini player.
        // The Box is as tall as the mini-player row (56 dp) while
        // playing so the circles sit centred on it; with no mini
        // player they sit on the nav row instead (48 dp).
        if (shrunk) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(if (isPlaying) 56.dp else 48.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                NavCircleButton(
                    icon = Icons.Filled.Home,
                    label = "Home",
                    selected = currentRoute == Screen.Home.route ||
                        (currentRoute?.startsWith(Screen.Home.route) == true),
                    onClick = { onTabClick(Screen.Home) },
                    accent = accent,
                    surface = pillSurface,
                    border = pillBorder,
                )
                NavCircleButton(
                    icon = Icons.Filled.Search,
                    label = "Search",
                    selected = currentRoute == Screen.Search.route ||
                        (currentRoute?.startsWith(Screen.Search.route) == true),
                    onClick = { onTabClick(Screen.Search) },
                    accent = accent,
                    surface = pillSurface,
                    border = pillBorder,
                )
            }
        } else {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(32.dp),
            color = pillSurface,
            // Bar border fix (2 Dec 2026, his screenshot): the
            // 4 dp shadow read as a black outline the bar stuck
            // out above, so the pill has NO shadow now — one clean
            // 1 dp border, nothing to stick out of. (Library
            // rebuild: the mini-player is a separate pill above
            // this bar, no longer docked into it.)
            tonalElevation = 0.dp,
            shadowElevation = 0.dp,
            border = BorderStroke(1.dp, pillBorder),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = if (slim) 2.dp else 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Tabs in order: Home, Search, [centre button
                // slot], Library, Profile — the gold button sits
                // BETWEEN Search and Library, at the bar's centre.
                // (A first version put the centre slot after
                // Library, so the raised button covered the Library
                // tab's centre and its taps landed on the button.)
                tabs.forEachIndexed { index, (screen, label, icon) ->
                    // Echo-style (2 Dec 2026, his screenshots):
                    // only the ACTIVE tab shows its label, inside
                    // the accent capsule — the rest are icons.
                    val tabSelected = currentRoute == screen.route ||
                        (currentRoute?.startsWith(screen.route) == true)
                    PillNavItem(
                        icon = icon,
                        label = label,
                        selected = tabSelected,
                        onClick = { onTabClick(screen) },
                        accent = accent,
                        showLabel = tabSelected && !shrunk,
                        modifier = Modifier.weight(1f),
                    )
                    // The centre slot, after Search: an empty weight
                    // while NOT playing, so the raised gold button
                    // has a slot to sit over. While playing the
                    // button has merged into the mini player, so the
                    // 4 tabs spread across the full bar.
                    if (index == 1 && !isPlaying) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
                // Profile (Stage 2b, item 5): the mockup's 4th tab.
                // An action, never selected — it opens Settings
                // directly (Dec 2026, user order).
                // Organisation pass (30 Nov 2026): shows the chosen
                // avatar instead of the plain person icon.
                PillNavItem(
                    icon = Icons.Filled.Person,
                    label = "Profile",
                    selected = false,
                    onClick = onProfileClick,
                    accent = accent,
                    // Echo-style: Profile is an action, never
                    // selected — no label, the avatar says it.
                    showLabel = false,
                    avatarContent = profileAvatar,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        // The raised gold centre button, overlapping the bar — only
        // when NOT playing (while playing it lives in the mini
        // player). Rendered outside the Surface so the raised part
        // is never clipped by the pill shape.
        if (!isPlaying) {
            CenterNavButton(
                track = currentTrack,
                size = centerSize,
                raise = centerRaise,
                onClick = onCenterClick,
            )
        }
        } // else (not shrunk)
    }
}

/**
 * One floating circular tab of the Echo-style shrunk bar (2 Dec
 * 2026, his video): a 48 dp circle in the skin's nav surface +
 * hairline border, icon in the skin accent when selected.
 * The content description lives on the circle itself so the pill
 * regression test finds exactly one "Home" / "Search" node.
 */
@Composable
private fun NavCircleButton(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    accent: Color,
    surface: Color,
    border: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .size(48.dp)
            .semantics { contentDescription = label }
            .clickable(onClick = onClick),
        shape = CircleShape,
        color = surface,
        // Same bar-border fix (2 Dec 2026): no shadow halo on the
        // shrunk circles either — one clean 1 dp border.
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
        border = BorderStroke(1.dp, border),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) accent else Color.White.copy(alpha = 0.55f),
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

/**
 * One tab of the approved nav bar (launch, 1 Dec 2026): a plain
 * clickable Column — no 48 dp IconButton, so the bar stays thin.
 * A 22 dp icon, an 11 sp label, and for the active tab an Echo-
 * style capsule — a soft rounded background in the skin accent
 * (2 Dec 2026, his screenshots). Only the active tab shows its
 * label; the old neon dot + icon halo are gone, Echo has neither.
 *
 * The content description lives on the clickable Column itself
 * (not the inner Icon) so the pill regression test finds exactly
 * one "Home" / "Search" / "Library" / "Profile" node and its
 * performClick lands on the tab's click action.
 */
@Composable
private fun PillNavItem(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    accent: Color,
    showLabel: Boolean = true,
    // Organisation pass (30 Nov 2026): when set, this renders in
    // place of [icon] — the chosen avatar in the Profile slot.
    avatarContent: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clickable(onClick = onClick)
            .semantics { contentDescription = label }
            .padding(vertical = 1.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Echo-style capsule (2 Dec 2026): the active tab sits
        // in a soft rounded background in the skin accent; the
        // label shows only when selected.
        Box(
            modifier = Modifier
                .background(
                    color = if (selected) accent.copy(alpha = 0.18f)
                    else Color.Transparent,
                    shape = RoundedCornerShape(20.dp),
                )
                .padding(horizontal = 12.dp, vertical = 2.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    modifier = Modifier.size(24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    if (avatarContent != null) {
                        avatarContent()
                    } else {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = if (selected) {
                                Color.White
                            } else {
                                Color.White.copy(alpha = 0.55f)
                            },
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
                if (showLabel) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                        color = if (selected) {
                            Color.White
                        } else {
                            Color.White.copy(alpha = 0.55f)
                        },
                    )
                }
            }
        }
    }
}

/**
 * The raised gold centre button of the approved nav bar (launch,
 * 1 Dec 2026). IDLE (no track loaded yet) = a plain gold play
 * button. PAUSED (a track is loaded but not playing) = that song's
 * cover art in a gold ring, with a white play triangle over a
 * small dark scrim — tapping it resumes the same song. While
 * PLAYING this button is not rendered at all: it has merged into
 * the mini player.
 */
@Composable
private fun CenterNavButton(
    track: Track?,
    size: Dp,
    raise: Dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .offset(y = raise)
            .size(size)
            .clip(CircleShape)
            .background(Color(0xFFD4AF37))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (track != null) {
            AsyncImage(
                model = ArtworkUrls.highResArtworkUrl(track.thumbnailUrl, track.videoId),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(2.dp)
                    .clip(CircleShape),
            )
            // Dark scrim so the white triangle reads on any cover.
            Box(
                modifier = Modifier
                    .size(size * 0.55f)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.35f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = "Resume",
                    tint = Color.White,
                    modifier = Modifier.size(size * 0.4f),
                )
            }
        } else {
            Icon(
                imageVector = Icons.Filled.PlayArrow,
                contentDescription = "Play",
                tint = Color(0xFF1A1A1A),
                modifier = Modifier.size(size * 0.55f),
            )
        }
    }
}

/**
 * Spotify Minimal's nav (launch, 1 Dec 2026) — the ONE exception
 * to the one-nav rule, by explicit user order: Spotify's own nav
 * (Home / Search / Your Library), white active tab, grey inactive,
 * NO centre button, NO neon glow. The Profile avatar stays a 4th
 * tab so Settings — which lives ONLY in the bottom-nav Profile
 * tab since the top-bar fix — stays reachable in every skin.
 */

@Composable
private fun YtMusicPillNav(
    currentRoute: String?,
    onTabClick: (Screen) -> Unit,
    onProfileClick: () -> Unit,
    profileAvatar: (@Composable () -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val tabs = listOf(
        Triple(Screen.Home, "Home", Icons.Filled.Home),
        Triple(Screen.Search, "Search", Icons.Filled.Search),
        Triple(Screen.Library, "Library", Icons.Filled.Bookmark),
    )
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(0.dp),
        color = YtMusicTokens.Panel,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().height(64.dp)
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            tabs.forEach { (screen, label, icon) ->
                val selected = currentRoute == screen.route ||
                    (currentRoute?.startsWith(screen.route) == true)
                Column(
                    modifier = Modifier.weight(1f).clickable { onTabClick(screen) }
                        .semantics { contentDescription = label }
                        .padding(vertical = 2.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(icon, contentDescription = null,
                        tint = if (selected) Color.White else YtMusicTokens.TextGrey,
                        modifier = Modifier.size(26.dp))
                    Text(label, style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                        color = if (selected) Color.White else YtMusicTokens.TextGrey)
                }
            }
            Column(
                modifier = Modifier.weight(1f).clickable(onClick = onProfileClick)
                    .semantics { contentDescription = "Profile" }
                    .padding(vertical = 2.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (profileAvatar != null) {
                    profileAvatar()
                } else {
                    Icon(Icons.Filled.Person, contentDescription = null,
                        tint = YtMusicTokens.TextGrey, modifier = Modifier.size(26.dp))
                }
                Text("Profile", style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                    color = YtMusicTokens.TextGrey)
            }
        }
    }
}

@Composable
private fun SpotifyPillNav(
    currentRoute: String?,
    onTabClick: (Screen) -> Unit,
    onProfileClick: () -> Unit,
    profileAvatar: (@Composable () -> Unit)?,
    modifier: Modifier = Modifier,
    // Echo-style shrink (2 Dec 2026): the pill collapses to
    // Home + Search circles, like every other skin.
    shrunk: Boolean = false,
    isPlaying: Boolean = false,
    // Paused-track fix (2 Dec 2026): the compact mini player
    // stays visible on pause in this skin, so the shrunk row
    // needs its 56 dp height whenever a track is loaded.
    hasTrack: Boolean = false,
) {
    if (shrunk) {
        Row(
            modifier = modifier
                .fillMaxWidth()
                .height(if (isPlaying || hasTrack) 56.dp else 48.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            NavCircleButton(
                icon = Icons.Filled.Home,
                label = "Home",
                selected = currentRoute == Screen.Home.route ||
                    (currentRoute?.startsWith(Screen.Home.route) == true),
                onClick = { onTabClick(Screen.Home) },
                accent = Color.White,
                surface = SpotifyTokens.Background,
                border = SpotifyTokens.Background,
            )
            NavCircleButton(
                icon = Icons.Filled.Search,
                label = "Search",
                selected = currentRoute == Screen.Search.route ||
                    (currentRoute?.startsWith(Screen.Search.route) == true),
                onClick = { onTabClick(Screen.Search) },
                accent = Color.White,
                surface = SpotifyTokens.Background,
                border = SpotifyTokens.Background,
            )
        }
        return
    }
    val tabs = listOf(
        Triple(Screen.Home, "Home", Icons.Filled.Home),
        Triple(Screen.Search, "Search", Icons.Filled.Search),
        Triple(Screen.Library, "Your Library", Icons.Filled.LibraryMusic),
    )
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(32.dp),
        color = SpotifyTokens.Background,
        tonalElevation = 4.dp,
        shadowElevation = 4.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            tabs.forEach { (screen, label, icon) ->
                val selected = currentRoute == screen.route ||
                    (currentRoute?.startsWith(screen.route) == true)
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { onTabClick(screen) }
                        // The visible label is "Your Library"; the
                        // content description stays "Library" so
                        // the pill regression test still finds it.
                        .semantics {
                            contentDescription =
                                if (screen == Screen.Library) "Library" else label
                        }
                        .padding(vertical = 1.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = if (selected) Color.White else SpotifyTokens.NavInactive,
                        modifier = Modifier.size(22.dp),
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                        color = if (selected) Color.White else SpotifyTokens.NavInactive,
                    )
                }
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clickable(onClick = onProfileClick)
                    .semantics { contentDescription = "Profile" }
                    .padding(vertical = 1.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (profileAvatar != null) {
                    profileAvatar()
                } else {
                    Icon(
                        imageVector = Icons.Filled.Person,
                        contentDescription = null,
                        tint = SpotifyTokens.NavInactive,
                        modifier = Modifier.size(22.dp),
                    )
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "Profile",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                    color = SpotifyTokens.NavInactive,
                )
            }
        }
    }
}

/**
 * High refresh rate (Appearance core #75, Dec 2026): prefer the
 * display's fastest mode while on; off caps at the fastest mode
 * at or below 60 Hz (or the slowest mode when the display has no
 * 60 Hz mode at all). A no-op on displays with a single mode.
 * Uses `preferredDisplayModeId`, so it only affects this app's
 * window — never a global setting.
 */
internal fun applyRefreshRate(activity: Activity, enabled: Boolean) {
    runCatching {
        @Suppress("DEPRECATION")
        val display = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            activity.display
        } else {
            activity.windowManager.defaultDisplay
        } ?: return
        val modes = display.supportedModes
        if (modes.isEmpty()) return
        val target = if (enabled) {
            modes.maxByOrNull { it.refreshRate }
        } else {
            modes.filter { it.refreshRate <= 60.5f }
                .maxByOrNull { it.refreshRate }
                ?: modes.minByOrNull { it.refreshRate }
        } ?: return
        val attributes = activity.window.attributes
        if (attributes.preferredDisplayModeId != target.modeId) {
            attributes.preferredDisplayModeId = target.modeId
            activity.window.attributes = attributes
        }
    }
}
