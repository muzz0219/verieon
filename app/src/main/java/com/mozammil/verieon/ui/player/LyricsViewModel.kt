package com.mozammil.verieon.ui.player

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mozammil.verieon.data.local.PreferencesStore
import com.mozammil.verieon.data.repository.LyricsLoadResult
import com.mozammil.verieon.data.repository.LyricsRepository
import com.mozammil.verieon.domain.lyrics.TranslationTone
import com.mozammil.verieon.domain.player.PlayerManager
import com.mozammil.verieon.model.LrcParser
import com.mozammil.verieon.model.LyricWord
import com.mozammil.verieon.model.Track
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
    /** Translation toggle state. */
    val translationEnabled: Boolean = false,
    val translationTarget: String? = null,
    val translationLoading: Boolean = false,
    val translationError: String? = null,
    /**
     * Fresh AI translation text for targets other than hi/en —
     * those have no cache column (no schema change), so the text
     * lives in state until the track changes.
     */
    val translationText: String? = null,
)

/**
 * Lyrics for the currently playing track (Slice 2.4, §7.4).
 *
 * Loads once per track from [LyricsRepository] (Room cache, then
 * LRCLib). Translation is derived on demand and cached in the same
 * Room row.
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
                translationText = null,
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
            result.onSuccess { translated ->
                // hi/en come back from the cached row in rebuild();
                // any other language lives only in state (no cache
                // column, no schema change).
                if (targetLang != "hi" && targetLang != "en") {
                    _state.value = _state.value.copy(translationText = translated)
                }
                rebuild()
            }
            result.onFailure { error ->
                _state.value = _state.value.copy(
                    translationLoading = false,
                    translationError = error.message
                        ?: "Translation unavailable right now.",
                )
            }
        }
    }

    /**
     * AI Hub auto-translate (Echo item 27): when the master switch
     * and auto-translate are both on, a new track translates itself
     * into the AI Hub target language. Never fires before the
     * disclosure has been shown once (Rule 0.5).
     */
    private fun maybeAutoTranslate(track: Track) {
        viewModelScope.launch {
            val masterOn = runCatching {
                preferencesStore.lyricsTranslation.first()
            }.getOrDefault(false)
            val autoOn = runCatching {
                preferencesStore.aiAutoTranslate.first()
            }.getOrDefault(false)
            if (!masterOn || !autoOn) return@launch
            if (!preferencesStore.translationDisclosureShown.first()) return@launch
            val target = runCatching {
                preferencesStore.aiTargetLanguage.first()
            }.getOrNull() ?: "en"
            enableTranslation(target)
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
                        translationEnabled = prev.translationEnabled,
                        translationTarget = prev.translationTarget,
                    )
                    if (prev.translationEnabled && prev.translationTarget != null) {
                        applyTranslation(track, prev.translationTarget)
                    } else {
                        maybeAutoTranslate(track)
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
            val translatedText = when {
                !_state.value.translationEnabled -> null
                _state.value.translationTarget == "hi" -> entity.translatedHi
                _state.value.translationTarget == "en" -> entity.translatedEn
                else -> _state.value.translationText
            }
            _state.value = _state.value.copy(
                lines = buildLines(
                    syncedLrc = entity.syncedLrc,
                    plainText = entity.plainText,
                    translatedText = translatedText,
                ),
                translationLoading = false,
            )
        }
    }

    /**
     * Build display lines from the source LRC/plain text, pairing
     * each translated line by index. A derived text whose line
     * count does not match the source is dropped for that track —
     * a misaligned translation is worse than none.
     */
    private fun buildLines(
        syncedLrc: String?,
        plainText: String?,
        translatedText: String? = null,
    ): List<DisplayLyricLine> {
        val synced = syncedLrc?.let { LrcParser.parse(it) }?.takeIf { it.isNotEmpty() }
        if (synced != null) {
            val translatedLines = translatedText
                ?.lines()?.filter { it.isNotBlank() }
                ?.takeIf { it.size == synced.size }
            return synced.mapIndexed { index, line ->
                DisplayLyricLine(
                    startMs = line.startMs,
                    text = line.text,
                    translated = translatedLines?.get(index),
                    words = line.words,
                )
            }
        }
        val plainLines = plainText?.lines().orEmpty().filter { it.isNotBlank() }
        val translatedLines = translatedText
            ?.lines()?.filter { it.isNotBlank() }
            ?.takeIf { it.size == plainLines.size }
        return plainLines.mapIndexed { index, line ->
            DisplayLyricLine(
                startMs = -1,
                text = line,
                translated = translatedLines?.get(index),
            )
        }
    }
}
