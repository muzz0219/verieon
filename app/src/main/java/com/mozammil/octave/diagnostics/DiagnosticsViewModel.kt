package com.mozammil.octave.diagnostics

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mozammil.octave.BuildConfig
import com.mozammil.octave.data.innertube.ClientConfigSource
import com.mozammil.octave.data.innertube.InnerTubeClient
import com.mozammil.octave.data.innertube.RemoteClientConfig
import com.mozammil.octave.data.innertube.ResolutionRecord
import com.mozammil.octave.data.innertube.displayLabel
import com.mozammil.octave.data.local.PreferencesStore
import com.mozammil.octave.model.IpVersion
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import javax.inject.Inject

/**
 * Playback Diagnostics (Slice F, ARCHITECTURE.md §6.1.1).
 * Everything on the screen is local: resolution history, service
 * status, build + signing info, audio path, storage, crash log.
 * Nothing is uploaded (Rule 0.1).
 */
@HiltViewModel
class DiagnosticsViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val innerTubeClient: InnerTubeClient,
    private val remoteClientConfig: RemoteClientConfig,
    private val preferencesStore: PreferencesStore,
    private val okHttp: OkHttpClient,
) : ViewModel() {

    companion object {
        /**
         * Self-test track: a well-known public video, used only to
         * resolve a stream through every client — never played.
         * The result lands in the resolution history below.
         */
        const val SELF_TEST_VIDEO_ID = "dQw4w9WgXcQ"
    }

    private val _resolutions = MutableStateFlow<List<ResolutionRecord>>(emptyList())
    val resolutions: StateFlow<List<ResolutionRecord>> = _resolutions

    private val _serviceStatus = MutableStateFlow<ServiceStatus?>(null)
    val serviceStatus: StateFlow<ServiceStatus?> = _serviceStatus

    private val _checkingServices = MutableStateFlow(false)
    val checkingServices: StateFlow<Boolean> = _checkingServices

    private val _crashLog = MutableStateFlow<String?>(null)
    val crashLog: StateFlow<String?> = _crashLog

    private val _cacheStats = MutableStateFlow(CacheStats.Stats(0, 0, 0))
    val cacheStats: StateFlow<CacheStats.Stats> = _cacheStats

    private val _bluetoothInfo = MutableStateFlow("Checking…")
    val bluetoothInfo: StateFlow<String> = _bluetoothInfo

    private val _selfTestMessage = MutableStateFlow<String?>(null)
    val selfTestMessage: StateFlow<String?> = _selfTestMessage

    private val _refreshMessage = MutableStateFlow<String?>(null)
    val refreshMessage: StateFlow<String?> = _refreshMessage

    /** Signing-key fingerprint, first 16 chars of the SHA-256. */
    val signingFingerprint: String = SigningInfo.signingFingerprint(context)

    /** App version label, e.g. "1.0 (1)". */
    val appVersion: String = CrashLog.appVersion(context)

    val ipVersion: StateFlow<IpVersion> = preferencesStore.ipVersion.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = IpVersion.AUTO,
    )

    val remoteClientConfigEnabled: StateFlow<Boolean> =
        preferencesStore.remoteClientConfigEnabled.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = true,
        )

    /** "Remote config — 7 clients" / "Bundled config — 7 clients". */
    fun configDescription(): String = remoteClientConfig.describeState()

    fun configSource(): ClientConfigSource = remoteClientConfig.currentSource()

    fun lastProtocol(): String? = innerTubeClient.lastHttpProtocol

    /** Audio-offload state (derived, honest — see the comment). */
    fun audioOffloadInfo(): String {
        val audioManager = context.getSystemService(AudioManager::class.java)
        val sampleRate = audioManager?.getProperty(AudioManager.PROPERTY_OUTPUT_SAMPLE_RATE)
            ?: "?"
        val frames = audioManager?.getProperty(AudioManager.PROPERTY_OUTPUT_FRAMES_PER_BUFFER)
            ?: "?"
        // No audio effects exist yet (EQ / spatial / night mode land
        // in Slice 2.5), so offload is available; it turns off
        // automatically the moment any effect enters the chain.
        // Offload is a player-internal choice, never a setting (§6.1.1).
        return "Automatic — on (no audio effects active). " +
            "Output $sampleRate Hz, $frames frames/buffer."
    }

    init {
        refreshLocal()
        checkServices()
        viewModelScope.launch {
            _bluetoothInfo.value = bluetoothAudioInfo()
        }
    }

    /** Reload everything that needs no network. */
    fun refreshLocal() {
        _resolutions.value = innerTubeClient.resolutionHistory()
        _crashLog.value = CrashLog.readAll(context)
        _cacheStats.value = CacheStats.collect(context)
    }

    /** Refresh the remote config (if configured) + re-check services. */
    fun refreshAll() {
        viewModelScope.launch {
            val result = runCatching { remoteClientConfig.refreshNow() }.getOrNull()
            _refreshMessage.value = when (result) {
                is RemoteClientConfig.RefreshResult.Updated ->
                    "Remote config updated — ${configDescription()}"
                is RemoteClientConfig.RefreshResult.Failed ->
                    "Remote config refresh failed: ${result.reason}. " +
                        "Keeping ${configDescription()}."
                RemoteClientConfig.RefreshResult.NotConfigured ->
                    "No remote config host set up yet — bundled config in use."
                RemoteClientConfig.RefreshResult.Disabled ->
                    "Remote config is off — bundled config in use."
                null -> "Remote config refresh failed — keeping current config."
            }
            refreshLocal()
            checkServices()
        }
    }

    fun checkServices() {
        viewModelScope.launch {
            _checkingServices.value = true
            _serviceStatus.value = runCatching {
                ServiceStatusChecker.checkAll(
                    probe = { url ->
                        withContext(Dispatchers.IO) {
                            runCatching {
                                val request = Request.Builder().url(url).get().build()
                                okHttp.newCall(request).execute().use { response ->
                                    if (response.isSuccessful || response.code in 300..399) {
                                        response.code
                                    } else {
                                        null
                                    }
                                }
                            }.getOrNull()
                        }
                    },
                    remoteConfig = remoteClientConfig,
                    resolutionHistory = { innerTubeClient.resolutionHistory() },
                )
            }.getOrNull()
            _checkingServices.value = false
        }
    }

    /** Resolve the self-test track through the whole chain. */
    fun runSelfTest() {
        viewModelScope.launch {
            _selfTestMessage.value = "Resolving self-test track…"
            val result = runCatching {
                innerTubeClient.getResolvedStream(SELF_TEST_VIDEO_ID)
            }.getOrNull()
            val resolved = result?.getOrNull()
            _selfTestMessage.value = if (resolved != null) {
                "Self-test OK — resolved via ${resolved.clientName} " +
                    "(${resolved.format.displayLabel()}). See the latest record below."
            } else {
                val reason = result?.exceptionOrNull()?.message
                    ?: "unknown error"
                "Self-test FAILED — $reason"
            }
            refreshLocal()
        }
    }

    fun setIpVersion(version: IpVersion) {
        viewModelScope.launch { preferencesStore.setIpVersion(version) }
    }

    fun setRemoteClientConfigEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferencesStore.setRemoteClientConfigEnabled(enabled)
            if (!enabled) {
                _refreshMessage.value =
                    "Remote config off — bundled config in use."
            }
        }
    }

    fun clearCrashLog() {
        CrashLog.clear(context)
        _crashLog.value = null
    }

    /** Copy the diagnostics report as plain text (X4). */
    fun copyReport(): Boolean {
        val report = buildReport()
        val clipboard = context.getSystemService(ClipboardManager::class.java)
            ?: return false
        clipboard.setPrimaryClip(
            ClipData.newPlainText("Octave diagnostics", report),
        )
        return true
    }

    private fun buildReport(): String = buildString {
        append("Octave diagnostics\n")
        append("App: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
        append(" — commit ${BuildConfig.GIT_COMMIT}, ${BuildConfig.BUILD_DATE}")
        append(", slice ${BuildConfig.SLICE_NAME}\n")
        append("Signing fingerprint: $signingFingerprint\n")
        append("Client config: ${configDescription()}\n")
        append("HTTP protocol: ${lastProtocol() ?: "—"}\n")
        _serviceStatus.value?.let { append("Services: ${it.summary}\n") }
        val latest = _resolutions.value.lastOrNull()
        if (latest != null) {
            append("Last resolve: ${latest.videoId} via ${latest.winnerClient}")
            append(" (${latest.winnerPass}")
            latest.winnerFormat?.let { append(", ${it.displayLabel()}") }
            append(")\n")
            for (attempt in latest.attempts) {
                append("  ${attempt.client}: ${attempt.result}")
                append(" (${attempt.pass}, ${attempt.durationMs} ms)")
                attempt.error?.let { append(" — $it") }
                append("\n")
            }
        } else {
            append("No resolutions recorded yet.\n")
        }
        append("Bluetooth: ${_bluetoothInfo.value}\n")
        append("Offload: ${audioOffloadInfo()}\n")
    }

    /**
     * Active Bluetooth audio device, best-effort. The codec is NOT
     * reported: Android's public SDK does not expose the active A2DP
     * codec to apps — `BluetoothA2dp.getCodecStatus` is a hidden
     * system API, absent from android.jar, so there is no honest
     * way to read it. The screen says so instead of guessing.
     */
    private suspend fun bluetoothAudioInfo(): String = withContext(Dispatchers.IO) {
        val audioManager = context.getSystemService(AudioManager::class.java)
            ?: return@withContext "Audio service unavailable"
        val devices = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            .filter { it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP }
        if (devices.isEmpty()) return@withContext "No Bluetooth audio device connected"
        val device = devices.first()
        val name = device.productName?.toString() ?: "Bluetooth device"
        "$name — codec not shown (Android does not expose the active " +
            "A2DP codec to apps)"
    }
}
