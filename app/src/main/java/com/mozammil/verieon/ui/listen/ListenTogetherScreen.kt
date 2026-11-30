package com.mozammil.verieon.ui.listen

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ExitToApp
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardColors
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.mozammil.verieon.data.backend.ChartEntry
import com.mozammil.verieon.data.backend.RoomChatMessage
import com.mozammil.verieon.data.backend.RoomMember
import com.mozammil.verieon.data.backend.RoomQueueItem
import com.mozammil.verieon.domain.listen.ListenTogetherSession
import com.mozammil.verieon.ui.common.Artwork
import com.mozammil.verieon.ui.common.SkinWashBackground
import com.mozammil.verieon.ui.skin.LocalSkin

/**
 * Listen Together (integrations, 30 Nov 2026) — Echo-style room
 * list / create-join screen + the room itself (members, shared
 * queue, chat, reactions). No audio passes through the server:
 * every phone streams its own copy; the room only keeps everyone
 * on the same song at the same time.
 *
 * Redesign (1 Dec 2026): the first version read like a written
 * page — bare text rows, no structure. This version gives the
 * screen real visual structure: a now-playing hero card with
 * artwork, member rows with initial avatars and presence dots,
 * queue rows with artwork, chat as bubbles, reaction pills that
 * fit the screen. Functions are unchanged — only the visual design
 * moved. Cards follow the active skin (surface, accent, corner
 * shape) via LocalSkin: cut corners on Neon Grid, the skin's card
 * radius everywhere else.
 */
@Composable
fun ListenTogetherScreen(
    onBack: () -> Unit = {},
    onTrackClick: () -> Unit = {},
    viewModel: ListenTogetherViewModel = hiltViewModel(),
    modifier: Modifier = Modifier,
) {
    val sessionState by viewModel.sessionState.collectAsState()
    val accent = listenAccent()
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
                    Card(
                        colors = listenCardColors(),
                        shape = listenCardShape(),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                        ) {
                            CircularProgressIndicator(color = accent)
                            Spacer(modifier = Modifier.width(12.dp))
                            Text("Joining room ${state.code}…")
                        }
                    }
                }
                else -> {
                    LobbyContent(viewModel, onTrackClick)
                }
            }
        }
    }
}

/** Card shape for this screen: cut corners on Neon Grid, the skin's card radius everywhere else. */
@Composable
private fun listenCardShape(): Shape {
    val skin = LocalSkin.current
    return if (skin.key == "neon_grid") CutCornerShape(6.dp)
    else RoundedCornerShape(skin.cardRadiusDp.dp)
}

@Composable
private fun listenCardColors(): CardColors = CardDefaults.cardColors(
    containerColor = Color(LocalSkin.current.surfaceArgb),
)

@Composable
private fun listenAccent(): Color = Color(LocalSkin.current.accentArgb)

@Composable
private fun ListenSectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        modifier = modifier,
    )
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
    val accent = listenAccent()

    // Hero: people mark + one-line promise, centred.
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Surface(
            color = accent.copy(alpha = 0.16f),
            shape = CircleShape,
            modifier = Modifier.size(72.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Filled.People,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(36.dp),
                )
            }
        }
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = "One room, one song",
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "Listen in sync with friends — everyone hears the same " +
                "song at the same time on their own phone.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
    Spacer(modifier = Modifier.height(16.dp))

    if (!viewModel.listenEnabled) {
        Text(
            text = "Listen Together is turned off right now. Check back later.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error,
        )
        Spacer(modifier = Modifier.height(16.dp))
    }

    Card(
        colors = listenCardColors(),
        shape = listenCardShape(),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            OutlinedTextField(
                value = name,
                onValueChange = { viewModel.setName(it) },
                label = { Text("Your name") },
                placeholder = { Text("Guest") },
                singleLine = true,
                enabled = !busy,
                shape = RoundedCornerShape(12.dp),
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
                shape = RoundedCornerShape(12.dp),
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
        }
    }

    Spacer(modifier = Modifier.height(24.dp))
    ListenSectionTitle(text = "What everyone's listening to")
    Spacer(modifier = Modifier.height(4.dp))
    Text(
        text = "Most-played songs this week, across all Verieon listeners.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(modifier = Modifier.height(8.dp))
    if (chartsLoading) {
        CircularProgressIndicator(color = accent)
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
    val accent = listenAccent()
    Card(
        colors = listenCardColors(),
        shape = listenCardShape(),
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Artwork(
                url = null,
                videoId = entry.videoId,
                contentDescription = "Chart artwork",
                modifier = Modifier.size(48.dp),
                cornerRadiusDp = 8.dp,
            )
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = "$rank.",
                style = MaterialTheme.typography.titleMedium,
                color = accent,
                modifier = Modifier.width(28.dp),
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
                tint = accent,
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
    val accent = listenAccent()
    var chatText by remember { mutableStateOf("") }

    NowPlayingCard(state, viewModel, copied, isHost, accent)

    Spacer(modifier = Modifier.height(20.dp))
    ListenSectionTitle(text = "In this room (${state.members.size})")
    Spacer(modifier = Modifier.height(8.dp))
    Card(
        colors = listenCardColors(),
        shape = listenCardShape(),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(vertical = 4.dp)) {
            state.members.forEachIndexed { index, member ->
                MemberRow(member = member, accent = accent)
                if (index < state.members.lastIndex) {
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                    )
                }
            }
        }
    }

    Spacer(modifier = Modifier.height(20.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        ListenSectionTitle(
            text = "Shared queue (${state.queue.size})",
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
    Spacer(modifier = Modifier.height(8.dp))
    FilledTonalButton(
        onClick = { viewModel.addCurrentTrackToQueue() },
        colors = ButtonDefaults.filledTonalButtonColors(
            containerColor = accent.copy(alpha = 0.20f),
            contentColor = accent,
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Icon(
            imageVector = Icons.Filled.Add,
            contentDescription = null,
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text("Add the song I'm playing to the queue")
    }
    Spacer(modifier = Modifier.height(8.dp))
    if (state.queue.isEmpty()) {
        Card(
            colors = listenCardColors(),
            shape = listenCardShape(),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(
                    imageVector = Icons.Filled.MusicNote,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(28.dp),
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Queue is empty — add a song and the host can play it next.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        }
    } else {
        Card(
            colors = listenCardColors(),
            shape = listenCardShape(),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(vertical = 4.dp)) {
                state.queue.forEachIndexed { index, item ->
                    QueueRow(item = item, isHost = isHost, viewModel = viewModel)
                    if (index < state.queue.lastIndex) {
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                        )
                    }
                }
            }
        }
    }

    Spacer(modifier = Modifier.height(20.dp))
    ListenSectionTitle(text = "Chat")
    Spacer(modifier = Modifier.height(8.dp))
    if (state.chat.isEmpty()) {
        Card(
            colors = listenCardColors(),
            shape = listenCardShape(),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = "No messages yet — say hi to the room.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
            )
        }
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            state.chat.takeLast(20).forEach { message ->
                ChatBubble(
                    message = message,
                    isOwn = message.memberId == state.memberId,
                    accent = accent,
                )
            }
        }
    }
    Spacer(modifier = Modifier.height(12.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(
            value = chatText,
            onValueChange = { chatText = it },
            placeholder = { Text("Message the room…") },
            singleLine = true,
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier.weight(1f),
        )
        Spacer(modifier = Modifier.width(8.dp))
        FilledTonalIconButton(
            onClick = {
                viewModel.sendChat(chatText)
                chatText = ""
            },
            enabled = chatText.isNotBlank(),
            colors = IconButtonDefaults.filledTonalIconButtonColors(
                containerColor = accent.copy(alpha = 0.20f),
                contentColor = accent,
            ),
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
            OutlinedButton(
                onClick = { viewModel.sendReaction(emoji) },
                shape = RoundedCornerShape(50),
                contentPadding = PaddingValues(vertical = 8.dp),
                modifier = Modifier.weight(1f),
            ) {
                Text(text = emoji)
            }
        }
    }
    if (state.reactions.isNotEmpty()) {
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            state.reactions.takeLast(3).forEach { reaction ->
                Surface(
                    color = accent.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.weight(1f),
                ) {
                    Text(
                        text = "${reaction.name} ${reaction.emoji}",
                        style = MaterialTheme.typography.bodySmall,
                        color = accent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }
        }
    }
    Spacer(modifier = Modifier.height(16.dp))
}

/** The room hero: now-playing artwork + title + status, room code, host controls. */
@Composable
private fun NowPlayingCard(
    state: ListenTogetherSession.State.InRoom,
    viewModel: ListenTogetherViewModel,
    copied: Boolean,
    isHost: Boolean,
    accent: Color,
) {
    val track = state.track
    Card(
        colors = listenCardColors(),
        shape = listenCardShape(),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Artwork(
                    url = track?.thumbnailUrl,
                    videoId = track?.videoId,
                    contentDescription = "Now playing artwork",
                    modifier = Modifier.size(96.dp),
                    cornerRadiusDp = 12.dp,
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "NOW PLAYING",
                        style = MaterialTheme.typography.labelSmall.copy(
                            letterSpacing = 2.sp,
                        ),
                        color = accent,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = track?.title ?: "No song yet",
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = track?.artist?.takeIf { it.isNotBlank() }
                            ?: "The host picks one",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    StatusPill(status = state.status, accent = accent)
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
            )
            Spacer(modifier = Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    color = accent.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(8.dp),
                ) {
                    Text(
                        text = "Room ${state.code}",
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontFamily = FontFamily.Monospace,
                        ),
                        color = accent,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (isHost) "You are the host — you control playback"
                    else "Host controls playback",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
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
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Share link copied — verieon://listen-together/${state.code}",
                    style = MaterialTheme.typography.bodySmall,
                    color = accent,
                )
            }
            if (isHost) {
                Spacer(modifier = Modifier.height(12.dp))
                FilledTonalButton(
                    onClick = { viewModel.togglePlayback() },
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = accent.copy(alpha = 0.20f),
                        contentColor = accent,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(
                        imageVector = if (state.status == "playing") {
                            Icons.Filled.Pause
                        } else {
                            Icons.Filled.PlayArrow
                        },
                        contentDescription = null,
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        if (state.status == "playing") "Pause for everyone"
                        else "Play for everyone",
                    )
                }
            }
        }
    }
}

@Composable
private fun StatusPill(status: String, accent: Color) {
    val playing = status == "playing"
    Surface(
        color = accent.copy(alpha = 0.16f),
        shape = RoundedCornerShape(50),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(
                        if (playing) accent
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                    ),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = status.replaceFirstChar { it.uppercase() },
                style = MaterialTheme.typography.labelSmall,
                color = if (playing) accent
                else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun MemberRow(member: RoomMember, accent: Color) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box {
            Surface(
                color = accent.copy(alpha = 0.18f),
                shape = CircleShape,
                modifier = Modifier.size(40.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = member.name.firstOrNull()?.toString()?.uppercase()
                            ?: "?",
                        style = MaterialTheme.typography.titleMedium,
                        color = accent,
                    )
                }
            }
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(12.dp)
                    .clip(CircleShape)
                    .background(
                        if (member.connected) accent
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    .border(2.dp, Color(LocalSkin.current.surfaceArgb), CircleShape),
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = member.name,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = if (member.connected) "Listening now" else "Away",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (member.role == "host") {
            Surface(
                color = accent.copy(alpha = 0.18f),
                shape = RoundedCornerShape(50),
            ) {
                Text(
                    text = "HOST",
                    style = MaterialTheme.typography.labelSmall,
                    color = accent,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
        }
    }
}

@Composable
private fun QueueRow(
    item: RoomQueueItem,
    isHost: Boolean,
    viewModel: ListenTogetherViewModel,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Artwork(
            url = item.track.thumbnailUrl,
            videoId = item.track.videoId,
            contentDescription = "Queue artwork",
            modifier = Modifier.size(48.dp),
            cornerRadiusDp = 8.dp,
        )
        Spacer(modifier = Modifier.width(12.dp))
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
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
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

@Composable
private fun ChatBubble(message: RoomChatMessage, isOwn: Boolean, accent: Color) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (isOwn) Alignment.End else Alignment.Start,
    ) {
        Text(
            text = if (isOwn) "You" else message.name,
            style = MaterialTheme.typography.labelSmall,
            color = if (isOwn) accent
            else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp),
        )
        Surface(
            color = if (isOwn) accent.copy(alpha = 0.20f)
            else MaterialTheme.colorScheme.surfaceVariant,
            shape = RoundedCornerShape(
                topStart = 16.dp,
                topEnd = 16.dp,
                bottomStart = if (isOwn) 16.dp else 4.dp,
                bottomEnd = if (isOwn) 4.dp else 16.dp,
            ),
            modifier = Modifier.fillMaxWidth(0.8f),
        ) {
            Text(
                text = message.text,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            )
        }
    }
}
