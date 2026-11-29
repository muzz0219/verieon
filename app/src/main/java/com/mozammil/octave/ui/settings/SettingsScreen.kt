package com.mozammil.octave.ui.settings

import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.mozammil.octave.BuildConfig
import com.mozammil.octave.R
import com.mozammil.octave.model.AudioQuality
import com.mozammil.octave.model.LiquidGlassIntensity
import com.mozammil.octave.model.ProxyType
import com.mozammil.octave.model.StreamSource
import com.mozammil.octave.ui.theme.AccentOptions

/**
 * Settings (Slice 2.1, minimal but functional — ARCHITECTURE.md §5/§9):
 * data saver, accent colour, About. Every row does something; nothing
 * here is a dead toggle. The full surface (themes, player styles,
 * layouts, gestures) lands in Stage 3.
 */
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel = hiltViewModel(),
    onDiagnosticsClick: () -> Unit = {},
    onUpdatesClick: () -> Unit = {},
    onDownloadsClick: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val dataSaver by viewModel.dataSaver.collectAsState()
    val audioQuality by viewModel.audioQuality.collectAsState()
    val streamSource by viewModel.streamSource.collectAsState()
    val downloadOnWifiOnly by viewModel.downloadOnWifiOnly.collectAsState()
    val smartDownloads by viewModel.smartDownloads.collectAsState()
    val proxySettings by viewModel.proxySettings.collectAsState()
    val proxyTestResult by viewModel.proxyTestResult.collectAsState()
    val accentKey by viewModel.accentColor.collectAsState()
    val pauseListenHistory by viewModel.pauseListenHistory.collectAsState()
    val pauseSearchHistory by viewModel.pauseSearchHistory.collectAsState()
    val ambientMode by viewModel.ambientMode.collectAsState()
    val showCodec by viewModel.showCodec.collectAsState()
    val liquidGlass by viewModel.liquidGlass.collectAsState()
    val liquidGlassIntensity by viewModel.liquidGlassIntensity.collectAsState()
    val liquidGlassTintFromArtwork by viewModel.liquidGlassTintFromArtwork.collectAsState()

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
    ) {
        Text(text = "Settings", style = MaterialTheme.typography.titleLarge)
        Spacer(modifier = Modifier.height(20.dp))

        Text(text = "Playback", style = MaterialTheme.typography.titleMedium)
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Data saver", style = MaterialTheme.typography.bodyLarge)
                Text(
                    "Lower stream quality to save mobile data",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(
                checked = dataSaver,
                onCheckedChange = { viewModel.setDataSaver(it) },
            )
        }

        Spacer(modifier = Modifier.height(24.dp))
        Text(text = "Audio & downloads", style = MaterialTheme.typography.titleMedium)
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Show stream info", style = MaterialTheme.typography.bodyLarge)
                Text(
                    "Show the stream under the seek bar in Now Playing — " +
                        "e.g. \"Opus 251 · ~160 kbps\"",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(
                checked = showCodec,
                onCheckedChange = { viewModel.setShowCodec(it) },
            )
        }
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            "Audio quality",
            style = MaterialTheme.typography.bodyLarge,
        )
        Text(
            "High always plays the best quality YouTube serves. " +
                "Auto plays the best too — unless Data saver is on, " +
                "then it plays the lowest to save data.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(8.dp))
        AudioQualityRow(
            title = "High (best quality)",
            subtitle = "Highest-bitrate audio, up to 256 kbps AAC",
            selected = audioQuality == AudioQuality.HIGH,
            onClick = { viewModel.setAudioQuality(AudioQuality.HIGH) },
        )
        AudioQualityRow(
            title = "Auto",
            subtitle = "Best quality, or lowest when Data saver is on",
            selected = audioQuality == AudioQuality.AUTO,
            onClick = { viewModel.setAudioQuality(AudioQuality.AUTO) },
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            "YouTube Music tops out around 256 kbps AAC — " +
                "there is no lossless stream.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(16.dp))
        // Stream source (Slice F, R-STREAM): which stream the
        // resolver is allowed to take. Auto is the verified default.
        Text(
            "Stream source",
            style = MaterialTheme.typography.bodyLarge,
        )
        Text(
            "Auto tries the best audio first. Best quality plays " +
                "Opus only and says so when none is available. " +
                "Compatibility plays combined video+audio first, " +
                "for weak networks.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(8.dp))
        AudioQualityRow(
            title = "Auto (best first)",
            subtitle = "Audio-only first, combined only as a fallback",
            selected = streamSource == StreamSource.AUTO,
            onClick = { viewModel.setStreamSource(StreamSource.AUTO) },
        )
        AudioQualityRow(
            title = "Best quality (Opus only)",
            subtitle = "Fails honestly if no Opus stream exists",
            selected = streamSource == StreamSource.BEST_QUALITY,
            onClick = { viewModel.setStreamSource(StreamSource.BEST_QUALITY) },
        )
        AudioQualityRow(
            title = "Compatibility",
            subtitle = "Combined itag 18 first, for weak networks",
            selected = streamSource == StreamSource.COMPATIBILITY,
            onClick = { viewModel.setStreamSource(StreamSource.COMPATIBILITY) },
        )
        Spacer(modifier = Modifier.height(16.dp))
        // Downloads (Slice 2.3): the two §9.1 download keys, plus a
        // row into the Downloads screen for the queue + storage.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onDownloadsClick)
                .padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Downloads", style = MaterialTheme.typography.bodyLarge)
                Text(
                    "Offline songs, download queue and storage",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(
                imageVector = Icons.Filled.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(modifier = Modifier.height(16.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Download on Wi-Fi only", style = MaterialTheme.typography.bodyLarge)
                Text(
                    "Downloads wait for Wi-Fi instead of using mobile data.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(
                checked = downloadOnWifiOnly,
                onCheckedChange = { viewModel.setDownloadOnWifiOnly(it) },
            )
        }
        Spacer(modifier = Modifier.height(16.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Smart downloads", style = MaterialTheme.typography.bodyLarge)
                Text(
                    "Songs you finish 3+ times download themselves on Wi-Fi.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(
                checked = smartDownloads,
                onCheckedChange = { viewModel.setSmartDownloads(it) },
            )
        }

        Spacer(modifier = Modifier.height(24.dp))
        Text(text = "Appearance", style = MaterialTheme.typography.titleMedium)
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Ambient mode", style = MaterialTheme.typography.bodyLarge)
                Text(
                    "Colour the player from the album art — glow and " +
                        "tinted controls. Off means the plain dark theme.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(
                checked = ambientMode,
                onCheckedChange = { viewModel.setAmbientMode(it) },
            )
        }
        Spacer(modifier = Modifier.height(16.dp))
        // Liquid Glass (Slice 2.1e): Octave's own glass player look.
        // Own small set — NOT Echo's 13 Liquid Glass settings.
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Liquid Glass", style = MaterialTheme.typography.bodyLarge)
                Text(
                    "Glassy player background with real blur from the " +
                        "album art. Off means the plain gradient.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(
                checked = liquidGlass,
                onCheckedChange = { viewModel.setLiquidGlass(it) },
            )
        }
        if (liquidGlass) {
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                "Glass intensity",
                style = MaterialTheme.typography.bodyLarge,
            )
            Text(
                "Low is a soft blur, High is the strongest blur " +
                    "and gloss. On low-memory phones the glass " +
                    "turns off by itself to keep playback smooth.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(8.dp))
            AudioQualityRow(
                title = "Low",
                subtitle = "Soft blur, light gloss",
                selected = liquidGlassIntensity == LiquidGlassIntensity.LOW,
                onClick = { viewModel.setLiquidGlassIntensity(LiquidGlassIntensity.LOW) },
            )
            AudioQualityRow(
                title = "Medium",
                subtitle = "Balanced blur and gloss",
                selected = liquidGlassIntensity == LiquidGlassIntensity.MEDIUM,
                onClick = { viewModel.setLiquidGlassIntensity(LiquidGlassIntensity.MEDIUM) },
            )
            AudioQualityRow(
                title = "High",
                subtitle = "Strongest blur, brightest gloss",
                selected = liquidGlassIntensity == LiquidGlassIntensity.HIGH,
                onClick = { viewModel.setLiquidGlassIntensity(LiquidGlassIntensity.HIGH) },
            )
            Spacer(modifier = Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Tint glass from artwork", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        "Colour the glass from the album art. Off " +
                            "means neutral dark glass.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = liquidGlassTintFromArtwork,
                    onCheckedChange = { viewModel.setLiquidGlassTintFromArtwork(it) },
                )
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            "Accent colour",
            style = MaterialTheme.typography.bodyLarge,
        )
        Text(
            "Applies across the whole app, immediately",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            AccentOptions.forEach { accent ->
                val selected = accent.key == accentKey
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(accent.light)
                        .then(
                            if (selected) {
                                Modifier.border(
                                    width = 2.dp,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    shape = CircleShape,
                                )
                            } else Modifier
                        )
                        .clickable { viewModel.setAccentColor(accent.key) },
                    contentAlignment = Alignment.Center,
                ) {
                    if (selected) {
                        Icon(
                            imageVector = Icons.Filled.Check,
                            contentDescription = "${accent.label} selected",
                            tint = androidx.compose.ui.graphics.Color.White,
                        )
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            AccentOptions.firstOrNull { it.key == accentKey }?.label ?: "Deep Purple",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Spacer(modifier = Modifier.height(24.dp))
        Text(text = "Privacy", style = MaterialTheme.typography.titleMedium)
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Pause listen history", style = MaterialTheme.typography.bodyLarge)
                Text(
                    "Stop recording songs you play — history and " +
                        "listening stats stay empty while this is on",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(
                checked = pauseListenHistory,
                onCheckedChange = { viewModel.setPauseListenHistory(it) },
            )
        }
        Spacer(modifier = Modifier.height(16.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Pause search history", style = MaterialTheme.typography.bodyLarge)
                Text(
                    "Stop saving your searches — recent searches " +
                        "stay empty while this is on",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(
                checked = pauseSearchHistory,
                onCheckedChange = { viewModel.setPauseSearchHistory(it) },
            )
        }

        Spacer(modifier = Modifier.height(24.dp))
        Text(text = "Network", style = MaterialTheme.typography.titleMedium)
        Spacer(modifier = Modifier.height(8.dp))
        // Proxy (Slice F, R-PROXY): enable, type, host, port,
        // username, password + "Test connection" (T17). Text fields
        // commit when they lose focus, so typing does not write to
        // DataStore on every keystroke.
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Use a proxy", style = MaterialTheme.typography.bodyLarge)
                Text(
                    "Route all Octave traffic through a proxy. " +
                        "Leave off unless you know you need one.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(
                checked = proxySettings.enabled,
                onCheckedChange = {
                    viewModel.setProxySettings(proxySettings.copy(enabled = it))
                },
            )
        }
        if (proxySettings.enabled) {
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                "Proxy type",
                style = MaterialTheme.typography.bodyLarge,
            )
            Spacer(modifier = Modifier.height(8.dp))
            AudioQualityRow(
                title = "HTTP",
                subtitle = "Standard web proxy",
                selected = proxySettings.type == ProxyType.HTTP,
                onClick = {
                    viewModel.setProxySettings(proxySettings.copy(type = ProxyType.HTTP))
                },
            )
            AudioQualityRow(
                title = "SOCKS",
                subtitle = "SOCKS5 proxy",
                selected = proxySettings.type == ProxyType.SOCKS,
                onClick = {
                    viewModel.setProxySettings(proxySettings.copy(type = ProxyType.SOCKS))
                },
            )
            Spacer(modifier = Modifier.height(8.dp))
            var host by remember(proxySettings.host) {
                mutableStateOf(proxySettings.host)
            }
            var port by remember(proxySettings.port) {
                mutableStateOf(proxySettings.port.toString())
            }
            var username by remember(proxySettings.username) {
                mutableStateOf(proxySettings.username)
            }
            var password by remember(proxySettings.password) {
                mutableStateOf(proxySettings.password)
            }
            fun commitProxy() {
                viewModel.setProxySettings(
                    proxySettings.copy(
                        host = host.trim(),
                        port = port.toIntOrNull() ?: 8080,
                        username = username,
                        password = password,
                    ),
                )
            }
            OutlinedTextField(
                value = host,
                onValueChange = { host = it },
                label = { Text("Host") },
                placeholder = { Text("proxy.example.com") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .onFocusChanged { if (!it.hasFocus) commitProxy() },
            )
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = port,
                onValueChange = { port = it.filter { c -> c.isDigit() }.take(5) },
                label = { Text("Port") },
                placeholder = { Text("8080") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier
                    .fillMaxWidth()
                    .onFocusChanged { if (!it.hasFocus) commitProxy() },
            )
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = username,
                onValueChange = { username = it },
                label = { Text("Username (optional)") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .onFocusChanged { if (!it.hasFocus) commitProxy() },
            )
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text("Password (optional)") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier
                    .fillMaxWidth()
                    .onFocusChanged { if (!it.hasFocus) commitProxy() },
            )
            Text(
                text = "The password is stored in the app-private settings " +
                    "file, not encrypted. Only fill it in if you trust the proxy.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(12.dp))
            Button(onClick = {
                commitProxy()
                viewModel.testProxyConnection()
            }) { Text("Test connection") }
            proxyTestResult?.let { result ->
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = result,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }

        Spacer(modifier = Modifier.height(24.dp))
        Text(text = "Diagnostics & updates", style = MaterialTheme.typography.titleMedium)
        Spacer(modifier = Modifier.height(8.dp))
        SettingsNavRow(
            title = "Playback Diagnostics",
            subtitle = "Service status, resolutions, crash log, signing key",
            onClick = onDiagnosticsClick,
        )
        SettingsNavRow(
            title = "Updates",
            subtitle = "Check for a new build, and what is coming next",
            onClick = onUpdatesClick,
        )

        Spacer(modifier = Modifier.height(24.dp))
        Text(text = "About", style = MaterialTheme.typography.titleMedium)
        Spacer(modifier = Modifier.height(8.dp))
        // Slice 2.1d: final logo, same circular presentation as the
        // launcher icon and the splash screen.
        Image(
            painter = painterResource(id = R.drawable.octave_logo),
            contentDescription = "Octave logo",
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(96.dp)
                .clip(CircleShape),
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            "Octave ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
            style = MaterialTheme.typography.bodyLarge,
        )
        Text(
            // R-BUILD (§9.5): commit hash, build date, slice name —
            // know exactly which build you are running.
            "Commit ${BuildConfig.GIT_COMMIT} · ${BuildConfig.BUILD_DATE} " +
                "· slice ${BuildConfig.SLICE_NAME}",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            "Tuned by Mozammil Siddiqui",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            "Octave is ad-free — no ads, no tracking. It streams songs " +
                "from YouTube Music and hosts no music itself.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** One selectable audio-quality row (Slice 2.1b). */
@Composable
private fun AudioQualityRow(
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        RadioButton(selected = selected, onClick = onClick)
    }
}

/** One navigation row (Slice F): Diagnostics / Updates. */
@Composable
private fun SettingsNavRow(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Icon(
            imageVector = Icons.Filled.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
