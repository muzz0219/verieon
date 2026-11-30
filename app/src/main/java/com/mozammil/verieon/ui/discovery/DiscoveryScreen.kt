package com.mozammil.verieon.ui.discovery

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import com.mozammil.verieon.domain.discovery.LocalTrack
import com.mozammil.verieon.domain.discovery.RecognitionMatch
import com.mozammil.verieon.domain.discovery.matchesLocalQuery
import com.mozammil.verieon.domain.player.PlayerManager
import com.mozammil.verieon.ui.common.EmptyState
import com.mozammil.verieon.ui.common.SkinWashBackground
import com.mozammil.verieon.ui.common.plural
import kotlinx.coroutines.delay

/**
 * Discover hub (fix/features-discovery): Echo Find, Music DNA, AI
 * playlists, local media — one screen, four tabs, reached from
 * Settings → Discover.
 *
 * Skin language: the shared [SkinWashBackground] (Aurora's living
 * background, every other skin's own accent wash) + MaterialTheme
 * colours, the same mechanism every other detail screen uses — so
 * all ten skins theme this screen with no per-skin copy.
 *
 * Honesty is in the copy, not just the code: the Find tab says the
 * clip goes to AudD and is deleted after; DNA says when it is still
 * forming and that genres need a tag source; AI playlists always
 * name the mode that ran (Brain vs the provider); local media says
 * when a scan found nothing vs when permission is missing.
 */
@Composable
fun DiscoveryScreen(
    playerManager: PlayerManager,
    onBack: () -> Unit = {},
    onOpenPlayer: () -> Unit = {},
    onPlaylistClick: (Long) -> Unit = {},
    viewModel: DiscoveryViewModel = hiltViewModel(),
    modifier: Modifier = Modifier,
) {
    var tab by remember { mutableStateOf(0) }
    val tabs = listOf("Find", "Music DNA", "AI Playlists", "Local")

    Box(modifier = modifier.fillMaxSize()) {
        SkinWashBackground()
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(top = 16.dp, start = 4.dp, end = 20.dp),
            ) {
                IconButton(onClick = onBack) {
                    Icon(imageVector = Icons.Filled.ArrowBack, contentDescription = "Back")
                }
                Text(text = "Discover", style = MaterialTheme.typography.titleLarge)
            }
            TabRow(selectedTabIndex = tab) {
                tabs.forEachIndexed { index, title ->
                    Tab(
                        selected = tab == index,
                        onClick = { tab = index },
                        text = { Text(title) },
                    )
                }
            }
            when (tab) {
                0 -> FindTab(viewModel = viewModel, onOpenPlayer = onOpenPlayer)
                1 -> DnaTab(viewModel = viewModel, playerManager = playerManager, onOpenPlayer = onOpenPlayer)
                2 -> AiPlaylistsTab(viewModel = viewModel, onPlaylistClick = onPlaylistClick)
                else -> LocalMediaTab(viewModel = viewModel)
            }
        }
    }
}

private fun hasMicPermission(context: Context): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
        PackageManager.PERMISSION_GRANTED

private fun mediaPermission(context: Context): String =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Manifest.permission.READ_MEDIA_AUDIO
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }

private fun hasMediaPermission(context: Context): Boolean =
    ContextCompat.checkSelfPermission(context, mediaPermission(context)) ==
        PackageManager.PERMISSION_GRANTED

// --- Echo Find ------------------------------------------------------------

@Composable
private fun FindTab(
    viewModel: DiscoveryViewModel,
    onOpenPlayer: () -> Unit,
) {
    val context = LocalContext.current
    val findState by viewModel.findState.collectAsState()
    val amplitude by viewModel.amplitude.collectAsState()
    val auddKey by viewModel.auddKey.collectAsState()
    val auddKeySaved by viewModel.auddKeySaved.collectAsState()
    val recognitions by viewModel.recognitions.collectAsState()
    var micGranted by remember { mutableStateOf(hasMicPermission(context)) }
    var keyDraft by remember(auddKey) { mutableStateOf(auddKey) }

    val micLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted -> micGranted = granted }

    // A listen caps at 15 s — the clip never grows unbounded.
    LaunchedEffect(findState) {
        if (findState is FindState.Listening) {
            delay(15_000)
            viewModel.stopListening()
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text(
                text = "Hear a song playing around you? Tap Listen — Verieon records a short clip " +
                    "and asks AudD what it is. The clip is sent only to AudD for matching and " +
                    "deleted right after. Nothing is recorded unless you tap Listen.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (!auddKeySaved) {
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Recognition needs a free AudD key", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Get one free at audd.io (no card), then paste it here. It stays on your phone.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        OutlinedTextField(
                            value = keyDraft,
                            onValueChange = { keyDraft = it },
                            label = { Text("AudD API key") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Button(
                            onClick = { viewModel.saveAuddKey(keyDraft) },
                            enabled = keyDraft.isNotBlank(),
                        ) { Text("Save key") }
                    }
                }
            }
        }
        item {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
            ) {
                IconButton(
                    onClick = {
                        when (findState) {
                            is FindState.Listening -> viewModel.stopListening()
                            is FindState.Recognizing -> { /* wait for the reply */ }
                            else -> {
                                if (!micGranted) {
                                    micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                } else if (!auddKeySaved) {
                                    // Key field above is the way in.
                                } else {
                                    viewModel.startListening()
                                }
                            }
                        }
                    },
                    enabled = findState !is FindState.Recognizing,
                    modifier = Modifier
                        .size(96.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Mic,
                        contentDescription = "Listen",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(56.dp),
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                when (val state = findState) {
                    is FindState.Idle -> Text(
                        if (!micGranted) "Microphone permission needed — tap Listen to grant it."
                        else if (!auddKeySaved) "Save your AudD key above to turn on recognition."
                        else "Tap Listen, hold the phone near the music.",
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center,
                    )
                    is FindState.Listening -> {
                        Text("Listening… tap again to stop.", style = MaterialTheme.typography.bodyMedium)
                        Spacer(modifier = Modifier.height(8.dp))
                        LinearProgressIndicator(
                            progress = { amplitude },
                            modifier = Modifier.fillMaxWidth(0.6f),
                        )
                    }
                    is FindState.Recognizing -> {
                        Text("Asking AudD what that was…", style = MaterialTheme.typography.bodyMedium)
                        Spacer(modifier = Modifier.height(8.dp))
                        CircularProgressIndicator(modifier = Modifier.size(24.dp))
                    }
                    is FindState.Matched -> MatchCard(
                        match = state.match,
                        onPlay = { viewModel.playRecognition(state.match, state.recognitionId, onOpenPlayer) },
                        onDismiss = { viewModel.resetFind() },
                    )
                    is FindState.Failed -> {
                        Text(state.message, style = MaterialTheme.typography.bodyMedium)
                        Spacer(modifier = Modifier.height(8.dp))
                        TextButton(onClick = { viewModel.resetFind() }) { Text("Try again") }
                    }
                }
            }
        }
        if (recognitions.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Recognition history", style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.weight(1f))
                    TextButton(onClick = { viewModel.clearRecognitions() }) { Text("Clear all") }
                }
            }
            items(recognitions, key = { it.id }) { entry ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(entry.title, style = MaterialTheme.typography.bodyLarge)
                        Text(
                            entry.artist,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(onClick = {
                        viewModel.playRecognition(
                            RecognitionMatch(entry.title, entry.artist, entry.album, null),
                            entry.id,
                            onOpenPlayer,
                        )
                    }) {
                        Icon(imageVector = Icons.Filled.PlayArrow, contentDescription = "Play")
                    }
                    IconButton(onClick = { viewModel.deleteRecognition(entry.id) }) {
                        Icon(imageVector = Icons.Filled.Delete, contentDescription = "Delete")
                    }
                }
            }
        }
    }
}

@Composable
private fun MatchCard(
    match: RecognitionMatch,
    onPlay: () -> Unit,
    onDismiss: () -> Unit,
) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("That's", style = MaterialTheme.typography.bodyMedium)
            Text(match.title, style = MaterialTheme.typography.titleLarge)
            Text(match.artist, style = MaterialTheme.typography.titleMedium)
            if (match.album != null) {
                Text(match.album, style = MaterialTheme.typography.bodyMedium)
            }
            if (match.score != null) {
                Text(
                    "Match score ${match.score}/100",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row(modifier = Modifier.padding(top = 8.dp)) {
                Button(onClick = onPlay) { Text("Play") }
                Spacer(modifier = Modifier.width(8.dp))
                OutlinedButton(onClick = onDismiss) { Text("Dismiss") }
            }
            Text(
                "Saved to recognition history.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

// --- Music DNA ------------------------------------------------------------

@Composable
private fun DnaTab(
    viewModel: DiscoveryViewModel,
    playerManager: PlayerManager,
    onOpenPlayer: () -> Unit,
) {
    val dna by viewModel.dna.collectAsState()
    val loading by viewModel.dnaLoading.collectAsState()

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text(
                "Your taste profile, counted from your own listening history — " +
                    "plays, likes and local files. Nothing here is guessed.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        val profile = dna
        if (loading && profile == null) {
            item { CircularProgressIndicator(modifier = Modifier.size(24.dp)) }
        } else if (profile == null) {
            item { EmptyState(title = "No profile yet", message = "Listen to a few songs and come back.") }
        } else {
            if (profile.isColdStart) {
                item {
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Your DNA is still forming", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "${profile.playsSoFar} plays so far — ${com.mozammil.verieon.domain.discovery.MusicDna.MIN_PLAYS_FOR_DNA} " +
                                    "plays make a profile worth showing.",
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                }
            }
            item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    DnaStat("${profile.totalPlays}", "plays")
                    DnaStat("${profile.distinctArtists}", "artists")
                    DnaStat("${profile.distinctTracks}", "songs")
                    DnaStat("${profile.activeDays}", "active days")
                }
            }
            if (profile.primeTime.isNotEmpty()) {
                item {
                    Text(
                        "You listen most in the ${profile.primeTime.lowercase()} — " +
                            "${(profile.repeatRate * 100).toInt()}% of your plays are songs you've heard before.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
            item {
                Text("When you listen (by last play)", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(4.dp))
                profile.rhythm.forEach { bucket ->
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 2.dp)) {
                        Text(
                            bucket.label,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.width(96.dp),
                        )
                        LinearProgressIndicator(
                            progress = { bucket.share },
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            "${(bucket.share * 100).toInt()}%",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.width(48.dp),
                            textAlign = TextAlign.End,
                        )
                    }
                }
            }
            if (profile.topArtists.isNotEmpty()) {
                item { Text("Top artists", style = MaterialTheme.typography.titleMedium) }
                items(profile.topArtists) { artist ->
                    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                        Text(artist.name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                        Text(plural(artist.plays, "play"), style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            if (profile.topTracks.isNotEmpty()) {
                item { Text("Top tracks", style = MaterialTheme.typography.titleMedium) }
                items(profile.topTracks) { top ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(top.track.title, style = MaterialTheme.typography.bodyLarge)
                            Text(
                                top.track.artist,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Text(plural(top.plays, "play"), style = MaterialTheme.typography.bodyMedium)
                        IconButton(onClick = {
                            playerManager.playTrack(top.track)
                            onOpenPlayer()
                        }) {
                            Icon(imageVector = Icons.Filled.PlayArrow, contentDescription = "Play")
                        }
                    }
                }
            }
            item {
                Text(
                    "Genres aren't shown: Verieon has no genre data for any song yet, and guessing " +
                        "genres from artist names would be invented. A Last.fm tag source would fill this in.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun DnaStat(value: String, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.titleLarge)
        Text(label, style = MaterialTheme.typography.bodySmall)
    }
}

// --- AI playlists ---------------------------------------------------------

@Composable
private fun AiPlaylistsTab(
    viewModel: DiscoveryViewModel,
    onPlaylistClick: (Long) -> Unit,
) {
    val providerLabel by viewModel.aiProviderLabel.collectAsState()
    val keyConfigured by viewModel.aiKeyConfigured.collectAsState()
    val keyDraft by viewModel.aiKeyDraft.collectAsState()
    val prompt by viewModel.prompt.collectAsState()
    val aiState by viewModel.aiState.collectAsState()
    val playlists by viewModel.playlists.collectAsState()

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text(
                if (keyConfigured) {
                    "AI mode: $providerLabel (your key is saved). The model suggests songs; " +
                        "each one is checked against the catalogue — suggestions that don't resolve " +
                        "are dropped and counted, never invented."
                } else {
                    "No AI key saved — playlists are built by Brain, on your phone, from your own " +
                        "library and history. Add a key below to switch to AI generation " +
                        "($providerLabel is the configured provider)."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        item {
            OutlinedTextField(
                value = keyDraft,
                onValueChange = { viewModel.setAiKeyDraft(it) },
                label = { Text("$providerLabel API key") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.height(8.dp))
            Button(onClick = { viewModel.saveAiKey() }, enabled = keyDraft.isNotBlank()) {
                Text("Save key")
            }
        }
        item {
            OutlinedTextField(
                value = prompt,
                onValueChange = { viewModel.setPrompt(it) },
                label = { Text("A mood, an activity, an artist…") },
                placeholder = { Text("rainy evening, lofi focus") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { viewModel.generatePlaylist() }),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row {
                Button(
                    onClick = { viewModel.generatePlaylist() },
                    enabled = aiState !is AiPlaylistState.Generating,
                ) { Text(if (keyConfigured) "Generate with AI" else "Generate") }
                Spacer(modifier = Modifier.width(8.dp))
                OutlinedButton(
                    onClick = { viewModel.generateBrainOnly() },
                    enabled = aiState !is AiPlaylistState.Generating,
                ) { Text("Brain-only") }
            }
        }
        when (val state = aiState) {
            is AiPlaylistState.Generating -> item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(modifier = Modifier.size(24.dp))
                    Spacer(modifier = Modifier.width(12.dp))
                    Text("Building your playlist…")
                }
            }
            is AiPlaylistState.Done -> item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(state.playlistName, style = MaterialTheme.typography.titleMedium)
                        Text(state.modeLabel, style = MaterialTheme.typography.bodyMedium)
                        Text(
                            "${state.resolved} songs" +
                                if (state.dropped > 0) " · ${state.dropped} suggestion(s) dropped — not found in the catalogue" else "",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Row(modifier = Modifier.padding(top = 8.dp)) {
                            Button(onClick = { onPlaylistClick(state.playlistId) }) { Text("Open playlist") }
                            Spacer(modifier = Modifier.width(8.dp))
                            TextButton(onClick = { viewModel.resetAiState() }) { Text("Done") }
                        }
                    }
                }
            }
            is AiPlaylistState.Failed -> item {
                Text(state.message, style = MaterialTheme.typography.bodyMedium)
                TextButton(onClick = { viewModel.resetAiState() }) { Text("Try again") }
            }
            else -> {}
        }
        if (playlists.isNotEmpty()) {
            item {
                Text("Or extend a playlist", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Uses your prompt above, or “more like this” when it is empty.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            items(playlists, key = { it.id }) { playlist ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(playlist.name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    OutlinedButton(
                        onClick = { viewModel.extendPlaylist(playlist.id) },
                        enabled = aiState !is AiPlaylistState.Generating,
                    ) { Text("Extend") }
                }
            }
        }
    }
}

// --- Local media ----------------------------------------------------------

@Composable
private fun LocalMediaTab(viewModel: DiscoveryViewModel) {
    val context = LocalContext.current
    val tracks by viewModel.localTracks.collectAsState()
    val isScanning by viewModel.isScanning.collectAsState()
    val scanError by viewModel.scanError.collectAsState()
    val filterSummary by viewModel.localFilterSummary.collectAsState()
    val query by viewModel.localQuery.collectAsState()
    val playCounts by viewModel.localPlayCounts.collectAsState()
    var mediaGranted by remember { mutableStateOf(hasMediaPermission(context)) }

    val mediaLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        mediaGranted = granted
        if (granted) viewModel.scanLocal()
    }

    LaunchedEffect(mediaGranted) {
        if (mediaGranted && tracks.isEmpty() && !isScanning) viewModel.scanLocal()
    }

    val visible = tracks.filter { matchesLocalQuery(it, query) }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            Text(
                "Songs stored on this phone — scanned from MediaStore, played from the file itself. " +
                    "Local plays count separately and never touch your streaming history.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (!mediaGranted) {
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Media permission needed", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Verieon needs permission to read audio files on this phone.",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Button(onClick = { mediaLauncher.launch(mediaPermission(context)) }) {
                            Text("Grant permission")
                        }
                    }
                }
            }
            return@LazyColumn
        }
        item {
            Row {
                Button(onClick = { viewModel.scanLocal() }, enabled = !isScanning) {
                    Text(if (isScanning) "Scanning…" else "Scan again")
                }
                Spacer(modifier = Modifier.width(8.dp))
                OutlinedButton(
                    onClick = { viewModel.playLocalMix() },
                    enabled = tracks.isNotEmpty(),
                ) { Text("Local mix") }
            }
            if (isScanning) {
                Spacer(modifier = Modifier.height(8.dp))
                CircularProgressIndicator(modifier = Modifier.size(24.dp))
            }
            if (scanError != null) {
                Text(scanError!!, style = MaterialTheme.typography.bodyMedium)
            }
            if (!isScanning && scanError == null) {
                Text(
                    plural(tracks.size, "local song") + " found" +
                        if (filterSummary.isNotEmpty()) " · $filterSummary" else "",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    "Folder lists and the minimum duration live in Settings → Content (local songs).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (tracks.isNotEmpty()) {
            item {
                OutlinedTextField(
                    value = query,
                    onValueChange = { viewModel.setLocalQuery(it) },
                    label = { Text("Search your files") },
                    leadingIcon = { Icon(imageVector = Icons.Filled.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (visible.isEmpty()) {
                item { EmptyState(title = "No match", message = "No local file matches \"$query\".") }
            } else {
                items(visible, key = { it.mediaId }) { track ->
                    LocalTrackRow(
                        track = track,
                        playCount = playCounts[track.mediaId] ?: 0,
                        onPlay = { viewModel.playLocal(track) },
                        onPlayNext = { viewModel.playLocalNext(track) },
                        onQueue = { viewModel.enqueueLocal(track) },
                        onRadio = { viewModel.playLocalRadio(track) },
                    )
                }
            }
        } else if (!isScanning && scanError == null) {
            item {
                EmptyState(
                    title = "No local songs found",
                    message = "No audio files were found on this phone — or the folders " +
                        "in Settings → Content exclude them.",
                )
            }
        }
    }
}

@Composable
private fun LocalTrackRow(
    track: LocalTrack,
    playCount: Int,
    onPlay: () -> Unit,
    onPlayNext: () -> Unit,
    onQueue: () -> Unit,
    onRadio: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(track.title, style = MaterialTheme.typography.bodyLarge)
            Text(
                buildString {
                    append(track.artist)
                    if (track.album.isNotBlank()) append(" · ${track.album}")
                    if (playCount > 0) append(" · ${plural(playCount, "play")}")
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        IconButton(onClick = onPlay) {
            Icon(imageVector = Icons.Filled.PlayArrow, contentDescription = "Play")
        }
        Box {
            IconButton(onClick = { menuOpen = true }) {
                Icon(imageVector = Icons.Filled.MoreVert, contentDescription = "More")
            }
            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                DropdownMenuItem(text = { Text("Play next") }, onClick = { menuOpen = false; onPlayNext() })
                DropdownMenuItem(text = { Text("Add to queue") }, onClick = { menuOpen = false; onQueue() })
                DropdownMenuItem(
                    text = { Text("Local radio") },
                    leadingIcon = { Icon(imageVector = Icons.Filled.Radio, contentDescription = null) },
                    onClick = { menuOpen = false; onRadio() },
                )
            }
        }
    }
}
