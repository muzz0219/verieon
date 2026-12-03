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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.mozammil.verieon.data.integrations.ExtensionServer
import com.mozammil.verieon.model.AudioQuality
import com.mozammil.verieon.ui.theme.DesignTokens

/**
 * Extensions screen (Integrations leftover, 1 Dec 2026 — Echo
 * settings #333–338: Prefer Extension Audio, preferred audio
 * addon, add custom server, add extension, extension sources,
 * high-quality 320 kbps music).
 *
 * What is real here: the prefer toggle really routes playback
 * through the configured servers first (YouTube is the fallback),
 * the preferred-server choice really picks which server is tried
 * first, servers can really be added / disabled / tested /
 * removed, and "Best available" really changes format selection.
 * What is NOT built is said on the screen, not hidden: installing
 * an extension from a repository URL (#336) — Verieon never
 * downloads or runs extension code — and there is no 320 kbps or
 * lossless toggle, because YouTube serves neither; those qualities
 * only exist through your own audio server, and the screen
 * documents the one call such a server must answer.
 *
 * Colours come from the active skin (see IntegrationsUi) — the
 * screen follows all ten skins.
 */
@Composable
fun ExtensionsScreen(
    viewModel: ExtensionsViewModel = hiltViewModel(),
    onBack: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val preferExtensionAudio by viewModel.preferExtensionAudio.collectAsState()
    val servers by viewModel.servers.collectAsState()
    val preferredServerId by viewModel.preferredServerId.collectAsState()
    val lastAttempt by viewModel.lastAttempt.collectAsState()
    val audioQuality by viewModel.audioQuality.collectAsState()
    val testResults by viewModel.testResults.collectAsState()
    val testing by viewModel.testing.collectAsState()
    val addError by viewModel.addError.collectAsState()

    var newName by remember { mutableStateOf("") }
    var newEndpoint by remember { mutableStateOf("") }

    // Clear the add-server form only once a server is actually
    // added — on a validation error the typed values stay, so they
    // can be fixed instead of re-typed.
    var lastServerCount by remember { mutableStateOf(servers.size) }
    LaunchedEffect(servers.size) {
        if (servers.size > lastServerCount) {
            newName = ""
            newEndpoint = ""
        }
        lastServerCount = servers.size
    }

    val enabledServers = servers.filter { it.enabled }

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
                    text = "Extensions",
                    style = MaterialTheme.typography.titleLarge,
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                "Play audio from your own servers first — for higher " +
                    "quality than YouTube serves — with YouTube always " +
                    "there as the fallback.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            IntegrationsGap()

            IntegrationsSection(title = "Extension audio") {
                IntegrationsSwitchRow(
                    title = "Prefer Extension Audio",
                    subtitle = "Try your extension servers first, before " +
                        "YouTube. Off means YouTube only, as today.",
                    checked = preferExtensionAudio,
                    onCheckedChange = { viewModel.setPreferExtensionAudio(it) },
                )
                if (preferExtensionAudio && enabledServers.isEmpty()) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        "Turned on, but no server is added yet — playback " +
                            "still uses YouTube. Add a server below.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                if (lastAttempt.isNotBlank()) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        "Last attempt: $lastAttempt",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (enabledServers.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        "Preferred server",
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(
                        "Tried first when several servers are on.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    IntegrationsOptionRow(
                        title = "First enabled server",
                        subtitle = "No preference — servers are tried in the order added",
                        selected = preferredServerId == null,
                        onClick = { viewModel.setPreferredServer(null) },
                    )
                    enabledServers.forEach { server ->
                        IntegrationsOptionRow(
                            title = server.name,
                            subtitle = server.endpoint,
                            selected = preferredServerId == server.id,
                            onClick = { viewModel.setPreferredServer(server.id) },
                        )
                    }
                }
            }
            IntegrationsGap()

            IntegrationsSection(title = "Extension servers") {
                if (servers.isEmpty()) {
                    Text(
                        "No servers yet. An extension server is a server " +
                            "you run (or trust) that answers one question: " +
                            "“give me a playable audio stream for this song”.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                }
                servers.forEach { server ->
                    ExtensionServerRow(
                        server = server,
                        testResult = testResults[server.id],
                        isTesting = testing.contains(server.id),
                        onEnabledChange = {
                            viewModel.setServerEnabled(server.id, it)
                        },
                        onTest = { viewModel.testServer(server) },
                        onRemove = { viewModel.removeServer(server.id) },
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                }
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    label = { Text("Server name") },
                    placeholder = { Text("My music server") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = newEndpoint,
                    onValueChange = { newEndpoint = it },
                    label = { Text("Server address") },
                    placeholder = { Text("https://example.com") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                addError?.let { error ->
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        error,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
                Button(
                    onClick = { viewModel.addServer(newName, newEndpoint) },
                ) { Text("Add custom server") }
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    "What a server must do: answer " +
                        "GET {address}/stream?videoId=<id> with JSON " +
                        "containing at least “url” (a direct audio URL) " +
                        "and “itag”. “bitrate”, “mimeType” and " +
                        "“expiresInSeconds” are optional. A server that " +
                        "fails, times out (8 s) or sends no stream is " +
                        "skipped, and YouTube plays instead.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    "Installing an extension from a repository URL is " +
                        "not supported: Verieon never downloads or runs " +
                        "extension code. A server that answers the call " +
                        "above is the way to add an extension.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IntegrationsGap()

            IntegrationsSection(title = "High-quality audio") {
                Text(
                    "Audio quality",
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(
                    "What YouTube itself serves. Best available checks " +
                        "every player and takes the highest-bitrate stream " +
                        "any of them served — a song can take a second " +
                        "longer to start.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(8.dp))
                IntegrationsOptionRow(
                    title = "High (best quality)",
                    subtitle = "Highest-bitrate audio, up to ~160 kbps Opus",
                    selected = audioQuality == AudioQuality.HIGH,
                    onClick = { viewModel.setAudioQuality(AudioQuality.HIGH) },
                )
                IntegrationsOptionRow(
                    title = "Auto",
                    subtitle = "Best quality, or lowest when Data saver is on",
                    selected = audioQuality == AudioQuality.AUTO,
                    onClick = { viewModel.setAudioQuality(AudioQuality.AUTO) },
                )
                IntegrationsOptionRow(
                    title = "Best available (up to ~256 kbps)",
                    subtitle = "Checks every player; takes the highest-bitrate " +
                        "stream served. Data saver does not lower it.",
                    selected = audioQuality == AudioQuality.BEST,
                    onClick = { viewModel.setAudioQuality(AudioQuality.BEST) },
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    "The honest ceiling: YouTube tops out around ~160 kbps " +
                        "Opus for free accounts, and ~256 kbps AAC (itag 141) " +
                        "where it is served at all. YouTube serves no 320 kbps " +
                        "audio and no lossless audio — there is no toggle " +
                        "here that pretends otherwise. True 320 kbps and " +
                        "lossless FLAC/ALAC only exist through your own audio " +
                        "server (add one above and turn on “Prefer Extension " +
                        "Audio”).",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun ExtensionServerRow(
    server: ExtensionServer,
    testResult: String?,
    isTesting: Boolean,
    onEnabledChange: (Boolean) -> Unit,
    onTest: () -> Unit,
    onRemove: () -> Unit,
) {
    Column {
        IntegrationsSwitchRow(
            title = server.name,
            subtitle = server.endpoint,
            checked = server.enabled,
            onCheckedChange = onEnabledChange,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = onTest,
                enabled = !isTesting,
            ) {
                Text(if (isTesting) "Testing…" else "Test connection")
            }
            OutlinedButton(onClick = onRemove) { Text("Remove") }
        }
        testResult?.let { result ->
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                result,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
