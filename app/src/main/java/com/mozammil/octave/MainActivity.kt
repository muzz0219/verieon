package com.mozammil.octave

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavHostController
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.mozammil.octave.ui.MainViewModel
import com.mozammil.octave.ui.navigation.OctaveNavHost
import com.mozammil.octave.ui.navigation.Screen
import com.mozammil.octave.ui.player.MiniPlayer
import com.mozammil.octave.ui.theme.OctaveTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            OctaveTheme {
                OctaveAppContent()
            }
        }
    }
}

@Composable
private fun OctaveAppContent() {
    val viewModel: MainViewModel = hiltViewModel()
    val navController: NavHostController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    val isPlayerRoute = currentRoute == Screen.Player.route

    val currentTrack by viewModel.currentTrack.collectAsState()

    val bottomNavItems = listOf(
        Triple(Screen.Home, "Home", Icons.Filled.Home),
        Triple(Screen.Search, "Search", Icons.Filled.Search),
        Triple(Screen.Library, "Library", Icons.Filled.LibraryMusic),
    )

    Scaffold(
        bottomBar = {
            if (!isPlayerRoute) {
                NavigationBar {
                    bottomNavItems.forEach { (screen, label, icon) ->
                        val selected = currentRoute == screen.route ||
                            (currentRoute?.startsWith(screen.route) == true)
                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                navController.navigate(screen.route) {
                                    popUpTo(Screen.Home.route) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(icon, contentDescription = label) },
                            label = { Text(label) },
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            Box(modifier = Modifier.weight(1f)) {
                OctaveNavHost(
                    navController = navController,
                    playerManager = viewModel.playerManager,
                )
            }
            // Mini player sits above the bottom bar, hidden on the full
            // player screen and whenever nothing is playing/queued.
            if (currentTrack != null && !isPlayerRoute) {
                MiniPlayer(
                    viewModel = viewModel,
                    onClick = { navController.navigate(Screen.Player.route) },
                )
            }
        }
    }
}
