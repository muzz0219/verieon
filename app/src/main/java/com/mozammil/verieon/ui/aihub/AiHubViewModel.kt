package com.mozammil.verieon.ui.aihub

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mozammil.verieon.data.local.PreferencesStore
import com.mozammil.verieon.domain.ai.AiConfigResolver
import com.mozammil.verieon.domain.ai.AiLlmClient
import com.mozammil.verieon.domain.ai.AiProvider
import com.mozammil.verieon.domain.ai.AiTranslationMode
import com.mozammil.verieon.domain.ai.CUSTOM_MODEL_ID
import com.mozammil.verieon.domain.ai.DailyPlaylistRefresher
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Test Connection outcome — the key itself never appears in any of these. */
sealed interface AiTestState {
    data object Idle : AiTestState
    data object Testing : AiTestState
    data class Success(val reply: String) : AiTestState
    data class Failure(val message: String) : AiTestState
}

sealed interface AiRefreshState {
    data object Idle : AiRefreshState
    data object Refreshing : AiRefreshState
    data class Done(val rebuilt: List<String>) : AiRefreshState
}

/**
 * AI Hub (Echo REA §9.4, items 18–32).
 *
 * Owns the provider picker (OpenRouter default; Google, OpenAI,
 * xAI, DeepSeek, Custom — never locked to one), the per-provider
 * API key (stored locally, never logged, never shown in full),
 * the model list that follows the chosen provider, Test
 * Connection, and the daily-playlist toggles. The daily refresh
 * runs once when the Hub opens if a playlist is due — the
 * refresher no-ops when nothing is due.
 */
@HiltViewModel
class AiHubViewModel @Inject constructor(
    private val preferencesStore: PreferencesStore,
    private val aiLlmClient: AiLlmClient,
    private val dailyPlaylistRefresher: DailyPlaylistRefresher,
) : ViewModel() {

    val provider: StateFlow<AiProvider> =
        kotlinx.coroutines.flow.map(preferencesStore.aiProvider) { AiProvider.fromId(it) }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000),
                initialValue = AiProvider.OPENROUTER,
            )

    /** The key for the currently selected provider ("" = not set). */
    val apiKey: StateFlow<String> =
        preferencesStore.aiProvider.flatMapLatest { providerId ->
            preferencesStore.aiApiKey(providerId)
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = "",
        )

    val apiKeySet: StateFlow<Boolean> = kotlinx.coroutines.flow.map(apiKey) { it.isNotBlank() }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = false,
        )

    private val storedBaseUrl: StateFlow<String> =
        preferencesStore.aiBaseUrl.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = "",
        )
    private val storedModel: StateFlow<String> =
        preferencesStore.aiModel.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = "",
        )
    val customModel: StateFlow<String> =
        preferencesStore.aiCustomModel.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = "",
        )

    /** Endpoint actually used: stored override, else the provider default. */
    val resolvedBaseUrl: StateFlow<String> = combine(provider, storedBaseUrl) { p, stored ->
        stored.ifBlank { p.defaultBaseUrl }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = AiProvider.OPENROUTER.defaultBaseUrl,
    )

    /** Model actually used: stored pick, custom text, or provider default. */
    val resolvedModel: StateFlow<String> =
        combine(provider, storedModel, customModel) { p, stored, custom ->
            when {
                stored == CUSTOM_MODEL_ID -> custom.ifBlank { p.defaultModel }
                stored.isNotBlank() -> stored
                else -> p.defaultModel
            }
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = AiProvider.OPENROUTER.defaultModel,
        )

    val targetLanguage: StateFlow<String> =
        preferencesStore.aiTargetLanguage.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = "en",
        )
    val translationMode: StateFlow<AiTranslationMode> =
        kotlinx.coroutines.flow.map(preferencesStore.aiTranslationMode) {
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

    fun setProvider(provider: AiProvider) {
        viewModelScope.launch {
            preferencesStore.setAiProvider(provider.id)
            // A new provider starts from its own default model; the
            // stored base URL is cleared so the new default applies
            // (Custom keeps whatever the user typed — it has no default).
            preferencesStore.setAiModel("")
            if (provider != AiProvider.CUSTOM) preferencesStore.setAiBaseUrl("")
            _testState.value = AiTestState.Idle
        }
    }

    fun setApiKey(apiKey: String) {
        viewModelScope.launch {
            preferencesStore.setAiApiKey(provider.value.id, apiKey.trim())
            _testState.value = AiTestState.Idle
        }
    }

    fun setBaseUrl(baseUrl: String) {
        viewModelScope.launch {
            preferencesStore.setAiBaseUrl(baseUrl)
            _testState.value = AiTestState.Idle
        }
    }

    fun setModel(modelId: String) {
        viewModelScope.launch {
            preferencesStore.setAiModel(modelId)
            _testState.value = AiTestState.Idle
        }
    }

    fun setCustomModel(modelId: String) {
        viewModelScope.launch {
            preferencesStore.setAiCustomModel(modelId)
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

    /** The Test Connection row: proves provider + model + key work together. */
    fun testConnection() {
        viewModelScope.launch {
            _testState.value = AiTestState.Testing
            val config = AiConfigResolver.resolve(
                preferencesStore,
                targetLang = targetLanguage.first(),
            )
            if (config == null) {
                _testState.value = AiTestState.Failure(
                    "No API key set for ${provider.value.label}. Enter one first.",
                )
                return@launch
            }
            val result = aiLlmClient.testConnection(config)
            _testState.value = result.fold(
                onSuccess = { AiTestState.Success(it) },
                onFailure = { AiTestState.Failure(it.message ?: "Connection failed.") },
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
