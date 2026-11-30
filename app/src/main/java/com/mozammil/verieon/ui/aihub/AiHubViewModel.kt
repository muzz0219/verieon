package com.mozammil.verieon.ui.aihub

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mozammil.verieon.data.local.PreferencesStore
import com.mozammil.verieon.domain.ai.AiConfigResolver
import com.mozammil.verieon.domain.ai.AiError
import com.mozammil.verieon.domain.ai.AiLlmClient
import com.mozammil.verieon.domain.ai.AiTranslationMode
import com.mozammil.verieon.domain.ai.BACKEND_MODELS
import com.mozammil.verieon.domain.ai.DEFAULT_BACKEND_MODEL
import com.mozammil.verieon.domain.ai.DailyPlaylistRefresher
import com.mozammil.verieon.domain.ai.isBackendModel
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Test Connection outcome — no key is involved anywhere in these. */
sealed interface AiTestState {
    data object Idle : AiTestState
    data object Testing : AiTestState
    data class Success(
        val reply: String,
        val usedToday: Int? = null,
        val limit: Int? = null,
    ) : AiTestState

    /** 503 — the server key is not set yet. Shown honestly, never faked. */
    data class NotConfigured(val message: String) : AiTestState

    /** 429 — the 50-calls/day/device cap is hit. */
    data class RateLimited(
        val message: String,
        val usedToday: Int? = null,
        val limit: Int? = null,
    ) : AiTestState

    data class Failure(val message: String) : AiTestState
}

sealed interface AiRefreshState {
    data object Idle : AiRefreshState
    data object Refreshing : AiRefreshState
    data class Done(val rebuilt: List<String>) : AiRefreshState
}

/**
 * AI Hub (Echo REA §9.4, items 18–32) — backend-proxy edition.
 *
 * No provider picker, no API key, no base URL: the Verieon
 * backend IS the provider (OpenRouter routing on the server) and
 * the key lives there. This ViewModel owns the model picker (only
 * the backend's allowlist), Test Connection (now tests the backend
 * route), and the daily-playlist toggles. The daily refresh runs
 * once when the Hub opens if a playlist is due — the refresher
 * no-ops when nothing is due.
 */
@HiltViewModel
class AiHubViewModel @Inject constructor(
    private val preferencesStore: PreferencesStore,
    private val aiLlmClient: AiLlmClient,
    private val dailyPlaylistRefresher: DailyPlaylistRefresher,
) : ViewModel() {

    private val storedModel: StateFlow<String> =
        preferencesStore.aiModel.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = "",
        )

    /** Model actually used: stored pick when the backend serves it, else the default. */
    val resolvedModel: StateFlow<String> =
        storedModel.map { stored ->
            stored.takeIf { isBackendModel(it) } ?: DEFAULT_BACKEND_MODEL
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = DEFAULT_BACKEND_MODEL,
        )

    /** The models the backend serves — the whole picker. */
    val availableModels: List<String> = BACKEND_MODELS.map { it.id }

    val targetLanguage: StateFlow<String> =
        preferencesStore.aiTargetLanguage.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = "en",
        )
    val translationMode: StateFlow<AiTranslationMode> =
        preferencesStore.aiTranslationMode.map {
            AiTranslationMode.fromId(it)
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = AiTranslationMode.LITERAL,
        )
    val autoTranslate: StateFlow<Boolean> =
        preferencesStore.aiAutoTranslate.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = false,
        )
    /** Master lyrics-translation switch — the same key the Lyrics group uses. */
    val translateLyrics: StateFlow<Boolean> =
        preferencesStore.lyricsTranslation.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = false,
        )
    val aiRecommendations: StateFlow<Boolean> =
        preferencesStore.aiRecommendations.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = false,
        )
    val createFromTaste: StateFlow<Boolean> =
        preferencesStore.aiCreateFromTaste.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = false,
        )
    val recommendationsLastDay: StateFlow<String> =
        preferencesStore.aiRecommendationsLastDay.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = "",
        )
    val tasteLastDay: StateFlow<String> =
        preferencesStore.aiTasteLastDay.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = "",
        )

    private val _testState = MutableStateFlow<AiTestState>(AiTestState.Idle)
    val testState: StateFlow<AiTestState> = _testState

    private val _refreshState = MutableStateFlow<AiRefreshState>(AiRefreshState.Idle)
    val refreshState: StateFlow<AiRefreshState> = _refreshState

    init {
        // Daily refresh check on open — no-ops when nothing is due.
        viewModelScope.launch {
            val rebuilt = dailyPlaylistRefresher.refreshDue()
            if (rebuilt.isNotEmpty()) _refreshState.value = AiRefreshState.Done(rebuilt)
        }
    }

    /** Only allowlisted models are stored — an unknown id is ignored. */
    fun setModel(modelId: String) {
        if (!isBackendModel(modelId)) return
        viewModelScope.launch {
            preferencesStore.setAiModel(modelId)
            _testState.value = AiTestState.Idle
        }
    }

    fun setTargetLanguage(code: String) {
        viewModelScope.launch { preferencesStore.setAiTargetLanguage(code) }
    }

    fun setTranslationMode(mode: AiTranslationMode) {
        viewModelScope.launch { preferencesStore.setAiTranslationMode(mode.id) }
    }

    fun setAutoTranslate(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setAiAutoTranslate(enabled) }
    }

    fun setTranslateLyrics(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setLyricsTranslation(enabled) }
    }

    fun setAiRecommendations(enabled: Boolean) {
        viewModelScope.launch {
            preferencesStore.setAiRecommendations(enabled)
            if (enabled) refreshDaily()
        }
    }

    fun setCreateFromTaste(enabled: Boolean) {
        viewModelScope.launch {
            preferencesStore.setAiCreateFromTaste(enabled)
            if (enabled) refreshDaily()
        }
    }

    /** The Test Connection row: proves the backend route + model work. */
    fun testConnection() {
        viewModelScope.launch {
            _testState.value = AiTestState.Testing
            val config = AiConfigResolver.resolve(
                preferencesStore,
                targetLang = targetLanguage.first(),
            )
            val result = aiLlmClient.testConnection(config)
            _testState.value = result.fold(
                onSuccess = { reply ->
                    AiTestState.Success(
                        reply = reply.content,
                        usedToday = reply.usage?.usedToday,
                        limit = reply.usage?.limit,
                    )
                },
                onFailure = { error ->
                    when (error) {
                        is AiError.NotConfigured ->
                            AiTestState.NotConfigured(error.message ?: "AI is not configured yet.")
                        is AiError.RateLimited ->
                            AiTestState.RateLimited(
                                message = error.message ?: "Daily AI limit reached.",
                                usedToday = error.usedToday,
                                limit = error.limit,
                            )
                        else -> AiTestState.Failure(error.message ?: "Connection failed.")
                    }
                },
            )
        }
    }

    /** "Refresh now" — rebuilds any enabled daily playlist today. */
    fun refreshDaily() {
        viewModelScope.launch {
            _refreshState.value = AiRefreshState.Refreshing
            val rebuilt = dailyPlaylistRefresher.forceRefresh()
            _refreshState.value = AiRefreshState.Done(rebuilt)
        }
    }

    fun clearTestResult() {
        _testState.value = AiTestState.Idle
    }
}
