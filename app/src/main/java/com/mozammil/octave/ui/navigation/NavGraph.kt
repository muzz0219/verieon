package com.mozammil.octave.ui.navigation

import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.mozammil.octave.diagnostics.DiagnosticsScreen
import com.mozammil.octave.diagnostics.UpdatesScreen
import com.mozammil.octave.domain.player.PlayerManager
import com.mozammil.octave.ui.artist.AlbumScreen
import com.mozammil.octave.ui.artist.ArtistScreen
import com.mozammil.octave.ui.downloads.DownloadsScreen
import com.mozammil.octave.ui.history.HistoryScreen
import com.mozammil.octave.ui.home.HomeScreen
import com.mozammil.octave.ui.library.LibraryScreen
import com.mozammil.octave.ui.player.NowPlayingScreen
import com.mozammil.octave.ui.playlist.PlaylistDetailScreen
import com.mozammil.octave.ui.search.SearchScreen
import com.mozammil.octave.ui.settings.SettingsScreen
import com.mozammil.octave.ui.stats.StatsScreen

/**
 * Top-level destinations. The Search destination carries an optional
 * `query` argument; see [Screen.searchRoute] for building that route.
 * The bottom pill matches on the base route ("home" / "search" /
 * "library"). Artist / album / playlist are detail destinations reached
 * from Home shelves, search results, or the Library sections.
 */
sealed class Screen(val route: String) {
    object Home : Screen("home")
    object Search : Screen("search")
    object Library : Screen("library")
    object Player : Screen("player")
    object Artist : Screen("artist/{browseId}")
    object Album : Screen("album/{browseId}")
    object Playlist : Screen("playlist/{playlistId}")
    object Downloads : Screen("downloads")
    object Settings : Screen("settings")
    object History : Screen("history")
    object Stats : Screen("stats")
    object Diagnostics : Screen("diagnostics")
    object Updates : Screen("updates")

    companion object {
        const val SEARCH_ROUTE_WITH_ARG = "search?query={query}"

        fun searchRoute(query: String): String =
            "search?query=${Uri.encode(query)}"

        fun artistRoute(browseId: String): String = "artist/${Uri.encode(browseId)}"

        fun albumRoute(browseId: String): String = "album/${Uri.encode(browseId)}"

        fun playlistRoute(playlistId: String): String =
            "playlist/${Uri.encode(playlistId)}"
    }
}

@Composable
fun OctaveNavHost(
    navController: NavHostController,
    playerManager: PlayerManager,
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
                onTrackClick = { navController.navigate(Screen.Player.route) },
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
                onTrackClick = { navController.navigate(Screen.Player.route) },
                onArtistClick = { browseId ->
                    navController.navigate(Screen.artistRoute(browseId))
                },
                onAlbumClick = { browseId ->
                    navController.navigate(Screen.albumRoute(browseId))
                },
            )
        }
        composable(Screen.Library.route) {
            LibraryScreen(
                playerManager = playerManager,
                onSearchQuery = { query ->
                    navController.navigate(Screen.searchRoute(query))
                },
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
            )
        }
        composable(Screen.Downloads.route) {
            DownloadsScreen(
                onNavigateToSearch = { navController.navigate(Screen.Search.route) },
                onTrackClick = { navController.navigate(Screen.Player.route) },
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
                onTrackClick = { navController.navigate(Screen.Player.route) },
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
                onTrackClick = { navController.navigate(Screen.Player.route) },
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
                onTrackClick = { navController.navigate(Screen.Player.route) },
                onPlaylistDeleted = { navController.popBackStack() },
            )
        }
        composable(Screen.Settings.route) {
            SettingsScreen(
                onDiagnosticsClick = {
                    navController.navigate(Screen.Diagnostics.route)
                },
                onUpdatesClick = { navController.navigate(Screen.Updates.route) },
                onDownloadsClick = {
                    navController.navigate(Screen.Downloads.route)
                },
            )
        }
        composable(Screen.Diagnostics.route) {
            DiagnosticsScreen()
        }
        composable(Screen.Updates.route) {
            UpdatesScreen()
        }
        composable(Screen.Player.route) {
            NowPlayingScreen(
                onBack = { navController.popBackStack() },
            )
        }
    }
}
