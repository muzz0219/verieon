package com.mozammil.verieon.ui.discovery

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mozammil.verieon.data.local.RecognitionEntity
import com.mozammil.verieon.data.repository.LibraryRepository
import com.mozammil.verieon.data.repository.LocalMediaRepository
import com.mozammil.verieon.data.innertube.SearchRepository
import com.mozammil.verieon.domain.ai.AiProvider
import com.mozammil.verieon.data.local.PreferencesStore
import com.mozammil.verieon.domain.discovery.AiPlaylistLlm
import com.mozammil.verieon.domain.discovery.LocalTrack
import com.mozammil.verieon.domain.discovery.MusicDna
import com.mozammil.verieon.domain.discovery.RecognitionMatch
import com.mozammil.verieon.domain.discovery.SongRecognizer
import com.mozammil.verieon.domain.discovery.aiPlaylistSystemPrompt
import com.mozammil.verieon.domain.discovery.computeMusicDna
import com.mozammil.verieon.domain.discovery.localMixOrder
import com.mozammil.verieon.domain.discovery.localRadioOrder
import com.mozammil.verieon.domain.discovery.parseLlmTrackList
import com.mozammil.verieon.domain.discovery.parsePrompt
import com.mozammil.verieon.domain.discovery.scorePromptMatch
import com.mozammil.verieon.domain.player.PlayerManager
import com.mozammil.verieon.model.Playlist
import com.mozammil.verieon.model.Track
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject
import kotlin.random.Random

/** Echo Find state machine — one state at a time, no fake listening. */
sealed class FindState {
    object Idle : FindState()
    object Listening : FindState()
    object Recognizing : FindState()
    data class Matched(val match: RecognitionMatch, val recognitionId: Long) : FindState()
    data class Failed(val message: String) : FindState()
}

/** AI playlist generation state — the mode label is part of the state, so the UI can never mislabel it. */
sealed class AiPlaylistState {
    object Idle : AiPlaylistState()
    object Generating : AiPlaylistState()
    data class Done(
        val playlistId: Long,
        val playlistName: String,
        /** "Built by Brain" or "Generated with <provider>". */
        val modeLabel: String,
        val resolved: Int,
        val dropped: Int,
    ) : AiPlaylistState()

    data class Failed(val message: String) : AiPlaylistState()
}

/**
 * Discovery ViewModel (fix/features-discovery): Echo Find, Music
 * DNA, AI playlists, local media — one ViewModel for the one
 * Discover hub screen. Every feature reads real data only:
 * recognition needs the user's AudD key, DNA needs real history,
 * AI playlists need the AI Hub key or fall back to Brain-only,
 * local media needs the media permission + a real scan.
 */
@HiltViewModel
class DiscoveryViewModel @Inject constructor(
    @ApplicationContext private val appContext: Context,
    private val localMediaRepository: LocalMediaRepository,
    private val libraryRepository: LibraryRepository,
    private val preferencesStore: PreferencesStore,
    private val searchRepository: SearchRepository,
    private val playerManager: PlayerManager,
    private val songRecognizer: SongRecognizer,
    private val aiPlaylistLlm: AiPlaylistLlm,
) : ViewModel() {

    // --- Local media ---------------------------------------------------

    private val _localTracks = MutableStateFlow<List<LocalTrack>>(emptyList())
    val localTracks: StateFlow<List<LocalTrack>> = _localTracks.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _scanError = MutableStateFlow<String?>(null)
    val scanError: StateFlow<String?> = _scanError.asStateFlow()

    private val _localFilterSummary = MutableStateFlow("")
    val localFilterSummary: StateFlow<String> = _localFilterSummary.asStateFlow()

    private val _localQuery = MutableStateFlow("")
    val localQuery: StateFlow<String> = _localQuery.asStateFlow()

    /** Local play counts by MediaStore id (for "Played N times" rows + Local Mix). */
    private val _localPlayCounts = MutableStateFlow<Map<Long, Int>>(emptyMap())
    val localPlayCounts: StateFlow<Map<Long, Int>> = _localPlayCounts.asStateFlow()

    init {
        viewModelScope.launch {
            localMediaRepository.localPlays().collect { rows ->
                _localPlayCounts.value = rows.associate { it.mediaId to it.playCount }
            }
        }
    }

    fun setLocalQuery(query: String) {
        _localQuery.value = query
    }

    /** Scan device audio with the five local-media settings applied. */
    fun scanLocal() {
        _isScanning.value = true
        _scanError.value = null
        viewModelScope.launch {
            val filter = localMediaRepository.currentFilter()
            _localFilterSummary.value = buildString {
                if (filter.minDurationMs > 0) append("Skipping tracks under ${filter.minDurationMs / 1000}s. ")
                if (filter.excludedFolders.isNotEmpty()) {
                    append("${filter.excludedFolders.size} excluded folder(s). ")
                }
                if (filter.includedFolders.isNotEmpty()) {
                    append("Only ${filter.includedFolders.size} included folder(s). ")
                }
            }.trim()
            localMediaRepository.scanLocalTracks(filter)
                .onSuccess { _localTracks.value = it }
                .onFailure { e ->
                    _scanError.value = e.message ?: "Could not scan device audio."
                }
            _isScanning.value = false
        }
    }

    fun playLocal(track: LocalTrack) {
        val index = _localTracks.value.indexOfFirst { it.mediaId == track.mediaId }
        if (index < 0) return
        playerManager.playLocalQueue(_localTracks.value, index)
    }

    fun playLocalNext(track: LocalTrack) {
        playerManager.enqueueLocalNext(track)
    }

    fun enqueueLocal(track: LocalTrack) {
        playerManager.enqueueLocalTracks(listOf(track))
    }

    /** Local album radio: seed's album, then same artist, then the rest shuffled. */
    fun playLocalRadio(seed: LocalTrack) {
        val library = _localTracks.value
        if (library.isEmpty()) return
        val shuffled = library.shuffled(Random(System.currentTimeMillis()))
        playerManager.playLocalQueue(localRadioOrder(seed, library, shuffled), 0)
    }

    /** Local mix: favourites-first head, then the library shuffled. */
    fun playLocalMix() {
        viewModelScope.launch {
            val library = _localTracks.value
            if (library.isEmpty()) return@launch
            val plays = localMediaRepository.localPlays().first()
                .associate { it.mediaId to it.playCount }
            val shuffled = library.shuffled(Random(System.currentTimeMillis()))
            playerManager.playLocalQueue(localMixOrder(library, plays, shuffled), 0)
        }
    }

    // --- Music DNA ------------------------------------------------------

    private val _dna = MutableStateFlow<MusicDna?>(null)
    val dna: StateFlow<MusicDna?> = _dna.asStateFlow()

    private val _dnaLoading = MutableStateFlow(false)
    val dnaLoading: StateFlow<Boolean> = _dnaLoading.asStateFlow()

    fun loadDna() {
        _dnaLoading.value = true
        viewModelScope.launch {
            val history = runCatching { libraryRepository.historyEntries().first() }.getOrDefault(emptyList())
            val liked = runCatching { libraryRepository.likedSongs().first() }.getOrDefault(emptyList())
            val localPlays = runCatching { localMediaRepository.localPlays().first() }.getOrDefault(emptyList())
            _dna.value = computeMusicDna(
                history = history,
                liked = liked,
                localPlays = localPlays.associate { it.mediaId to it.playCount },
                localLastPlayedAtMs = localPlays.associate { it.mediaId to it.lastPlayedAt },
                // No genre source wired in: no genres shown, honestly.
                genreTags = emptyList(),
            )
            _dnaLoading.value = false
        }
    }

    // --- Echo Find ------------------------------------------------------

    private val _findState = MutableStateFlow<FindState>(FindState.Idle)
    val findState: StateFlow<FindState> = _findState.asStateFlow()

    val amplitude: StateFlow<Float> = songRecognizer.amplitude

    private val _auddKey = MutableStateFlow("")
    val auddKey: StateFlow<String> = _auddKey.asStateFlow()

    private val _auddKeySaved = MutableStateFlow(false)
    val auddKeySaved: StateFlow<Boolean> = _auddKeySaved.asStateFlow()

    private val _recognitions = MutableStateFlow<List<RecognitionEntity>>(emptyList())
    val recognitions: StateFlow<List<RecognitionEntity>> = _recognitions.asStateFlow()

    init {
        viewModelScope.launch {
            _auddKey.value = runCatching { preferencesStore.auddApiKey.first() }.getOrDefault("")
            _auddKeySaved.value = _auddKey.value.isNotBlank()
        }
        viewModelScope.launch {
            localMediaRepository.recognitions().collect { _recognitions.value = it }
        }
        loadDna()
    }

    fun saveAuddKey(key: String) {
        viewModelScope.launch {
            preferencesStore.setAuddApiKey(key)
            _auddKey.value = key.trim()
            _auddKeySaved.value = key.isNotBlank()
        }
    }

    /** Start the mic. Returns false when the recorder could not start. */
    fun startListening(): Boolean {
        if (!songRecognizer.startListening(appContext)) {
            _findState.value = FindState.Failed("Could not start the microphone.")
            return false
        }
        _findState.value = FindState.Listening
        return true
    }

    /** Stop the mic and ask AudD what it heard. */
    fun stopListening() {
        if (_findState.value !is FindState.Listening) return
        _findState.value = FindState.Recognizing
        viewModelScope.launch {
            val key = runCatching { preferencesStore.auddApiKey.first() }.getOrDefault("")
            val result = songRecognizer.stopAndRecognize(key)
            result.fold(
                onSuccess = { match ->
                    if (match == null) {
                        _findState.value = FindState.Failed("No match — try again closer to the speaker.")
                    } else {
                        val id = runCatching { localMediaRepository.saveRecognition(match) }.getOrDefault(0L)
                        _findState.value = FindState.Matched(match, id)
                    }
                },
                onFailure = { e ->
                    _findState.value = FindState.Failed(e.message ?: "Recognition failed.")
                },
            )
        }
    }

    fun cancelListening() {
        songRecognizer.cancel()
        _findState.value = FindState.Idle
    }

    fun resetFind() {
        _findState.value = FindState.Idle
    }

    /** Play a recognised match: resolve it through search, then play the real catalogue track. */
    fun playRecognition(match: RecognitionMatch, recognitionId: Long, onOpenPlayer: () -> Unit) {
        viewModelScope.launch {
            val found = withContext(Dispatchers.IO) {
                searchRepository.search("${match.artist} ${match.title}").getOrNull()
                    ?.songs?.firstOrNull()
            }
            if (found == null) {
                _findState.value = FindState.Failed(
                    "Found \"${match.title}\" but could not find it in the catalogue to play.",
                )
                return@launch
            }
            if (recognitionId > 0) {
                runCatching { localMediaRepository.setRecognitionVideoId(recognitionId, found.videoId) }
            }
            playerManager.playTrack(found)
            onOpenPlayer()
        }
    }

    fun deleteRecognition(id: Long) {
        viewModelScope.launch { localMediaRepository.deleteRecognition(id) }
    }

    fun clearRecognitions() {
        viewModelScope.launch { localMediaRepository.clearRecognitions() }
    }

    // --- AI playlists ---------------------------------------------------

    private val _aiProviderLabel = MutableStateFlow("OpenRouter")
    val aiProviderLabel: StateFlow<String> = _aiProviderLabel.asStateFlow()

    private val _aiKeyConfigured = MutableStateFlow(false)
    val aiKeyConfigured: StateFlow<Boolean> = _aiKeyConfigured.asStateFlow()

    private val _aiKeyDraft = MutableStateFlow("")
    val aiKeyDraft: StateFlow<String> = _aiKeyDraft.asStateFlow()

    private val _prompt = MutableStateFlow("")
    val prompt: StateFlow<String> = _prompt.asStateFlow()

    private val _aiState = MutableStateFlow<AiPlaylistState>(AiPlaylistState.Idle)
    val aiState: StateFlow<AiPlaylistState> = _aiState.asStateFlow()

    private val _playlists = MutableStateFlow<List<Playlist>>(emptyList())
    val playlists: StateFlow<List<Playlist>> = _playlists.asStateFlow()

    init {
        viewModelScope.launch {
            refreshAiConfig()
            libraryRepository.playlists().collect { _playlists.value = it }
        }
    }

    private suspend fun refreshAiConfig() {
        val providerId = runCatching { preferencesStore.aiProvider.first() }.getOrDefault("openrouter")
        val provider = AiProvider.fromId(providerId)
        _aiProviderLabel.value = provider.label
        _aiKeyConfigured.value = runCatching {
            preferencesStore.aiApiKey(providerId).first().isNotBlank()
        }.getOrDefault(false)
    }

    fun setPrompt(prompt: String) {
        _prompt.value = prompt
    }

    fun setAiKeyDraft(draft: String) {
        _aiKeyDraft.value = draft
    }

    /** Save a key for the currently selected AI provider (the AI Hub picker owns provider choice). */
    fun saveAiKey() {
        viewModelScope.launch {
            val providerId = runCatching { preferencesStore.aiProvider.first() }.getOrDefault("openrouter")
            val key = _aiKeyDraft.value.trim()
            if (key.isNotBlank()) {
                preferencesStore.setAiApiKey(providerId, key)
                _aiKeyDraft.value = ""
            }
            refreshAiConfig()
        }
    }

    /** Generate a playlist from the prompt — AI when a key is configured, Brain-only otherwise. */
    fun generatePlaylist() {
        val promptText = _prompt.value.trim()
        if (promptText.isEmpty()) {
            _aiState.value = AiPlaylistState.Failed("Type a prompt first — a mood, an activity, an artist.")
            return
        }
        _aiState.value = AiPlaylistState.Generating
        viewModelScope.launch {
            val providerId = runCatching { preferencesStore.aiProvider.first() }.getOrDefault("openrouter")
            val provider = AiProvider.fromId(providerId)
            val apiKey = runCatching { preferencesStore.aiApiKey(providerId).first() }.getOrDefault("")
            val baseUrl = runCatching { preferencesStore.aiBaseUrl.first() }.getOrDefault("")
            val model = runCatching { preferencesStore.aiModel.first() }.getOrDefault("")
            val customModel = runCatching { preferencesStore.aiCustomModel.first() }.getOrDefault("")
            if (apiKey.isBlank()) {
                generateBrainPlaylist(promptText, extendPlaylistId = null)
                return@launch
            }
            val history = runCatching { libraryRepository.historyEntries().first() }.getOrDefault(emptyList())
            val taste = history.sortedByDescending { it.playCount }.take(10)
                .joinToString(", ") { "${it.track.artist} — ${it.track.title}" }
            val userPrompt = buildString {
                append("Make a playlist for: $promptText. ")
                if (taste.isNotEmpty()) append("The listener's taste (their most-played songs): $taste. ")
                append("15 songs.")
            }
            val reply = aiPlaylistLlm.chatCompletion(
                provider = provider,
                apiKey = apiKey,
                baseUrlOverride = baseUrl,
                modelOverride = model,
                customModel = customModel,
                systemPrompt = aiPlaylistSystemPrompt(),
                userPrompt = userPrompt,
            )
            reply.fold(
                onSuccess = { text ->
                    val pairs = parseLlmTrackList(text)
                    resolvePairsToPlaylist(
                        pairs = pairs,
                        name = "AI: ${promptText.take(40)}",
                        modeLabel = "Generated with ${provider.label}",
                    )
                },
                onFailure = { e ->
                    _aiState.value = AiPlaylistState.Failed(
                        "The AI provider could not generate a list (${e.message}). " +
                            "Try Brain-only instead — clear the key or check the provider.",
                    )
                },
            )
        }
    }

    /** Brain-only generation (no key): prompt words matched against the user's own library + history. */
    fun generateBrainOnly() {
        val promptText = _prompt.value.trim()
        if (promptText.isEmpty()) {
            _aiState.value = AiPlaylistState.Failed("Type a prompt first — a mood, an activity, an artist.")
            return
        }
        _aiState.value = AiPlaylistState.Generating
        viewModelScope.launch { generateBrainPlaylist(promptText, extendPlaylistId = null) }
    }

    /** Extend an existing playlist from a prompt — AI when configured, Brain-only otherwise. */
    fun extendPlaylist(playlistId: Long) {
        val promptText = _prompt.value.trim()
        _aiState.value = AiPlaylistState.Generating
        viewModelScope.launch {
            val providerId = runCatching { preferencesStore.aiProvider.first() }.getOrDefault("openrouter")
            val provider = AiProvider.fromId(providerId)
            val apiKey = runCatching { preferencesStore.aiApiKey(providerId).first() }.getOrDefault("")
            if (apiKey.isBlank()) {
                generateBrainPlaylist(promptText.ifBlank { "more like this" }, extendPlaylistId = playlistId)
                return@launch
            }
            val existing = runCatching { libraryRepository.playlistTracks(playlistId).first() }
                .getOrDefault(emptyList())
            val context = existing.take(15).joinToString(", ") { "${it.artist} — ${it.title}" }
            val baseUrl = runCatching { preferencesStore.aiBaseUrl.first() }.getOrDefault("")
            val model = runCatching { preferencesStore.aiModel.first() }.getOrDefault("")
            val customModel = runCatching { preferencesStore.aiCustomModel.first() }.getOrDefault("")
            val reply = aiPlaylistLlm.chatCompletion(
                provider = provider,
                apiKey = apiKey,
                baseUrlOverride = baseUrl,
                modelOverride = model,
                customModel = customModel,
                systemPrompt = aiPlaylistSystemPrompt(),
                userPrompt = "Add 10 more songs in the style of this playlist: $context. " +
                    "The listener also asked: ${promptText.ifBlank { "more of the same" }}.",
            )
            reply.fold(
                onSuccess = { text ->
                    resolvePairsToPlaylist(
                        pairs = parseLlmTrackList(text),
                        name = null,
                        modeLabel = "Generated with ${provider.label}",
                        extendPlaylistId = playlistId,
                    )
                },
                onFailure = { e ->
                    _aiState.value = AiPlaylistState.Failed(
                        "The AI provider could not extend the playlist (${e.message}).",
                    )
                },
            )
        }
    }

    private suspend fun generateBrainPlaylist(promptText: String, extendPlaylistId: Long?) {
        val keywords = parsePrompt(promptText)
        val history = runCatching { libraryRepository.historyEntries().first() }.getOrDefault(emptyList())
        val liked = runCatching { libraryRepository.likedSongs().first() }.getOrDefault(emptyList())
        val likedIds = liked.map { it.videoId }.toSet()
        val playCounts = history.associate { it.track.videoId to it.playCount }
        val pool = (liked + history.map { it.track }).distinctBy { it.videoId }
        if (pool.isEmpty()) {
            _aiState.value = AiPlaylistState.Failed(
                "Brain has nothing to build from yet — listen to some songs first, then try again.",
            )
            return
        }
        val existingIds = if (extendPlaylistId != null) {
            runCatching { libraryRepository.playlistTracks(extendPlaylistId).first() }
                .getOrDefault(emptyList()).map { it.videoId }.toSet()
        } else emptySet()
        val scored = pool
            .filter { it.videoId !in existingIds }
            .map { track ->
                track to scorePromptMatch(track, keywords, playCounts[track.videoId] ?: 0, track.videoId in likedIds)
            }
            .filter { it.second > 0f }
            .sortedByDescending { it.second }
            .take(15)
            .map { it.first }
        if (scored.isEmpty()) {
            _aiState.value = AiPlaylistState.Failed(
                "Nothing in your library matches \"$promptText\" — try a mood or an artist you listen to.",
            )
            return
        }
        saveTracksAsPlaylist(
            tracks = scored,
            name = if (extendPlaylistId == null) "Brain: ${promptText.take(40)}" else null,
            modeLabel = "Built by Brain (on-device, no AI key)",
            extendPlaylistId = extendPlaylistId,
        )
    }

    private suspend fun resolvePairsToPlaylist(
        pairs: List<Pair<String, String>>,
        name: String?,
        modeLabel: String,
        extendPlaylistId: Long? = null,
    ) {
        if (pairs.isEmpty()) {
            _aiState.value = AiPlaylistState.Failed(
                "The AI provider returned no usable songs. Try a different prompt.",
            )
            return
        }
        val resolved = mutableListOf<Track>()
        var dropped = 0
        for ((artist, title) in pairs) {
            val songs = withContext(Dispatchers.IO) {
                searchRepository.search("$artist $title").getOrNull()?.songs.orEmpty()
            }
            val found = songs.firstOrNull { it.artist.contains(artist, ignoreCase = true) }
                ?: songs.firstOrNull()
            if (found != null) resolved += found else dropped++
        }
        val deduped = resolved.distinctBy { it.videoId }
        if (deduped.isEmpty()) {
            _aiState.value = AiPlaylistState.Failed(
                "None of the AI-suggested songs could be found in the catalogue " +
                    "($dropped suggested, none resolved). Nothing was invented — try another prompt.",
            )
            return
        }
        saveTracksAsPlaylist(
            tracks = deduped,
            name = name,
            modeLabel = modeLabel,
            extendPlaylistId = extendPlaylistId,
            dropped = dropped,
        )
    }

    private suspend fun saveTracksAsPlaylist(
        tracks: List<Track>,
        name: String?,
        modeLabel: String,
        extendPlaylistId: Long? = null,
        dropped: Int = 0,
    ) {
        val playlistId = extendPlaylistId ?: runCatching {
            libraryRepository.createPlaylist(name ?: "Discovery mix")
        }.getOrNull()
        if (playlistId == null) {
            _aiState.value = AiPlaylistState.Failed("Could not save the playlist.")
            return
        }
        runCatching { libraryRepository.addTracksToPlaylist(playlistId, tracks) }
        val playlistName = if (extendPlaylistId != null) {
            runCatching { libraryRepository.playlist(playlistId).first()?.name }.getOrNull()
                ?: "Playlist"
        } else {
            name ?: "Discovery mix"
        }
        _aiState.value = AiPlaylistState.Done(
            playlistId = playlistId,
            playlistName = playlistName,
            modeLabel = modeLabel,
            resolved = tracks.size,
            dropped = dropped,
        )
    }

    fun resetAiState() {
        _aiState.value = AiPlaylistState.Idle
    }
}
