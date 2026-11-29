package com.mozammil.octave.ui.player

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mozammil.octave.data.local.PreferencesStore
import com.mozammil.octave.data.repository.LyricsLoadResult
import com.mozammil.octave.data.repository.LyricsRepository
import com.mozammil.octave.domain.lyrics.TranslationTone
import com.mozammil.octave.domain.player.PlayerManager
import com.mozammil.octave.model.LrcParser
import com.mozammil.octave.model.LyricWord
import com.mozammil.octave.model.Track
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** One lyric line ready for display, with its derived texts paired by line. */
data class DisplayLyricLine(
    /** Start time in ms, or -1 for plain (unsynced) lyrics. */
    val startMs: Long,
    val text: String,
    val romanized: String?,
    val translated: String?,
    val words: List<LyricWord> = emptyList(),
)

sealed interface LyricsStatus {
    data object Loading : LyricsStatus
    /** LRCLib has no lyrics for this track — honest empty state. */
    data object Empty : LyricsStatus
    /** The lyrics service could not be reached. */
    data class Error(val message: String) : LyricsStatus
    data object Ready : LyricsStatus
}

data class LyricsUiState(
    val status: LyricsStatus = LyricsStatus.Loading,
    /** Synced lines (empty when the lyrics are plain-only). */
    val lines: List<DisplayLyricLine> = emptyList(),
    val isSynced: Boolean = false,
    val hasWordTimings: Boolean = false,
    /** True when a romanized copy exists for this track. */
    val romanizedAvailable: Boolean = false,
    /** Translation toggle state. */
    val translationEnabled: Boolean = false,
    val translationTarget: String? = null,
    val translationLoading: Boolean = false,
    val translationError: String? = null,
)

/**
 * Lyrics for the currently playing track (Slice 2.4, §7.4).
 *
 * Loads once per track from [LyricsRepository] (Room cache, then
 * LRCLib). Romanization and translation are derived on demand and
 * cached in the same Room row. The per-track romanize toggle
 * ([romanizeOverride]) overrides the global `lyrics_romanize`
 * setting for this track only; the global setting is the default.
 */
@HiltViewModel
class LyricsViewModel @Inject constructor(
    private val lyricsRepository: LyricsRepository,
    private val playerManager: PlayerManager,
    private val preferencesStore: PreferencesStore,
) : ViewModel() {

    val currentTrack: StateFlow<Track?> = playerManager.currentTrack

    private val _state = MutableStateFlow(LyricsUiState())
    val state: StateFlow<LyricsUiState> = _state.asStateFlow()

    /** Lyrics settings (§9.1), wired live. */
    val romanizeGlobal: StateFlow<Boolean> = preferencesStore.lyricsRomanize.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = true,
    )
    val textSizeSp: StateFlow<Int> = preferencesStore.lyricsTextSize.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = 24,
    )
    val autoScroll: StateFlow<Boolean> = preferencesStore.lyricsAutoScroll.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = true,
    )
    val tapToSeek: StateFlow<Boolean> = preferencesStore.lyricsTapToSeek.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = true,
    )
    val translationTone: StateFlow<String> = preferencesStore.translationTone.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = TranslationTone.NEUTRAL.key,
    )
    val disclosureShown: StateFlow<Boolean> =
        preferencesStore.translationDisclosureShown.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = false,
        )

    /** Per-track romanize override (null = follow the global setting). */
    private val romanizeOverride = MutableStateFlow<Boolean?>(null)
    val romanizeShown: StateFlow<Boolean?> = romanizeOverride.asStateFlow()

    /** Pending translation target while the disclosure dialog is up. */
    private val _pendingDisclosureTarget = MutableStateFlow<String?>(null)
    val pendingDisclosureTarget: StateFlow<String?> = _pendingDisclosureTarget.asStateFlow()

    private var loadJob: Job? = null
    private var currentTrackId: String? = null

    init {
        viewModelScope.launch {
            playerManager.currentTrack.collect { track ->
                if (track?.videoId != currentTrackId) {
                    currentTrackId = track?.videoId
                    romanizeOverride.value = null
                    // The translation choice survives a track change —
                    // the next song translates the same way.
                    val prev = _state.value
                    _state.value = LyricsUiState(
                        translationEnabled = prev.translationEnabled,
                        translationTarget = prev.translationTarget,
                    )
                    if (track != null) load(track)
                }
            }
        }
    }

    fun refresh() {
        val track = playerManager.currentTrack.value ?: return
        load(track)
    }

    fun seekTo(ms: Long) = playerManager.seekTo(ms)

    /** Per-track romanize toggle (the global setting stays as it is). */
    fun toggleRomanize() {
        val global = romanizeGlobal.value
        val newValue = !(romanizeOverride.value ?: global)
        romanizeOverride.value = newValue
        val track = playerManager.currentTrack.value ?: return
        // Turning it on derives the romanized copy first when it
        // was never built (e.g. the global setting was off at load).
        if (newValue) applyRomanized(track) else rebuild()
    }

    fun setTranslationTone(tone: TranslationTone) {
        viewModelScope.launch { preferencesStore.setTranslationTone(tone) }
    }

    /**
     * Turn translation on for [targetLang] (`"hi"` or `"en"`).
     * First enable shows the disclosure instead: the caller shows
     * the dialog, then calls [confirmDisclosure].
     */
    fun requestTranslation(targetLang: String) {
        viewModelScope.launch {
            if (!preferencesStore.translationDisclosureShown.first()) {
                _pendingDisclosureTarget.value = targetLang
                return@launch
            }
            enableTranslation(targetLang)
        }
    }

    fun confirmDisclosure() {
        val target = _pendingDisclosureTarget.value ?: return
        _pendingDisclosureTarget.value = null
        viewModelScope.launch {
            preferencesStore.setTranslationDisclosureShown(true)
            enableTranslation(target)
        }
    }

    fun dismissDisclosure() {
        _pendingDisclosureTarget.value = null
    }

    fun turnTranslationOff() {
        viewModelScope.launch {
            preferencesStore.setLyricsTranslation(false)
            _state.value = _state.value.copy(
                translationEnabled = false,
                translationTarget = null,
            )
        }
    }

    private suspend fun enableTranslation(targetLang: String) {
        preferencesStore.setLyricsTranslation(true)
        _state.value = _state.value.copy(
            translationEnabled = true,
            translationTarget = targetLang,
            translationLoading = true,
            translationError = null,
        )
        val track = playerManager.currentTrack.value ?: return
        applyTranslation(track, targetLang)
    }

    /** Fetch (or read from cache) the translation, then rebuild the lines. */
    private fun applyTranslation(track: Track, targetLang: String) {
        viewModelScope.launch {
            val result = lyricsRepository.ensureTranslation(track, targetLang)
            result.onSuccess { rebuild() }
            result.onFailure { error ->
                _state.value = _state.value.copy(
                    translationLoading = false,
                    translationError = error.message
                        ?: "Translation unavailable right now.",
                )
            }
        }
    }

    private fun load(track: Track) {
        loadJob?.cancel()
        // Capture the translation choice before the Loading reset wipes it.
        val prevTranslationEnabled = _state.value.translationEnabled
        val prevTranslationTarget = _state.value.translationTarget
        loadJob = viewModelScope.launch {
            _state.value = LyricsUiState(
                status = LyricsStatus.Loading,
                translationEnabled = prevTranslationEnabled,
                translationTarget = prevTranslationTarget,
            )
            when (val result = lyricsRepository.lyricsFor(track)) {
                is LyricsLoadResult.Loaded -> {
                    val prev = _state.value
                    _state.value = LyricsUiState(
                        status = LyricsStatus.Ready,
                        lines = buildLines(result.entity.syncedLrc, result.entity.plainText),
                        isSynced = result.data.hasSynced,
                        hasWordTimings = result.data.hasWordTimings,
                        romanizedAvailable = result.entity.romanized != null,
                        translationEnabled = prev.translationEnabled,
                        translationTarget = prev.translationTarget,
                    )
                    // Romanize eagerly when the global setting is on
                    // and the lyrics are Devanagari — the line is
                    // already there when the user opens the tab.
                    if (romanizeGlobal.value) {
                        applyRomanized(track)
                    }
                    if (prev.translationEnabled && prev.translationTarget != null) {
                        applyTranslation(track, prev.translationTarget)
                    }
                }
                LyricsLoadResult.NotFound -> {
                    _state.value = LyricsUiState(
                        status = LyricsStatus.Empty,
                        translationEnabled = prevTranslationEnabled,
                        translationTarget = prevTranslationTarget,
                    )
                }
                is LyricsLoadResult.Error -> {
                    _state.value = LyricsUiState(
                        status = LyricsStatus.Error(result.message),
                        translationEnabled = prevTranslationEnabled,
                        translationTarget = prevTranslationTarget,
                    )
                }
            }
        }
    }

    /** Rebuild the display lines from the cached row + derived texts. */
    private fun rebuild() {
        val track = playerManager.currentTrack.value ?: return
        viewModelScope.launch {
            val entity = lyricsRepository.lyricsFlow(track.videoId).first() ?: return@launch
            val romanizedText =
                if (romanizeShown() && entity.romanized != null) entity.romanized else null
            val translatedText = when {
                !_state.value.translationEnabled -> null
                _state.value.translationTarget == "hi" -> entity.translatedHi
                _state.value.translationTarget == "en" -> entity.translatedEn
                else -> null
            }
            _state.value = _state.value.copy(
                lines = buildLines(
                    syncedLrc = entity.syncedLrc,
                    plainText = entity.plainText,
                    romanizedText = romanizedText,
                    translatedText = translatedText,
                ),
                romanizedAvailable = entity.romanized != null,
                translationLoading = false,
            )
        }
    }

    private fun romanizeShown(): Boolean =
        romanizeOverride.value ?: romanizeGlobal.value

    /** Derive + cache the romanized copy, then rebuild the lines. */
    private fun applyRomanized(track: Track) {
        viewModelScope.launch {
            val romanized = lyricsRepository.ensureRomanized(track).getOrNull()
            if (romanized != null && romanizeShown()) rebuild()
            if (romanized != null) {
                _state.value = _state.value.copy(romanizedAvailable = true)
            }
        }
    }

    /**
     * Build display lines from the source LRC/plain text, pairing
     * each romanized/translated line by index. A derived text whose
     * line count does not match the source is dropped for that
     * track — a misaligned translation is worse than none.
     */
    private fun buildLines(
        syncedLrc: String?,
        plainText: String?,
        romanizedText: String? = null,
        translatedText: String? = null,
    ): List<DisplayLyricLine> {
        val synced = syncedLrc?.let { LrcParser.parse(it) }?.takeIf { it.isNotEmpty() }
        if (synced != null) {
            val romanizedLines = romanizedText
                ?.let { LrcParser.parse(it) }?.map { it.text }
                ?.takeIf { it.size == synced.size }
            val translatedLines = translatedText
                ?.lines()?.filter { it.isNotBlank() }
                ?.takeIf { it.size == synced.size }
            return synced.mapIndexed { index, line ->
                DisplayLyricLine(
                    startMs = line.startMs,
                    text = line.text,
                    romanized = romanizedLines?.get(index),
                    translated = translatedLines?.get(index),
                    words = line.words,
                )
            }
        }
        val plainLines = plainText?.lines().orEmpty().filter { it.isNotBlank() }
        val romanizedLines = romanizedText
            ?.lines()?.filter { it.isNotBlank() }
            ?.takeIf { it.size == plainLines.size }
        val translatedLines = translatedText
            ?.lines()?.filter { it.isNotBlank() }
            ?.takeIf { it.size == plainLines.size }
        return plainLines.mapIndexed { index, line ->
            DisplayLyricLine(
                startMs = -1,
                text = line,
                romanized = romanizedLines?.get(index),
                translated = translatedLines?.get(index),
            )
        }
    }
}
