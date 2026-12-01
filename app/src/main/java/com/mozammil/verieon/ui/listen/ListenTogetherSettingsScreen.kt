package com.mozammil.verieon.ui.listen

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.mozammil.verieon.data.backend.VERIEON_BACKEND_BASE_URL
import com.mozammil.verieon.domain.listen.ListenTogetherSession
import com.mozammil.verieon.ui.common.SkinWashBackground

/**
 * Listen Together settings (Echo §9.8 #188–192, #196, 1 Dec 2026).
 *
 * Server URL override, join auto-approval (+ the host's pending
 * requests), host volume sync, smart resync, blocked users, and
 * the diagnostics log. Every row uses MaterialTheme tokens, so
 * all 10 skins restyle this screen with the rest of the app —
 * no hard-coded colours anywhere.
 *
 * The v2-gated rows (approval, volume sync, blocking) are
 * disabled — with the reason in plain words — until a v2 room
 * server has been seen. Nothing here is a fake toggle: a switch
 * that is off either works, or says why it cannot yet.
 */
@Composable
fun ListenTogetherSettingsScreen(
    onBack: () -> Unit = {},
    viewModel: ListenTogetherSettingsViewModel = hiltViewModel(),
    modifier: Modifier = Modifier,
) {
    val sessionState by viewModel.sessionState.collectAsState()
    val pendingApproval by viewModel.pendingApproval.collectAsState()
    val serverSupported by viewModel.serverExtrasSupported.collectAsState()
    val autoApprove by viewModel.autoApprove.collectAsState()
    val volumeSync by viewModel.volumeSync.collectAsState()
    val smartResync by viewModel.smartResync.collectAsState()
    val blockedNames by viewModel.blockedNames.collectAsState()
    val savedServerUrl by viewModel.savedServerUrl.collectAsState()
    val serverUrlInput by viewModel.serverUrlInput.collectAsState()
    val serverUrlMessage by viewModel.serverUrlMessage.collectAsState()
    val testResult by viewModel.testResult.collectAsState()
    val blockNameInput by viewModel.blockNameInput.collectAsState()
    val logEntries by viewModel.logEntries.collectAsState()

    val inRoom = sessionState as? ListenTogetherSession.State.InRoom
    val isHost = inRoom?.role == "host"

private enum class ListenTab(val label: String) {
    SERVER("Server"),
    JOIN("Join approval"),
    VOLUME("Volume sync"),
    RESYNC("Smart resync"),
    BLOCKED("Blocked users"),
    LOGS("Logs");
}
    var selectedTab by remember { mutableStateOf(ListenTab.SERVER) }

    Box(modifier = modifier.fillMaxSize()) {
        SkinWashBackground()
        Column(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier.padding(
                    horizontal = 20.dp,
                    top = 16.dp,
                    bottom = 8.dp,
                ),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.Filled.ArrowBack,
                            contentDescription = "Back",
                        )
                    }
                    Text(
                        text = "Listen Together settings",
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
            }
            ScrollableTabRow(
                selectedTabIndex = selectedTab.ordinal,
                edgePadding = 20.dp,
            ) {
                ListenTab.entries.forEach { tab ->
                    Tab(
                        selected = selectedTab == tab,
                        onClick = { selectedTab = tab },
                        text = { Text(tab.label) },
                    )
                }
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 16.dp),
            ) {
                when (selectedTab) {
                    ListenTab.SERVER -> {
            // ---- Server status (what the room server can do) ----
            Text(
                text = if (serverSupported) {
                    "Room server v2 — join approval, blocking and volume sync are available."
                } else {
                    "Room server v2 not seen yet — join approval, blocking and volume sync switch on by themselves once you join a room on the updated server."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (pendingApproval) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Waiting for the host to approve your join…",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            Spacer(modifier = Modifier.height(16.dp))

            // ---- Server ----
            LtSection(title = "Server") {
                Text(
                    text = "The relay your rooms run on. Leave it blank to use the Verieon backend.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = serverUrlInput ?: "",
                    onValueChange = { viewModel.setServerUrlInput(it) },
                    label = { Text("Server URL") },
                    placeholder = { Text(VERIEON_BACKEND_BASE_URL) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { viewModel.saveServerUrl() }) {
                        Text("Save")
                    }
                    OutlinedButton(onClick = { viewModel.testConnection() }) {
                        Text("Test connection")
                    }
                }
                serverUrlMessage?.let {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(it, style = MaterialTheme.typography.bodyMedium)
                }
                testResult?.let {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(it, style = MaterialTheme.typography.bodyMedium)
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Now using: ${savedServerUrl.ifBlank { VERIEON_BACKEND_BASE_URL }}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
                    }
                    ListenTab.JOIN -> {
            LtSection(title = "Join approval") {
                LtSwitchRow(
                    title = "Auto-approve joins",
                    subtitle = if (serverSupported) {
                        "Guests join instantly. Turn it off and every join waits for you to approve it here."
                    } else {
                        "Needs the room-server update (v2) — until then every join is instant."
                    },
                    checked = autoApprove,
                    enabled = serverSupported,
                    onCheckedChange = { viewModel.setAutoApprove(it) },
                )
                Spacer(modifier = Modifier.height(8.dp))
                if (inRoom == null || !isHost) {
                    Text(
                        text = "Join requests appear here while you host a room.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else if (inRoom.pendingRequests.isEmpty()) {
                    Text(
                        text = "No join requests waiting.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    for (request in inRoom.pendingRequests) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = request.name,
                                style = MaterialTheme.typography.bodyLarge,
                                modifier = Modifier.weight(1f),
                            )
                            Button(onClick = { viewModel.approveJoin(request.memberId) }) {
                                Text("Approve")
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            OutlinedButton(onClick = { viewModel.declineJoin(request.memberId) }) {
                                Text("Decline")
                            }
                        }
                    }
                }
            }
                    }
                    ListenTab.VOLUME -> {
            LtSection(title = "Volume sync") {
                LtSwitchRow(
                    title = "Sync volume with host",
                    subtitle = if (serverSupported) {
                        "As a guest, your volume follows the host's. Your own volume is saved when you join and restored when you leave."
                    } else {
                        "Needs the room-server update (v2)."
                    },
                    checked = volumeSync,
                    enabled = serverSupported,
                    onCheckedChange = { viewModel.setVolumeSync(it) },
                )
            }
                    }
                    ListenTab.RESYNC -> {
            LtSection(title = "Smart resync") {
                LtSwitchRow(
                    title = "Smart resync",
                    subtitle = "When a track changes, wait until your phone has actually buffered it before jumping to the room's position — instead of guessing with a fixed delay. Also tells the room when you are buffering.",
                    checked = smartResync,
                    enabled = true,
                    onCheckedChange = { viewModel.setSmartResync(it) },
                )
                if (inRoom != null && inRoom.bufferingMembers.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    val names = inRoom.members
                        .filter { it.id in inRoom.bufferingMembers }
                        .joinToString(", ") { it.name }
                    Text(
                        text = "Buffering now: ${names.ifBlank { "${inRoom.bufferingMembers.size} member(s)" }}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
                    }
                    ListenTab.BLOCKED -> {
            LtSection(title = "Blocked users") {
                Text(
                    text = if (serverSupported) {
                        "Blocked names cannot join your rooms, and are removed at once if they are already inside."
                    } else {
                        "Names are saved here now and enforced once the room server is updated (v2)."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = blockNameInput,
                        onValueChange = { viewModel.setBlockNameInput(it) },
                        label = { Text("Name to block") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(onClick = { viewModel.addBlockedName() }) {
                        Text("Block")
                    }
                }
                if (blockedNames.isEmpty()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Nobody blocked.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    for (name in blockedNames.sorted()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = name,
                                style = MaterialTheme.typography.bodyLarge,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(onClick = { viewModel.unblockName(name) }) {
                                Text("Unblock")
                            }
                        }
                    }
                }
            }
                    }
                    ListenTab.LOGS -> {
            LtSection(title = "Listen Together logs") {
                Text(
                    text = "What the room actually did — connects, sync decisions, requests, blocks, volume. Stays on this phone.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { viewModel.copyLog() }) {
                        Text("Copy log")
                    }
                    OutlinedButton(onClick = { viewModel.clearLog() }) {
                        Text("Clear")
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                if (logEntries.isEmpty()) {
                    Text(
                        text = "No room activity logged yet — join a room and it appears here.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    for (entry in logEntries.takeLast(50)) {
                        Text(
                            text = entry.formatted(),
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
                    }
                }
            }
        }
    }
}

@Composable
private fun LtSection(
    title: String,
    content: @Composable () -> Unit,
) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 4.dp, bottom = 6.dp),
    )
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
        ),
        shape = RoundedCornerShape(16.dp),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            content()
        }
    }
    Spacer(modifier = Modifier.height(16.dp))
}

@Composable
private fun LtSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.bodyLarge)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Switch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = onCheckedChange,
        )
    }
}
