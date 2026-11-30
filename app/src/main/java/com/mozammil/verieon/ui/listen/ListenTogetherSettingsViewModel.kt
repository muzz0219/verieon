package com.mozammil.verieon.ui.listen

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mozammil.verieon.data.backend.VerieonBackend
import com.mozammil.verieon.data.local.PreferencesStore
import com.mozammil.verieon.domain.listen.ListenServerUrl
import com.mozammil.verieon.domain.listen.ListenTogetherLog
import com.mozammil.verieon.domain.listen.ListenTogetherSession
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Listen Together settings (Echo §9.8 #188–192, #196, 1 Dec 2026).
 *
 * Server URL override, join auto-approval (+ the host's pending
 * requests), host volume sync, smart resync, blocked users, and
 * the diagnostics log. The ViewModel only drives the session and
 * the preferences — the sync itself lives in
 * [ListenTogetherSession].
 *
 * Honesty rule: approval, blocking and volume sync need the room
 * server to speak protocol v2. Until a v2 `welcome` has been
 * seen, [serverExtrasSupported] is false and the screen disables
 * those toggles with the reason, instead of letting the user flip
 * a switch that does nothing. They switch on by themselves the
 * moment a v2 room is joined — no app update needed.
 */
@HiltViewModel
class ListenTogetherSettingsViewModel @Inject constructor(
    private val backend: VerieonBackend,
    private val session: ListenTogetherSession,
    private val preferencesStore: PreferencesStore,
    private val log: ListenTogetherLog,
    @ApplicationContext private val context: Context,
) : ViewModel() {

    val sessionState: StateFlow<ListenTogetherSession.State> = session.state
    val pendingApproval: StateFlow<Boolean> = session.pendingApproval
    val serverExtrasSupported: StateFlow<Boolean> = session.serverExtrasSupported
    val logEntries: StateFlow<List<ListenTogetherLog.Entry>> =
        log.entries.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val autoApprove: StateFlow<Boolean> = preferencesStore.listenAutoApprove
        .stateIn(viewModelScope, SharingStarted.Eagerly, true)
    val volumeSync: StateFlow<Boolean> = preferencesStore.listenHostVolumeSync
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)
    val smartResync: StateFlow<Boolean> = preferencesStore.listenSmartResync
        .stateIn(viewModelScope, SharingStarted.Eagerly, true)
    val blockedNames: StateFlow<Set<String>> = preferencesStore.listenBlockedNames
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())
    val savedServerUrl: StateFlow<String> = preferencesStore.listenServerUrl
        .stateIn(viewModelScope, SharingStarted.Eagerly, "")

    private val _serverUrlInput = MutableStateFlow<String?>(null)
    /** The editable URL text (null = not yet loaded from prefs). */
    val serverUrlInput: StateFlow<String?> = _serverUrlInput.asStateFlow()

    private val _serverUrlMessage = MutableStateFlow<String?>(null)
    val serverUrlMessage: StateFlow<String?> = _serverUrlMessage.asStateFlow()

    private val _testResult = MutableStateFlow<String?>(null)
    val testResult: StateFlow<String?> = _testResult.asStateFlow()

    private val _blockNameInput = MutableStateFlow("")
    val blockNameInput: StateFlow<String> = _blockNameInput.asStateFlow()

    init {
        viewModelScope.launch {
            _serverUrlInput.value = preferencesStore.listenServerUrl.first()
        }
    }

    fun setServerUrlInput(value: String) {
        _serverUrlInput.value = value
        _serverUrlMessage.value = null
        _testResult.value = null
    }

    /** Saves the URL. Blank = back to the Verieon backend. Invalid = refused with a reason. */
    fun saveServerUrl() {
        val input = (_serverUrlInput.value ?: "").trim()
        if (input.isEmpty()) {
            viewModelScope.launch {
                preferencesStore.setListenServerUrl("")
                _serverUrlMessage.value = "Using the Verieon backend again."
                log.add("server", "Server URL reset to the Verieon backend")
            }
            return
        }
        if (!ListenServerUrl.isValidOverride(input)) {
            _serverUrlMessage.value =
                "That is not a usable server URL — use http(s)://host, e.g. https://my-relay.example.com"
            return
        }
        viewModelScope.launch {
            preferencesStore.setListenServerUrl(input)
            _serverUrlMessage.value = "Saved. New rooms use this server."
            log.add("server", "Server URL set to $input")
        }
    }

    /** Pings the saved server's config endpoint — a real connectivity check, not a guess. */
    fun testConnection() {
        _testResult.value = "Checking…"
        viewModelScope.launch {
            runCatching { backend.getListenBaseVersion() }
                .onSuccess { version ->
                    _testResult.value = "Connected — server answered (config v$version)."
                    log.add("server", "Test connection OK (config v$version)")
                }
                .onFailure { e ->
                    _testResult.value = "Could not reach that server: ${e.message ?: "connection failed"}"
                    log.add("server", "Test connection failed: ${e.message}")
                }
        }
    }

    fun setAutoApprove(enabled: Boolean) {
        session.setAutoApprove(enabled)
    }

    fun setVolumeSync(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setListenHostVolumeSync(enabled) }
        log.add("volume", "Host volume sync ${if (enabled) "on" else "off"}")
    }

    fun setSmartResync(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setListenSmartResync(enabled) }
        log.add("sync", "Smart resync ${if (enabled) "on" else "off"}")
    }

    fun approveJoin(memberId: String) = session.approveJoin(memberId)
    fun declineJoin(memberId: String) = session.declineJoin(memberId)

    fun setBlockNameInput(value: String) {
        _blockNameInput.value = value
    }

    fun addBlockedName() {
        val name = _blockNameInput.value.trim()
        if (name.isEmpty()) return
        session.blockName(name)
        _blockNameInput.value = ""
    }

    fun unblockName(name: String) = session.unblockName(name)

    fun copyLog() {
        val text = log.asText()
        if (text.isBlank()) return
        val clipboard = context.getSystemService(ClipboardManager::class.java) ?: return
        clipboard.setPrimaryClip(ClipData.newPlainText("Verieon Listen Together log", text))
        log.add("log", "Log copied (${log.entries.value.size} entries)")
    }

    fun clearLog() = log.clear()
}
