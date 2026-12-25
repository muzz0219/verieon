package com.mozammil.verieon.ui.settings

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.view.ViewGroup
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.hilt.navigation.compose.hiltViewModel
import coil.compose.AsyncImage
import com.mozammil.verieon.data.integrations.SpotifyAuth
import com.mozammil.verieon.data.integrations.SpotifyPlaylist
import com.mozammil.verieon.ui.common.SkinWashBackground
import com.mozammil.verieon.ui.theme.DesignTokens
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Account screen — the Integrations hub (1 Dec 2026).
 *
 * Echo's Account screen, grouped the same way (echo-features-ui.md
 * §9.2): PERSONAL CLOUD is Verieon's YouTube Music row, and
 * INTEGRATIONS holds Spotify and Last.fm. The sections reuse
 * [SettingsSection], so the hub looks like the rest of Settings in
 * all ten skins — same cards, same gold titles under Aurora.
 *
 * Honesty is the whole point of this screen: a row says "Connected"
 * only when a live check passed, every sync/import reports real
 * counts, and anything that needs the user's own setup (a YouTube
 * cookie, a Last.fm login — a Spotify developer app only when the
 * app was built without Verieon's own ID baked in) says so in
 * plain words with the steps. Nothing here shows a fake connected
 * state. Subsonic/Navidrome and Jellyfin are deliberately NOT
 * listed: Verieon has no account of its own to link them to,
 * and a dead row would be a lie.
 */
@Composable
fun AccountScreen(
    onBack: () -> Unit,
    spotifyCode: String? = null,
    spotifyState: String? = null,
    // WebView sign-in (fix/ytm-webview-login): the "Connect account"
    // button opens the in-app Google sign-in; the paste dialog stays
    // as "Advanced login" for when the WebView flow is blocked.
    onYtmLoginClick: () -> Unit = {},
    viewModel: AccountViewModel = hiltViewModel(),
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsState()
    val scrollState = rememberScrollState()

    // External-browser Spotify callback (see NavGraph + MainActivity):
    // the code/state arrive as nav args; complete the connect once.
    LaunchedEffect(spotifyCode, spotifyState) {
        if (!spotifyCode.isNullOrBlank() && !spotifyState.isNullOrBlank()) {
            viewModel.completeSpotifyConnect(spotifyCode, spotifyState)
        }
    }

    var showYtmDialog by rememberSaveable { mutableStateOf(false) }
    var showLastFmDialog by rememberSaveable { mutableStateOf(false) }

    Box(modifier = modifier.fillMaxSize()) {
        SkinWashBackground()
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(horizontal = DesignTokens.ScreenPadding, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(DesignTokens.SectionGap),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.Filled.ArrowBack,
                        contentDescription = "Back",
                    )
                }
                Text(
                    text = "Connected services",
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }

            Text(
                text = "Connect your music accounts. Verieon never shows " +
                    "a service as connected unless it really is — and " +
                    "nothing here uploads your library anywhere.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            if (state.statusMessage != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = state.statusMessage ?: "",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = { viewModel.clearStatus() }) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Dismiss",
                        )
                    }
                }
            }

            // --- YouTube Music -----------------------------------------
            SettingsSection(
                title = "YouTube Music",
                labelIcon = { YoutubeMusicLogoMark(Modifier.fillMaxSize()) },
            ) {
                Text(
                    text = if (state.ytmConnected) {
                        "Connected — your liked songs and playlists can sync into Verieon."
                    } else {
                        "Not connected — syncing needs your YouTube Music account."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(8.dp))
                if (!state.ytmConnected) {
                    Text(
                        text = "Without a sign-in, Verieon still plays, searches " +
                            "and builds radio from YouTube Music — it just " +
                            "cannot see your personal library. Sign in with " +
                            "your Google account: YouTube Music opens inside " +
                            "the app and you sign in there, like Echo. " +
                            "Verieon never sees your password.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(onClick = onYtmLoginClick) {
                        Text("Sign in with Google")
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    TextButton(onClick = { showYtmDialog = true }) {
                        Text("Advanced login (paste a cookie)")
                    }
                } else {
                    if (!state.ytmCookieEncrypted) {
                        Text(
                            text = "Your YouTube Music session is stored " +
                                "unencrypted on this device — the encrypted " +
                                "store could not be created here.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                    AccountToggleRow(
                        title = "Sync liked songs",
                        subtitle = "Your liked songs become Verieon likes.",
                        checked = state.ytmSyncLiked,
                        onCheckedChange = { viewModel.setYtmSyncLiked(it) },
                    )
                    AccountToggleRow(
                        title = "Sync playlists",
                        subtitle = "Your account playlists become Verieon playlists.",
                        checked = state.ytmSyncPlaylists,
                        onCheckedChange = { viewModel.setYtmSyncPlaylists(it) },
                    )
                    AccountToggleRow(
                        title = "Use login for browsing",
                        subtitle = "Browse YouTube Music as your account (your home feed, your recommendations). Off keeps browsing anonymous.",
                        checked = state.ytmUseLoginForBrowse,
                        onCheckedChange = { viewModel.setYtmUseLoginForBrowse(it) },
                    )
                    if (state.ytmLastSyncAt > 0L) {
                        Text(
                            text = "Last sync: ${formatSyncTime(state.ytmLastSyncAt)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(
                        onClick = { viewModel.syncYtm() },
                        enabled = !state.busy,
                    ) {
                        Text(if (state.busy) "Syncing…" else "Sync now")
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    TextButton(onClick = { viewModel.signOutYtm() }) {
                        Text("Sign out")
                    }
                }
            }

            // --- Spotify ------------------------------------------------
            SettingsSection(
                title = "Spotify",
                labelIcon = { SpotifyLogoMark(Modifier.fillMaxSize()) },
            ) {
                Text(
                    text = "Connect Spotify for recommendations — your top " +
                        "tracks and playlists can be imported into Verieon. " +
                        "Playback stays on YouTube Music; nothing is " +
                        "streamed from Spotify.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(8.dp))
                if (!state.spotifyConnected) {
                    SpotifySetupSection(
                        clientId = state.spotifyClientId,
                        bakedInClientId = state.spotifyClientIdBakedIn,
                        onConnect = { viewModel.beginSpotifyConnect() },
                        onSaveClientId = { viewModel.setSpotifyClientId(it) },
                    )
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (state.spotifyAvatar != null) {
                            AsyncImage(
                                model = state.spotifyAvatar,
                                contentDescription = "Spotify profile picture",
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape),
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = (state.spotifyName?.firstOrNull()
                                        ?: 'S').toString(),
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = state.spotifyName ?: "Spotify account",
                                style = MaterialTheme.typography.titleSmall,
                            )
                            Text(
                                text = "Connected",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "Recommendations from",
                        style = MaterialTheme.typography.titleSmall,
                    )
                    AccountRadioRow(
                        title = "YouTube Music",
                        selected = state.recommendationSource == "youtube",
                        onClick = { viewModel.setRecommendationSource("youtube") },
                    )
                    AccountRadioRow(
                        title = "Spotify",
                        subtitle = "Your top tracks seed the Brain's recommendations.",
                        selected = state.recommendationSource == "spotify",
                        onClick = { viewModel.setRecommendationSource("spotify") },
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(onClick = { viewModel.importSpotifyTopTracks() }) {
                        Text("Import my top tracks")
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    SpotifyPlaylistsSection(
                        playlists = state.spotifyPlaylists,
                        loaded = state.spotifyPlaylistsLoaded,
                        busy = state.busy,
                        onLoad = { viewModel.loadSpotifyPlaylists() },
                        onImport = { viewModel.importSpotifyPlaylist(it) },
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    TextButton(onClick = { viewModel.disconnectSpotify() }) {
                        Text("Disconnect Spotify")
                    }
                }
            }

            // --- Last.fm -------------------------------------------------
            SettingsSection(title = "Last.fm") {
                if (!state.lastFmConfigured) {
                    Text(
                        text = "Last.fm is not available in this build — the app " +
                            "key was not included at build time. It works in " +
                            "the release builds from the project.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else if (!state.lastFmConnected) {
                    Text(
                        text = "Log in with your Last.fm account to scrobble " +
                            "what you play. Your password is used once to " +
                            "log in and is never stored.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedButton(onClick = { showLastFmDialog = true }) {
                        Text("Log in to Last.fm")
                    }
                } else {
                    Text(
                        text = "Connected as ${state.lastFmUsername ?: "your account"}",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    AccountToggleRow(
                        title = "Scrobble played tracks",
                        subtitle = "A track counts once half of it — or 4 minutes — has played.",
                        checked = state.lastFmScrobble,
                        onCheckedChange = { viewModel.setLastFmScrobble(it) },
                    )
                    AccountToggleRow(
                        title = "Send now playing",
                        subtitle = "Tell Last.fm what started playing.",
                        checked = state.lastFmNowPlaying,
                        onCheckedChange = { viewModel.setLastFmNowPlaying(it) },
                    )
                    AccountToggleRow(
                        title = "Send liked tracks as loves",
                        subtitle = "Tracks you like in Verieon are loved on Last.fm too.",
                        checked = state.lastFmSendLikes,
                        onCheckedChange = { viewModel.setLastFmSendLikes(it) },
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    TextButton(onClick = { viewModel.logoutLastFm() }) {
                        Text("Log out of Last.fm")
                    }
                }
            }
        }
    }

    if (showYtmDialog) {
        YtmCookieDialog(
            onDismiss = { showYtmDialog = false },
            onConnect = { cookie ->
                showYtmDialog = false
                viewModel.connectYtm(cookie)
            },
        )
    }
    if (showLastFmDialog) {
        LastFmLoginDialog(
            onDismiss = { showLastFmDialog = false },
            onLogin = { username, password ->
                showLastFmDialog = false
                viewModel.loginLastFm(username, password)
            },
        )
    }
    // Spotify sign-in opens in the real browser (25 Dec 2026):
    // Google blocks "Continue with Google" inside embedded
    // WebViews, so the boss could not log in with Google.
    // Spotify redirects to verieon://spotify-callback, which
    // MainActivity already handles.
    val spotifyContext = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(state.spotifyAuthUrl) {
        val url = state.spotifyAuthUrl ?: return@LaunchedEffect
        runCatching {
            spotifyContext.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse(url)),
            )
        }.onFailure {
            viewModel.spotifyAuthFailed("No browser found to open Spotify sign-in.")
        }
        viewModel.dismissSpotifyAuth()
    }
    if (false && state.spotifyAuthUrl != null) {
        SpotifyAuthDialog(
            authUrl = state.spotifyAuthUrl ?: "",
            onCode = { code, authState -> viewModel.completeSpotifyConnect(code, authState) },
            onError = { message -> viewModel.spotifyAuthFailed(message) },
            onDismiss = { viewModel.dismissSpotifyAuth() },
        )
    }
}

@Composable
private fun AccountToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun AccountRadioRow(
    title: String,
    subtitle: String? = null,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = onClick)
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium)
            if (subtitle != null) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/**
 * Spotify one-time setup — only when the build has no baked-in
 * client ID. When Verieon's own app ID is baked in
 * ([AccountUiState.spotifyClientIdBakedIn]) there is nothing to set
 * up: the field, the save button and the setup steps are all hidden
 * and the user just taps Connect and signs in, like Echo. The
 * fallback below stays for builds without a baked-in ID.
 */
@Composable
private fun SpotifySetupSection(
    clientId: String,
    bakedInClientId: Boolean,
    onConnect: () -> Unit,
    onSaveClientId: (String) -> Unit,
) {
    var clientIdText by rememberSaveable { mutableStateOf("") }
    var initialised by rememberSaveable { mutableStateOf(false) }
    var showHelp by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(clientId) {
        if (!initialised) {
            clientIdText = clientId
            initialised = true
        }
    }

    if (bakedInClientId) {
        Text(
            text = "Not connected. Tap Connect Spotify and sign in " +
                "on Spotify's own page — no setup needed.",
            style = MaterialTheme.typography.bodyMedium,
        )
        Spacer(modifier = Modifier.height(12.dp))
        Button(onClick = onConnect) {
            Text("Connect Spotify")
        }
        return
    }

    Text(
        text = "Not connected. Spotify needs a one-time setup: create " +
            "a free Spotify developer app and paste its Client ID " +
            "here. No secret is ever needed.",
        style = MaterialTheme.typography.bodyMedium,
    )
    Spacer(modifier = Modifier.height(12.dp))
    OutlinedTextField(
        value = clientIdText,
        onValueChange = { clientIdText = it.trim() },
        modifier = Modifier.fillMaxWidth(),
        label = { Text("Spotify Client ID") },
        placeholder = { Text("e.g. 8a1b2c3d4e5f6a7b8c9d0e1f2a3b4c5d") },
        singleLine = true,
    )
    Spacer(modifier = Modifier.height(8.dp))
    Row {
        OutlinedButton(
            onClick = { onSaveClientId(clientIdText) },
            enabled = clientIdText.isNotBlank() && clientIdText != clientId,
        ) {
            Text("Save Client ID")
        }
        Spacer(modifier = Modifier.width(8.dp))
        TextButton(onClick = { showHelp = !showHelp }) {
            Text(if (showHelp) "Hide setup steps" else "How to create the app")
        }
    }
    if (showHelp) {
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "1. Open developer.spotify.com/dashboard and log in " +
                "with your Spotify account.\n" +
                "2. Create app — give it any name (e.g. Verieon) and " +
                "description.\n" +
                "3. In the app's settings, add this Redirect URI:\n" +
                "${SpotifyAuth.REDIRECT_URI}\n" +
                "4. Copy the Client ID from the app's settings page " +
                "and paste it above, then Save.\n" +
                "5. Tap Connect Spotify and sign in on Spotify's own page.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    Spacer(modifier = Modifier.height(12.dp))
    Button(
        onClick = onConnect,
        enabled = clientId.isNotBlank(),
    ) {
        Text("Connect Spotify")
    }
    if (clientId.isBlank()) {
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "Save a Client ID first — the Connect button unlocks then.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun SpotifyPlaylistsSection(
    playlists: List<SpotifyPlaylist>,
    loaded: Boolean,
    busy: Boolean,
    onLoad: () -> Unit,
    onImport: (SpotifyPlaylist) -> Unit,
) {
    LaunchedEffect(Unit) {
        if (!loaded) onLoad()
    }
    Text(
        text = "Your playlists",
        style = MaterialTheme.typography.titleSmall,
    )
    if (!loaded) {
        Text(
            text = "Loading playlists…",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }
    if (playlists.isEmpty()) {
        Text(
            text = "No playlists on this Spotify account.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }
    for (playlist in playlists) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    playlist.name,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${playlist.trackCount} songs" +
                        (playlist.ownerName?.let { " · $it" } ?: ""),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            OutlinedButton(
                onClick = { onImport(playlist) },
                enabled = !busy,
            ) {
                Text("Import")
            }
        }
    }
}

@Composable
private fun YtmCookieDialog(
    onDismiss: () -> Unit,
    onConnect: (String) -> Unit,
) {
    var cookie by rememberSaveable { mutableStateOf("") }
    var showHelp by rememberSaveable { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Advanced login — paste a cookie") },
        text = {
            Column {
                Text(
                    text = "Only needed when the Google sign-in page " +
                        "does not work for you. Paste your YouTube Music " +
                        "account cookie. It is stored only on this phone " +
                        "and sent only to YouTube — it is a session key, " +
                        "so keep it private and replace it if it stops working.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = cookie,
                    onValueChange = { cookie = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Cookie") },
                    placeholder = { Text("VISITOR_INFO1_LIVE=…; YSC=…; …") },
                    minLines = 3,
                    maxLines = 6,
                )
                Spacer(modifier = Modifier.height(8.dp))
                TextButton(onClick = { showHelp = !showHelp }) {
                    Text(if (showHelp) "Hide steps" else "How to get the cookie")
                }
                if (showHelp) {
                    Text(
                        text = "On your computer, in Chrome:\n" +
                            "1. Open music.youtube.com and make sure you are signed in.\n" +
                            "2. Press F12 to open DevTools, then open the Network tab and refresh the page.\n" +
                            "3. Click any request, find Request Headers, and copy the whole Cookie value.\n" +
                            "4. Paste it here.\n" +
                            "The cookie expires when you sign out of YouTube in that browser — paste a fresh one then.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConnect(cookie) },
                enabled = cookie.isNotBlank(),
            ) {
                Text("Connect")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@Composable
private fun LastFmLoginDialog(
    onDismiss: () -> Unit,
    onLogin: (String, String) -> Unit,
) {
    var username by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Log in to Last.fm") },
        text = {
            Column {
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it.trim() },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Last.fm username") },
                    singleLine = true,
                )
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Password") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Your password is used once to log in and is never stored.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onLogin(username, password) },
                enabled = username.isNotBlank() && password.isNotBlank(),
            ) {
                Text("Log in")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

/**
 * Spotify sign-in in an in-app WebView (Echo signs its own OAuth
 * integrations in the same way — the OAuth page stays inside the
 * app). Spotify's page
 * redirects to `verieon://spotify-callback?code=…&state=…`; the
 * WebView intercepts it, hands the code to the ViewModel, and the
 * dialog closes. No browser dependency is added — WebView is part
 * of the platform, which also keeps the APK inside its size budget.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun SpotifyAuthDialog(
    authUrl: String,
    onCode: (String, String) -> Unit,
    onError: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surface)
                .padding(16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Sign in to Spotify",
                    style = MaterialTheme.typography.titleMedium,
                )
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "Cancel",
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            AndroidView(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(480.dp),
                factory = { context ->
                    WebView(context).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT,
                        )
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.allowFileAccess = false
                        settings.allowContentAccess = false
                        settings.mixedContentMode =
                            android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW
                        settings.safeBrowsingEnabled = true
                        settings.setGeolocationEnabled(false)
                        webViewClient = object : WebViewClient() {
                            // The callback must be handled exactly
                            // once: completing twice would fail the
                            // second time (the round-trip state is
                            // cleared after the first) and overwrite
                            // the success message with a failure.
                            private var handled = false

                            override fun shouldOverrideUrlLoading(
                                view: WebView?,
                                request: WebResourceRequest?,
                            ): Boolean {
                                val url = request?.url?.toString() ?: return false
                                return handleCallbackUrl(url)
                            }

                            override fun onPageFinished(view: WebView?, url: String?) {
                                if (url != null) handleCallbackUrl(url)
                            }

                            private fun handleCallbackUrl(url: String): Boolean {
                                if (!url.startsWith(SpotifyAuth.REDIRECT_URI)) return false
                                if (handled) return true
                                handled = true
                                val uri = Uri.parse(url)
                                val error = uri.getQueryParameter("error")
                                if (error != null) {
                                    onError("Spotify sign-in was cancelled or denied ($error).")
                                    return true
                                }
                                val code = uri.getQueryParameter("code")
                                val state = uri.getQueryParameter("state")
                                if (code.isNullOrBlank() || state.isNullOrBlank()) {
                                    onError("Spotify did not return a sign-in code — please try again.")
                                    return true
                                }
                                onCode(code, state)
                                return true
                            }
                        }
                        loadUrl(authUrl)
                    }
                },
                onRelease = { webView -> webView.destroy() },
            )
        }
    }
}

private fun formatSyncTime(epochMillis: Long): String {
    val format = SimpleDateFormat("d MMM yyyy, h:mm a", Locale.getDefault())
    return format.format(Date(epochMillis))
}
