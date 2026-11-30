package com.mozammil.verieon.ui.settings

import android.os.SystemClock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mozammil.verieon.OctaveApp
import com.mozammil.verieon.data.innertube.ResolutionLog
import com.mozammil.verieon.data.local.BlockedArtistDao
import com.mozammil.verieon.data.local.DislikedSongDao
import com.mozammil.verieon.data.local.PreferencesStore
import com.mozammil.verieon.data.repository.LibraryRepository
import com.mozammil.verieon.domain.discovery.PinnedQuickPicks
import com.mozammil.verieon.model.LocalFolderFilterMode
import com.mozammil.verieon.model.ShelfItem
import com.mozammil.verieon.model.Track
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject

// ----------------------------------------------------------------------
// Blocked & disliked (Content #253 / #254)
// ----------------------------------------------------------------------

/** Lists of blocked artists and disliked songs, with undo. */
@HiltViewModel
class BlockedContentViewModel @Inject constructor(
    private val blockedArtistDao: BlockedArtistDao,
    private val dislikedSongDao: DislikedSongDao,
) : ViewModel() {

    val blockedArtists = blockedArtistDao.getAll().stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList(),
    )

    val dislikedSongs = dislikedSongDao.getAll().stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList(),
    )

    fun unblockArtist(id: Long) {
        viewModelScope.launch {
            runCatching { blockedArtistDao.deleteById(id) }
        }
    }

    fun undislikeSong(videoId: String) {
        viewModelScope.launch {
            runCatching { dislikedSongDao.delete(videoId) }
        }
    }
}

@Composable
fun BlockedContentScreen(
    viewModel: BlockedContentViewModel = hiltViewModel(),
    modifier: Modifier = Modifier,
) {
    val blockedArtists by viewModel.blockedArtists.collectAsState()
    val dislikedSongs by viewModel.dislikedSongs.collectAsState()

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
    ) {
        Text("Blocked & disliked", style = MaterialTheme.typography.titleLarge)
        Text(
            "Blocked artists never appear in Home, search, or " +
                "recommendations. Disliked songs leave Smart Queue picks.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(24.dp))
        Text("Blocked artists", style = MaterialTheme.typography.titleMedium)
        Spacer(modifier = Modifier.height(8.dp))
        if (blockedArtists.isEmpty()) {
            Text(
                "No blocked artists.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            for (artist in blockedArtists) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        artist.name,
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = { viewModel.unblockArtist(artist.id) }) {
                        Text("Unblock")
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(24.dp))
        Text("Disliked songs", style = MaterialTheme.typography.titleMedium)
        Spacer(modifier = Modifier.height(8.dp))
        if (dislikedSongs.isEmpty()) {
            Text(
                "No disliked songs.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            for (song in dislikedSongs) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(song.title, style = MaterialTheme.typography.bodyLarge)
                        Text(
                            song.artist,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    TextButton(onClick = { viewModel.undislikeSong(song.videoId) }) {
                        Text("Remove")
                    }
                }
            }
        }
    }
}

// ----------------------------------------------------------------------
// Set quick picks (Content #203)
// ----------------------------------------------------------------------

/**
 * Pick up to 6 songs to pin at the top of Quick Picks. Candidates are
 * your recently played and liked songs. The Home quick-picks shelf
 * reads the same [PinnedQuickPicks] JSON.
 */
@HiltViewModel
class SetQuickPicksViewModel @Inject constructor(
    private val preferencesStore: PreferencesStore,
    private val libraryRepository: LibraryRepository,
) : ViewModel() {

    val pinned: StateFlow<List<ShelfItem>> = preferencesStore.pinnedQuickPicks
        .map { PinnedQuickPicks.decode(it) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList(),
        )

    /** Recent + liked, deduped, minus the pinned ones. */
    val candidates: StateFlow<List<ShelfItem>> =
        combine(
            libraryRepository.history(),
            libraryRepository.likedSongs(),
            pinned,
        ) { history, liked, pinnedList ->
            val pinnedIds = pinnedList.mapNotNull { it.videoId }.toSet()
            (history + liked)
                .distinctBy { it.videoId }
                .filter { it.videoId !in pinnedIds }
                .take(50)
                .map { it.toShelfItem() }
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList(),
        )

    private fun Track.toShelfItem(): ShelfItem = ShelfItem(
        title = title,
        subtitle = artist,
        thumbnailUrl = thumbnailUrl,
        videoId = videoId,
    )

    fun togglePin(item: ShelfItem) {
        viewModelScope.launch {
            val current = PinnedQuickPicks.decode(
                preferencesStore.pinnedQuickPicks.first(),
            )
            val next = if (current.any { it.videoId == item.videoId }) {
                current.filter { it.videoId != item.videoId }
            } else if (current.size >= PinnedQuickPicks.MAX_PINNED) {
                current // full — the screen shows "6 of 6 pinned"
            } else {
                current + item
            }
            preferencesStore.setPinnedQuickPicks(PinnedQuickPicks.encode(next))
        }
    }
}

@Composable
fun SetQuickPicksScreen(
    viewModel: SetQuickPicksViewModel = hiltViewModel(),
    modifier: Modifier = Modifier,
) {
    val pinned by viewModel.pinned.collectAsState()
    val candidates by viewModel.candidates.collectAsState()

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
    ) {
        Text("Set quick picks", style = MaterialTheme.typography.titleLarge)
        Text(
            "Pin up to 6 songs — they stay at the top of Quick Picks " +
                "on Home. Tap a pinned song to remove it.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(24.dp))
        Text(
            "Pinned (${pinned.size} of ${PinnedQuickPicks.MAX_PINNED})",
            style = MaterialTheme.typography.titleMedium,
        )
        Spacer(modifier = Modifier.height(8.dp))
        if (pinned.isEmpty()) {
            Text(
                "Nothing pinned yet.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            for (track in pinned) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { viewModel.togglePin(track) },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(track.title, style = MaterialTheme.typography.bodyLarge)
                        Text(
                            track.subtitle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    TextButton(onClick = { viewModel.togglePin(track) }) {
                        Text("Remove")
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(24.dp))
        Text("Your recent & liked songs", style = MaterialTheme.typography.titleMedium)
        Spacer(modifier = Modifier.height(8.dp))
        if (candidates.isEmpty()) {
            Text(
                "Play or like some songs first — they will show up here.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            for (track in candidates) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(track.title, style = MaterialTheme.typography.bodyLarge)
                        Text(
                            track.subtitle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    TextButton(
                        onClick = { viewModel.togglePin(track) },
                        enabled = pinned.size < PinnedQuickPicks.MAX_PINNED,
                    ) {
                        Text("Pin")
                    }
                }
            }
        }
    }
}

// ----------------------------------------------------------------------
// Local media (Content #255-259)
// ----------------------------------------------------------------------

/**
 * Local-media settings: which on-device folders are scanned, and the
 * minimum song length. The scanner itself (features-discovery track)
 * reads the same keys.
 */
@HiltViewModel
class LocalMediaSettingsViewModel @Inject constructor(
    private val preferencesStore: PreferencesStore,
) : ViewModel() {

    val minDurationMs: StateFlow<Int> = preferencesStore.localMinDurationMs.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = 30000,
    )

    val folderFilterMode: StateFlow<LocalFolderFilterMode> =
        preferencesStore.localFolderFilterMode.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = LocalFolderFilterMode.INCLUDE_ONLY,
        )

    val includedFolders: StateFlow<String> = preferencesStore.localIncludedFolders.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = "",
    )

    val excludedFolders: StateFlow<String> = preferencesStore.localExcludedFolders.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = "",
    )

    val storageDirs: StateFlow<String> = preferencesStore.localStorageDirs.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = "",
    )

    fun setMinDurationMs(ms: Int) {
        viewModelScope.launch { preferencesStore.setLocalMinDurationMs(ms) }
    }

    fun setFolderFilterMode(mode: LocalFolderFilterMode) {
        viewModelScope.launch { preferencesStore.setLocalFolderFilterMode(mode) }
    }

    fun setIncludedFolders(value: String) {
        viewModelScope.launch { preferencesStore.setLocalIncludedFolders(value) }
    }

    fun setExcludedFolders(value: String) {
        viewModelScope.launch { preferencesStore.setLocalExcludedFolders(value) }
    }

    fun setStorageDirs(value: String) {
        viewModelScope.launch { preferencesStore.setLocalStorageDirs(value) }
    }

    /** Append a picked folder URI (one per line) to the given list. */
    fun addFolder(uri: String, included: Boolean) {
        viewModelScope.launch {
            val current = if (included) {
                preferencesStore.localIncludedFolders.first()
            } else {
                preferencesStore.localExcludedFolders.first()
            }
            val lines = current.lines().map { it.trim() }.filter { it.isNotEmpty() }
            if (uri !in lines) {
                val next = (lines + uri).joinToString("\n")
                if (included) preferencesStore.setLocalIncludedFolders(next)
                else preferencesStore.setLocalExcludedFolders(next)
            }
        }
    }
}

@Composable
fun LocalMediaSettingsScreen(
    viewModel: LocalMediaSettingsViewModel = hiltViewModel(),
    modifier: Modifier = Modifier,
) {
    val minDurationMs by viewModel.minDurationMs.collectAsState()
    val folderFilterMode by viewModel.folderFilterMode.collectAsState()
    val includedFolders by viewModel.includedFolders.collectAsState()
    val excludedFolders by viewModel.excludedFolders.collectAsState()
    val storageDirs by viewModel.storageDirs.collectAsState()

    // SAF folder pickers — one for the include list, one for exclude.
    val pickIncluded = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree(),
    ) { uri -> uri?.let { viewModel.addFolder(it.toString(), included = true) } }
    val pickExcluded = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree(),
    ) { uri -> uri?.let { viewModel.addFolder(it.toString(), included = false) } }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
    ) {
        Text("Local media", style = MaterialTheme.typography.titleLarge)
        Text(
            "Songs stored on this device. The scanner reads these " +
                "settings when it looks for your files.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(24.dp))
        Text("Minimum song length", style = MaterialTheme.typography.titleMedium)
        Spacer(modifier = Modifier.height(8.dp))
        for ((ms, label) in listOf(
            0 to "Any length",
            10_000 to "10 seconds",
            20_000 to "20 seconds",
            30_000 to "30 seconds",
            60_000 to "1 minute",
        )) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { viewModel.setMinDurationMs(ms) }
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(
                    selected = minDurationMs == ms,
                    onClick = { viewModel.setMinDurationMs(ms) },
                )
                Text(label, style = MaterialTheme.typography.bodyLarge)
            }
        }
        Spacer(modifier = Modifier.height(24.dp))
        Text("Folder filter", style = MaterialTheme.typography.titleMedium)
        Spacer(modifier = Modifier.height(8.dp))
        for ((mode, label) in listOf(
            LocalFolderFilterMode.INCLUDE_ONLY to "Only scan the folders below",
            LocalFolderFilterMode.EXCLUDE to "Scan everything except the folders below",
        )) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { viewModel.setFolderFilterMode(mode) }
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(
                    selected = folderFilterMode == mode,
                    onClick = { viewModel.setFolderFilterMode(mode) },
                )
                Text(label, style = MaterialTheme.typography.bodyLarge)
            }
        }
        Spacer(modifier = Modifier.height(24.dp))
        Text("Included folders", style = MaterialTheme.typography.titleMedium)
        Spacer(modifier = Modifier.height(8.dp))
        FolderListField(
            value = includedFolders,
            onValueChange = { viewModel.setIncludedFolders(it) },
            onAddClick = { pickIncluded.launch(null) },
        )
        Spacer(modifier = Modifier.height(24.dp))
        Text("Excluded folders", style = MaterialTheme.typography.titleMedium)
        Spacer(modifier = Modifier.height(8.dp))
        FolderListField(
            value = excludedFolders,
            onValueChange = { viewModel.setExcludedFolders(it) },
            onAddClick = { pickExcluded.launch(null) },
        )
        Spacer(modifier = Modifier.height(24.dp))
        Text("Storage locations", style = MaterialTheme.typography.titleMedium)
        Text(
            "Extra storage locations to scan, one per line.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedTextField(
            value = storageDirs,
            onValueChange = { viewModel.setStorageDirs(it) },
            label = { Text("Storage locations") },
            modifier = Modifier.fillMaxWidth(),
            minLines = 2,
        )
    }
}

/** One-per-line folder list with an "Add folder" picker button. */
@Composable
private fun FolderListField(
    value: String,
    onValueChange: (String) -> Unit,
    onAddClick: () -> Unit,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text("One folder per line") },
        modifier = Modifier.fillMaxWidth(),
        minLines = 2,
    )
    Spacer(modifier = Modifier.height(8.dp))
    OutlinedButton(onClick = onAddClick) {
        Text("Add folder")
    }
}

// ----------------------------------------------------------------------
// Service status (Content #260)
// ----------------------------------------------------------------------

/**
 * Service status: app uptime since launch, InnerTube reachability
 * (check-now ping), the last stream-resolution result, and whether
 * the settings store reads cleanly. All local, all live.
 */
@HiltViewModel
class ServiceStatusViewModel @Inject constructor(
    private val okHttpClient: OkHttpClient,
    private val preferencesStore: PreferencesStore,
) : ViewModel() {

    private val timeFormat = SimpleDateFormat("HH:mm:ss", Locale.US)

    private val _uptime = mutableStateOf("—")
    val uptime: androidx.compose.runtime.State<String> = _uptime

    private val _innerTubeStatus = mutableStateOf("Not checked yet")
    val innerTubeStatus: androidx.compose.runtime.State<String> = _innerTubeStatus

    private val _lastResolution = mutableStateOf("No streams resolved yet this session")
    val lastResolution: androidx.compose.runtime.State<String> = _lastResolution

    private val _settingsStore = mutableStateOf("Checking…")
    val settingsStore: androidx.compose.runtime.State<String> = _settingsStore

    init {
        viewModelScope.launch {
            // Uptime ticks once a second from the app start recorded
            // in OctaveApp.onCreate.
            while (true) {
                val elapsed = SystemClock.elapsedRealtime() - OctaveApp.startedAtMs
                _uptime.value = formatUptime(elapsed)
                refreshResolution()
                delay(1_000)
            }
        }
        viewModelScope.launch {
            _settingsStore.value = try {
                preferencesStore.appLanguage.first()
                "OK — settings read cleanly"
            } catch (e: Exception) {
                "Error: ${e.message ?: "could not read settings"}"
            }
        }
    }

    /** Ping YouTube Music's front door; a 2xx/3xx means reachable. */
    fun checkInnerTube() {
        viewModelScope.launch {
            _innerTubeStatus.value = "Checking…"
            _innerTubeStatus.value = withContext(Dispatchers.IO) {
                try {
                    val client = okHttpClient.newBuilder()
                        .callTimeout(5, java.util.concurrent.TimeUnit.SECONDS)
                        .build()
                    val request = Request.Builder()
                        .url("https://music.youtube.com")
                        .head()
                        .build()
                    client.newCall(request).execute().use { response ->
                        val code = response.code
                        val at = timeFormat.format(Date())
                        if (code in 200..399) {
                            "Reachable — HTTP $code at $at"
                        } else {
                            "Unreachable — HTTP $code at $at"
                        }
                    }
                } catch (e: Exception) {
                    "Unreachable — ${e.message ?: e.javaClass.simpleName}"
                }
            }
        }
    }

    private fun refreshResolution() {
        val last = ResolutionLog.snapshot().lastOrNull() ?: return
        val at = timeFormat.format(Date(last.recordedAtMs))
        _lastResolution.value = if (last.winnerClient != null) {
            "Last stream resolved at $at via ${last.winnerClient} (${last.winnerPass})"
        } else {
            "Last stream failed at $at — see Diagnostics for the reason"
        }
    }

    private fun formatUptime(ms: Long): String {
        val seconds = ms / 1_000
        val hours = seconds / 3_600
        val minutes = (seconds % 3_600) / 60
        val secs = seconds % 60
        return if (hours > 0) {
            "${hours}h ${minutes}m ${secs}s"
        } else if (minutes > 0) {
            "${minutes}m ${secs}s"
        } else {
            "${secs}s"
        }
    }
}

@Composable
fun ServiceStatusScreen(
    viewModel: ServiceStatusViewModel = hiltViewModel(),
    modifier: Modifier = Modifier,
) {
    val uptime by viewModel.uptime
    val innerTubeStatus by viewModel.innerTubeStatus
    val lastResolution by viewModel.lastResolution
    val settingsStore by viewModel.settingsStore

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
    ) {
        Text("Service status", style = MaterialTheme.typography.titleLarge)
        Text(
            "Is Verieon up, and how long has it been running.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(24.dp))
        StatusRow(label = "Uptime", value = uptime)
        Spacer(modifier = Modifier.height(16.dp))
        StatusRow(label = "YouTube Music", value = innerTubeStatus)
        Spacer(modifier = Modifier.height(8.dp))
        Button(onClick = { viewModel.checkInnerTube() }) {
            Text("Check now")
        }
        Spacer(modifier = Modifier.height(16.dp))
        StatusRow(label = "Stream resolver", value = lastResolution)
        Spacer(modifier = Modifier.height(16.dp))
        StatusRow(label = "Settings store", value = settingsStore)
    }
}

@Composable
private fun StatusRow(label: String, value: String) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(label, style = MaterialTheme.typography.titleSmall)
        Text(
            value,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
