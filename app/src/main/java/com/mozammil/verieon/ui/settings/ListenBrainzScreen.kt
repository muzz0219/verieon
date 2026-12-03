package com.mozammil.verieon.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.mozammil.verieon.ui.theme.DesignTokens

/**
 * ListenBrainz screen (Integrations leftover, 1 Dec 2026 — Echo
 * settings #331–332: Enable ListenBrainz + ListenBrainz token).
 *
 * What is real here: the enable toggle actually starts/stops
 * scrobbling, the token is verified live against ListenBrainz
 * before it is kept, the token is encrypted on-device with the
 * Android Keystore, and the status line shows the real account
 * name ListenBrainz returned — never a fake "connected". The
 * last scrobble, the count and the queued-while-offline count are
 * read from the same store the scrobble observer writes.
 *
 * Colours come from the active skin (see IntegrationsUi) — the
 * screen follows all ten skins.
 */
@Composable
fun ListenBrainzScreen(
    viewModel: ListenBrainzViewModel = hiltViewModel(),
    onBack: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val enabled by viewModel.enabled.collectAsState()
    val status by viewModel.status.collectAsState()
    val lastScrobble by viewModel.lastScrobble.collectAsState()
    val lastError by viewModel.lastError.collectAsState()
    val scrobbleCount by viewModel.scrobbleCount.collectAsState()
    val pendingCount by viewModel.pendingCount.collectAsState()

    var tokenText by remember { mutableStateOf("") }

    // Clear the token field only once ListenBrainz accepts it — on
    // a failed check the typed token stays, so it can be fixed
    // instead of re-pasted.
    LaunchedEffect(status) {
        if (status is ListenBrainzStatus.Connected) tokenText = ""
    }

    val tone = when (status) {
        is ListenBrainzStatus.Connected -> IntegrationsStatusTone.CONNECTED
        ListenBrainzStatus.NotConnected -> IntegrationsStatusTone.NOT_CONNECTED
        ListenBrainzStatus.Checking -> IntegrationsStatusTone.CHECKING
        ListenBrainzStatus.InvalidToken -> IntegrationsStatusTone.ERROR
        is ListenBrainzStatus.Unreachable -> IntegrationsStatusTone.ERROR
    }
    val statusText = when (val s = status) {
        is ListenBrainzStatus.Connected -> "Connected as ${s.username}"
        ListenBrainzStatus.NotConnected -> "Not connected"
        ListenBrainzStatus.Checking -> "Checking with ListenBrainz…"
        ListenBrainzStatus.InvalidToken -> "That token is not valid"
        is ListenBrainzStatus.Unreachable -> "Could not reach ListenBrainz"
    }

    Box(modifier = modifier.fillMaxSize()) {
        IntegrationsBackground()
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(
                    horizontal = DesignTokens.ScreenPadding,
                    vertical = 16.dp,
                ),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.Filled.ArrowBack, contentDescription = "Back")
                }
                Text(
                    text = "ListenBrainz",
                    style = MaterialTheme.typography.titleLarge,
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                "Your listening history, on the open music database — " +
                    "scrobble what you play to your ListenBrainz account.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            IntegrationsGap()

            IntegrationsSection(title = "Connection") {
                IntegrationsStatusPill(text = statusText, tone = tone)
                Spacer(modifier = Modifier.height(12.dp))
                if (status is ListenBrainzStatus.Unreachable) {
                    Text(
                        (status as ListenBrainzStatus.Unreachable).message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                }
                Text(
                    "Find your token on listenbrainz.org — sign in, open " +
                        "Settings, and copy the token shown there.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = tokenText,
                    onValueChange = { tokenText = it },
                    label = { Text("ListenBrainz token") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(modifier = Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { viewModel.saveToken(tokenText) },
                    ) { Text("Save & verify") }
                    if (status is ListenBrainzStatus.Connected ||
                        status is ListenBrainzStatus.InvalidToken
                    ) {
                        OutlinedButton(onClick = { viewModel.disconnect() }) {
                            Text("Disconnect")
                        }
                    }
                }
                if (status is ListenBrainzStatus.Connected) {
                    Spacer(modifier = Modifier.height(8.dp))
                    TextButton(onClick = { viewModel.refreshStatus() }) {
                        Text("Check again")
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    "Your token is encrypted on this phone with the " +
                        "Android Keystore. It is sent only to ListenBrainz " +
                        "itself, and it is never shown back to you.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IntegrationsGap()

            IntegrationsSection(title = "Scrobbling") {
                IntegrationsSwitchRow(
                    title = "Enable ListenBrainz",
                    subtitle = "Send what you play to ListenBrainz. " +
                        "Needs a saved token.",
                    checked = enabled,
                    onCheckedChange = { viewModel.setEnabled(it) },
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    "A song is scrobbled after half of it — or 4 minutes, " +
                        "whichever comes first — has played. Songs shorter " +
                        "than 30 seconds are never scrobbled. If the phone " +
                        "is offline, listens wait and send later.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    "Scrobbles sent: $scrobbleCount",
                    style = MaterialTheme.typography.bodyMedium,
                )
                if (pendingCount > 0) {
                    Text(
                        "Waiting to send: $pendingCount",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                if (lastScrobble.isNotBlank()) {
                    Text(
                        "Last scrobble: $lastScrobble",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                lastError?.let { error ->
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        error,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    "Scrobbling sends the song title, artist and album to " +
                        "ListenBrainz. Turning on “Pause listen history” " +
                        "in Privacy stops scrobbling too.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
