package com.mozammil.verieon.domain.listen

import com.mozammil.verieon.data.backend.BackendTrack
import com.mozammil.verieon.data.backend.ListenServerMessage
import com.mozammil.verieon.data.backend.ListenSocket
import com.mozammil.verieon.data.backend.RoomChatMessage
import com.mozammil.verieon.data.backend.RoomMember
import com.mozammil.verieon.data.backend.RoomMembership
import com.mozammil.verieon.data.backend.RoomQueueItem
import com.mozammil.verieon.data.backend.RoomSnapshot
import com.mozammil.verieon.data.backend.RoomState
import com.mozammil.verieon.data.backend.VerieonBackend
import com.mozammil.verieon.data.local.PreferencesStore
import com.mozammil.verieon.domain.player.PlayerManager
import com.mozammil.verieon.model.Track
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Listen Together session (integrations, 30 Nov 2026).
 *
 * Owns one room: the WebSocket, the canonical room state, the
 * clock-offset estimate, and the bridge to the local player.
 * The model is the backend contract (API.md §2) + Echo's REA
 * behaviour (§6.3 of the Echo study): no audio through the relay
 * — every phone streams its own copy; the host's player events
 * become control messages (1 s debounce, a short "am syncing"
 * guard so echoed state never loops back); guests apply incoming
 * sync by seeking only outside the 2.5 s tolerance; drift inside
 * the window is ignored on purpose.
 *
 * The player itself is never modified — this class only calls
 * [PlayerManager]'s public API (`playTrack`, `pause`,
 * `togglePlayPause`, `seekTo`) and observes its public flows.
 * Host-only control is the server's rule (non-hosts get
 * `error/forbidden`); a guest's stray local change is pulled
 * back by the next sync/resync, it is not locked out of the UI.
 */
@Singleton
class ListenTogetherSession @Inject constructor(
    private val okHttp: OkHttpClient,
    private val backend: VerieonBackend,
    private val playerManager: PlayerManager,
    private val preferencesStore: PreferencesStore,
) {
    sealed interface State {
        data object Idle : State
        data class Connecting(val code: String) : State
        data class InRoom(
            val code: String,
            val memberId: String,
            val role: String,
            val members: List<RoomMember>,
            val queue: List<RoomQueueItem>,
            val chat: List<RoomChatMessage>,
            val reactions: List<ReactionEvent>,
            val track: BackendTrack?,
            val status: String,
            val stateVersion: Long,
            val connected: Boolean,
        ) : State

        data class Failed(val message: String) : State
    }

    data class ReactionEvent(
        val memberId: String,
        val name: String,
        val emoji: String,
        val atMs: Long,
    )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _state = MutableStateFlow<State>(State.Idle)
    val state: StateFlow<State> = _state.asStateFlow()

    val isHost: Boolean
        get() = (_state.value as? State.InRoom)?.role == "host"

    val roomCode: String?
        get() = when (val s = _state.value) {
            is State.InRoom -> s.code
            is State.Connecting -> s.code
            else -> null
        }

    private var socket: ListenSocket? = null
    private var membership: RoomMembership? = null
    private var syncToleranceMs: Long = 2500L
    private var offsetSamples: List<Long> = emptyList()
    private var clockOffsetMs: Long = 0L

    /** Guard while applying remote state — local echoes ignored. */
    @Volatile
    private var applyingRemoteUntilMs: Long = 0L

    private var pingJob: Job? = null
    private var positionJob: Job? = null
    private var hostForwardJob: Job? = null
    private var pendingSeekJob: Job? = null
    private var reconnectJob: Job? = null
    private var reconnectAttempts: Int = 0

    /** False once the user (or the screen) deliberately drops the
     * session — a manual drop never auto-reconnects. */
    @Volatile
    private var reconnectEnabled: Boolean = false

    /**
     * Bumped on every connect/disconnect: callbacks from a stale
     * socket (closed by a newer connect) are ignored, so two
     * sockets can never both drive the room.
     */
    @Volatile
    private var generation: Int = 0

    private fun isApplyingRemote(): Boolean =
        System.currentTimeMillis() < applyingRemoteUntilMs

    private fun markApplyingRemote(durationMs: Long = 1000L) {
        applyingRemoteUntilMs = System.currentTimeMillis() + durationMs
    }

    // ---- lifecycle ----

    /**
     * Opens the socket for a membership from create/join. Stores
     * the rejoin token on the device (same token = same member on
     * reconnect — the server replaces the old socket).
     */
    fun connect(membership: RoomMembership) {
        if (_state.value is State.InRoom &&
            (membership.roomCode == roomCode)
        ) return
        disconnect(leave = false)
        this.membership = membership
        generation++
        reconnectEnabled = true
        reconnectAttempts = 0
        _state.value = State.Connecting(membership.roomCode)
        scope.launch {
            runCatching {
                preferencesStore.setRoomToken(membership.roomCode, membership.token)
            }
            openSocket()
        }
    }

    private fun openSocket() {
        val membership = membership ?: return
        val generationAtOpen = generation
        val socket = ListenSocket(
            okHttp,
            backend.wsUrlFor(membership.wsUrl),
            object : com.mozammil.verieon.data.backend.ListenSocketListener {
                override fun onMessage(message: ListenServerMessage) {
                    if (generationAtOpen != generation) return
                    onServerMessage(message)
                }

                override fun onClosed(code: Int, reason: String) {
                    if (generationAtOpen != generation) return
                    onSocketClosed()
                }

                override fun onFailure(error: Throwable) {
                    if (generationAtOpen != generation) return
                    onSocketFailed(error)
                }
            },
        )
        this.socket = socket
        socket.connect()
    }

    /** Leaves the room for good: tells the server, clears the token. */
    fun leave() {
        scope.launch {
            runCatching { socket?.sendLeave() }
            membership?.let { runCatching { preferencesStore.clearRoomToken(it.roomCode) } }
            disconnect(leave = true)
        }
    }

    /**
     * Drops the socket without leaving (network drop / screen
     * teardown). The token stays, so a later connect rejoins as
     * the same member — but a manual drop never auto-reconnects.
     */
    fun disconnect(leave: Boolean = false) {
        generation++
        reconnectEnabled = false
        pingJob?.cancel()
        positionJob?.cancel()
        hostForwardJob?.cancel()
        pendingSeekJob?.cancel()
        reconnectJob?.cancel()
        socket?.close()
        socket = null
        if (leave) membership = null
        _state.value = State.Idle
    }

    private fun onSocketClosed() {
        if (reconnectEnabled &&
            (_state.value is State.InRoom || _state.value is State.Connecting)
        ) {
            scheduleReconnect()
        }
    }

    private fun onSocketFailed(error: Throwable) {
        if (reconnectEnabled &&
            (_state.value is State.InRoom || _state.value is State.Connecting)
        ) {
            scheduleReconnect()
        }
    }

    private fun scheduleReconnect() {
        if (!reconnectEnabled) return
        if (reconnectJob?.isActive == true) return
        reconnectAttempts++
        // Back off: 1 s, 2 s, 4 s… capped at 30 s.
        val delayMs = minOf(30_000L, 1_000L shl minOf(reconnectAttempts - 1, 5))
        reconnectJob = scope.launch {
            val generationAtSchedule = generation
            delay(delayMs)
            if (!reconnectEnabled) return@launch
            if (generationAtSchedule != generation) return@launch
            val membership = membership ?: return@launch
            if (_state.value is State.Idle) return@launch
            openSocket()
        }
    }

    // ---- incoming messages ----

    private fun onServerMessage(message: ListenServerMessage) {
        // Clock-offset sample from every server timestamp.
        val sample = message.serverTime - System.currentTimeMillis()
        offsetSamples = ListenSync.smoothOffset(offsetSamples, sample)
        clockOffsetMs = ListenSync.medianOffset(offsetSamples)

        when (message) {
            is ListenServerMessage.Welcome -> {
                reconnectAttempts = 0
                syncToleranceMs = message.syncToleranceMs
                applySnapshot(message.room)
                _state.value = State.InRoom(
                    code = message.room.code,
                    memberId = message.memberId,
                    role = message.role,
                    members = message.room.members,
                    queue = message.room.queue,
                    chat = message.room.recentChat,
                    reactions = emptyList(),
                    track = message.room.state.track,
                    status = message.room.state.status,
                    stateVersion = message.room.state.stateVersion,
                    connected = true,
                )
                startLoops()
            }
            is ListenServerMessage.Sync -> {
                updateState(message.state)
                applySync(message.state)
            }
            is ListenServerMessage.Resync -> {
                updateState(message.state)
                // Drift beyond tolerance: hard-seek, exactly.
                applySync(message.state, forceSeek = true)
            }
            is ListenServerMessage.MemberJoined -> updateMembers { list ->
                (list.filterNot { it.id == message.member.id } + message.member)
            }
            is ListenServerMessage.MemberLeft -> updateMembers { list ->
                list.map {
                    if (it.id == message.memberId) it.copy(connected = false) else it
                }
            }
            is ListenServerMessage.Members -> updateMembers { message.members }
            is ListenServerMessage.QueueChanged -> updateQueue(message.queue)
            is ListenServerMessage.Chat -> updateChat(message.message)
            is ListenServerMessage.Reaction -> updateReactions(message)
            is ListenServerMessage.Pong -> Unit
            is ListenServerMessage.ServerError -> {
                // Forbidden (guest tried a host action) and friends
                // surface as a failed state only when we are not in
                // a room; inside a room they are just ignored.
                if (_state.value !is State.InRoom) {
                    _state.value = State.Failed(message.message)
                }
            }
            is ListenServerMessage.Unknown -> Unit
        }
    }

    private fun applySnapshot(snapshot: RoomSnapshot) {
        // Joining mid-song: adopt the room's track/state at once.
        applySync(snapshot.state, forceSeek = true)
    }

    private fun updateState(state: RoomState) {
        val current = _state.value as? State.InRoom ?: return
        _state.value = current.copy(
            track = state.track,
            status = state.status,
            stateVersion = state.stateVersion,
        )
    }

    private fun updateMembers(transform: (List<RoomMember>) -> List<RoomMember>) {
        val current = _state.value as? State.InRoom ?: return
        _state.value = current.copy(members = transform(current.members))
    }

    private fun updateQueue(queue: List<RoomQueueItem>) {
        val current = _state.value as? State.InRoom ?: return
        _state.value = current.copy(queue = queue)
    }

    private fun updateChat(message: RoomChatMessage) {
        val current = _state.value as? State.InRoom ?: return
        _state.value = current.copy(chat = (current.chat + message).takeLast(50))
    }

    private fun updateReactions(message: ListenServerMessage.Reaction) {
        val current = _state.value as? State.InRoom ?: return
        val event = ReactionEvent(
            memberId = message.memberId,
            name = message.name,
            emoji = message.emoji,
            atMs = System.currentTimeMillis(),
        )
        _state.value = current.copy(
            reactions = (current.reactions + event).takeLast(10),
        )
    }

    // ---- applying remote state to the local player ----

    /**
     * Applies one canonical state. Same track: seek only outside
     * tolerance, then match play/pause. New track: load it, then
     * seek once it is playing (pending seek — the stream needs a
     * moment before a seek lands).
     */
    private fun applySync(state: RoomState, forceSeek: Boolean = false) {
        val track = state.track ?: return
        val target = ListenSync.targetPositionMs(
            state,
            System.currentTimeMillis(),
            clockOffsetMs,
        )
        val current = playerManager.currentTrack.value
        if (current?.videoId != track.videoId) {
            markApplyingRemote(2000L)
            playerManager.playTrack(track.toTrack())
            if (state.status == "playing") {
                pendingSeekJob?.cancel()
                pendingSeekJob = scope.launch {
                    delay(1500)
                    if (playerManager.currentTrack.value?.videoId == track.videoId) {
                        markApplyingRemote()
                        playerManager.seekTo(target)
                    }
                }
            }
            return
        }
        val drift = ListenSync.driftMs(playerManager.positionMs.value, target)
        val needsSeek = forceSeek || ListenSync.needsResync(drift, syncToleranceMs)
        val playing = playerManager.isPlaying.value
        if (state.status == "playing") {
            if (needsSeek) {
                markApplyingRemote()
                playerManager.seekTo(target)
            }
            if (!playing) {
                markApplyingRemote()
                playerManager.togglePlayPause()
            }
        } else {
            if (needsSeek) {
                markApplyingRemote()
                playerManager.seekTo(target)
            }
            if (playing) {
                markApplyingRemote()
                playerManager.pause()
            }
        }
    }

    // ---- loops: ping, position reports, host forwarding ----

    private fun startLoops() {
        pingJob?.cancel()
        positionJob?.cancel()
        hostForwardJob?.cancel()
        pingJob = scope.launch {
            while (true) {
                delay(15_000)
                val s = socket ?: break
                if (!s.sendPing()) break
            }
        }
        positionJob = scope.launch {
            while (true) {
                delay(5_000)
                val socket = socket ?: break
                if (!socket.sendPositionReport(playerManager.positionMs.value)) break
            }
        }
        if (isHost) startHostForwarding()
    }

    /**
     * Host only: forwards local player events as control messages.
     * 1 s debounce between sends; the "am syncing" guard skips
     * changes that came from the room itself. A position jump over
     * 3 s that is not from a sync is a seek.
     */
    private fun startHostForwarding() {
        hostForwardJob = scope.launch {
            var lastSentTrackId: String? = playerManager.currentTrack.value?.videoId
            var lastSentPlaying: Boolean = playerManager.isPlaying.value
            var lastSentPositionMs: Long = playerManager.positionMs.value
            var lastSendMs: Long = 0L
            combine(
                playerManager.currentTrack.map { it?.videoId }.distinctUntilChanged(),
                playerManager.isPlaying,
                playerManager.positionMs,
            ) { trackId, playing, position -> Triple(trackId, playing, position) }
                .collect { (trackId, playing, position) ->
                    if (isApplyingRemote()) {
                        lastSentTrackId = trackId
                        lastSentPlaying = playing
                        lastSentPositionMs = position
                        return@collect
                    }
                    val now = System.currentTimeMillis()
                    val socket = socket ?: return@collect
                    if (trackId != lastSentTrackId) {
                        val track = playerManager.currentTrack.value
                        if (track != null) {
                            socket.sendControl(
                                action = "set_track",
                                track = track.toBackendTrack(),
                                autoplay = playing,
                            )
                            lastSentTrackId = trackId
                            lastSendMs = now
                        }
                    } else if (playing != lastSentPlaying) {
                        if (now - lastSendMs < 1000L) return@collect
                        socket.sendControl(action = if (playing) "play" else "pause")
                        lastSentPlaying = playing
                        lastSendMs = now
                    } else {
                        val jump = position - lastSentPositionMs
                        if (kotlin.math.abs(jump) > 3000L && now - lastSendMs >= 1000L) {
                            socket.sendControl(action = "seek", positionMs = position)
                            lastSendMs = now
                        }
                    }
                    lastSentPositionMs = position
                }
        }
    }

    // ---- outgoing actions (UI calls these) ----

    fun sendQueueAdd(track: Track) {
        socket?.sendQueueAdd(track.toBackendTrack())
    }

    fun sendQueueRemove(itemId: String) {
        socket?.sendQueueRemove(itemId)
    }

    fun sendQueueClear() {
        socket?.sendQueueClear()
    }

    fun sendQueuePlay(itemId: String) {
        socket?.sendQueuePlay(itemId)
    }

    fun sendChat(text: String) {
        if (text.isBlank()) return
        socket?.sendChat(text.trim().take(500))
    }

    fun sendReaction(emoji: String) {
        socket?.sendReaction(emoji)
    }

    fun requestSync() {
        socket?.sendSyncRequest()
    }

    // ---- mapping ----

    companion object {
        fun BackendTrack.toTrack(): Track = Track(
            videoId = videoId,
            title = title,
            artist = artist,
            album = null,
            durationSeconds = durationMs.takeIf { it > 0 }?.div(1000),
            thumbnailUrl = thumbnailUrl,
            viewCount = null,
        )

        fun Track.toBackendTrack(): BackendTrack = BackendTrack(
            videoId = videoId,
            title = title,
            artist = artist,
            thumbnailUrl = thumbnailUrl,
            durationMs = (durationSeconds ?: 0L) * 1000L,
        )
    }
}
