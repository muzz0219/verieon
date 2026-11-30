package com.mozammil.verieon.data.backend

import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject

/**
 * Listen Together WebSocket (integrations, 30 Nov 2026).
 *
 * One thin wrapper over OkHttp's WebSocket: connects with the
 * member token, parses each server text frame into a typed
 * [ListenServerMessage], and sends client messages as JSON.
 * Reconnect is the session's job (same token = same member, the
 * server replaces the old socket). No audio ever flows here —
 * only small control/state frames; every phone streams its own
 * copy of the song.
 */
sealed interface ListenServerMessage {
    val serverTime: Long

    data class Welcome(
        val memberId: String,
        val role: String,
        val room: RoomSnapshot,
        val syncToleranceMs: Long,
        override val serverTime: Long,
    ) : ListenServerMessage

    data class Sync(
        val state: RoomState,
        override val serverTime: Long,
    ) : ListenServerMessage

    data class Resync(
        val reason: String,
        val driftMs: Long,
        val state: RoomState,
        override val serverTime: Long,
    ) : ListenServerMessage

    data class MemberJoined(
        val member: RoomMember,
        override val serverTime: Long,
    ) : ListenServerMessage

    data class MemberLeft(
        val memberId: String,
        override val serverTime: Long,
    ) : ListenServerMessage

    data class Members(
        val members: List<RoomMember>,
        override val serverTime: Long,
    ) : ListenServerMessage

    data class QueueChanged(
        val queue: List<RoomQueueItem>,
        override val serverTime: Long,
    ) : ListenServerMessage

    data class Chat(
        val message: RoomChatMessage,
        override val serverTime: Long,
    ) : ListenServerMessage

    data class Reaction(
        val memberId: String,
        val name: String,
        val emoji: String,
        override val serverTime: Long,
    ) : ListenServerMessage

    data class Pong(
        override val serverTime: Long,
    ) : ListenServerMessage

    data class ServerError(
        val code: String,
        val message: String,
        override val serverTime: Long,
    ) : ListenServerMessage

    /** A frame we do not know — ignored, socket stays open. */
    data class Unknown(
        val type: String,
        override val serverTime: Long,
    ) : ListenServerMessage
}

interface ListenSocketListener {
    fun onMessage(message: ListenServerMessage)
    fun onClosed(code: Int, reason: String)
    fun onFailure(error: Throwable)
}

class ListenSocket(
    private val okHttp: OkHttpClient,
    private val url: String,
    private val listener: ListenSocketListener,
) {
    @Volatile
    private var socket: WebSocket? = null

    @Volatile
    var isOpen: Boolean = false
        private set

    fun connect() {
        val request = Request.Builder().url(url).build()
        socket = okHttp.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                isOpen = true
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                runCatching { parseMessage(text) }.onSuccess {
                    listener.onMessage(it)
                }
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                isOpen = false
                webSocket.close(code, reason)
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                isOpen = false
                listener.onClosed(code, reason)
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                isOpen = false
                listener.onFailure(t)
            }
        })
    }

    fun send(json: JSONObject): Boolean {
        val socket = socket ?: return false
        if (!isOpen) return false
        return socket.send(json.toString())
    }

    fun sendPing(): Boolean = send(JSONObject().apply { put("type", "ping") })

    fun sendSyncRequest(): Boolean =
        send(JSONObject().apply { put("type", "sync_request") })

    fun sendPositionReport(positionMs: Long): Boolean =
        send(JSONObject().apply {
            put("type", "position_report")
            put("positionMs", positionMs)
        })

    fun sendControl(action: String, positionMs: Long? = null, track: BackendTrack? = null, autoplay: Boolean? = null): Boolean =
        send(JSONObject().apply {
            put("type", "control")
            put("action", action)
            positionMs?.let { put("positionMs", it) }
            track?.let { put("track", VerieonBackend.trackToJson(it)) }
            autoplay?.let { put("autoplay", it) }
        })

    fun sendQueueAdd(track: BackendTrack): Boolean =
        send(JSONObject().apply {
            put("type", "queue_add")
            put("track", VerieonBackend.trackToJson(track))
        })

    fun sendQueueRemove(itemId: String): Boolean =
        send(JSONObject().apply {
            put("type", "queue_remove")
            put("itemId", itemId)
        })

    fun sendQueueClear(): Boolean =
        send(JSONObject().apply { put("type", "queue_clear") })

    fun sendQueuePlay(itemId: String): Boolean =
        send(JSONObject().apply {
            put("type", "queue_play")
            put("itemId", itemId)
        })

    fun sendChat(text: String): Boolean =
        send(JSONObject().apply {
            put("type", "chat")
            put("text", text)
        })

    fun sendReaction(emoji: String): Boolean =
        send(JSONObject().apply {
            put("type", "reaction")
            put("emoji", emoji)
        })

    fun sendLeave(): Boolean =
        send(JSONObject().apply { put("type", "leave") })

    fun close(code: Int = 1000, reason: String = "leaving") {
        socket?.close(code, reason)
        socket = null
        isOpen = false
    }

    companion object {
        /** Pure frame parser — unit-tested. Unknown types stay open. */
        fun parseMessage(text: String): ListenServerMessage {
            val json = JSONObject(text)
            val type = json.optString("type")
            val serverTime = json.optLong("serverTime")
            return when (type) {
                "welcome" -> ListenServerMessage.Welcome(
                    memberId = json.optString("memberId"),
                    role = json.optString("role"),
                    room = VerieonBackend.parseRoomSnapshot(
                        json.optJSONObject("room") ?: JSONObject(),
                    ),
                    syncToleranceMs = json.optLong("syncToleranceMs", 2500),
                    serverTime = serverTime,
                )
                "sync" -> ListenServerMessage.Sync(
                    state = VerieonBackend.parseRoomState(
                        json.optJSONObject("state") ?: JSONObject(),
                    ),
                    serverTime = serverTime,
                )
                "resync" -> ListenServerMessage.Resync(
                    reason = json.optString("reason"),
                    driftMs = json.optLong("driftMs"),
                    state = VerieonBackend.parseRoomState(
                        json.optJSONObject("state") ?: JSONObject(),
                    ),
                    serverTime = serverTime,
                )
                "member_joined" -> ListenServerMessage.MemberJoined(
                    member = VerieonBackend.parseMember(
                        json.optJSONObject("member") ?: JSONObject(),
                    ),
                    serverTime = serverTime,
                )
                "member_left" -> ListenServerMessage.MemberLeft(
                    memberId = json.optString("memberId"),
                    serverTime = serverTime,
                )
                "members" -> ListenServerMessage.Members(
                    members = json.optJSONArray("members")?.let { arr ->
                        (0 until arr.length()).mapNotNull {
                            arr.optJSONObject(it)?.let(VerieonBackend::parseMember)
                        }
                    }.orEmpty(),
                    serverTime = serverTime,
                )
                "queue" -> ListenServerMessage.QueueChanged(
                    queue = json.optJSONArray("queue")?.let { arr ->
                        (0 until arr.length()).mapNotNull {
                            arr.optJSONObject(it)?.let(VerieonBackend::parseQueueItem)
                        }
                    }.orEmpty(),
                    serverTime = serverTime,
                )
                "chat" -> ListenServerMessage.Chat(
                    message = VerieonBackend.parseChatMessage(
                        json.optJSONObject("message") ?: JSONObject(),
                    ),
                    serverTime = serverTime,
                )
                "reaction" -> ListenServerMessage.Reaction(
                    memberId = json.optString("memberId"),
                    name = json.optString("name"),
                    emoji = json.optString("emoji"),
                    serverTime = serverTime,
                )
                "pong" -> ListenServerMessage.Pong(serverTime)
                "error" -> ListenServerMessage.ServerError(
                    code = json.optString("code"),
                    message = json.optString("message"),
                    serverTime = serverTime,
                )
                else -> ListenServerMessage.Unknown(type, serverTime)
            }
        }
    }
}
