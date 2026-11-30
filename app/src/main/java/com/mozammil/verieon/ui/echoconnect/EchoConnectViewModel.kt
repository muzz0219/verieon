package com.mozammil.verieon.ui.echoconnect

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mozammil.verieon.data.local.EchoPairedDeviceEntity
import com.mozammil.verieon.data.local.EchoSyncLogEntity
import com.mozammil.verieon.domain.connect.EchoConnectManager
import com.mozammil.verieon.domain.connect.EchoConnectProtocol
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Echo Connect screen state (1 Dec 2026).
 *
 * Everything here is a live read of [EchoConnectManager] — the
 * pairing code, the server state, the paired list and the sync log
 * are never invented in the UI. Discovery runs only while this
 * screen is open (started here, stopped in [onCleared]).
 */
@HiltViewModel
class EchoConnectViewModel @Inject constructor(
    private val manager: EchoConnectManager,
) : ViewModel() {

    val serverRunning: StateFlow<Boolean> = manager.serverRunning
    val lanAddress: StateFlow<String?> = manager.lanAddress
    val pairingCode: StateFlow<String> = manager.pairingCode
    val codeExpiresAt: StateFlow<Long> = manager.codeExpiresAt
    val discoveredDevices = manager.discoveredDevices
    val nsdError = manager.nsdError
    val syncInProgress: StateFlow<Boolean> = manager.syncInProgress
    val lastSyncSummary = manager.lastSyncSummary

    val pairedDevices: StateFlow<List<EchoPairedDeviceEntity>> =
        manager.pairedDevices.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val syncLog: StateFlow<List<EchoSyncLogEntity>> =
        manager.syncLog.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val lanSyncEnabled: StateFlow<Boolean> =
        manager.lanSyncEnabled.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    /** One-shot message after a pair attempt (shown once, then cleared). */
    private val _pairResult = MutableStateFlow<String?>(null)
    val pairResult: StateFlow<String?> = _pairResult.asStateFlow()

    init {
        manager.startDiscovery()
    }

    override fun onCleared() {
        manager.stopDiscovery()
        super.onCleared()
    }

    fun startServer() = manager.startServer()

    fun stopServer() = manager.stopServer()

    fun setLanSyncEnabled(enabled: Boolean) {
        viewModelScope.launch { manager.setLanSyncEnabled(enabled) }
    }

    fun regenerateCode() = manager.regenerateCode()

    fun forceSync() {
        viewModelScope.launch { manager.forceSync("MANUAL") }
    }

    fun unpair(deviceId: String) {
        viewModelScope.launch { manager.unpair(deviceId) }
    }

    fun clearLog() {
        viewModelScope.launch { manager.clearLog() }
    }

    fun pairWith(host: String, code: String) {
        val (cleanHost, port) = parseHostPort(host)
        viewModelScope.launch {
            val (_, message) = manager.pairWithPeer(cleanHost, port, code.trim())
            _pairResult.value = message
        }
    }

    fun clearPairResult() {
        _pairResult.value = null
    }

    companion object {
        /** "192.168.1.5" -> ("192.168.1.5", 4691); "192.168.1.5:4691" -> ("192.168.1.5", 4691). */
        fun parseHostPort(input: String): Pair<String, Int> {
            val clean = input.trim()
                .removePrefix("http://").removePrefix("https://")
                .substringBefore("/").trim()
            val lastColon = clean.lastIndexOf(':')
            if (lastColon > 0) {
                val port = clean.substring(lastColon + 1).toIntOrNull()
                if (port != null) return clean.substring(0, lastColon) to port
            }
            return clean to EchoConnectProtocol.PORT
        }
    }
}
