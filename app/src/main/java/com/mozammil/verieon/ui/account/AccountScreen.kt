package com.mozammil.verieon.ui.account

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.mozammil.verieon.data.account.Account
import com.mozammil.verieon.data.account.AccountStatus
import com.mozammil.verieon.data.account.AuthMethod
import com.mozammil.verieon.ui.common.SkinWashBackground
import com.mozammil.verieon.ui.theme.DesignTokens

/**
 * Account screen (fix/account-system) — Echo §9.2 in Verieon's own
 * skin language: the screen sits on the skin wash like every other
 * screen, so all 10 skins theme it with no per-skin code.
 *
 * What lives here (this track's scope only): Google login, advanced
 * token login, logout (keep / clear local data), multi-account,
 * use-login-for-browse, selected YTM playlists, "More content".
 * YTM Sync, Spotify, Last.fm, Subsonic/Jellyfin and ListenBrainz
 * are other tracks' rows — they are NOT listed here, so nothing on
 * this screen promises a feature that does not exist.
 *
 * "More content" (Echo §9.2 #14): Echo's own inventory marks its
 * purpose unverified — it is a search-index pointer back at the
 * Account page. Verieon's version is the account's extra content
 * surface: Liked songs (real — the account's VLLM playlist) and
 * Your playlists (the selection below), plus honest "not built
 * yet" rows for subscriptions and history sync.
 */
@Composable
fun AccountScreen(
    onBack: () -> Unit = {},
    onPlaylistClick: (String) -> Unit = {},
    // Merge (1 Dec 2026): the integrations-hub screen (YouTube
    // Music sync, Spotify, Last.fm) lives one tap away — the
    // "Connected services" row below navigates to it.
    onIntegrationsClick: () -> Unit = {},
    // WebView sign-in (fix/ytm-webview-login): the working Google
    // sign-in path — in-app WebView, no OAuth client needed. The
    // OAuth code below stays dormant.
    onYtmLoginClick: () -> Unit = {},
    viewModel: AccountViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsState()
    val playlists by viewModel.libraryPlaylists.collectAsState()
    val playlistsError by viewModel.libraryPlaylistsError.collectAsState()
    val busy by viewModel.busy.collectAsState()
    val message by viewModel.message.collectAsState()
    val googleAuthUrl by viewModel.googleAuthUrl.collectAsState()
    val context = LocalContext.current

    // Open the Google consent page in the browser when a flow starts.
    LaunchedEffect(googleAuthUrl) {
        val url = googleAuthUrl ?: return@LaunchedEffect
        context.startActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse(url)),
        )
        viewModel.consumeGoogleAuthUrl()
    }

    var cookieText by remember { mutableStateOf("") }
    var cookieVisible by remember { mutableStateOf(false) }
    var showGoogleSetup by remember { mutableStateOf(false) }
    var logoutTarget by remember { mutableStateOf<Account?>(null) }
    var logoutClearData by remember { mutableStateOf(false) }

    Box(modifier = Modifier.fillMaxSize()) {
        SkinWashBackground()
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = DesignTokens.ScreenPadding, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(DesignTokens.SectionGap),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.Filled.ArrowBack, contentDescription = "Back")
                }
                Text(text = "Account", style = MaterialTheme.typography.titleLarge)
                Spacer(modifier = Modifier.weight(1f))
                if (busy) CircularProgressIndicator(modifier = Modifier.size(24.dp))
            }

            if (!state.storageEncrypted) {
                AccountCard {
                    Text(
                        "Tokens are stored unencrypted on this device",
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(
                        "The encrypted store could not be created here " +
                            "(device keystore unavailable), so this build " +
                            "falls back to plain storage. Your tokens are " +
                            "still never logged or sent anywhere except " +
                            "Google / YouTube Music.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            message?.let { text ->
                AccountCard {
                    Text(text, style = MaterialTheme.typography.bodyMedium)
                    TextButton(onClick = { viewModel.clearMessage() }) {
                        Text("Dismiss")
                    }
                }
            }

            // --- Signed-in account / sign-in -------------------------
            val active = state.activeAccount
            AccountCard {
                Text("Signed in", style = MaterialTheme.typography.titleSmall)
                Spacer(modifier = Modifier.height(8.dp))
                if (active == null) {
                    Text(
                        "Not signed in. Browsing, search and playback " +
                            "work without an account — signing in unlocks " +
                            "your YouTube Music library, liked songs, " +
                            "age-restricted tracks and higher bitrates.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    AccountRow(
                        account = active,
                        isActive = true,
                        onClick = {},
                    )
                    Text(
                        when (active.status) {
                            AccountStatus.VERIFIED ->
                                "Verified — YouTube / Google confirmed this account."
                            AccountStatus.UNVERIFIED ->
                                "Unverified — the login is saved and used " +
                                    "for browse, but YouTube did not " +
                                    "confirm the account name."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // --- Google login (Echo §9.2 #1) -------------------------
            AccountCard {
                Text("Sign in with Google", style = MaterialTheme.typography.titleSmall)
                Text(
                    "Signs into your YouTube Music Google account " +
                        "inside the app. Verieon never sees your password.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(8.dp))
                if (viewModel.googleConfigured) {
                    Button(
                        onClick = { viewModel.startGoogleSignIn() },
                        enabled = !busy,
                    ) { Text("Sign in with Google") }
                } else {
                    Button(
                        onClick = onYtmLoginClick,
                        enabled = !busy,
                    ) { Text("Sign in with Google") }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        "Signs in inside the app: your Google sign-in " +
                            "page opens here and your YouTube Music " +
                            "session is captured from it — no OAuth " +
                            "client needed. The OAuth setup below is the " +
                            "older path and is not needed for this.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    TextButton(onClick = { showGoogleSetup = !showGoogleSetup }) {
                        Text(if (showGoogleSetup) "Hide OAuth setup steps" else "Show OAuth setup steps")
                    }
                    if (showGoogleSetup) {
                        Text(
                            "1. In Google Cloud Console, create a project " +
                                "and an OAuth consent screen (External, " +
                                "app name Verieon).\n" +
                                "2. Credentials → Create OAuth client ID → " +
                                "Application type: Android → package name " +
                                "com.mozammil.verieon → SHA-1 of the " +
                                "signing certificate (run `apksigner verify " +
                                "--print-certs` on any Verieon APK).\n" +
                                "3. Copy the client ID into gradle.properties " +
                                "as verieonGoogleOAuthClientId=<the id> and " +
                                "rebuild. No password or secret is ever " +
                                "pasted into the app.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            // --- Advanced login (Echo §9.2 #2) -----------------------
            AccountCard {
                Text("Advanced login", style = MaterialTheme.typography.titleSmall)
                Text(
                    "Paste the Cookie header from music.youtube.com " +
                        "(signed in, in your browser's devtools → " +
                        "Network → any youtubei request → Cookie). " +
                        "It is checked against YouTube before it is " +
                        "saved, and stored encrypted on this phone only.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = cookieText,
                    onValueChange = { cookieText = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("SAPISID=…; __Secure-3PAPISID=…; …") },
                    visualTransformation = if (cookieVisible) {
                        VisualTransformation.None
                    } else {
                        PasswordVisualTransformation()
                    },
                    trailingIcon = {
                        TextButton(onClick = { cookieVisible = !cookieVisible }) {
                            Text(if (cookieVisible) "Hide" else "Show")
                        }
                    },
                    singleLine = false,
                    minLines = 3,
                )
                Spacer(modifier = Modifier.height(8.dp))
                Button(
                    onClick = { viewModel.signInWithToken(cookieText) },
                    enabled = !busy && cookieText.isNotBlank(),
                ) { Text("Sign in with this cookie") }
            }

            // --- Multi-account (Echo §9.2 #4) ------------------------
            if (state.accounts.size > 1 || active != null) {
                AccountCard {
                    Text("Your accounts", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "Tap an account to switch to it. Switching " +
                            "changes which login browse uses.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    state.accounts.forEach { account ->
                        val isActive = account.id == state.activeAccountId
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            AccountRow(
                                account = account,
                                isActive = isActive,
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    if (!isActive) viewModel.switchAccount(account.id)
                                },
                            )
                            if (!isActive) {
                                TextButton(
                                    onClick = {
                                        logoutTarget = account
                                        logoutClearData = false
                                    },
                                ) { Text("Remove") }
                            }
                        }
                    }
                }
            }

            // --- Use login for browse (Echo §9.2 #6) -----------------
            AccountCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Use login for browse",
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Text(
                            if (active == null) {
                                "Sign in first — there is no login to browse with yet."
                            } else {
                                "Home, charts and search use the signed-in " +
                                    "account instead of the anonymous session."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = state.useLoginForBrowse,
                        enabled = active != null,
                        onCheckedChange = { viewModel.setUseLoginForBrowse(it) },
                    )
                }
            }

            // --- Selected YTM playlists (Echo §9.2 #7) ---------------
            AccountCard {
                Text(
                    "Your YouTube Music playlists",
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(
                    "Pick which of the account's playlists are synced " +
                        "into the library. Loaded live from YouTube — " +
                        "nothing here is made up.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { viewModel.refreshPlaylists() },
                    enabled = !busy && active != null,
                ) { Text("Load my playlists") }
                playlistsError?.let { err ->
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        err,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                playlists.forEach { playlist ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                viewModel.setPlaylistSelected(
                                    playlist.browseId,
                                    playlist.browseId !in state.selectedPlaylistIds,
                                )
                            }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(
                            checked = playlist.browseId in state.selectedPlaylistIds,
                            onCheckedChange = { checked ->
                                viewModel.setPlaylistSelected(playlist.browseId, checked)
                            },
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                playlist.title,
                                style = MaterialTheme.typography.titleSmall,
                            )
                            if (playlist.subtitle.isNotBlank()) {
                                Text(
                                    playlist.subtitle,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
                if (playlists.isNotEmpty()) {
                    Text(
                        "${state.selectedPlaylistIds.size} playlist(s) selected.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // --- More content (Echo §9.2 #14) ------------------------
            AccountCard {
                Text("More content", style = MaterialTheme.typography.titleSmall)
                Text(
                    "What else the signed-in account unlocks.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(8.dp))
                MoreContentRow(
                    title = "Liked songs",
                    subtitle = if (active == null) {
                        "Sign in to open your YouTube Music liked songs."
                    } else {
                        "Your liked songs on YouTube Music."
                    },
                    enabled = active != null,
                    onClick = { onPlaylistClick("VLLM") },
                )
                MoreContentRow(
                    title = "Your playlists",
                    subtitle = "Choose them in the section above.",
                    enabled = true,
                    onClick = {},
                )
                MoreContentRow(
                    title = "Connected services",
                    subtitle = "YouTube Music sync, Spotify, Last.fm.",
                    enabled = true,
                    onClick = onIntegrationsClick,
                )
                MoreContentRow(
                    title = "Subscriptions",
                    subtitle = "Not built yet — artist subscriptions are not fetched in this build.",
                    enabled = false,
                    onClick = {},
                )
                MoreContentRow(
                    title = "History sync (YTM Sync)",
                    subtitle = "Not in this build — a separate track is building account sync.",
                    enabled = false,
                    onClick = {},
                )
            }

            // --- Logout (Echo §9.2 #3) -------------------------------
            if (active != null) {
                AccountCard {
                    Text("Log out", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "Logging out removes the login from this phone. " +
                            "Your library stays unless you choose to clear it.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = {
                            logoutTarget = active
                            logoutClearData = false
                        },
                    ) { Text("Log out (keep my library)") }
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = {
                            logoutTarget = active
                            logoutClearData = true
                        },
                    ) { Text("Log out and clear local data") }
                }
            }
        }
    }

    logoutTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { logoutTarget = null },
            title = {
                Text(
                    if (logoutClearData) "Log out and clear local data?"
                    else "Log out of ${target.displayName}?",
                )
            },
            text = {
                Text(
                    if (logoutClearData) {
                        "This removes the login AND wipes the local " +
                            "library data on this phone (liked songs, " +
                            "playlists, history, download records). " +
                            "Downloaded audio files stay on disk. " +
                            "This cannot be undone."
                    } else {
                        "This removes the login from this phone. Your " +
                            "library, history and downloads stay."
                    },
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.logout(target.id, logoutClearData)
                        logoutTarget = null
                    },
                ) { Text("Log out") }
            },
            dismissButton = {
                TextButton(onClick = { logoutTarget = null }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun AccountCard(content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface,
        ),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            content()
        }
    }
}

@Composable
private fun AccountRow(
    account: Account,
    isActive: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit = {},
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable { onClick() },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Filled.Person,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(28.dp),
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(account.displayName, style = MaterialTheme.typography.titleSmall)
            val detail = listOfNotNull(
                account.email.takeIf { it.isNotBlank() },
                when (account.authMethod) {
                    AuthMethod.GOOGLE -> "Google"
                    AuthMethod.TOKEN -> "Token login"
                },
                if (account.status == AccountStatus.VERIFIED) "Verified" else "Unverified",
            ).joinToString(" · ")
            Text(
                detail,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (isActive) {
            Icon(
                Icons.Filled.Check,
                contentDescription = "Active account",
                tint = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
private fun MoreContentRow(
    title: String,
    subtitle: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled) { onClick() }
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
        if (enabled) {
            Icon(
                Icons.Filled.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
