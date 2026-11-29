package com.mozammil.octave

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavHostController
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.mozammil.octave.ui.MainViewModel
import com.mozammil.octave.ui.navigation.OctaveNavHost
import com.mozammil.octave.ui.navigation.Screen
import com.mozammil.octave.ui.player.MiniPlayer
import com.mozammil.octave.ui.splash.SplashScreen
import com.mozammil.octave.ui.theme.OctaveTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val viewModel: MainViewModel = hiltViewModel()
            val accentKey by viewModel.accentColor.collectAsState()
            // Slice 2.3 (N2): a download notification tap carries
            // octave_route=downloads — open that screen on start.
            LaunchedEffect(Unit) {
                intent?.getStringExtra("octave_route")?.let { route ->
                    viewModel.pendingRoute.value = route
                }
            }
            OctaveTheme(accentKey = accentKey) {
                OctaveAppContent(viewModel = viewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        // The activity is already alive (notification tap while the
        // app runs): hand the route to the same flow the composable
        // collects, so it navigates exactly like a cold start.
        intent.getStringExtra("octave_route")?.let { route ->
            androidx.lifecycle.ViewModelProvider(this)[MainViewModel::class.java]
                .pendingRoute.value = route
        }
    }
}

/**
 * One activity, one nav graph. The bottom navigation is a floating pill
 * (ARCHITECTURE.md §5, §11): an opaque pill container floating above
 * the bottom edge, icons only — Home / Search / Library, nothing else.
 * The mini-player floats just above the pill in matching style — one
 * visual system. Pill + mini-player hide on the full player screen and
 * on the Settings screen.
 *
 * Slice 2.3e: the pill used to hold a ⋮ overflow with a Settings
 * popup. That popup floated over the mini-player on the user's phone
 * (the 2.3b -80 dp offset only moved the problem). The overflow is
 * gone entirely — no DropdownMenu / Popup may live in this nav — and
 * Settings now has a proper home: a labelled row in the Library
 * screen, a normal nav push to the Settings route (which hides pill
 * + mini-player, so no overlay is geometrically possible).
 */
@Composable
private fun OctaveAppContent(viewModel: MainViewModel) {
    val navController: NavHostController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    val isPlayerRoute = currentRoute == Screen.Player.route
    val isSettingsRoute = currentRoute == Screen.Settings.route

    val currentTrack by viewModel.currentTrack.collectAsState()
    val showChrome = !isPlayerRoute && !isSettingsRoute
    val showMiniPlayer = showChrome && currentTrack != null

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
    var showSplash by rememberSaveable { mutableStateOf(true) }

    // Bottom space for the floating chrome so content never slides
    // underneath the pill (or the mini-player above it).
    val bottomPadding = when {
        showMiniPlayer -> 148.dp
        showChrome -> 84.dp
        else -> 0.dp
    }

    Box(modifier = Modifier.fillMaxSize()) {
        OctaveNavHost(
            navController = navController,
            playerManager = viewModel.playerManager,
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = bottomPadding),
        )

        if (showChrome) {
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 12.dp),
            ) {
                if (showMiniPlayer) {
                    MiniPlayer(
                        viewModel = viewModel,
                        onClick = { navController.navigate(Screen.Player.route) },
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                }
                FloatingPillNav(
                    currentRoute = currentRoute,
                    onTabClick = { screen ->
                        navController.navigate(screen.route) {
                            popUpTo(Screen.Home.route) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                )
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
 * The floating pill nav: exactly three tabs — Home / Search / Library.
 *
 * Slice 2.3e: the ⋮ overflow + Settings DropdownMenu that used to live
 * here is deleted. Its popup floated over the mini-player on the user's
 * phone and no offset could fix a broken pattern, so the pattern is
 * gone: this composable must never contain a DropdownMenu, Popup or
 * overflow button again (see PillNavRegressionTest — a red test blocks
 * anyone re-adding it). Settings lives as a labelled row in Library.
 *
 * `internal` (not private) so the regression test can compose it.
 */
@Composable
internal fun FloatingPillNav(
    currentRoute: String?,
    onTabClick: (Screen) -> Unit,
    modifier: Modifier = Modifier,
) {
    val tabs = listOf(
        Triple(Screen.Home, "Home", Icons.Filled.Home),
        Triple(Screen.Search, "Search", Icons.Filled.Search),
        Triple(Screen.Library, "Library", Icons.Filled.LibraryMusic),
    )

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(32.dp),
        tonalElevation = 8.dp,
        shadowElevation = 8.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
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
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun PillNavItem(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Selected tab gets a filled capsule so the active destination is
    // obvious at a glance (Slice 2.1b pill polish).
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
