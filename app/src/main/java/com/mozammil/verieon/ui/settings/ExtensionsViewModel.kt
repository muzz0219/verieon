package com.mozammil.verieon.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mozammil.verieon.data.integrations.ExtensionAudioResolver
import com.mozammil.verieon.data.integrations.ExtensionServer
import com.mozammil.verieon.data.integrations.ExtensionServersCodec
import com.mozammil.verieon.data.local.PreferencesStore
import com.mozammil.verieon.model.AudioQuality
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Extensions screen state (Integrations leftover, 1 Dec 2026 —
 * Echo settings #333–338).
 *
 * What is real here: "Prefer Extension Audio" really routes
 * playback through the configured servers first (with YouTube as
 * the fallback), the preferred-server choice really picks which
 * server is tried first, and "Best available" really changes
 * format selection (every client is tried, the highest-bitrate
 * audio-only stream wins). What is NOT built, said plainly on the
 * screen: installing an extension from a repository URL (#336) —
 * Verieon never downloads or runs extension code, so there is no
 * extension-install system; a server that answers the documented
 * /stream call is the supported way to add high-quality audio.
 * And there is no lossless toggle that pretends YouTube serves
 * lossless audio: YouTube does not, so the screen says so.
 */
@HiltViewModel
class ExtensionsViewModel @Inject constructor(
    private val preferencesStore: PreferencesStore,
    private val extensionAudioResolver: ExtensionAudioResolver,
) : ViewModel() {

    val preferExtensionAudio: StateFlow<Boolean> =
        preferencesStore.preferExtensionAudio.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = false,
        )

    val servers: StateFlow<List<ExtensionServer>> =
        preferencesStore.extensionServersJson
            .map { ExtensionServersCodec.decode(it) }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000),
                initialValue = emptyList(),
            )

    val preferredServerId: StateFlow<String?> =
        preferencesStore.extensionPreferredServerId.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = null,
        )

    val lastAttempt: StateFlow<String> =
        preferencesStore.extensionLastAttempt.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = "",
        )

    /** Stream quality (High / Auto / Best available). */
    val audioQuality: StateFlow<AudioQuality> =
        preferencesStore.audioQuality.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = AudioQuality.HIGH,
        )

    /** "Test connection" results, keyed by server id. */
    private val _testResults = MutableStateFlow<Map<String, String>>(emptyMap())
    val testResults: StateFlow<Map<String, String>> = _testResults

    /** Server ids currently being tested (shows "Testing…"). */
    private val _testing = MutableStateFlow<Set<String>>(emptySet())
    val testing: StateFlow<Set<String>> = _testing

    /** The add-server form's validation error, if any. */
    private val _addError = MutableStateFlow<String?>(null)
    val addError: StateFlow<String?> = _addError

    fun setPreferExtensionAudio(enabled: Boolean) {
        viewModelScope.launch {
            preferencesStore.setPreferExtensionAudio(enabled)
        }
    }

    fun setAudioQuality(quality: AudioQuality) {
        viewModelScope.launch {
            preferencesStore.setAudioQuality(quality)
        }
    }

    fun setPreferredServer(id: String?) {
        viewModelScope.launch {
            preferencesStore.setExtensionPreferredServerId(id)
        }
    }

    /** Add a server by name + endpoint URL (Echo #335). */
    fun addServer(name: String, endpoint: String) {
        val cleanName = name.trim()
        val cleanEndpoint = ExtensionServersCodec.normalizeEndpoint(endpoint)
        if (cleanName.isEmpty()) {
            _addError.value = "Give the server a name."
            return
        }
        if (!ExtensionServersCodec.isValidEndpoint(cleanEndpoint)) {
            _addError.value = "That is not an http(s) address — " +
                "it needs to look like https://example.com."
            return
        }
        viewModelScope.launch {
            val current = ExtensionServersCodec.decode(
                preferencesStore.extensionServersJson.first(),
            )
            if (current.any {
                    ExtensionServersCodec.normalizeEndpoint(it.endpoint) ==
                        cleanEndpoint
                }
            ) {
                _addError.value = "That server is already added."
                return@launch
            }
            _addError.value = null
            preferencesStore.setExtensionServersJson(
                ExtensionServersCodec.encode(
                    current + ExtensionServer(
                        id = ExtensionServersCodec.newId(),
                        name = cleanName,
                        endpoint = cleanEndpoint,
                        enabled = true,
                    ),
                ),
            )
        }
    }

    /** Remove a server (Echo #337). Also clears it as preferred. */
    fun removeServer(id: String) {
        viewModelScope.launch {
            val current = ExtensionServersCodec.decode(
                preferencesStore.extensionServersJson.first(),
            )
            preferencesStore.setExtensionServersJson(
                ExtensionServersCodec.encode(current.filter { it.id != id }),
            )
            if (preferencesStore.extensionPreferredServerId.first() == id) {
                preferencesStore.setExtensionPreferredServerId(null)
            }
            _testResults.value = _testResults.value - id
        }
    }

    /** Enable / disable one server (Echo #337). */
    fun setServerEnabled(id: String, enabled: Boolean) {
        viewModelScope.launch {
            val current = ExtensionServersCodec.decode(
                preferencesStore.extensionServersJson.first(),
            )
            val updated = current.map {
                if (it.id == id) it.copy(enabled = enabled) else it
            }
            preferencesStore.setExtensionServersJson(
                ExtensionServersCodec.encode(updated),
            )
        }
    }

    /** Check one server answers at all (reachability, not quality). */
    fun testServer(server: ExtensionServer) {
        viewModelScope.launch {
            _testing.value = _testing.value + server.id
            val result = extensionAudioResolver.testConnection(server)
            _testing.value = _testing.value - server.id
            _testResults.value = _testResults.value + (
                server.id to result.fold(
                    onSuccess = { it },
                    onFailure = {
                        "“${server.name}” did not answer — " +
                            "check the address and that the server is running."
                    },
                )
                )
        }
    }
}
