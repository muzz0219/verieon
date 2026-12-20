package com.mozammil.verieon.ui.pcsync

import android.app.Activity
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mozammil.verieon.domain.pcsync.PcLibrarySnapshot
import com.mozammil.verieon.domain.pcsync.PcPairing
import com.mozammil.verieon.domain.pcsync.PcSyncProtocol
import com.mozammil.verieon.domain.pcsync.PcSyncSender
import com.mozammil.verieon.ui.theme.DesignTokens
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Sync to PC (20 Dec 2026, boss order): scan the QR code shown by the
 * Verieon PC app (or type the PC address + 6-digit code), approve in a
 * dialog that names the PC and exactly what will be sent, then the
 * library (liked, playlists, history) goes to that PC over home Wi-Fi.
 * Nothing is sent before the approval tap. Playback untouched.
 */
sealed interface PcSyncState {
    data object Idle : PcSyncState
    data class Confirm(val pairing: PcPairing, val snapshot: PcLibrarySnapshot) : PcSyncState
    data object Sending : PcSyncState
    data class Done(val message: String) : PcSyncState
    data class Error(val message: String) : PcSyncState
}

@HiltViewModel
class PcSyncViewModel @Inject constructor(
    private val sender: PcSyncSender,
) : ViewModel() {

    private val _state = MutableStateFlow<PcSyncState>(PcSyncState.Idle)
    val state: StateFlow<PcSyncState> = _state.asStateFlow()

    fun onQrScanned(text: String?) {
        if (text.isNullOrBlank()) return // user backed out of the scanner
        PcSyncProtocol.parseQr(text).fold(
            onSuccess = { prepare(it) },
            onFailure = { _state.value = PcSyncState.Error(it.message.orEmpty()) },
        )
    }

    fun onManual(address: String, code: String) {
        PcSyncProtocol.manualPairing(address, code).fold(
            onSuccess = { prepare(it) },
            onFailure = { _state.value = PcSyncState.Error(it.message.orEmpty()) },
        )
    }

    private fun prepare(pairing: PcPairing) {
        // One scan = connect (boss order): no approval step in between.
        _state.value = PcSyncState.Sending
        viewModelScope.launch {
            runCatching { sender.snapshot() }.fold(
                onSuccess = { snap ->
                    sender.send(pairing, snap).fold(
                        onSuccess = { _state.value = PcSyncState.Done(it) },
                        onFailure = { _state.value = PcSyncState.Error(it.message.orEmpty()) },
                    )
                },
                onFailure = {
                    _state.value = PcSyncState.Error(
                        "Could not read your library. Try again.",
                    )
                },
            )
        }
    }

    fun confirmSend() {
        val confirm = _state.value as? PcSyncState.Confirm ?: return
        _state.value = PcSyncState.Sending
        viewModelScope.launch {
            sender.send(confirm.pairing, confirm.snapshot).fold(
                onSuccess = { _state.value = PcSyncState.Done(it) },
                onFailure = { _state.value = PcSyncState.Error(it.message.orEmpty()) },
            )
        }
    }

    fun dismiss() {
        _state.value = PcSyncState.Idle
    }
}

@Composable
fun PcSyncScreen(
    onBack: () -> Unit = {},
    modifier: Modifier = Modifier,
    viewModel: PcSyncViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsState()
    var address by rememberSaveable { mutableStateOf("") }
    var code by rememberSaveable { mutableStateOf("") }

    val context = LocalContext.current
    val scanner = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            viewModel.onQrScanned(
                result.data?.getStringExtra(QrScannerActivity.EXTRA_RESULT),
            )
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = DesignTokens.ScreenPadding, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(DesignTokens.SectionGap),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.Filled.ArrowBack, contentDescription = "Back")
            }
            Icon(Icons.Filled.Computer, contentDescription = null)
            Spacer(modifier = Modifier.padding(horizontal = 4.dp))
            Text(
                text = "Sync to PC",
                style = MaterialTheme.typography.titleLarge,
            )
        }
        Text(
            "Open Verieon on your PC, tap Sync, and scan the QR code it " +
                "shows. Your liked songs, playlists and history are sent " +
                "to that PC over your home Wi-Fi — nothing leaves your " +
                "network, and nothing is sent until you approve it here. " +
                "Phone and PC must be on the same Wi-Fi router — if the laptop is on this phone's hotspot, the phone may block the connection; then use the PC app's Google login sync instead.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Button(
            onClick = {
                scanner.launch(Intent(context, QrScannerActivity::class.java))
            },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Icon(Icons.Filled.QrCodeScanner, contentDescription = null)
            Spacer(modifier = Modifier.padding(horizontal = 4.dp))
            Text("Scan PC QR code")
        }

        Text(
            "No camera? Type it instead — the address and 6-digit code " +
                "are shown under the QR code on the PC.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedTextField(
            value = address,
            onValueChange = { address = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("PC address (e.g. 192.168.1.5:54321)") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
        )
        OutlinedTextField(
            value = code,
            onValueChange = { code = it.filter(Char::isDigit).take(6) },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("6-digit code") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
        )
        OutlinedButton(
            onClick = { viewModel.onManual(address, code) },
            enabled = address.isNotBlank() && code.length == 6,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text("Connect with code")
        }

        when (val s = state) {
            is PcSyncState.Sending -> Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                CircularProgressIndicator()
                Text("Connecting to your PC… keep this screen open. On a phone hotspot this can take a few seconds.")
            }
            is PcSyncState.Done -> Text(
                s.message,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.primary,
            )
            is PcSyncState.Error -> Text(
                s.message,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.error,
            )
            else -> Spacer(modifier = Modifier.height(4.dp))
        }
    }

    val confirm = state as? PcSyncState.Confirm
    if (confirm != null) {
        val snap = confirm.snapshot
        AlertDialog(
            onDismissRequest = { viewModel.dismiss() },
            title = { Text("Send library to this PC?") },
            text = {
                Text(
                    "PC address: ${confirm.pairing.hostLabel}\n\n" +
                        "This sends:\n" +
                        "• ${snap.liked.size} liked songs\n" +
                        "• ${snap.playlists.size} playlists " +
                        "(${snap.playlistSongCount} songs)\n" +
                        "• ${snap.history.size} history songs\n\n" +
                        "Only song names and artists — no password, no account. " +
                        "Send only if this is your PC showing the code.",
                )
            },
            confirmButton = {
                TextButton(onClick = { viewModel.confirmSend() }) { Text("Send") }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.dismiss() }) { Text("Cancel") }
            },
        )
    }
}
