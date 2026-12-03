package com.mozammil.verieon.ui.listen

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mozammil.verieon.data.backend.BackendException
import com.mozammil.verieon.data.backend.ChartEntry
import com.mozammil.verieon.data.backend.RoomMembership
import com.mozammil.verieon.data.backend.VerieonBackend
import com.mozammil.verieon.data.local.PreferencesStore
import com.mozammil.verieon.domain.analytics.AnalyticsTracker
import com.mozammil.verieon.domain.listen.ListenTogetherSession
import com.mozammil.verieon.domain.listen.ListenTogetherSession.Companion.toBackendTrack
import com.mozammil.verieon.domain.player.PlayerManager
import com.mozammil.verieon.model.Track
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Listen Together UI state (integrations, 30 Nov 2026).
 *
 * Lobby (create / join / global charts) + room (members, shared
 * queue, chat, reactions). The heavy lifting — socket, sync,
 * clock offset, host forwarding — lives in
 * [ListenTogetherSession]; this ViewModel only drives it and
 * renders state. Deep links land here with a room code prefilled
 * (`listen/{code}`); a stored token for that code offers a
 * one-tap rejoin as the same member.
 */
@HiltViewModel
class ListenTogetherViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val backend: VerieonBackend,
    private val session: ListenTogetherSession,
    private val playerManager: PlayerManager,
    private val preferencesStore: PreferencesStore,
    private val analytics: AnalyticsTracker,
    @ApplicationContext private val context: Context,
) : ViewModel() {

    val sessionState: StateFlow<ListenTogetherSession.State> = session.state

    private val _name = MutableStateFlow("")
    val name: StateFlow<String> = _name.asStateFlow()

    private val _codeInput = MutableStateFlow(
        savedStateHandle.get<String>("code").orEmpty(),
    )
    val codeInput: StateFlow<String> = _codeInput.asStateFlow()

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    private val _charts = MutableStateFlow<List<ChartEntry>>(emptyList())
    val charts: StateFlow<List<ChartEntry>> = _charts.asStateFlow()

    private val _chartsLoading = MutableStateFlow(false)
    val chartsLoading: StateFlow<Boolean> = _chartsLoading.asStateFlow()

    private val _hasStoredToken = MutableStateFlow(false)
    val hasStoredToken: StateFlow<Boolean> = _hasStoredToken.asStateFlow()

    private val _copied = MutableStateFlow(false)
    val copied: StateFlow<Boolean> = _copied.asStateFlow()

    /** True when the backend has the feature switched on. */
    val listenEnabled: Boolean
        get() = backend.lastConfig?.settings?.listenTogetherEnabled ?: true

    init {
        viewModelScope.launch {
            val storedName = preferencesStore.userName.first()
            if (storedName.isNotBlank()) _name.value = storedName
            refreshCharts()
            val code = _codeInput.value
            if (code.isNotBlank()) {
                _hasStoredToken.value =
                    preferencesStore.roomToken(code.uppercase()).first() != null
            }
        }
    }

    fun setName(value: String) {
        _name.value = value
    }

    fun setCodeInput(value: String) {
        _codeInput.value = value.uppercase().filter { it.isLetterOrDigit() }.take(6)
        _error.value = null
        viewModelScope.launch {
            _hasStoredToken.value = if (_codeInput.value.isBlank()) false
            else preferencesStore.roomToken(_codeInput.value).first() != null
        }
    }

    private fun displayName(): String =
        _name.value.trim().ifBlank { "Guest" }

    private fun friendlyError(e: Throwable): String = when (e) {
        is BackendException -> when (e.code) {
            "room_not_found" -> "No room with that code — check the code and try again."
            "blocked" -> "The host has blocked this name from the room."
            "bad_request" -> e.message ?: "That request was rejected by the server."
            else -> e.message ?: "Couldn't reach the server."
        }
        else -> e.message ?: "Couldn't reach the server. Check your connection."
    }

    fun createRoom() {
        if (_busy.value) return
        _busy.value = true
        _error.value = null
        viewModelScope.launch {
            runCatching {
                val current = playerManager.currentTrack.value
                // The host's approval + block preferences travel
                // with the room (protocol v2); a v1 server ignores them.
                val membership = backend.createRoom(
                    hostName = displayName(),
                    track = current?.toBackendTrack(),
                    autoApprove = preferencesStore.listenAutoApprove.first(),
                    blockedNames = preferencesStore.listenBlockedNames.first().toList(),
                )
                analytics.trackRoomCreated()
                session.connect(membership)
            }.onFailure {
                _error.value = friendlyError(it)
            }
            _busy.value = false
        }
    }

    fun joinRoom() {
        val code = _codeInput.value.trim()
        if (code.length != 6) {
            _error.value = "A room code is 6 letters and numbers."
            return
        }
        if (_busy.value) return
        _busy.value = true
        _error.value = null
        viewModelScope.launch {
            runCatching {
                when (val result = backend.joinRoom(code, displayName())) {
                    is com.mozammil.verieon.data.backend.JoinResult.Admitted -> {
                        analytics.trackRoomJoined()
                        session.connect(result.membership)
                    }
                    is com.mozammil.verieon.data.backend.JoinResult.Pending -> {
                        // The room needs host approval: connect the
                        // socket and wait — the lobby shows
                        // "Joining room…" until the verdict lands.
                        analytics.trackRoomJoined()
                        session.connectPending(result.membership)
                    }
                }
            }.onFailure {
                _error.value = friendlyError(it)
            }
            _busy.value = false
        }
    }

    /** Rejoin with the stored token — same member, same role. */
    fun rejoinRoom() {
        val code = _codeInput.value.trim()
        if (code.length != 6 || _busy.value) return
        _busy.value = true
        _error.value = null
        viewModelScope.launch {
            val token = preferencesStore.roomToken(code).first()
            if (token.isNullOrBlank()) {
                _error.value = "No saved session for that room — join with your name instead."
                _hasStoredToken.value = false
                _busy.value = false
                return@launch
            }
            session.connect(
                RoomMembership(
                    roomCode = code,
                    memberId = "",
                    token = token,
                    role = "member",
                    wsUrl = "/v1/rooms/$code/ws?token=$token",
                ),
            )
            _busy.value = false
        }
    }

    fun leaveRoom() {
        session.leave()
    }

    fun copyShareLink() {
        val code = session.roomCode ?: return
        val clipboard = context.getSystemService(ClipboardManager::class.java) ?: return
        clipboard.setPrimaryClip(
            ClipData.newPlainText("Verieon room", "verieon://listen-together/$code"),
        )
        _copied.value = true
        viewModelScope.launch {
            kotlinx.coroutines.delay(2000)
            _copied.value = false
        }
    }

    fun refreshCharts() {
        if (_chartsLoading.value) return
        _chartsLoading.value = true
        viewModelScope.launch {
            runCatching { backend.getCharts() }
                .onSuccess { _charts.value = it.week }
                .onFailure { /* charts are a bonus — a failed load leaves the list empty */ }
            _chartsLoading.value = false
        }
    }

    fun playChartSong(entry: ChartEntry) {
        val track = Track(
            videoId = entry.videoId,
            title = entry.title,
            artist = "",
            album = null,
            durationSeconds = null,
            thumbnailUrl = null,
        )
        playerManager.playTrack(track)
    }

    fun togglePlayback() {
        // Host only: the session forwards this as a control message
        // to the room; guests see the button disabled instead.
        if (!session.isHost) return
        playerManager.togglePlayPause()
    }

    fun addCurrentTrackToQueue() {
        val track = playerManager.currentTrack.value ?: return
        session.sendQueueAdd(track)
    }

    fun playQueueItem(itemId: String) = session.sendQueuePlay(itemId)
    fun removeQueueItem(itemId: String) = session.sendQueueRemove(itemId)
    fun clearQueue() = session.sendQueueClear()
    fun sendChat(text: String) = session.sendChat(text)
    fun sendReaction(emoji: String) = session.sendReaction(emoji)

    fun clearError() {
        _error.value = null
    }

    override fun onCleared() {
        // Leaving the screen drops the socket, not the room: the
        // token stays, so coming back rejoins as the same member.
        session.disconnect()
        super.onCleared()
    }
}
