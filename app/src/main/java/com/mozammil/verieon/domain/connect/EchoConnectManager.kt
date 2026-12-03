package com.mozammil.verieon.domain.connect

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import androidx.core.content.ContextCompat
import com.mozammil.verieon.data.local.AppDatabase
import com.mozammil.verieon.data.local.EchoPairedDeviceEntity
import com.mozammil.verieon.data.local.EchoSyncLogEntity
import com.mozammil.verieon.data.local.PlaylistEntity
import com.mozammil.verieon.data.local.PreferencesStore
import com.mozammil.verieon.data.local.toLikedTrackEntity
import com.mozammil.verieon.data.local.toPlaylistTrackEntity
import com.mozammil.verieon.domain.player.PlayerManager
import com.mozammil.verieon.model.Track
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import org.json.JSONArray
import org.json.JSONObject
import java.net.Inet4Address
import java.net.NetworkInterface
import javax.inject.Inject
import javax.inject.Singleton

/** A peer found on the LAN via NSD discovery. */
data class DiscoveredDevice(val name: String, val host: String, val port: Int)

/**
 * Echo Connect, application-scoped owner (1 Dec 2026).
 *
 * What it does, in Echo's shape (§9.3 #15–17, reimplemented in our
 * own code):
 *  1. **Desktop pairing** — a 6-digit code that rotates every 60 s.
 *     A desktop browser (or another Verieon phone) presents the code
 *     and gets one shared token; the token is what later requests
 *     present. Nothing is ever shown as "paired" until the code was
 *     actually presented and accepted.
 *  2. **Force sync + sync log** — [forceSync] pulls the peer's
 *     library, merges it (bidirectional, no duplicates), pushes ours
 *     back, and writes one timestamped log row per peer. Auto-sync
 *     runs the same pass every 5 minutes, but only while the server
 *     is running — the app never syncs behind the user's back.
 *  3. **LAN sync** — the [EchoConnectServer] on port 4691 plus NSD
 *     discovery (`_verieon-connect._tcp.`), so peers find each other
 *     without typing addresses.
 *
 * Honest limits (also shown on the screen): history, downloads,
 * podcasts, Spotify and accounts do NOT sync — Verieon keeps history
 * per device, downloads are audio files that are not copied, and it
 * has no podcasts, no Spotify connection and no sign-in in this
 * build. What syncs is liked songs + local playlists + now-playing
 * remote control.
 */
@Singleton
class EchoConnectManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val db: AppDatabase,
    private val preferencesStore: PreferencesStore,
    private val playerManager: PlayerManager,
    private val okHttp: OkHttpClient,
) : EchoConnectServerHost {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val nsdManager: NsdManager? =
        runCatching { context.getSystemService(Context.NSD_SERVICE) as NsdManager }.getOrNull()

    // --- observable state -----------------------------------------------

    private val _serverRunning = MutableStateFlow(false)
    val serverRunning: StateFlow<Boolean> = _serverRunning.asStateFlow()

    private val _lanAddress = MutableStateFlow<String?>(null)
    val lanAddress: StateFlow<String?> = _lanAddress.asStateFlow()

    private val _pairingCode = MutableStateFlow("")
    val pairingCode: StateFlow<String> = _pairingCode.asStateFlow()

    private val _codeExpiresAt = MutableStateFlow(0L)
    val codeExpiresAt: StateFlow<Long> = _codeExpiresAt.asStateFlow()

    private val _discoveredDevices = MutableStateFlow<List<DiscoveredDevice>>(emptyList())
    val discoveredDevices: StateFlow<List<DiscoveredDevice>> = _discoveredDevices.asStateFlow()

    private val _nsdError = MutableStateFlow<String?>(null)
    val nsdError: StateFlow<String?> = _nsdError.asStateFlow()

    private val _syncInProgress = MutableStateFlow(false)
    val syncInProgress: StateFlow<Boolean> = _syncInProgress.asStateFlow()

    private val _lastSyncSummary = MutableStateFlow<String?>(null)
    val lastSyncSummary: StateFlow<String?> = _lastSyncSummary.asStateFlow()

    val pairedDevices: Flow<List<EchoPairedDeviceEntity>> = db.echoPairedDeviceDao().getAll()
    val syncLog: Flow<List<EchoSyncLogEntity>> = db.echoSyncLogDao().getRecent()
    val lanSyncEnabled: Flow<Boolean> = preferencesStore.echoConnectLanSync

    // --- pairing code -----------------------------------------------------

    private var currentCode: String = ""
    private var previousCode: String? = null
    private var codeJob: Job? = null
    private var autoSyncJob: Job? = null
    private var server: EchoConnectServer? = null
    private var nsdRegistrationListener: NsdManager.RegistrationListener? = null
    private var nsdDiscoveryListener: NsdManager.DiscoveryListener? = null
    private var nsdResolveListener: NsdManager.ResolveListener? = null

    init {
        rotateCode()
        codeJob = scope.launch {
            while (isActive) {
                delay(EchoConnectProtocol.PAIR_CODE_VALID_MS)
                rotateCode()
            }
        }
    }

    /** New code now (the previous one stays valid for one more minute, so a code typed a second ago still works). */
    fun regenerateCode() {
        rotateCode()
    }

    private fun rotateCode() {
        previousCode = currentCode.ifEmpty { null }
        currentCode = EchoConnectProtocol.generatePairCode()
        _pairingCode.value = currentCode
        _codeExpiresAt.value = System.currentTimeMillis() + EchoConnectProtocol.PAIR_CODE_VALID_MS
    }

    override suspend fun isValidPairCode(code: String): Boolean =
        code == currentCode || (previousCode != null && code == previousCode)

    suspend fun getOrCreateDeviceId(): String {
        val existing = preferencesStore.echoConnectDeviceId.first()
        if (!existing.isNullOrBlank()) return existing
        val fresh = EchoConnectProtocol.generateDeviceId()
        preferencesStore.setEchoConnectDeviceId(fresh)
        return fresh
    }

    // --- EchoConnectServerHost ---------------------------------------------

    override fun deviceName(): String = Build.MODEL

    override suspend fun ownDeviceId(): String = getOrCreateDeviceId()

    override fun lanSyncEnabled(): Boolean = _lanSyncEnabledCache
    private var _lanSyncEnabledCache: Boolean = true

    init {
        scope.launch {
            preferencesStore.echoConnectLanSync.collect { _lanSyncEnabledCache = it }
        }
    }

    override suspend fun registerPairing(deviceId: String, deviceName: String, host: String): String {
        val token = EchoConnectProtocol.generateToken()
        val now = System.currentTimeMillis()
        db.echoPairedDeviceDao().upsert(
            EchoPairedDeviceEntity(
                deviceId = deviceId,
                deviceName = deviceName,
                host = host,
                port = EchoConnectProtocol.PORT,
                token = token,
                pairedAt = now,
                lastSeenAt = now,
            ),
        )
        return token
    }

    override suspend fun isValidToken(token: String): Boolean =
        db.echoPairedDeviceDao().getByToken(token) != null

    override suspend fun peerNameForToken(token: String): String? =
        db.echoPairedDeviceDao().getByToken(token)?.deviceName

    override suspend fun statusJson(): JSONObject {
        val track = playerManager.currentTrack.value
        return JSONObject().apply {
            put("deviceName", deviceName())
            put("deviceId", getOrCreateDeviceId())
            put("protocolVersion", EchoConnectProtocol.PROTOCOL_VERSION)
            put("serverRunning", _serverRunning.value)
            put("lanSyncEnabled", _lanSyncEnabledCache)
            put("pairedDeviceCount", db.echoPairedDeviceDao().getAllNow().size)
            put("address", _lanAddress.value)
            put("port", EchoConnectProtocol.PORT)
            put("isPlaying", playerManager.isPlaying.value)
            put("positionMs", playerManager.positionMs.value)
            if (track == null) {
                put("nowPlaying", JSONObject.NULL)
            } else {
                put("nowPlaying", nowPlayingJson())
            }
        }
    }

    override suspend fun nowPlayingJson(): JSONObject {
        val track = playerManager.currentTrack.value ?: return JSONObject()
        return JSONObject().apply {
            put(EchoConnectProtocol.F_VIDEO_ID, track.videoId)
            put(EchoConnectProtocol.F_TITLE, track.title)
            put(EchoConnectProtocol.F_ARTIST, track.artist)
            if (track.album != null) put(EchoConnectProtocol.F_ALBUM, track.album)
            if (track.thumbnailUrl != null) put(EchoConnectProtocol.F_THUMBNAIL_URL, track.thumbnailUrl)
            if (track.durationSeconds != null) {
                put(EchoConnectProtocol.F_DURATION_SECONDS, track.durationSeconds)
            }
            put("positionMs", playerManager.positionMs.value)
            put("isPlaying", playerManager.isPlaying.value)
        }
    }

    override suspend fun exportLibrary(): JSONObject =
        EchoConnectProtocol.encodeLibrary(exportLibrarySnapshot())

    override suspend fun importLibrary(json: JSONObject): JSONObject {
        val incoming = EchoConnectProtocol.decodeLibrary(json)
            ?: throw IllegalArgumentException("Invalid library payload")
        val plan = computeMerge(incoming)
        applyMerge(plan)
        return JSONObject().apply {
            put("likedAdded", plan.likedAdded)
            put("playlistsCreated", plan.playlistsCreated)
            put("tracksAdded", plan.tracksAdded)
        }
    }

    override suspend fun applyControl(
        action: String,
        positionMs: Long?,
        volume: Int?,
        trackJson: JSONObject?,
    ): JSONObject {
        withContext(Dispatchers.Main) {
            when (action) {
                EchoConnectProtocol.ACTION_PLAY -> {
                    val track = trackJson?.let { EchoConnectProtocol.trackFromJson(it) }
                    if (track != null) {
                        playerManager.playTrack(
                            Track(
                                track.videoId,
                                track.title,
                                track.artist,
                                track.album,
                                track.durationSeconds,
                                track.thumbnailUrl,
                            ),
                        )
                    } else if (!playerManager.isPlaying.value) {
                        playerManager.togglePlayPause()
                    }
                }
                EchoConnectProtocol.ACTION_PAUSE -> playerManager.pause()
                EchoConnectProtocol.ACTION_TOGGLE -> playerManager.togglePlayPause()
                EchoConnectProtocol.ACTION_NEXT -> playerManager.next()
                EchoConnectProtocol.ACTION_PREVIOUS -> playerManager.previous()
                EchoConnectProtocol.ACTION_SEEK -> {
                    if (positionMs != null) playerManager.seekTo(positionMs.coerceAtLeast(0L))
                }
                EchoConnectProtocol.ACTION_VOLUME -> {
                    if (volume != null) {
                        val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
                        val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                        audio.setStreamVolume(
                            AudioManager.STREAM_MUSIC,
                            ((volume.coerceIn(0, 100) / 100f) * max).toInt().coerceIn(0, max),
                            0,
                        )
                    }
                }
                else -> throw IllegalArgumentException("Unknown action: $action")
            }
        }
        return nowPlayingJson()
    }

    override suspend fun syncLogJson(): JSONArray {
        val rows = db.echoSyncLogDao().getRecent().first()
        return JSONArray(rows.map { row ->
            JSONObject().apply {
                put("timestamp", row.timestamp)
                put("trigger", row.trigger)
                put("peerName", row.peerName)
                put("kind", row.kind)
                put("summary", row.summary)
                put("success", row.success)
            }
        })
    }

    override suspend fun logEvent(
        trigger: String,
        peerName: String,
        kind: String,
        summary: String,
        success: Boolean,
    ) {
        db.echoSyncLogDao().insert(
            EchoSyncLogEntity(
                timestamp = System.currentTimeMillis(),
                trigger = trigger,
                peerName = peerName,
                kind = kind,
                summary = summary,
                success = success,
            ),
        )
        db.echoSyncLogDao().prune()
    }

    // --- server lifecycle ---------------------------------------------------

    fun startServer() {
        if (_serverRunning.value) return
        val started = runCatching {
            ContextCompat.startForegroundService(context, Intent(context, EchoConnectService::class.java))
            true
        }.getOrDefault(false)
        if (!started) {
            // Fallback: bind directly. Works while the app is in the
            // foreground; the service is only what keeps it alive
            // after the user leaves.
            startServerInternal()
        }
    }

    /** Called by [EchoConnectService] once it is in the foreground. */
    fun onServiceStarted() {
        startServerInternal()
    }

    private fun startServerInternal() {
        if (server == null) server = EchoConnectServer(this, scope)
        if (server?.start() == true) {
            _serverRunning.value = true
            _lanAddress.value = findLanAddress()
            registerNsd()
            startAutoSyncLoop()
            scope.launch {
                logEvent(
                    "MANUAL", "—", "SERVER",
                    "Connect server started on ${_lanAddress.value ?: "this device"}:${EchoConnectProtocol.PORT}",
                    true,
                )
            }
        }
    }

    fun stopServer() {
        stopServerInternal()
        runCatching { context.stopService(Intent(context, EchoConnectService::class.java)) }
    }

    /** Called by [EchoConnectService] when it is destroyed. */
    fun onServiceDestroyed() {
        stopServerInternal()
    }

    private fun stopServerInternal() {
        autoSyncJob?.cancel()
        autoSyncJob = null
        unregisterNsd()
        server?.stop()
        _serverRunning.value = false
        _lanAddress.value = null
    }

    private fun startAutoSyncLoop() {
        autoSyncJob?.cancel()
        autoSyncJob = scope.launch {
            while (isActive) {
                delay(EchoConnectProtocol.AUTO_SYNC_INTERVAL_MS)
                if (_serverRunning.value && _lanSyncEnabledCache) {
                    forceSyncInternal("AUTO")
                }
            }
        }
    }

    // --- sync -----------------------------------------------------------------

    suspend fun setLanSyncEnabled(enabled: Boolean) {
        preferencesStore.setEchoConnectLanSync(enabled)
    }

    /** Manual sync trigger (Force Sync button, or the 5-minute auto pass). One log row per peer. */
    suspend fun forceSync(trigger: String = "MANUAL"): String {
        if (_syncInProgress.value) return "A sync is already running"
        _syncInProgress.value = true
        try {
            return forceSyncInternal(trigger)
        } finally {
            _syncInProgress.value = false
        }
    }

    private suspend fun forceSyncInternal(trigger: String): String {
        if (!_lanSyncEnabledCache) {
            val msg = "LAN sync is off — turn it on to sync"
            _lastSyncSummary.value = msg
            return msg
        }
        val devices = db.echoPairedDeviceDao().getAllNow()
        if (devices.isEmpty()) {
            val msg = "No paired devices yet — pair a desktop or another phone first"
            _lastSyncSummary.value = msg
            return msg
        }
        val results = devices.map { syncWithPeer(it, trigger) }
        val summary = results.joinToString("\n")
        _lastSyncSummary.value = summary
        return summary
    }

    private suspend fun syncWithPeer(device: EchoPairedDeviceEntity, trigger: String): String {
        val client = EchoConnectClient(okHttp)
        val incoming = client.pullLibrary(device.host, device.port, device.token)
        if (incoming == null) {
            val msg = "Could not reach ${device.deviceName} at ${device.host} — is it on the same Wi-Fi with its Connect server on?"
            logEvent(trigger, device.deviceName, "SYNC", msg, false)
            return msg
        }
        val plan = computeMerge(incoming)
        applyMerge(plan)
        db.echoPairedDeviceDao().updateSeen(device.deviceId, device.host, System.currentTimeMillis())
        val ours = exportLibrarySnapshot()
        val pushCounts = client.pushLibrary(device.host, device.port, device.token, ours)
        val pullSummary = EchoConnectProtocol.mergeSummary(plan, "Pulled from ${device.deviceName}")
        val pushSummary = if (pushCounts == null) {
            "could not push our library to ${device.deviceName}"
        } else {
            "pushed to ${device.deviceName} " +
                "(${pushCounts.optInt("likedAdded", 0)} liked, " +
                "${pushCounts.optInt("playlistsCreated", 0)} playlists, " +
                "${pushCounts.optInt("tracksAdded", 0)} tracks new there)"
        }
        val summary = "$pullSummary; $pushSummary"
        logEvent(trigger, device.deviceName, "SYNC", summary, true)
        return summary
    }

    /** Pair this phone with a peer that is showing a code (another Verieon phone, or a desktop speaking the protocol). */
    suspend fun pairWithPeer(hostAddr: String, port: Int, code: String): Pair<Boolean, String> {
        val client = EchoConnectClient(okHttp)
        val deviceId = getOrCreateDeviceId()
        val result = client.pair(hostAddr, port, code, deviceName(), deviceId)
        if (result == null) {
            logEvent("MANUAL", "$hostAddr:$port", "PAIR", "Pairing failed — wrong or expired code", false)
            return false to "Wrong or expired code — check the code on the other device and try again"
        }
        val peerDeviceId = result.optString(EchoConnectProtocol.F_DEVICE_ID, "")
            .takeIf { it.isNotBlank() } ?: "peer-$hostAddr:$port"
        val peerName = result.optString(EchoConnectProtocol.F_DEVICE_NAME, "")
            .takeIf { it.isNotBlank() } ?: "$hostAddr:$port"
        val token = result.optString(EchoConnectProtocol.F_TOKEN, "")
        val now = System.currentTimeMillis()
        db.echoPairedDeviceDao().upsert(
            EchoPairedDeviceEntity(
                deviceId = peerDeviceId,
                deviceName = peerName,
                host = hostAddr,
                port = port,
                token = token,
                pairedAt = now,
                lastSeenAt = now,
            ),
        )
        logEvent("MANUAL", peerName, "PAIR", "Paired with $peerName ($hostAddr)", true)
        return true to "Paired with $peerName"
    }

    suspend fun unpair(deviceId: String) {
        val device = db.echoPairedDeviceDao().get(deviceId)
        db.echoPairedDeviceDao().delete(deviceId)
        if (device != null) {
            logEvent("MANUAL", device.deviceName, "UNPAIR", "Unpaired ${device.deviceName} — its token no longer works", true)
        }
    }

    suspend fun clearLog() {
        db.echoSyncLogDao().deleteAll()
    }

    // --- library export / merge (Room) -----------------------------------------

    suspend fun exportLibrarySnapshot(): EchoConnectProtocol.LibrarySnapshot {
        val liked = db.likedTrackDao().getAll().first().map { entity ->
            EchoConnectProtocol.TrackSnapshot(
                entity.videoId, entity.title, entity.artist, entity.album,
                entity.thumbnailUrl, entity.durationSeconds,
            )
        }
        val playlists = db.playlistDao().getAllWithCounts().first().map { playlist ->
            val tracks = db.playlistDao().getTracks(playlist.id).first().map { entity ->
                EchoConnectProtocol.TrackSnapshot(
                    entity.videoId, entity.title, entity.artist, entity.album,
                    entity.thumbnailUrl, entity.durationSeconds,
                )
            }
            EchoConnectProtocol.PlaylistSnapshot(playlist.name, tracks)
        }
        return EchoConnectProtocol.LibrarySnapshot(liked, playlists)
    }

    private suspend fun computeMerge(
        incoming: EchoConnectProtocol.LibrarySnapshot,
    ): EchoConnectProtocol.MergePlan {
        val existingLikedIds = db.likedTrackDao().getAll().first().map { it.videoId }.toSet()
        val existingPlaylists = HashMap<String, Set<String>>()
        for (playlist in db.playlistDao().getAllWithCounts().first()) {
            val ids = db.playlistDao().getTracks(playlist.id).first().map { it.videoId }.toSet()
            existingPlaylists[playlist.name] = ids
        }
        return EchoConnectProtocol.computeMerge(incoming, existingLikedIds, existingPlaylists)
    }

    private suspend fun applyMerge(plan: EchoConnectProtocol.MergePlan) {
        val now = System.currentTimeMillis()
        for (track in plan.likedToAdd) {
            val entity = Track(
                track.videoId, track.title, track.artist, track.album,
                track.durationSeconds, track.thumbnailUrl,
            ).toLikedTrackEntity(now)
            db.likedTrackDao().insert(entity)
        }
        for (pl in plan.playlistsToCreate) {
            val id = db.playlistDao().insert(PlaylistEntity(name = pl.name, createdAt = now, updatedAt = now))
            pl.tracks.forEachIndexed { index, track ->
                val entity = Track(
                    track.videoId, track.title, track.artist, track.album,
                    track.durationSeconds, track.thumbnailUrl,
                ).toPlaylistTrackEntity(id, index, now)
                db.playlistDao().insertTrack(entity)
            }
            db.playlistDao().touch(id, now)
        }
        for ((name, tracks) in plan.tracksToAddByPlaylist) {
            val playlist = db.playlistDao().getAllWithCounts().first()
                .firstOrNull { it.name.equals(name, ignoreCase = true) } ?: continue
            var position = db.playlistDao().nextPosition(playlist.id)
            for (track in tracks) {
                val entity = Track(
                    track.videoId, track.title, track.artist, track.album,
                    track.durationSeconds, track.thumbnailUrl,
                ).toPlaylistTrackEntity(playlist.id, position++, now)
                db.playlistDao().insertTrack(entity)
            }
            db.playlistDao().touch(playlist.id, now)
        }
    }

    // --- discovery (NSD) ---------------------------------------------------------

    fun startDiscovery() {
        val manager = nsdManager ?: run {
            _nsdError.value = "Discovery is not available on this device — enter the address manually."
            return
        }
        if (nsdDiscoveryListener != null) return
        _nsdError.value = null
        val resolveListener = object : NsdManager.ResolveListener {
            override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) = Unit
            override fun onServiceResolved(serviceInfo: NsdServiceInfo) {
                val hostAddress = serviceInfo.host?.hostAddress ?: return
                if (hostAddress == _lanAddress.value) return // ourselves
                val entry = DiscoveredDevice(serviceInfo.serviceName, hostAddress, serviceInfo.port)
                val current = _discoveredDevices.value
                if (current.none { it.host == entry.host && it.port == entry.port }) {
                    _discoveredDevices.value = current + entry
                }
            }
        }
        nsdResolveListener = resolveListener
        val listener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(serviceType: String) = Unit
            override fun onServiceFound(service: NsdServiceInfo) {
                runCatching { manager.resolveService(service, resolveListener) }
            }
            override fun onServiceLost(service: NsdServiceInfo) {
                _discoveredDevices.value =
                    _discoveredDevices.value.filter { it.name != service.serviceName }
            }
            override fun onDiscoveryStopped(serviceType: String) = Unit
            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                _nsdError.value = "Discovery failed on this network (code $errorCode) — enter the address manually."
                nsdDiscoveryListener = null
            }
            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) = Unit
        }
        nsdDiscoveryListener = listener
        runCatching {
            manager.discoverServices(EchoConnectProtocol.SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, listener)
        }.onFailure {
            _nsdError.value = "Discovery failed on this network — enter the address manually."
            nsdDiscoveryListener = null
        }
    }

    fun stopDiscovery() {
        val manager = nsdManager
        val listener = nsdDiscoveryListener
        if (manager != null && listener != null) {
            runCatching { manager.stopServiceDiscovery(listener) }
        }
        nsdDiscoveryListener = null
        nsdResolveListener = null
        _discoveredDevices.value = emptyList()
    }

    private fun registerNsd() {
        val manager = nsdManager ?: return
        if (nsdRegistrationListener != null) return
        val info = NsdServiceInfo().apply {
            serviceName = "Verieon ${Build.MODEL}"
            serviceType = EchoConnectProtocol.SERVICE_TYPE
            port = EchoConnectProtocol.PORT
        }
        val listener = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(serviceInfo: NsdServiceInfo) = Unit
            override fun onRegistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {
                _nsdError.value =
                    "This network does not allow discovery (code $errorCode) — other devices can still connect with the address above."
            }
            override fun onServiceUnregistered(serviceInfo: NsdServiceInfo) = Unit
            override fun onUnregistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) = Unit
        }
        nsdRegistrationListener = listener
        runCatching { manager.registerService(info, NsdManager.PROTOCOL_DNS_SD, listener) }
    }

    private fun unregisterNsd() {
        val manager = nsdManager
        val listener = nsdRegistrationListener
        if (manager != null && listener != null) {
            runCatching { manager.unregisterService(listener) }
        }
        nsdRegistrationListener = null
    }

    /** First site-local IPv4 address (the Wi-Fi address). No permission needed. */
    fun findLanAddress(): String? {
        return runCatching {
            val interfaces = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
            for (iface in interfaces) {
                if (!iface.isUp || iface.isLoopback) continue
                for (address in iface.inetAddresses.toList()) {
                    if (address is Inet4Address && address.isSiteLocalAddress) {
                        return@runCatching address.hostAddress
                    }
                }
            }
            null
        }.getOrNull()
    }
}
