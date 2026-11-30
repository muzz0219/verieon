package com.mozammil.verieon.domain.connect

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.ConcurrentHashMap

/**
 * The phone side of Echo Connect: a tiny HTTP server on the LAN.
 *
 * Own code, no library: a [ServerSocket] accept loop plus a small
 * hand-rolled HTTP/1.1 request parser (request line + headers +
 * Content-Length body). Deliberately minimal — GET/POST only, one
 * request per connection, `Connection: close`.
 *
 * Security, such as it is on a LAN: nothing leaves the local network
 * (the socket binds the Wi-Fi address only via the OS routing — it
 * never talks to the internet), pairing needs the 6-digit code that
 * rotates every 60 s, every other endpoint needs the per-pairing
 * token, and pairing is rate-limited (5 bad codes per minute per
 * address, then a 60 s lockout). There is no TLS on the LAN — the
 * token is a bearer secret for the local network only, and the UI
 * says so.
 */
interface EchoConnectServerHost {
    fun deviceName(): String
    suspend fun ownDeviceId(): String
    fun lanSyncEnabled(): Boolean
    suspend fun isValidPairCode(code: String): Boolean
    suspend fun registerPairing(deviceId: String, deviceName: String, host: String): String
    suspend fun isValidToken(token: String): Boolean
    suspend fun peerNameForToken(token: String): String?
    suspend fun statusJson(): JSONObject
    suspend fun nowPlayingJson(): JSONObject
    suspend fun exportLibrary(): JSONObject
    /** Returns a counts object ({ likedAdded, playlistsCreated, tracksAdded }); throws on bad input. */
    suspend fun importLibrary(json: JSONObject): JSONObject
    /** Applies a remote-control action; returns the fresh now-playing object. */
    suspend fun applyControl(action: String, positionMs: Long?, volume: Int?, trackJson: JSONObject?): JSONObject
    suspend fun syncLogJson(): JSONArray
    suspend fun logEvent(trigger: String, peerName: String, kind: String, summary: String, success: Boolean)
}

class EchoConnectServer(
    private val host: EchoConnectServerHost,
    private val scope: CoroutineScope,
) {
    private var serverSocket: ServerSocket? = null
    private var acceptThread: Thread? = null

    /** Failed pair attempts per remote address, timestamps in ms. */
    private val failedPairAttempts = ConcurrentHashMap<String, MutableList<Long>>()

    val isRunning: Boolean
        get() = serverSocket?.let { !it.isClosed } ?: false

    fun start(): Boolean {
        if (isRunning) return true
        return runCatching {
            val socket = ServerSocket(EchoConnectProtocol.PORT)
            serverSocket = socket
            val thread = Thread({ acceptLoop(socket) }, "verieon-connect-accept")
            thread.isDaemon = true
            thread.start()
            acceptThread = thread
            true
        }.getOrDefault(false)
    }

    fun stop() {
        runCatching { serverSocket?.close() }
        serverSocket = null
        acceptThread = null
    }

    private fun acceptLoop(socket: ServerSocket) {
        while (!socket.isClosed) {
            val client = runCatching { socket.accept() }.getOrNull() ?: break
            scope.launch(Dispatchers.IO) { handle(client) }
        }
    }

    // --- request handling -------------------------------------------------

    private suspend fun handle(socket: Socket) {
        socket.use { s ->
            runCatching { s.soTimeout = 15_000 }
            val input = s.getInputStream()
            val request = readRequest(input) ?: run {
                writeResponse(s, 400, "text/plain", "Bad request".toByteArray())
                return
            }
            val response = route(request, s.inetAddress.hostAddress ?: "unknown")
            writeResponse(s, response.status, response.contentType, response.body)
        }
    }

    private data class Request(
        val method: String,
        val path: String,
        val headers: Map<String, String>,
        val body: ByteArray,
    )

    private data class Response(val status: Int, val contentType: String, val body: ByteArray)

    private fun readRequest(input: InputStream): Request? {
        // Headers: read byte-by-byte until \r\n\r\n (cap 16 KiB).
        val headerBytes = ByteArrayOutputStream()
        val window = ArrayDeque<Int>()
        while (headerBytes.size() < 16 * 1024) {
            val b = input.read()
            if (b == -1) return null
            headerBytes.write(b)
            window.addLast(b)
            if (window.size > 4) window.removeFirst()
            if (window.size == 4 && window.toList() == listOf(13, 10, 13, 10)) break
        }
        val headerText = String(headerBytes.toByteArray(), Charsets.UTF_8)
        val lines = headerText.split("\r\n").filter { it.isNotEmpty() }
        if (lines.isEmpty()) return null
        val requestLine = lines[0].split(" ")
        if (requestLine.size < 2) return null
        val method = requestLine[0].uppercase()
        val rawPath = requestLine[1].substringBefore("?")
        val headers = HashMap<String, String>()
        for (line in lines.drop(1)) {
            val idx = line.indexOf(':')
            if (idx > 0) headers[line.substring(0, idx).trim().lowercase()] = line.substring(idx + 1).trim()
        }
        val contentLength = headers["content-length"]?.toIntOrNull() ?: 0
        if (contentLength < 0 || contentLength > EchoConnectProtocol.MAX_BODY_BYTES) return null
        val body = ByteArray(contentLength)
        var read = 0
        while (read < contentLength) {
            val n = input.read(body, read, contentLength - read)
            if (n == -1) return null
            read += n
        }
        return Request(method, rawPath, headers, body)
    }

    private suspend fun route(request: Request, remoteHost: String): Response {
        return when {
            request.method == "GET" && request.path == "/" ->
                Response(200, "text/html; charset=utf-8", webRemotePage().toByteArray(Charsets.UTF_8))
            request.method == "GET" && request.path == "/api/status" ->
                jsonResponse(200, host.statusJson())
            request.method == "POST" && request.path == "/api/pair" ->
                handlePair(request, remoteHost)
            request.method == "GET" && request.path == "/api/library" ->
                authed(request) { host.exportLibrary() }
            request.method == "POST" && request.path == "/api/library/import" ->
                authed(request) { token ->
                    val json = parseBody(request) ?: throw BadInputException("Invalid JSON body")
                    val counts = host.importLibrary(json)
                    val peerName = host.peerNameForToken(token) ?: "paired device"
                    host.logEvent(
                        "REMOTE", peerName, "SYNC",
                        "Library received from $peerName " +
                            "(${counts.optInt("likedAdded", 0)} liked, " +
                            "${counts.optInt("playlistsCreated", 0)} playlists, " +
                            "${counts.optInt("tracksAdded", 0)} tracks new here)",
                        true,
                    )
                    counts
                }
            request.method == "POST" && request.path == "/api/control" ->
                authed(request) {
                    val json = parseBody(request) ?: throw BadInputException("Invalid JSON body")
                    val action = json.optString(EchoConnectProtocol.F_ACTION, "")
                    val position = if (json.has(EchoConnectProtocol.F_POSITION_MS)) json.optLong(EchoConnectProtocol.F_POSITION_MS) else null
                    val volume = if (json.has(EchoConnectProtocol.F_VOLUME)) json.optInt(EchoConnectProtocol.F_VOLUME) else null
                    val track = if (json.has(EchoConnectProtocol.F_TRACK)) json.optJSONObject(EchoConnectProtocol.F_TRACK) else null
                    host.applyControl(action, position, volume, track)
                }
            request.method == "GET" && request.path == "/api/sync/log" ->
                authed(request) { JSONObject().put("log", host.syncLogJson()) }
            else -> Response(404, "application/json", errorJson("Not found"))
        }
    }

    private class BadInputException(message: String) : Exception(message)

    private suspend fun authed(request: Request, block: suspend (String) -> JSONObject): Response {
        val token = tokenFrom(request.headers) ?: return Response(401, "application/json", errorJson("Missing token"))
        if (!host.isValidToken(token)) return Response(401, "application/json", errorJson("Invalid token"))
        return try {
            jsonResponse(200, block(token))
        } catch (e: BadInputException) {
            Response(400, "application/json", errorJson(e.message ?: "Bad input"))
        } catch (e: Exception) {
            Response(500, "application/json", errorJson("Server error: ${e.message}"))
        }
    }

    private suspend fun handlePair(request: Request, remoteHost: String): Response {
        if (isPairLockedOut(remoteHost)) {
            return Response(429, "application/json", errorJson("Too many wrong codes — try again in a minute"))
        }
        val json = parseBody(request) ?: return Response(400, "application/json", errorJson("Invalid JSON body"))
        val code = json.optString(EchoConnectProtocol.F_CODE, "")
        val deviceName = json.optString(EchoConnectProtocol.F_DEVICE_NAME, "Desktop").take(80)
        val deviceId = json.optString(EchoConnectProtocol.F_DEVICE_ID, "")
        if (!EchoConnectProtocol.isPairCodeFormat(code) || deviceId.isBlank()) {
            recordFailedPair(remoteHost)
            return Response(400, "application/json", errorJson("Code must be 6 digits"))
        }
        if (!host.isValidPairCode(code)) {
            recordFailedPair(remoteHost)
            host.logEvent("MANUAL", deviceName, "PAIR", "Pairing rejected — wrong code from $remoteHost", false)
            return Response(401, "application/json", errorJson("Wrong or expired code"))
        }
        failedPairAttempts.remove(remoteHost)
        val token = host.registerPairing(deviceId, deviceName.ifBlank { "Desktop" }, remoteHost)
        host.logEvent("MANUAL", deviceName, "PAIR", "Paired with $deviceName ($remoteHost)", true)
        return jsonResponse(200, JSONObject().apply {
            put(EchoConnectProtocol.F_TOKEN, token)
            put(EchoConnectProtocol.F_DEVICE_NAME, host.deviceName())
            put(EchoConnectProtocol.F_DEVICE_ID, host.ownDeviceId())
            put(EchoConnectProtocol.F_PROTOCOL_VERSION, EchoConnectProtocol.PROTOCOL_VERSION)
        })
    }

    private fun isPairLockedOut(remoteHost: String): Boolean {
        val now = System.currentTimeMillis()
        val attempts = failedPairAttempts[remoteHost] ?: return false
        val recent = synchronized(attempts) {
            attempts.removeAll { now - it > EchoConnectProtocol.PAIR_LOCKOUT_MS }
            attempts.toList()
        }
        return recent.size >= EchoConnectProtocol.MAX_FAILED_PAIR_ATTEMPTS
    }

    private fun recordFailedPair(remoteHost: String) {
        val attempts = failedPairAttempts.getOrPut(remoteHost) { mutableListOf() }
        synchronized(attempts) { attempts += System.currentTimeMillis() }
    }

    private fun tokenFrom(headers: Map<String, String>): String? {
        val auth = headers[EchoConnectProtocol.HEADER_AUTHORIZATION.lowercase()]
        if (auth != null && auth.startsWith("Bearer ", ignoreCase = true)) {
            return auth.substring(7).trim().takeIf { it.isNotEmpty() }
        }
        return headers[EchoConnectProtocol.HEADER_TOKEN.lowercase()]?.takeIf { it.isNotEmpty() }
    }

    private fun parseBody(request: Request): JSONObject? {
        if (request.body.isEmpty()) return null
        return runCatching { JSONObject(String(request.body, Charsets.UTF_8)) }.getOrNull()
    }

    private fun jsonResponse(status: Int, json: JSONObject): Response =
        Response(status, "application/json", json.toString().toByteArray(Charsets.UTF_8))

    private fun errorJson(message: String): ByteArray =
        JSONObject().put("error", message).toString().toByteArray(Charsets.UTF_8)

    private fun writeResponse(socket: Socket, status: Int, contentType: String, body: ByteArray) {
        val reason = when (status) {
            200 -> "OK"
            400 -> "Bad Request"
            401 -> "Unauthorized"
            404 -> "Not Found"
            413 -> "Payload Too Large"
            429 -> "Too Many Requests"
            else -> "Error"
        }
        val head = "HTTP/1.1 $status $reason\r\n" +
            "Content-Type: $contentType\r\n" +
            "Content-Length: ${body.size}\r\n" +
            "Connection: close\r\n\r\n"
        runCatching {
            val out = socket.getOutputStream()
            out.write(head.toByteArray(Charsets.UTF_8))
            out.write(body)
            out.flush()
        }
    }

    // --- desktop web remote -------------------------------------------------
    //
    // The v1 desktop client is the browser: any computer on the same
    // Wi-Fi opens http://<phone>:4691/, pairs with the 6-digit code,
    // and gets now-playing + remote control. No app to install on the
    // desktop, no account, nothing leaves the LAN.

    private fun webRemotePage(): String = """
<!DOCTYPE html>
<html lang="en"><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>Verieon Connect</title>
<style>
body{background:#121016;color:#eee;font-family:system-ui,sans-serif;margin:0;padding:24px;max-width:560px}
h1{color:#d4af37;font-size:22px}h2{font-size:16px;color:#d4af37}
.card{background:#1d1a24;border:1px solid #333;border-radius:12px;padding:16px;margin:14px 0}
input,button{font-size:16px;padding:10px;border-radius:8px;border:1px solid #444;background:#121016;color:#eee}
button{background:#7c4dff;border:none;cursor:pointer;margin:4px 4px 4px 0}
button:disabled{opacity:.5}.muted{color:#999;font-size:13px}
#now{font-size:18px;font-weight:600}#artist{color:#aaa}
</style></head><body>
<h1>Verieon Connect</h1>
<p class="muted">Desktop remote &mdash; this page only works on the same Wi-Fi as the phone. No cloud, no account.</p>
<div class="card" id="pairCard"><h2>Pair this browser</h2>
<p class="muted">Enter the 6-digit code shown on the phone under Settings &rarr; Echo Connect.</p>
<input id="code" maxlength="6" inputmode="numeric" placeholder="123456" size="8">
<input id="devName" placeholder="My laptop" size="12">
<button onclick="doPair()">Pair</button>
<p id="pairMsg" class="muted"></p></div>
<div class="card"><h2>Now playing</h2>
<div id="now">Nothing playing</div><div id="artist"></div>
<p><button onclick="control('toggle')">&#9654; / &#10074;&#10074;</button>
<button onclick="control('previous')">&larr; Prev</button>
<button onclick="control('next')">Next &rarr;</button></p>
<p><button onclick="control('seek', -10000)">-10s</button>
<button onclick="control('seek', 10000)">+10s</button>
<label class="muted">Volume <input id="vol" type="range" min="0" max="100" value="80" onchange="control('volume')"></label></p>
<p id="ctlMsg" class="muted"></p></div>
<div class="card"><h2>Library</h2>
<p class="muted">Your liked songs and playlists live on the phone. Download a copy as JSON:</p>
<p><button onclick="downloadLib()">Download my library (.json)</button></p></div>
<script>
var token = localStorage.getItem('verieon_token') || '';
var lastPosition = 0;
function headers(){ var h = {'Content-Type':'application/json'}; if(token) h['Authorization']='Bearer '+token; return h; }
function doPair(){
  var code = document.getElementById('code').value.trim();
  var name = document.getElementById('devName').value.trim() || 'Desktop browser';
  fetch('/api/pair',{method:'POST',headers:headers(),body:JSON.stringify({code:code,deviceName:name,deviceId:localStorage.getItem('verieon_device_id')||(localStorage.setItem('verieon_device_id','web-'+Math.random().toString(36).slice(2)),localStorage.getItem('verieon_device_id'))})})
  .then(function(r){ return r.json().then(function(j){ return {ok:r.ok, j:j}; }); })
  .then(function(x){ if(x.ok && x.j.token){ token=x.j.token; localStorage.setItem('verieon_token',token); document.getElementById('pairMsg').textContent='Paired with '+x.j.deviceName+'.'; } else { document.getElementById('pairMsg').textContent='Pairing failed: '+(x.j.error||'unknown error'); } })
  .catch(function(e){ document.getElementById('pairMsg').textContent='Could not reach the phone: '+e; });
}
function control(action, arg){
  var body = {action: action};
  if(action==='seek') body.positionMs = Math.max(0, lastPosition + arg);
  if(action==='volume') body.volume = parseInt(document.getElementById('vol').value, 10);
  fetch('/api/control',{method:'POST',headers:headers(),body:JSON.stringify(body)})
  .then(function(r){ return r.json().then(function(j){ return {ok:r.ok, j:j}; }); })
  .then(function(x){ document.getElementById('ctlMsg').textContent = x.ok ? 'Done' : ('Failed: '+(x.j.error||'not paired?')); refresh(); })
  .catch(function(e){ document.getElementById('ctlMsg').textContent='Could not reach the phone: '+e; });
}
function refresh(){
  fetch('/api/status').then(function(r){ return r.json(); }).then(function(s){
    var np = s.nowPlaying;
    lastPosition = s.positionMs || 0;
    document.getElementById('now').textContent = np ? np.title : 'Nothing playing';
    document.getElementById('artist').textContent = np ? (np.artist + (s.isPlaying ? '  \u25B6 playing' : '  \u23F8 paused')) : '';
  }).catch(function(){});
}
function downloadLib(){
  fetch('/api/library',{headers:headers()}).then(function(r){ if(!r.ok) throw new Error('Not paired yet — pair first.'); return r.blob(); })
  .then(function(b){ var a=document.createElement('a'); a.href=URL.createObjectURL(b); a.download='verieon-library.json'; a.click(); })
  .catch(function(e){ alert(e.message); });
}
refresh(); setInterval(refresh, 5000);
</script></body></html>
""".trimIndent()
}
