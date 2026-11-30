package com.mozammil.verieon.ui.listen

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ExitToApp
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.mozammil.verieon.data.backend.ChartEntry
import com.mozammil.verieon.domain.listen.ListenTogetherSession
import com.mozammil.verieon.ui.common.SkinWashBackground

/**
 * Listen Together (integrations, 30 Nov 2026) — Echo-style room
 * list / create-join screen + the room itself (members, shared
 * queue, chat, reactions). No audio passes through the server:
 * every phone streams its own copy; the room only keeps everyone
 * on the same song at the same time.
 */
@Composable
fun ListenTogetherScreen(
    onBack: () -> Unit = {},
    onTrackClick: () -> Unit = {},
    viewModel: ListenTogetherViewModel = hiltViewModel(),
    modifier: Modifier = Modifier,
) {
    val sessionState by viewModel.sessionState.collectAsState()
    Box(modifier = modifier.fillMaxSize()) {
        SkinWashBackground()
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.Filled.ArrowBack,
                        contentDescription = "Back",
                    )
                }
                Text(
                    text = "Listen Together",
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            when (val state = sessionState) {
                is ListenTogetherSession.State.InRoom -> {
                    RoomContent(state, viewModel)
                }
                is ListenTogetherSession.State.Connecting -> {
                    Spacer(modifier = Modifier.height(32.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        CircularProgressIndicator()
                        Spacer(modifier = Modifier.width(12.dp))
                        Text("Joining room ${state.code}…")
                    }
                }
                else -> {
                    LobbyContent(viewModel, onTrackClick)
                }
            }
        }
    }
}

@Composable
private fun LobbyContent(
    viewModel: ListenTogetherViewModel,
    onTrackClick: () -> Unit,
) {
    val name by viewModel.name.collectAsState()
    val code by viewModel.codeInput.collectAsState()
    val busy by viewModel.busy.collectAsState()
    val error by viewModel.error.collectAsState()
    val charts by viewModel.charts.collectAsState()
    val chartsLoading by viewModel.chartsLoading.collectAsState()
    val hasStoredToken by viewModel.hasStoredToken.collectAsState()

    Text(
        text = "Listen in sync with friends — one room, one song, " +
            "everyone hears it at the same time on their own phone.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(modifier = Modifier.height(16.dp))

    if (!viewModel.listenEnabled) {
        Text(
            text = "Listen Together is turned off right now. Check back later.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error,
        )
        Spacer(modifier = Modifier.height(16.dp))
    }

    OutlinedTextField(
        value = name,
        onValueChange = { viewModel.setName(it) },
        label = { Text("Your name") },
        placeholder = { Text("Guest") },
        singleLine = true,
        enabled = !busy,
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(modifier = Modifier.height(12.dp))
    OutlinedTextField(
        value = code,
        onValueChange = { viewModel.setCodeInput(it) },
        label = { Text("Room code") },
        placeholder = { Text("6 letters, e.g. VDV9DN") },
        singleLine = true,
        enabled = !busy,
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(modifier = Modifier.height(12.dp))

    Button(
        onClick = { viewModel.createRoom() },
        enabled = !busy && viewModel.listenEnabled,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(if (busy) "Working…" else "Create a room")
    }
    Spacer(modifier = Modifier.height(8.dp))
    Row(modifier = Modifier.fillMaxWidth()) {
        Button(
            onClick = { viewModel.joinRoom() },
            enabled = !busy && code.length == 6 && viewModel.listenEnabled,
            modifier = Modifier.weight(1f),
        ) {
            Text("Join room")
        }
        if (hasStoredToken) {
            Spacer(modifier = Modifier.width(8.dp))
            OutlinedButton(
                onClick = { viewModel.rejoinRoom() },
                enabled = !busy,
                modifier = Modifier.weight(1f),
            ) {
                Text("Rejoin $code")
            }
        }
    }

    error?.let {
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = it,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error,
        )
    }

    Spacer(modifier = Modifier.height(24.dp))
    Text(text = "What everyone's listening to", style = MaterialTheme.typography.titleMedium)
    Spacer(modifier = Modifier.height(4.dp))
    Text(
        text = "Most-played songs this week, across all Verieon listeners.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(modifier = Modifier.height(8.dp))
    if (chartsLoading) {
        CircularProgressIndicator()
    } else if (charts.isEmpty()) {
        Text(
            text = "No plays counted yet — be the first to play something.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    } else {
        charts.forEachIndexed { index, entry ->
            ChartRow(index + 1, entry) {
                viewModel.playChartSong(entry)
                onTrackClick()
            }
            Spacer(modifier = Modifier.height(4.dp))
        }
    }
    Spacer(modifier = Modifier.height(16.dp))
}

@Composable
private fun ChartRow(rank: Int, entry: ChartEntry, onClick: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface,
        ),
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "$rank.",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.width(32.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = entry.title,
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${entry.streams} plays",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(
                imageVector = Icons.Filled.PlayArrow,
                contentDescription = "Play",
            )
        }
    }
}

@Composable
private fun RoomContent(
    state: ListenTogetherSession.State.InRoom,
    viewModel: ListenTogetherViewModel,
) {
    val copied by viewModel.copied.collectAsState()
    val isHost = state.role == "host"
    var chatText by remember { mutableStateOf("") }

    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface,
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = "Room ${state.code}", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = if (isHost) "You are the host — you control playback"
                        else "Host controls playback",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = { viewModel.copyShareLink() }) {
                    Icon(
                        imageVector = Icons.Filled.ContentCopy,
                        contentDescription = "Copy share link",
                    )
                }
                IconButton(onClick = { viewModel.leaveRoom() }) {
                    Icon(
                        imageVector = Icons.Filled.ExitToApp,
                        contentDescription = "Leave room",
                    )
                }
            }
            if (copied) {
                Text(
                    text = "Share link copied — verieon://listen-together/${state.code}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = state.track?.let { "${it.title} — ${it.artist}" }
                    ?: "No song yet — the host picks one",
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = state.status.replaceFirstChar { it.uppercase() },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (isHost) {
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(onClick = { viewModel.togglePlayback() }) {
                    Text(if (state.status == "playing") "Pause for everyone" else "Play for everyone")
                }
            }
        }
    }

    Spacer(modifier = Modifier.height(16.dp))
    Text(
        text = "In this room (${state.members.size})",
        style = MaterialTheme.typography.titleMedium,
    )
    Spacer(modifier = Modifier.height(4.dp))
    state.members.forEach { member ->
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = if (member.connected) "● " else "○ ",
                color = if (member.connected) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = member.name,
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.weight(1f),
            )
            if (member.role == "host") {
                Text(
                    text = "HOST",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }

    Spacer(modifier = Modifier.height(16.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = "Shared queue (${state.queue.size})",
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.weight(1f),
        )
        if (isHost && state.queue.isNotEmpty()) {
            IconButton(onClick = { viewModel.clearQueue() }) {
                Icon(
                    imageVector = Icons.Filled.Delete,
                    contentDescription = "Clear queue",
                )
            }
        }
    }
    OutlinedButton(
        onClick = { viewModel.addCurrentTrackToQueue() },
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text("Add the song I'm playing to the queue")
    }
    Spacer(modifier = Modifier.height(8.dp))
    if (state.queue.isEmpty()) {
        Text(
            text = "Queue is empty — add a song and the host can play it next.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    } else {
        state.queue.forEach { item ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.track.title,
                        style = MaterialTheme.typography.bodyLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${item.track.artist} • added by ${item.addedByName}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (isHost) {
                    IconButton(onClick = { viewModel.playQueueItem(item.id) }) {
                        Icon(
                            imageVector = Icons.Filled.PlayArrow,
                            contentDescription = "Play this next",
                        )
                    }
                    IconButton(onClick = { viewModel.removeQueueItem(item.id) }) {
                        Icon(
                            imageVector = Icons.Filled.Delete,
                            contentDescription = "Remove",
                        )
                    }
                }
            }
        }
    }

    Spacer(modifier = Modifier.height(16.dp))
    Text(text = "Chat", style = MaterialTheme.typography.titleMedium)
    Spacer(modifier = Modifier.height(4.dp))
    if (state.chat.isEmpty()) {
        Text(
            text = "No messages yet — say hi to the room.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    } else {
        state.chat.takeLast(20).forEach { message ->
            Text(
                text = "${message.name}: ${message.text}",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 2.dp),
            )
        }
    }
    Spacer(modifier = Modifier.height(8.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(
            value = chatText,
            onValueChange = { chatText = it },
            placeholder = { Text("Message the room…") },
            singleLine = true,
            modifier = Modifier.weight(1f),
        )
        Spacer(modifier = Modifier.width(8.dp))
        IconButton(
            onClick = {
                viewModel.sendChat(chatText)
                chatText = ""
            },
            enabled = chatText.isNotBlank(),
        ) {
            Icon(
                imageVector = Icons.Filled.Send,
                contentDescription = "Send",
            )
        }
    }
    Spacer(modifier = Modifier.height(12.dp))
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        listOf("🔥", "❤️", "🎵", "👏", "😢").forEach { emoji ->
            OutlinedButton(onClick = { viewModel.sendReaction(emoji) }) {
                Text(text = emoji)
            }
        }
    }
    if (state.reactions.isNotEmpty()) {
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = state.reactions.takeLast(3).joinToString("  ") {
                "${it.name} ${it.emoji}"
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    Spacer(modifier = Modifier.height(16.dp))
}
