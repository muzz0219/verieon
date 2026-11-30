package com.mozammil.verieon.domain.listen

import android.content.Context
import android.media.AudioManager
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
import dagger.hilt.android.qualifiers.ApplicationContext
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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Listen Together session (integrations, 30 Nov 2026; extras 1 Dec 2026).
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
 * Extras (Echo §9.8 #188–192, #196):
 * - Server URL override (the backend client reads it; this class
 *   just uses the backend — the default never changes).
 * - Join approval: a room may require the host to approve each
 *   join. A pending guest waits on [pendingApproval] — they get
 *   no sync, chat or queue until the host approves (protocol v2).
 *   The host approves/declines from the settings screen.
 * - Host volume sync: the host's device media volume is relayed
 *   to guests (protocol v2); a guest's own volume is saved on
 *   join and restored on leave, so a room can never mute you
 *   permanently (Echo §6.4).
 * - Smart resync: a guest parks a track change until its own
 *   player has buffered (instead of a fixed 1.5 s guess), and
 *   reports buffering/ready so the room can see who is loading.
 * - Blocked users: the host's persistent block list, enforced by
 *   the server (protocol v2).
 * - LT logs: every event below is written to [ListenTogetherLog].
 *
 * Capability gating (honest toggles, no fakes): the server
 * announces protocol v2 in `welcome`. Against a v1 server
 * ([serverExtrasSupported] false) approval, blocking and volume
 * sync cannot work — the settings screen disables those toggles
 * and says the room server needs its update, instead of
 * pretending. Smart resync's guest-side parking and the log work
 * against any server.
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
    @ApplicationContext private val context: Context,
    private val log: ListenTogetherLog,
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
            /** Join requests waiting on the host (host only, protocol v2). */
            val pendingRequests: List<PendingJoin> = emptyList(),
            /** Member ids currently buffering a track (protocol v2). */
            val bufferingMembers: Set<String> = emptySet(),
            /** True when the room's server speaks protocol v2. */
            val serverExtrasSupported: Boolean = false,
            /** Whether this room currently auto-approves joins. */
            val autoApprove: Boolean = true,
        ) : State

        data class Failed(val message: String) : State
    }

    data class ReactionEvent(
        val memberId: String,
        val name: String,
        val emoji: String,
        val atMs: Long,
    )

    data class PendingJoin(
        val memberId: String,
        val name: String,
        val requestedAtMs: Long,
    )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _state = MutableStateFlow<State>(State.Idle)
    val state: StateFlow<State> = _state.asStateFlow()

    /** True while this device waits for the host to approve its join. */
    private val _pendingApproval = MutableStateFlow(false)
    val pendingApproval: StateFlow<Boolean> = _pendingApproval.asStateFlow()

    /**
     * True once any room server has announced protocol v2. Starts
     * false (v1 assumed) so the settings screen gates the v2
     * toggles until a v2 welcome proves otherwise.
     */
    private val _serverExtrasSupported = MutableStateFlow(false)
    val serverExtrasSupported: StateFlow<Boolean> = _serverExtrasSupported.asStateFlow()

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

    // Extras preferences, snapshotted at connect (they are read
    // once per room, not on every message).
    private var autoApproveOn: Boolean = true
    private var volumeSyncOn: Boolean = false
    private var smartResyncOn: Boolean = true
    private var blockedNames: List<String> = emptyList()

    /** This device's media volume before joining (guests only) — restored on leave. */
    private var preJoinVolumeFraction: Float? = null

    /** Last host volume sent (host only) — resends only on change. */
    private var lastSentVolume: Float = -1f

    /** Guard while applying remote state — local echoes ignored. */
    @Volatile
    private var applyingRemoteUntilMs: Long = 0L

    private var pingJob: Job? = null
    private var positionJob: Job? = null
    private var hostForwardJob: Job? = null
    private var pendingSeekJob: Job? = null
    private var reconnectJob: Job? = null
    private var bufferingJob: Job? = null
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

    private fun audioManager(): AudioManager? =
        context.getSystemService(AudioManager::class.java)

    /** Current device media volume as 0..1 (null when unavailable). */
    private fun currentVolumeFraction(): Float? {
        val audio = audioManager() ?: return null
        val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).takeIf { it > 0 } ?: return null
        return ListenServerUrl.clampVolume01(
            audio.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / max,
        )
    }

    private fun applyVolumeFraction(fraction: Float) {
        val audio = audioManager() ?: return
        val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).takeIf { it > 0 } ?: return
        audio.setStreamVolume(
            AudioManager.STREAM_MUSIC,
            (ListenServerUrl.clampVolume01(fraction) * max).roundToInt().coerceIn(0, max),
            0,
        )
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
            autoApproveOn = preferencesStore.listenAutoApprove.first()
            volumeSyncOn = preferencesStore.listenHostVolumeSync.first()
            smartResyncOn = preferencesStore.listenSmartResync.first()
            blockedNames = preferencesStore.listenBlockedNames.first().toList()
            // Guests only: remember the volume we had, so leaving
            // a room restores it (a room can never mute you for good).
            preJoinVolumeFraction = currentVolumeFraction()
            log.add("room", "Connecting to room ${membership.roomCode} as ${membership.role}")
            openSocket()
        }
    }

    /**
     * Connects a join that is waiting for host approval (protocol
     * v2, HTTP 202). Same socket path as [connect]; the welcome
     * arrives with role "pending" and the session stays in
     * Connecting with [pendingApproval] true until the verdict.
     */
    fun connectPending(membership: RoomMembership) {
        log.add("room", "Join needs host approval — waiting for room ${membership.roomCode}")
        connect(membership)
    }

    /**
     * Opens the socket. Suspend: the socket URL honors the
     * server-URL override ([VerieonBackend.wsUrlFor] reads it).
     * Called only from the session's own coroutines.
     */
    private suspend fun openSocket() {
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
            restoreGuestVolume("left room")
            disconnect(leave = true)
        }
    }

    private fun restoreGuestVolume(reason: String) {
        val saved = preJoinVolumeFraction ?: return
        // Only guests had their volume driven by the host.
        if ((_state.value as? State.InRoom)?.role == "member" || _pendingApproval.value) {
            applyVolumeFraction(saved)
            log.add("volume", "Restored your volume after $reason")
        }
        preJoinVolumeFraction = null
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
        bufferingJob?.cancel()
        socket?.close()
        socket = null
        _pendingApproval.value = false
        if (leave) membership = null
        _state.value = State.Idle
    }

    private fun onSocketClosed() {
        if (reconnectEnabled &&
            (_state.value is State.InRoom || _state.value is State.Connecting)
        ) {
            log.add("room", "Socket closed — reconnecting")
            scheduleReconnect()
        }
    }

    private fun onSocketFailed(error: Throwable) {
        if (reconnectEnabled &&
            (_state.value is State.InRoom || _state.value is State.Connecting)
        ) {
            log.add("room", "Socket failed (${error.message}) — reconnecting")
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

        // A pending guest hears nothing but their own verdict.
        if (_pendingApproval.value && message !is ListenServerMessage.Welcome &&
            message !is ListenServerMessage.Pong &&
            message !is ListenServerMessage.ServerError &&
            message !is ListenServerMessage.Declined &&
            message !is ListenServerMessage.Blocked
        ) return

        when (message) {
            is ListenServerMessage.Welcome -> {
                reconnectAttempts = 0
                syncToleranceMs = message.syncToleranceMs
                val extras = message.protocolVersion >= 2
                _serverExtrasSupported.value = extras
                log.add(
                    "room",
                    "Welcome to room ${message.room.code} as ${message.role}" +
                        if (extras) " (server v2: approval, blocking, volume sync available)"
                        else " (server v1: approval, blocking, volume sync need a server update)",
                )
                if (message.role == "pending") {
                    // Still waiting — stay in Connecting, say so.
                    _pendingApproval.value = true
                    return
                }
                val wasPending = _pendingApproval.value
                _pendingApproval.value = false
                if (wasPending) log.add("room", "Host approved you — joined room ${message.room.code}")
                val serverAutoApprove = message.roomSettings?.autoApprove
                    ?: message.room.autoApprove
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
                    pendingRequests = emptyList(),
                    bufferingMembers = emptySet(),
                    serverExtrasSupported = extras,
                    autoApprove = serverAutoApprove,
                )
                // Host-only: push the stored block list into rooms
                // that were created before blocking existed (or on
                // another device) so the list is actually enforced.
                if (message.role == "host") {
                    val serverBlocked = message.roomSettings?.blockedNames.orEmpty()
                    for (name in blockedNames) {
                        if (serverBlocked.none { it.equals(name, ignoreCase = true) }) {
                            socket?.sendBlock(name)
                        }
                    }
                    if (blockedNames.isNotEmpty()) {
                        log.add("room", "Synced ${blockedNames.size} blocked name(s) into the room")
                    }
                }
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
            // ---- Protocol v2 (LT extras) ----
            is ListenServerMessage.JoinRequest -> {
                if (!isHost) return
                val current = _state.value as? State.InRoom ?: return
                val request = PendingJoin(message.memberId, message.name, message.requestedAt)
                if (current.pendingRequests.any { it.memberId == request.memberId }) return
                _state.value = current.copy(
                    pendingRequests = current.pendingRequests + request,
                )
                log.add("approval", "Join request from ${message.name} — waiting for your decision")
            }
            is ListenServerMessage.JoinRequestCancelled -> {
                val current = _state.value as? State.InRoom ?: return
                _state.value = current.copy(
                    pendingRequests = current.pendingRequests.filterNot { it.memberId == message.memberId },
                )
                log.add("approval", "Join request ${message.memberId} withdrawn")
            }
            is ListenServerMessage.Declined -> {
                // Restore first: it checks the pending flag.
                restoreGuestVolume("the host declined your request")
                _pendingApproval.value = false
                log.add("approval", "Host declined your request to join")
                _state.value = State.Failed(message.message.ifBlank { "The host declined your request to join." })
            }
            is ListenServerMessage.Blocked -> {
                // Restore first: it checks the pending flag.
                restoreGuestVolume("you were blocked from the room")
                _pendingApproval.value = false
                log.add("block", "Host blocked you from this room")
                _state.value = State.Failed(message.message.ifBlank { "The host blocked you from this room." })
            }
            is ListenServerMessage.RoomSettings -> {
                val current = _state.value as? State.InRoom ?: return
                _state.value = current.copy(autoApprove = message.autoApprove)
                log.add(
                    "approval",
                    "Room now ${if (message.autoApprove) "auto-approves joins" else "requires host approval"}",
                )
            }
            is ListenServerMessage.BlockedUpdated -> {
                log.add("block", "Block list updated (${message.blockedNames.size} name(s))")
            }
            is ListenServerMessage.Volume -> {
                // Guests only, and only when their own volume-sync
                // setting is on — the host's volume never forces
                // itself on a guest who did not ask for it.
                if (isHost || !volumeSyncOn) return
                applyVolumeFraction(message.volume)
                log.add("volume", "Host volume ${((message.volume * 100).roundToInt())}% applied")
            }
            is ListenServerMessage.Buffering -> {
                val current = _state.value as? State.InRoom ?: return
                val updated = if (message.buffering) {
                    current.bufferingMembers + message.memberId
                } else {
                    current.bufferingMembers - message.memberId
                }
                if (updated != current.bufferingMembers) {
                    _state.value = current.copy(bufferingMembers = updated)
                    log.add(
                        "sync",
                        "${message.name} is ${if (message.buffering) "buffering…" else "ready"}",
                    )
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
     *
     * Smart resync (on): the pending seek waits until the player
     * reports buffering done (max 8 s) instead of a fixed 1.5 s
     * guess — a slow network no longer lands the guest mid-song
     * or seconds behind. Off: the old fixed 1.5 s delay.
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
            markApplyingRemote(9000L)
            playerManager.playTrack(track.toTrack())
            if (state.status == "playing") {
                pendingSeekJob?.cancel()
                pendingSeekJob = scope.launch {
                    if (smartResyncOn) {
                        withTimeoutOrNull(8_000L) {
                            playerManager.isBuffering.first { !it }
                        }
                        if (playerManager.currentTrack.value?.videoId == track.videoId) {
                            markApplyingRemote()
                            playerManager.seekTo(target)
                            log.add("sync", "Smart resync: track buffered, sought to room position")
                        }
                    } else {
                        delay(1500)
                        if (playerManager.currentTrack.value?.videoId == track.videoId) {
                            markApplyingRemote()
                            playerManager.seekTo(target)
                        }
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
        bufferingJob?.cancel()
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
                // Host volume sync: the host's device volume is
                // polled here (no volume-change callback exists for
                // apps) and relayed only when it actually moved.
                if (isHost && volumeSyncOn) {
                    val volume = currentVolumeFraction()
                    if (volume != null && abs(volume - lastSentVolume) > 0.02f) {
                        lastSentVolume = volume
                        if (socket.sendVolume(volume)) {
                            log.add("volume", "Shared host volume ${(volume * 100).roundToInt()}%")
                        }
                    }
                }
            }
        }
        // Buffering presence: every member reports buffering/ready
        // transitions so the host and the room can see who is
        // still loading (protocol v2 relay; harmless on v1).
        bufferingJob = scope.launch {
            playerManager.isBuffering
                .distinctUntilChanged()
                .collect { buffering ->
                    if (_state.value is State.InRoom) {
                        socket?.sendBuffering(buffering)
                    }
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
                        if (abs(jump) > 3000L && now - lastSendMs >= 1000L) {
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

    // ---- extras actions (settings screen calls these) ----

    /** Host approves a waiting join request. */
    fun approveJoin(memberId: String) {
        if (!isHost) return
        if (socket?.sendApprove(memberId) == true) {
            val current = _state.value as? State.InRoom ?: return
            _state.value = current.copy(
                pendingRequests = current.pendingRequests.filterNot { it.memberId == memberId },
            )
            log.add("approval", "Approved join request $memberId")
        }
    }

    /** Host declines a waiting join request. */
    fun declineJoin(memberId: String) {
        if (!isHost) return
        if (socket?.sendDecline(memberId) == true) {
            val current = _state.value as? State.InRoom ?: return
            _state.value = current.copy(
                pendingRequests = current.pendingRequests.filterNot { it.memberId == memberId },
            )
            log.add("approval", "Declined join request $memberId")
        }
    }

    /**
     * Host flips auto-approve live: stored on the device, sent to
     * the room (protocol v2), and applied optimistically.
     */
    fun setAutoApprove(enabled: Boolean) {
        autoApproveOn = enabled
        scope.launch { preferencesStore.setListenAutoApprove(enabled) }
        val current = _state.value as? State.InRoom ?: return
        if (!isHost) return
        if (socket?.sendRoomSettings(enabled) == true) {
            _state.value = current.copy(autoApprove = enabled)
            log.add(
                "approval",
                "Auto-approve ${if (enabled) "on — joins are instant again" else "off — joins wait for you"}",
            )
        }
    }

    /**
     * Host blocks a name: stored on the device (applies to every
     * room they host from now on) and sent to this room at once
     * (protocol v2 — the server disconnects them if present).
     */
    fun blockName(name: String) {
        val clean = name.trim().take(40)
        if (clean.isEmpty()) return
        blockedNames = (listOf(clean) + blockedNames.filterNot { it.equals(clean, ignoreCase = true) }).take(100)
        scope.launch { preferencesStore.addListenBlockedName(clean) }
        if (isHost) socket?.sendBlock(clean)
        log.add("block", "Blocked $clean")
    }

    /** Host unblocks a name (device list + this room, protocol v2). */
    fun unblockName(name: String) {
        blockedNames = blockedNames.filterNot { it.equals(name, ignoreCase = true) }
        scope.launch { preferencesStore.removeListenBlockedName(name) }
        if (isHost) socket?.sendUnblock(name)
        log.add("block", "Unblocked $name")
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
