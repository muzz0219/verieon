package com.mozammil.verieon.ui.navigation

import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.mozammil.verieon.diagnostics.DiagnosticsScreen
import com.mozammil.verieon.diagnostics.UpdatesScreen
import com.mozammil.verieon.diagnostics.UpcomingUpdateScreen
import com.mozammil.verieon.diagnostics.UptimeScreen
import com.mozammil.verieon.ui.about.AboutScreen
import com.mozammil.verieon.ui.about.ChangelogScreen
import com.mozammil.verieon.ui.about.CommitsScreen
import com.mozammil.verieon.ui.about.ContributorsScreen
import com.mozammil.verieon.domain.player.PlayerManager
import com.mozammil.verieon.ui.admin.AdminScreen
import com.mozammil.verieon.ui.aihub.AiHubScreen
import com.mozammil.verieon.ui.account.AccountScreen
import com.mozammil.verieon.ui.settings.AccountScreen as HubAccountScreen
import com.mozammil.verieon.ui.settings.YtmLoginScreen
import com.mozammil.verieon.ui.artist.AlbumScreen
import com.mozammil.verieon.ui.artist.ArtistScreen
import com.mozammil.verieon.ui.discovery.BrowseScreen
import com.mozammil.verieon.ui.discovery.DiscoveryScreen
import com.mozammil.verieon.ui.discovery.MoodsScreen
import com.mozammil.verieon.ui.flow.MusicFlowScreen
import com.mozammil.verieon.ui.downloads.DownloadsScreen
import com.mozammil.verieon.ui.echoconnect.EchoConnectScreen
import com.mozammil.verieon.ui.pcsync.PcSyncScreen
import com.mozammil.verieon.ui.history.HistoryScreen
import com.mozammil.verieon.ui.home.HomeScreen
import com.mozammil.verieon.ui.home.ShortcutsScreen
import com.mozammil.verieon.ui.library.LibraryScreen
import com.mozammil.verieon.ui.library.PlaylistImportScreen
import com.mozammil.verieon.ui.listen.ListenTogetherScreen
import com.mozammil.verieon.ui.listen.ListenTogetherSettingsScreen
import com.mozammil.verieon.ui.playlist.PlaylistDetailScreen
import com.mozammil.verieon.ui.search.SearchScreen
import com.mozammil.verieon.ui.settings.AccountScreen
import com.mozammil.verieon.ui.settings.ExtensionsScreen
import com.mozammil.verieon.ui.settings.ListenBrainzScreen
import com.mozammil.verieon.ui.ambient.AmbientModeScreen
import com.mozammil.verieon.ui.settings.SettingsScreen
import com.mozammil.verieon.ui.settings.AdvancedSettingsScreen
import com.mozammil.verieon.ui.settings.AiStatsSettingsScreen
import com.mozammil.verieon.ui.settings.AppearanceSettingsScreen
import com.mozammil.verieon.ui.settings.BackupSettingsScreen
import com.mozammil.verieon.ui.settings.DownloadsSettingsScreen
import com.mozammil.verieon.ui.settings.LyricsSettingsScreen
import com.mozammil.verieon.ui.settings.PlayerAudioSettingsScreen
import com.mozammil.verieon.ui.settings.PrivacySettingsScreen
import com.mozammil.verieon.ui.settings.StorageSettingsScreen
import com.mozammil.verieon.ui.stats.ListeningSummaryScreen
import com.mozammil.verieon.ui.stats.StatsScreen
import com.mozammil.verieon.ui.stats.WrappedScreen

/**
 * Top-level destinations. The Search destination carries an optional
 * `query` argument; see [Screen.searchRoute] for building that route.
 * The bottom pill matches on the base route ("home" / "search" /
 * "library"). Artist / album / playlist are detail destinations reached
 * from Home shelves, search results, or the Library sections.
 *
 * There is deliberately NO `player` route (player-as-bottom-sheet
 * slice, ARCHITECTURE.md §2/§5): tapping a track anywhere calls
 * [OctaveNavHost]'s `onOpenPlayer`, and MainActivity opens the player
 * as a bottom sheet over the current screen instead of navigating.
 */
sealed class Screen(val route: String) {
    object Home : Screen("home")
    object Search : Screen("search")
    object Library : Screen("library")
    object Artist : Screen("artist/{browseId}")
    object Album : Screen("album/{browseId}")
    object Playlist : Screen("playlist/{playlistId}")
    // Library rebuild (30 Nov 2026): the playlist import screen —
    // reached from the Library source toggle's Spotify side and
    // from the FAB's Import action.
    object PlaylistImport : Screen("playlist_import")
    object Downloads : Screen("downloads")
    object Settings : Screen("settings")
    // Account system (fix/account-system, Echo §9.2): Google login,
    // token login, multi-account, playlists. Reached from Settings.
    object Account : Screen("account")
    // Connected services (merge, 1 Dec 2026): the integrations-hub
    // screen (YouTube Music sync, Spotify, Last.fm) lives here, one
    // tap from Account — the Account screen itself is the
    // account-system screen (Google, cookie, accounts, playlists).
    object Integrations : Screen("integrations")
    // YouTube Music sign-in (fix/ytm-webview-login, 1 Dec 2026):
    // Google sign-in in an in-app WebView, Echo-style — the working
    // path that replaces the dead OAuth button and the paste-only
    // flow. Reached from Connected services and from Account.
    object YtmLogin : Screen("ytm_login")
    object History : Screen("history")
    object Stats : Screen("stats")
    object AiHub : Screen("ai_hub")
    object ListeningSummary : Screen("listening_summary")
    object Wrapped : Screen("wrapped")
    object Diagnostics : Screen("diagnostics")
    object Updates : Screen("updates")
    // Update / About (Echo §9.13–9.14, 1 Dec 2026): the About
    // screen and its history pages, the upcoming-update screen,
    // and the service-status (uptime) screen.
    object About : Screen("about")
    object Changelog : Screen("changelog")
    object Commits : Screen("commits")
    object Contributors : Screen("contributors")
    object UpcomingUpdate : Screen("upcoming_update")
    object ServiceStatus : Screen("service_status")
    // Integrations (30 Nov 2026): Listen Together (rooms) and the
    // in-app admin panel. ListenRoom carries an optional room code
    // — deep links (verieon://listen-together/<CODE>) land here.
    object Listen : Screen("listen")
    object ListenRoom : Screen("listen/{code}")
    // LT extras (1 Dec 2026): the Listen Together settings screen
    // (server URL, join approval, volume sync, blocked users, logs).
    object ListenSettings : Screen("listen_settings")
    object Admin : Screen("admin")
    // Echo Connect (1 Dec 2026): desktop pairing + LAN sync.
    object EchoConnect : Screen("echo_connect")
    // Sync to PC (20 Dec 2026): scan PC QR, approve, send library.
    object PcSync : Screen("pc_sync")
    // Separate listening sections (21 Dec 2026, boss order):
    // Audiobooks / Podcasts / Radio are their own screens from
    // Home cards; PC Remote is its own screen from Profile.
    // Never one mixed screen, never buried in Settings.
    object Audiobooks : Screen("audiobooks")
    object Podcasts : Screen("podcasts")
    object Radio : Screen("radio")
    object PcRemote : Screen("pc_remote")
    // Integrations leftover (1 Dec 2026): ListenBrainz scrobbling
    // and Extensions (custom audio servers + high-quality audio).
    object ListenBrainz : Screen("listenbrainz")
    object Extensions : Screen("extensions")
    // Slice 2.6: generic browse pages (charts, new releases,
    // mood/genre categories), the moods & genres screen, and the
    // home-shortcuts config screen.
    object Browse : Screen("browse/{browseId}")
    object Moods : Screen("moods")
    object Shortcuts : Screen("shortcuts")
    // Music Flow (Dec 2026): the full-screen swipe reel — reached
    // from the player's Music Flow tab and the App sheet.
    object MusicFlow : Screen("music_flow")
    // Discovery (fix/features-discovery): Echo Find, Music DNA, AI
    // playlists, local media — one hub screen.
    object Discover : Screen("discover")
    // Appearance (Echo §9.5.9): Ambient Mode — the landscape
    // split-screen player. A route, not a sheet: it locks the
    // orientation while open.
    object Ambient : Screen("ambient")
    // Settings hub reorg (1 Dec 2026): the old single-scroll
    // Settings screen is now a hub; each group opens its own
    // sub-screen. Routes are plain strings so the registry can
    // point search results at them without a Screen import.
    object SettingsAppearance : Screen("settings_appearance")
    object SettingsPlayerAudio : Screen("settings_player_audio")
    object SettingsLyrics : Screen("settings_lyrics")
    object SettingsPrivacy : Screen("settings_privacy")
    object SettingsStorage : Screen("settings_storage")
    // Downloads settings (v1.1): every download setting lives
    // here now — the Downloads screen itself is just the list.
    object SettingsDownloads : Screen("settings_downloads")
    object SettingsBackup : Screen("settings_backup")
    object SettingsAi : Screen("settings_ai")
    object SettingsAdvanced : Screen("settings_advanced")

    companion object {
        const val SEARCH_ROUTE_WITH_ARG = "search?query={query}"
        const val BROWSE_ROUTE_WITH_ARGS = "browse/{browseId}?params={params}&title={title}"
        const val PLAYLIST_IMPORT_ROUTE_WITH_ARG = "playlist_import?code={code}"
        const val ACCOUNT_ROUTE_WITH_ARGS =
            "account?spotify_code={spotify_code}&spotify_state={spotify_state}"

        fun accountRoute(code: String?, state: String?): String =
            if (code.isNullOrBlank() || state.isNullOrBlank()) "account"
            else "account?spotify_code=${Uri.encode(code)}&spotify_state=${Uri.encode(state)}"

        fun searchRoute(query: String): String =
            "search?query=${Uri.encode(query)}"

        fun playlistImportRoute(code: String?): String =
            if (code.isNullOrBlank()) "playlist_import"
            else "playlist_import?code=${Uri.encode(code)}"

        fun listenRoomRoute(code: String): String =
            "listen/${Uri.encode(code)}"

        fun browseRoute(browseId: String, params: String?, title: String): String {
            val encodedParams = params?.let { "&params=${Uri.encode(it)}" }.orEmpty()
            return "browse/${Uri.encode(browseId)}?title=${Uri.encode(title)}$encodedParams"
        }

        fun artistRoute(browseId: String): String = "artist/${Uri.encode(browseId)}"

        fun albumRoute(browseId: String): String = "album/${Uri.encode(browseId)}"

        fun playlistRoute(playlistId: String): String =
            "playlist/${Uri.encode(playlistId)}"
    }
}

/**
 * The app's nav graph. `onOpenPlayer` opens the player bottom sheet
 * (hosted by MainActivity) — every track row in every destination
 * calls it instead of navigating, because the player is a sheet, not
 * a route (player-as-bottom-sheet slice, ARCHITECTURE.md §2/§5).
 */
@Composable
fun OctaveNavHost(
    navController: NavHostController,
    playerManager: PlayerManager,
    onOpenPlayer: () -> Unit,
    /** Videos search tab (Dec 2026): a video result opens the player sheet on the Video tab. */
    onOpenPlayerVideo: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    NavHost(
        navController = navController,
        startDestination = Screen.Home.route,
        modifier = modifier,
    ) {
        composable(Screen.Home.route) {
            HomeScreen(
                onNavigateToSearch = { query ->
                    navController.navigate(Screen.searchRoute(query))
                },
                onArtistClick = { browseId ->
                    navController.navigate(Screen.artistRoute(browseId))
                },
                onAlbumClick = { browseId ->
                    navController.navigate(Screen.albumRoute(browseId))
                },
                onPlaylistClick = { playlistId ->
                    navController.navigate(Screen.playlistRoute(playlistId))
                },
                onTrackClick = onOpenPlayer,
                onBrowsePageClick = { browseId, params, title ->
                    navController.navigate(Screen.browseRoute(browseId, params, title))
                },
                onMoodsClick = { navController.navigate(Screen.Moods.route) },
                onAudiobooksClick = { navController.navigate(Screen.Audiobooks.route) },
                onPodcastsClick = { navController.navigate(Screen.Podcasts.route) },
                onRadioClick = { navController.navigate(Screen.Radio.route) },
                onShortcutsClick = { navController.navigate(Screen.Shortcuts.route) },
            )
        }
        composable(
            route = Screen.SEARCH_ROUTE_WITH_ARG,
            arguments = listOf(
                navArgument("query") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
            ),
        ) { backStackEntry ->
            SearchScreen(
                initialQuery = backStackEntry.arguments?.getString("query") ?: "",
                // SearchScreen plays the track itself and passes it
                // through; the sheet only needs opening. A video row
                // plays the video and opens the sheet on the Video tab.
                onTrackClick = { onOpenPlayer() },
                onVideoClick = { onOpenPlayerVideo() },
                onArtistClick = { browseId ->
                    navController.navigate(Screen.artistRoute(browseId))
                },
                onAlbumClick = { browseId ->
                    navController.navigate(Screen.albumRoute(browseId))
                },
                onPlaylistClick = { browseId ->
                    navController.navigate(Screen.playlistRoute(browseId))
                },
                onBrowseCategoryClick = { category ->
                    navController.navigate(
                        Screen.browseRoute(category.browseId, category.params, category.name),
                    )
                },
            )
        }
        composable(Screen.Library.route) {
            LibraryScreen(
                playerManager = playerManager,
                onPlaylistClick = { playlistId ->
                    navController.navigate(Screen.playlistRoute(playlistId))
                },
                onDownloadsClick = {
                    navController.navigate(Screen.Downloads.route)
                },
                onGoToSearch = {
                    navController.navigate(Screen.Search.route)
                },
                onHistoryClick = {
                    navController.navigate(Screen.History.route)
                },
                onImportPlaylistClick = {
                    navController.navigate(Screen.PlaylistImport.route)
                },
            )
        }
        composable(
            route = Screen.PLAYLIST_IMPORT_ROUTE_WITH_ARG,
            arguments = listOf(
                navArgument("code") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
            ),
        ) { backStackEntry ->
            PlaylistImportScreen(
                onBack = { navController.popBackStack() },
                onPlaylistClick = { playlistId ->
                    navController.navigate(Screen.playlistRoute(playlistId))
                },
                initialCode = backStackEntry.arguments?.getString("code").orEmpty(),
            )
        }
        composable(Screen.History.route) {
            HistoryScreen(
                playerManager = playerManager,
                onBack = { navController.popBackStack() },
            )
        }
        composable(Screen.Stats.route) {
            StatsScreen(
                playerManager = playerManager,
                onBack = { navController.popBackStack() },
                onDiagnosticsClick = {
                    navController.navigate(Screen.Diagnostics.route)
                },
            )
        }
        composable(Screen.Downloads.route) {
            DownloadsScreen(
                onNavigateToSearch = { navController.navigate(Screen.Search.route) },
                onTrackClick = onOpenPlayer,
            )
        }
        composable(
            route = Screen.Artist.route,
            arguments = listOf(
                navArgument("browseId") { type = NavType.StringType },
            ),
        ) { backStackEntry ->
            ArtistScreen(
                browseId = backStackEntry.arguments?.getString("browseId").orEmpty(),
                onArtistClick = { browseId ->
                    navController.navigate(Screen.artistRoute(browseId))
                },
                onAlbumClick = { browseId ->
                    navController.navigate(Screen.albumRoute(browseId))
                },
                onPlaylistClick = { playlistId ->
                    navController.navigate(Screen.playlistRoute(playlistId))
                },
                onTrackClick = onOpenPlayer,
            )
        }
        composable(
            route = Screen.Album.route,
            arguments = listOf(
                navArgument("browseId") { type = NavType.StringType },
            ),
        ) { backStackEntry ->
            AlbumScreen(
                browseId = backStackEntry.arguments?.getString("browseId").orEmpty(),
                onArtistClick = { browseId ->
                    navController.navigate(Screen.artistRoute(browseId))
                },
                onAlbumClick = { browseId ->
                    navController.navigate(Screen.albumRoute(browseId))
                },
                onTrackClick = onOpenPlayer,
            )
        }
        composable(
            route = Screen.Playlist.route,
            arguments = listOf(
                navArgument("playlistId") { type = NavType.StringType },
            ),
        ) { backStackEntry ->
            PlaylistDetailScreen(
                playlistId = backStackEntry.arguments?.getString("playlistId").orEmpty(),
                onPlaylistClick = { playlistId ->
                    navController.navigate(Screen.playlistRoute(playlistId))
                },
                // PlaylistDetailScreen plays the track itself and
                // passes it through; the sheet only needs opening.
                onTrackClick = { onOpenPlayer() },
                onPlaylistDeleted = { navController.popBackStack() },
            )
        }
        composable(Screen.Settings.route) {
            SettingsScreen(
                onAccountClick = {
                    navController.navigate(Screen.Account.route)
                },
                onIntegrationsClick = {
                    navController.navigate(Screen.Integrations.route)
                },
                onEchoConnectClick = {
                    navController.navigate(Screen.EchoConnect.route)
                },
                onListenTogetherSettingsClick = {
                    navController.navigate(Screen.ListenSettings.route)
                },
                onUpdatesClick = { navController.navigate(Screen.Updates.route) },
                onAboutClick = { navController.navigate(Screen.About.route) },
                onAdminClick = {
                    navController.navigate(Screen.Admin.route)
                },
                onDiagnosticsClick = {
                    navController.navigate(Screen.Diagnostics.route)
                },
                onBack = { navController.popBackStack() },
                onNavigateToRoute = { route -> navController.navigate(route) },
            )
        }
        composable(Screen.SettingsAppearance.route) {
            AppearanceSettingsScreen(
                onAmbientClick = { navController.navigate(Screen.Ambient.route) },
                onBack = { navController.popBackStack() },
            )
        }
        composable(Screen.SettingsPlayerAudio.route) {
            PlayerAudioSettingsScreen(
                onDownloadsClick = {
                    navController.navigate(Screen.Downloads.route)
                },
                onListenBrainzClick = {
                    navController.navigate(Screen.ListenBrainz.route)
                },
                onExtensionsClick = {
                    navController.navigate(Screen.Extensions.route)
                },
                onBack = { navController.popBackStack() },
            )
        }
        composable(Screen.SettingsLyrics.route) {
            LyricsSettingsScreen(
                onBack = { navController.popBackStack() },
            )
        }
        composable(Screen.SettingsPrivacy.route) {
            PrivacySettingsScreen(
                onBack = { navController.popBackStack() },
            )
        }
        composable(Screen.SettingsStorage.route) {
            StorageSettingsScreen(
                onDownloadsClick = {
                    navController.navigate(Screen.Downloads.route)
                },
                onBack = { navController.popBackStack() },
            )
        }
        composable(Screen.SettingsDownloads.route) {
            DownloadsSettingsScreen(
                onBack = { navController.popBackStack() },
            )
        }
        composable(Screen.SettingsBackup.route) {
            BackupSettingsScreen(
                onBack = { navController.popBackStack() },
            )
        }
        composable(Screen.SettingsAi.route) {
            AiStatsSettingsScreen(
                onAiHubClick = { navController.navigate(Screen.AiHub.route) },
                onListeningSummaryClick = {
                    navController.navigate(Screen.ListeningSummary.route)
                },
                onWrappedClick = { navController.navigate(Screen.Wrapped.route) },
                onDiscoverClick = { navController.navigate(Screen.Discover.route) },
                onBack = { navController.popBackStack() },
            )
        }
        composable(Screen.SettingsAdvanced.route) {
            AdvancedSettingsScreen(
                onEchoConnectClick = {
                    navController.navigate(Screen.EchoConnect.route)
                },
                onAdminClick = {
                    navController.navigate(Screen.Admin.route)
                },
                onDiagnosticsClick = {
                    navController.navigate(Screen.Diagnostics.route)
                },
                onBack = { navController.popBackStack() },
            )
        }
        composable(Screen.AiHub.route) {
            AiHubScreen(
                onBack = { navController.popBackStack() },
            )
        }
        composable(Screen.ListeningSummary.route) {
            ListeningSummaryScreen(
                playerManager = playerManager,
                onBack = { navController.popBackStack() },
            )
        }
        composable(Screen.Wrapped.route) {
            WrappedScreen(
                playerManager = playerManager,
                onBack = { navController.popBackStack() },
            )
        }
        composable(Screen.Account.route) {
            AccountScreen(
                onBack = { navController.popBackStack() },
                onPlaylistClick = { playlistId ->
                    navController.navigate(Screen.playlistRoute(playlistId))
                },
                onIntegrationsClick = {
                    navController.navigate(Screen.Integrations.route)
                },
                onYtmLoginClick = {
                    navController.navigate(Screen.YtmLogin.route)
                },
            )
        }
        composable(Screen.Integrations.route) {
            HubAccountScreen(
                onBack = { navController.popBackStack() },
                onYtmLoginClick = {
                    navController.navigate(Screen.YtmLogin.route)
                },
            )
        }
        composable(Screen.YtmLogin.route) {
            YtmLoginScreen(
                onBack = { navController.popBackStack() },
            )
        }
        composable(Screen.ListenBrainz.route) {
            ListenBrainzScreen(
                onBack = { navController.popBackStack() },
            )
        }
        composable(Screen.Extensions.route) {
            ExtensionsScreen(
                onBack = { navController.popBackStack() },
            )
        }
        composable(Screen.Discover.route) {
            DiscoveryScreen(
                playerManager = playerManager,
                onBack = { navController.popBackStack() },
                onOpenPlayer = onOpenPlayer,
                onPlaylistClick = { playlistId ->
                    navController.navigate(Screen.playlistRoute(playlistId.toString()))
                },
            )
        }
        composable(Screen.Ambient.route) {
            AmbientModeScreen(
                onBack = { navController.popBackStack() },
            )
        }
        composable(Screen.Diagnostics.route) {
            DiagnosticsScreen()
        }
        composable(Screen.Updates.route) {
            UpdatesScreen(
                onUpcomingClick = {
                    navController.navigate(Screen.UpcomingUpdate.route)
                },
            )
        }
        composable(Screen.UpcomingUpdate.route) {
            UpcomingUpdateScreen(
                onContributorsClick = {
                    navController.navigate(Screen.Contributors.route)
                },
                onCheckForUpdateClick = {
                    navController.navigate(Screen.Updates.route)
                },
            )
        }
        composable(Screen.About.route) {
            AboutScreen(
                onChangelogClick = {
                    navController.navigate(Screen.Changelog.route)
                },
                onCommitsClick = {
                    navController.navigate(Screen.Commits.route)
                },
                onContributorsClick = {
                    navController.navigate(Screen.Contributors.route)
                },
                onUpcomingClick = {
                    navController.navigate(Screen.UpcomingUpdate.route)
                },
                onServiceStatusClick = {
                    navController.navigate(Screen.ServiceStatus.route)
                },
            )
        }
        composable(Screen.Changelog.route) {
            ChangelogScreen()
        }
        composable(Screen.Commits.route) {
            CommitsScreen()
        }
        composable(Screen.Contributors.route) {
            ContributorsScreen()
        }
        composable(Screen.ServiceStatus.route) {
            UptimeScreen()
        }
        // Integrations (30 Nov 2026): Listen Together lobby + room
        // (optional code from a deep link) and the admin panel.
        composable(Screen.Listen.route) {
            ListenTogetherScreen(
                onBack = { navController.popBackStack() },
                onTrackClick = onOpenPlayer,
            )
        }
        composable(
            route = Screen.ListenRoom.route,
            arguments = listOf(
                navArgument("code") { type = NavType.StringType },
            ),
        ) { backStackEntry ->
            ListenTogetherScreen(
                onBack = { navController.popBackStack() },
                onTrackClick = onOpenPlayer,
            )
        }
        composable(Screen.Admin.route) {
            AdminScreen(
                onBack = { navController.popBackStack() },
            )
        }
        // Integrations hub (1 Dec 2026): Connected services screen.
        // The optional spotify_code/spotify_state args arrive only
        // from an external-browser Spotify callback (see MainActivity).
        composable(
            route = Screen.ACCOUNT_ROUTE_WITH_ARGS,
            arguments = listOf(
                navArgument("spotify_code") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
                navArgument("spotify_state") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
            ),
        ) { backStackEntry ->
            HubAccountScreen(
                onBack = { navController.popBackStack() },
                onYtmLoginClick = {
                    navController.navigate(Screen.YtmLogin.route)
                },
                spotifyCode = backStackEntry.arguments?.getString("spotify_code"),
                spotifyState = backStackEntry.arguments?.getString("spotify_state"),
            )
        }
        // Echo Connect (1 Dec 2026): desktop pairing + LAN sync.
        composable(Screen.EchoConnect.route) {
            EchoConnectScreen(
            )
        }
        // Sync to PC (20 Dec 2026): QR pairing with the PC app.
        composable(Screen.PcSync.route) {
            PcSyncScreen(
                onBack = { navController.popBackStack() },
            )
        }
        composable(Screen.Audiobooks.route) {
            com.mozammil.verieon.ui.extras.AudiobooksScreen(
                onBack = { navController.popBackStack() },
            )
        }
        composable(Screen.Podcasts.route) {
            com.mozammil.verieon.ui.extras.PodcastsScreen(
                onBack = { navController.popBackStack() },
            )
        }
        composable(Screen.Radio.route) {
            com.mozammil.verieon.ui.extras.RadioScreen(
                onBack = { navController.popBackStack() },
            )
        }
        composable(Screen.PcRemote.route) {
            com.mozammil.verieon.ui.extras.PcRemoteScreen(
                onBack = { navController.popBackStack() },
            )
        }
        // LT extras (1 Dec 2026): Listen Together settings.
        composable(Screen.ListenSettings.route) {
            ListenTogetherSettingsScreen(
                onBack = { navController.popBackStack() },
            )
        }
        // Slice 2.6 destinations (new routes only — the pill, top
        // bar, sheet and docked mini-player from 2.3e are untouched).
        composable(
            route = Screen.BROWSE_ROUTE_WITH_ARGS,
            arguments = listOf(
                navArgument("browseId") { type = NavType.StringType },
                navArgument("params") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
                navArgument("title") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
            ),
        ) { backStackEntry ->
            BrowseScreen(
                browseId = backStackEntry.arguments?.getString("browseId").orEmpty(),
                params = backStackEntry.arguments?.getString("params"),
                title = backStackEntry.arguments?.getString("title") ?: "Browse",
                onArtistClick = { browseId ->
                    navController.navigate(Screen.artistRoute(browseId))
                },
                onAlbumClick = { browseId ->
                    navController.navigate(Screen.albumRoute(browseId))
                },
                onPlaylistClick = { playlistId ->
                    navController.navigate(Screen.playlistRoute(playlistId))
                },
                onTrackClick = onOpenPlayer,
            )
        }
        composable(Screen.Moods.route) {
            MoodsScreen(
                onCategoryClick = { category ->
                    navController.navigate(
                        Screen.browseRoute(category.browseId, category.params, category.name),
                    )
                },
            )
        }
        composable(Screen.Shortcuts.route) {
            ShortcutsScreen()
        }
        composable(Screen.MusicFlow.route) {
            MusicFlowScreen(
                onBack = { navController.popBackStack() },
            )
        }
    }
}
