package com.mozammil.octave.ui.navigation

import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.mozammil.octave.domain.player.PlayerManager
import com.mozammil.octave.ui.home.HomeScreen
import com.mozammil.octave.ui.library.LibraryScreen
import com.mozammil.octave.ui.player.NowPlayingScreen
import com.mozammil.octave.ui.search.SearchScreen

/**
 * Top-level destinations. The Search destination carries an optional
 * `query` argument; see [Screen.searchRoute] for building that route.
 * The bottom bar matches on the base route ("home" / "search" / "library").
 */
sealed class Screen(val route: String) {
    object Home : Screen("home")
    object Search : Screen("search")
    object Library : Screen("library")
    object Player : Screen("player")

    companion object {
        const val SEARCH_ROUTE_WITH_ARG = "search?query={query}"

        fun searchRoute(query: String): String =
            "search?query=${Uri.encode(query)}"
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
            )
        }
        composable(Screen.Library.route) {
            LibraryScreen(
                playerManager = playerManager,
                onSearchQuery = { query ->
                    navController.navigate(Screen.searchRoute(query))
                },
            )
        }
        composable(Screen.Player.route) {
            NowPlayingScreen(
                onBack = { navController.popBackStack() },
            )
        }
    }
}
