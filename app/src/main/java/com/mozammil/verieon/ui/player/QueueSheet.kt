package com.mozammil.verieon.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.ThumbDown
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import com.mozammil.verieon.ui.common.VerieonBottomSheet
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.mozammil.verieon.model.Track
import com.mozammil.verieon.ui.cassette.CassetteQueueRow
import com.mozammil.verieon.ui.cassette.CassetteTokens
import com.mozammil.verieon.ui.cleanlight.CleanLightQueueRow
import com.mozammil.verieon.ui.cleanlight.CleanLightTokens
import com.mozammil.verieon.ui.common.SongRow
import com.mozammil.verieon.ui.concert.ConcertQueueRow
import com.mozammil.verieon.ui.concert.ConcertTokens
import com.mozammil.verieon.ui.deck.DeckFlickCard
import com.mozammil.verieon.ui.deck.DeckQueueRow
import com.mozammil.verieon.ui.deck.DeckTokens
import com.mozammil.verieon.ui.deck.FlickAction
import com.mozammil.verieon.ui.deck.FlickAxis
import com.mozammil.verieon.ui.deck.FlickSurface
import com.mozammil.verieon.ui.neon.NeonQueueRow
import com.mozammil.verieon.ui.frost.FrostQueueRow
import com.mozammil.verieon.ui.frost.FrostTokens
import com.mozammil.verieon.ui.orbit.OrbitQueueRow
import com.mozammil.verieon.ui.waveform.WaveformQueueRow
import com.mozammil.verieon.ui.theme.DesignTokens
import com.mozammil.verieon.ui.vinyl.VinylQueueRow
import com.mozammil.verieon.ui.vinyl.VinylTokens
import kotlinx.coroutines.launch

/**
 * Hotfix 2.2 — the full queue inside the player sheet (Echo parity,
 * behaviour only): the current track clearly highlighted, the up-next
 * list, drag to reorder (long-press the handle), remove any item,
 * a menu with Clear + Save as playlist, tap any item to jump to it.
 *
 * The rows are the shared [SongRow] (artist • duration, separated —
 * the row layout itself belongs to the search work; this sheet only
 * composes it). Drag is hand-rolled — no reorder library in the
 * build — with the standard long-press-drag pattern: the dragged row
 * follows the finger, crossing another row's middle swaps them via
 * [onMove], and the list auto-scrolls near the edges.
 *
 * Echo Brain injected tracks (AI marks in the queue) are a Stage 3.1
 * feature and are NOT part of this sheet.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QueueSheet(
    queue: List<Track>,
    currentIndex: Int,
    accentColor: Color,
    aurora: Boolean = false,
    /**
     * Queue rebuild (30 Nov 2026): whether the current track is
     * actually playing — the now-playing row's indicator bars show
     * it, so the highlight alone never claims a paused track is
     * playing.
     */
    isPlaying: Boolean = false,
    /**
     * Brain-injected tracks (queue-echo-rea.md §4): these rows
     * carry a small "AI pick" mark in every skin.
     */
    aiTrackIds: Set<String> = emptySet(),
    /**
     * Redesign Stage 3: the skin key picks the row style — Orbit
     * (circular art + gold bar) or Deck (stack of cards with the
     * four-way flick). Stage 4: Vinyl (disc-art cards stamped NOW
     * SPINNING) and Cassette (dashed track-list rows labelled NOW
     * PLAYING • SIDE A). Any other key keeps the Stage 1/2 rows.
     */
    skinKey: String = "aurora",
    onPlayAt: (Int) -> Unit,
    onMove: (Int, Int) -> Unit,
    onRemove: (Int) -> Unit,
    onClear: () -> Unit,
    onSaveAsPlaylist: (String) -> Unit,
    onDismiss: () -> Unit,
    /**
     * Queue rebuild (30 Nov 2026): "Not Interested" on a queued
     * track — writes the Brain exclusion and removes the track.
     * Defaulted so older call sites keep compiling.
     */
    onNotInterested: (Track) -> Unit = {},
    /**
     * Redesign Stage 3, Deck: flick-up on the current row likes
     * the playing track. Defaulted so older call sites keep
     * compiling.
     */
    onToggleLike: () -> Unit = {},
) {
    var showMenu by remember { mutableStateOf(false) }
    var showSaveDialog by remember { mutableStateOf(false) }
    var playlistName by remember { mutableStateOf("Verieon queue") }

    // Drag state, hoisted so the dragged row's offset survives the
    // recomposition that follows every swap.
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var draggedIndex by remember { mutableStateOf<Int?>(null) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }

    // Organisation pass, Q1: "Up next" counts the songs still to
    // come, not the current track as well.
    val remainingCount = if (currentIndex in queue.indices) {
        queue.size - currentIndex - 1
    } else {
        queue.size
    }

    val isOrbit = skinKey == "orbit"
    val isDeck = skinKey == "deck"
    val isVinyl = skinKey == "vinyl_flow"
    val isCassette = skinKey == "retro_cassette"
    val isConcert = skinKey == "concert_stage"
    val isNeon = skinKey == "neon_grid"
    val isWaveform = skinKey == "waveform_live"
    val isCleanLight = skinKey == "clean_light"
    val isFrost = skinKey == "frost"
    // Polish build (30 Nov 2026): the shared VerieonBottomSheet —
    // full-expand state, drag handle, spring entrance — never a
    // bare ModalBottomSheet that pops in dead. The per-skin frosted
    // container colour is unchanged.
    VerieonBottomSheet(
        onDismissRequest = onDismiss,
        // Redesign Stage 2, Aurora: the queue slides up as a
        // frosted glass sheet over the aurora, not an opaque card.
        // Stage 3: Orbit gets near-black, Deck gets felt.
        // Stage 4: Vinyl gets warm dark, Cassette gets dark brown.
        // Stage 4: Concert gets dark red.
        // Stage 4: Clean Light gets charcoal, Frost gets dark blue.
        containerColor = when {
            aurora -> Color(0xFF1D1A24).copy(alpha = 0.82f)
            isOrbit -> Color(0xFF0B0910).copy(alpha = 0.95f)
            isDeck -> Color(0xFF101014).copy(alpha = 0.95f)
            isVinyl -> Color(0xFF0B0F14).copy(alpha = 0.95f)
            isCassette -> Color(0xFF14100B).copy(alpha = 0.95f)
            isConcert -> Color(0xFF120B0B).copy(alpha = 0.95f)
            isNeon -> Color(0xFF0A0A12).copy(alpha = 0.95f)
            isWaveform -> Color(0xFF0B1210).copy(alpha = 0.95f)
            isCleanLight -> Color(0xFF1A1A1E).copy(alpha = 0.95f)
            isFrost -> Color(0xFF0E1216).copy(alpha = 0.95f)
            else -> androidx.compose.material3.MaterialTheme.colorScheme.surface
        },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Up next",
                style = MaterialTheme.typography.titleLarge,
            )
            Text(
                text = if (queue.isEmpty()) "" else " · $remainingCount songs",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.weight(1f))
            IconButton(onClick = { showMenu = true }) {
                Icon(
                    imageVector = Icons.Default.MoreVert,
                    contentDescription = "Queue options",
                )
            }
            DropdownMenu(
                expanded = showMenu,
                onDismissRequest = { showMenu = false },
            ) {
                DropdownMenuItem(
                    text = { Text("Save as playlist") },
                    onClick = {
                        showMenu = false
                        playlistName = "Verieon queue"
                        showSaveDialog = true
                    },
                    enabled = queue.isNotEmpty(),
                )
                DropdownMenuItem(
                    text = { Text("Clear queue") },
                    onClick = {
                        showMenu = false
                        onClear()
                    },
                    enabled = queue.isNotEmpty(),
                )
            }
        }

        if (queue.isEmpty()) {
            Text(
                text = "Nothing queued yet — play a song from search or " +
                    "your library and the next songs will appear here.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
            )
        } else {
            Text(
                text = when {
                    // Organisation pass, Q2: the old hint described
                    // the player ring, not this sheet — in the sheet,
                    // reorder is the long-press handle / ↑ ↓ buttons.
                    isOrbit -> "Tap a song to jump to it · long-press the handle or the ↑ ↓ buttons to reorder"
                    isDeck -> "Flick right for Play next · left to remove · " +
                        "long-press the handle or the ↑ ↓ buttons to reorder"
                    isVinyl -> "Tap a song to jump to it · the current disc is " +
                        "stamped NOW SPINNING · long-press the handle or the ↑ ↓ buttons to reorder"
                    isCassette -> "Tap a song to jump to it · the current track is " +
                        "labelled NOW PLAYING • SIDE A · long-press the handle or the ↑ ↓ buttons to reorder"
                    isConcert -> "Tap a song to jump to it · long-press the handle or the ↑ ↓ buttons to reorder"
                    isNeon -> "Tap a song to jump to it · long-press the handle or the ↑ ↓ buttons to reorder"
                    isWaveform -> "Tap a song to jump to it · long-press the handle or the ↑ ↓ buttons to reorder"
                    isCleanLight -> "Tap a song to jump to it · long-press the handle or the ↑ ↓ buttons to reorder"
                    isFrost -> "Tap a song to jump to it · long-press the handle or the ↑ ↓ buttons to reorder"
                    else -> "Tap a song to jump to it · long-press the handle or the ↑ ↓ buttons to reorder"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
            )
            LazyColumn(
                state = listState,
                // Redesign Stage 3, Deck: real 12 dp gaps — the
                // cards never touch. Stage 4: Clean Light and Frost
                // rows get the same real 12 dp gaps. Stage 4: Neon,
                // Waveform and Concert rows too. Stage 4: Vinyl cards
                // the same.
                verticalArrangement = if (isDeck) {
                    Arrangement.spacedBy(DeckTokens.QueueCardGap)
                } else if (isVinyl) {
                    Arrangement.spacedBy(VinylTokens.QueueCardGap)
                } else if (isCassette) {
                    Arrangement.spacedBy(CassetteTokens.QueueRowGap)
                } else if (isConcert) {
                    Arrangement.spacedBy(ConcertTokens.QueueRowGap)
                } else if (isNeon || isWaveform) {
                    Arrangement.spacedBy(12.dp)
                } else if (isCleanLight) {
                    Arrangement.spacedBy(CleanLightTokens.QueueRowGap)
                } else if (isFrost) {
                    Arrangement.spacedBy(FrostTokens.QueueRowGap)
                } else {
                    Arrangement.Top
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 480.dp)
                    .padding(horizontal = 8.dp),
            ) {
                // The drag grip + remove button, shared by all three
                // row styles: a full 48 dp touch target for the grip;
                // long-press-drag reorders (the dragged row follows
                // the finger, crossing another row's middle swaps
                // them via onMove, auto-scroll near the edges).
                val dragGrip: @Composable (Int, Track, Boolean) -> Unit =
                    { gripIndex, gripTrack, gripCurrent ->
                        Box(
                            modifier = Modifier
                                .size(DesignTokens.DragGripSize)
                                .pointerInput(gripTrack.videoId) {
                                    detectDragGesturesAfterLongPress(
                                        onDragStart = {
                                            draggedIndex = gripIndex
                                            dragOffsetY = 0f
                                        },
                                        onDragEnd = {
                                            draggedIndex = null
                                            dragOffsetY = 0f
                                        },
                                        onDragCancel = {
                                            draggedIndex = null
                                            dragOffsetY = 0f
                                        },
                                        onDrag = { change, dragAmount ->
                                            change.consume()
                                            val from = draggedIndex
                                                ?: return@detectDragGesturesAfterLongPress
                                            dragOffsetY += dragAmount.y
                                            val layoutInfo = listState.layoutInfo
                                            val draggedInfo =
                                                layoutInfo.visibleItemsInfo.firstOrNull {
                                                    it.index == from
                                                } ?: return@detectDragGesturesAfterLongPress
                                            val centerY = draggedInfo.offset +
                                                dragOffsetY + draggedInfo.size / 2
                                            // Crossed another row's middle: swap.
                                            val target =
                                                layoutInfo.visibleItemsInfo.firstOrNull {
                                                    centerY >= it.offset &&
                                                        centerY < it.offset + it.size
                                                }
                                            if (target != null && target.index != from) {
                                                val shift =
                                                    (target.index - from) * draggedInfo.size
                                                onMove(from, target.index)
                                                draggedIndex = target.index
                                                dragOffsetY -= shift
                                            }
                                            // Auto-scroll near the edges.
                                            val viewportStart =
                                                layoutInfo.viewportStartOffset
                                            val viewportEnd = layoutInfo.viewportEndOffset
                                            if (centerY < viewportStart + 120) {
                                                scope.launch {
                                                    listState.scroll { scrollBy(-48f) }
                                                }
                                            } else if (centerY > viewportEnd - 120) {
                                                scope.launch {
                                                    listState.scroll { scrollBy(48f) }
                                                }
                                            }
                                        },
                                    )
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Default.DragHandle,
                                contentDescription = "Drag to reorder",
                                tint = if (gripCurrent) {
                                    accentColor
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                        }
                    }
                // Queue feature: per-row actions — move up / move
                // down (the tap alternative to long-press drag
                // reorder; disabled at the ends of the list) plus
                // remove, plus "Not Interested" (Brain exclusion:
                // the track never auto-plays again). Shared by all
                // row styles so reorder and remove work the same in
                // every skin.
                val rowActions: @Composable (Int, Track) -> Unit = { rowIndex, rowTrack ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = { onMove(rowIndex, rowIndex - 1) },
                            enabled = rowIndex > 0,
                            modifier = Modifier.size(40.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.KeyboardArrowUp,
                                contentDescription = "Move up in queue",
                            )
                        }
                        IconButton(
                            onClick = { onMove(rowIndex, rowIndex + 1) },
                            enabled = rowIndex < queue.lastIndex,
                            modifier = Modifier.size(40.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.KeyboardArrowDown,
                                contentDescription = "Move down in queue",
                            )
                        }
                        IconButton(
                            onClick = { onNotInterested(rowTrack) },
                            modifier = Modifier.size(40.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.ThumbDown,
                                contentDescription = "Not interested",
                            )
                        }
                        IconButton(onClick = { onRemove(rowIndex) }) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Remove from queue",
                            )
                        }
                    }
                }
                itemsIndexed(queue, key = { _, track -> track.videoId }) { index, track ->
                    val isCurrent = index == currentIndex
                    val isDragged = index == draggedIndex
                    // Shared drag-reorder modifiers: the dragged row
                    // follows the finger (translationY).
                    val dragModifiers = Modifier
                        .fillMaxWidth()
                        .heightIn(min = DesignTokens.QueueRowMinHeight)
                        .zIndex(if (isDragged) 1f else 0f)
                        .graphicsLayer {
                            translationY = if (isDragged) dragOffsetY else 0f
                        }
                    when (skinKey) {
                        "concert_stage" -> ConcertQueueRow(
                            track = track,
                            isCurrent = isCurrent,
                            isAi = track.videoId in aiTrackIds,
                            onClick = { onPlayAt(index) },
                            modifier = dragModifiers.animateItem(),
                            leadingContent = { dragGrip(index, track, isCurrent) },
                            trailingContent = { rowActions(index, track) },
                        )
                        "orbit" -> OrbitQueueRow(
                            track = track,
                            isCurrent = isCurrent,
                            isAi = track.videoId in aiTrackIds,
                            isPlaying = isPlaying,
                            onClick = { onPlayAt(index) },
                            modifier = dragModifiers.animateItem(),
                            leadingContent = { dragGrip(index, track, isCurrent) },
                            trailingContent = { rowActions(index, track) },
                        )
                        "neon_grid" -> NeonQueueRow(
                            track = track,
                            isCurrent = isCurrent,
                            isAi = track.videoId in aiTrackIds,
                            onClick = { onPlayAt(index) },
                            modifier = dragModifiers.animateItem(),
                            leadingContent = { dragGrip(index, track, isCurrent) },
                            trailingContent = { rowActions(index, track) },
                        )
                        "waveform_live" -> WaveformQueueRow(
                            track = track,
                            isCurrent = isCurrent,
                            isAi = track.videoId in aiTrackIds,
                            onClick = { onPlayAt(index) },
                            modifier = dragModifiers.animateItem(),
                            leadingContent = { dragGrip(index, track, isCurrent) },
                            trailingContent = { rowActions(index, track) },
                        )
                        "clean_light" -> CleanLightQueueRow(
                            track = track,
                            isCurrent = isCurrent,
                            isAi = track.videoId in aiTrackIds,
                            onClick = { onPlayAt(index) },
                            modifier = dragModifiers.animateItem(),
                            leadingContent = { dragGrip(index, track, isCurrent) },
                            trailingContent = { rowActions(index, track) },
                        )
                        "frost" -> FrostQueueRow(
                            track = track,
                            isCurrent = isCurrent,
                            isAi = track.videoId in aiTrackIds,
                            onClick = { onPlayAt(index) },
                            modifier = dragModifiers.animateItem(),
                            leadingContent = { dragGrip(index, track, isCurrent) },
                            trailingContent = { rowActions(index, track) },
                        )
                        "deck" -> DeckFlickCard(
                            surface = FlickSurface.UP_NEXT,
                            enabledActions = if (isCurrent) {
                                setOf(
                                    FlickAction.REMOVE,
                                    FlickAction.LIKE,
                                    FlickAction.MOVE_TO_END,
                                )
                            } else {
                                setOf(
                                    FlickAction.PLAY_NEXT,
                                    FlickAction.REMOVE,
                                    FlickAction.MOVE_TO_END,
                                )
                            },
                            itemTitle = track.title,
                            onCommit = { action ->
                                when (action) {
                                    FlickAction.PLAY_NEXT -> {
                                        // Right after the current track:
                                        // after removing the item the
                                        // current track sits one earlier
                                        // when the item was before it.
                                        val target = if (index < currentIndex) {
                                            currentIndex
                                        } else {
                                            currentIndex + 1
                                        }
                                        onMove(index, target)
                                    }
                                    FlickAction.REMOVE -> onRemove(index)
                                    FlickAction.LIKE -> if (isCurrent) onToggleLike()
                                    FlickAction.MOVE_TO_END -> onMove(index, queue.lastIndex)
                                    else -> Unit
                                }
                            },
                            axis = FlickAxis.HORIZONTAL,
                            // Organisation pass, Q3: the drag
                            // translation lives on the outer flick
                            // card, so the dragged row follows the
                            // finger — not on the inner row.
                            modifier = dragModifiers.animateItem(),
                        ) {
                            DeckQueueRow(
                                track = track,
                                isCurrent = isCurrent,
                                isAi = track.videoId in aiTrackIds,
                                onClick = { onPlayAt(index) },
                                modifier = Modifier,
                                leadingContent = { dragGrip(index, track, isCurrent) },
                                trailingContent = { rowActions(index, track) },
                            )
                        }
                        "vinyl_flow" -> VinylQueueRow(
                            track = track,
                            isCurrent = isCurrent,
                            isAi = track.videoId in aiTrackIds,
                            onClick = { onPlayAt(index) },
                            modifier = dragModifiers.animateItem(),
                            leadingContent = { dragGrip(index, track, isCurrent) },
                            trailingContent = { rowActions(index, track) },
                        )
                        "retro_cassette" -> CassetteQueueRow(
                            track = track,
                            isCurrent = isCurrent,
                            isAi = track.videoId in aiTrackIds,
                            index = index,
                            onClick = { onPlayAt(index) },
                            modifier = dragModifiers.animateItem(),
                            leadingContent = { dragGrip(index, track, isCurrent) },
                            trailingContent = { rowActions(index, track) },
                        )
                        else -> SongRow(
                            track = track,
                            onClick = { onPlayAt(index) },
                            modifier = dragModifiers
                                // The current track is labelled, not just
                                // tinted: a gold bar down its left edge
                                // plus the "Now playing" line below (see
                                // subtitleExtra). The bar spans the full
                                // row height via drawBehind.
                                .background(
                                    if (isCurrent) {
                                        accentColor.copy(alpha = 0.14f)
                                    } else {
                                        Color.Transparent
                                    },
                                )
                                .drawBehind {
                                    if (isCurrent) {
                                        drawRect(
                                            color = accentColor,
                                            size = Size(4.dp.toPx(), size.height),
                                        )
                                    }
                                }
                                .animateItem(),
                            leadingContent = { dragGrip(index, track, isCurrent) },
                            trailingContent = { rowActions(index, track) },
                            // Queue rebuild (30 Nov 2026): 2-line
                            // titles so the full title + version is
                            // readable, and the now-playing row is
                            // unmistakable — gold tint + "Now playing"
                            // label + playing-indicator bars together
                            // (isActive draws the bars; isPlaying sets
                            // their state). A Brain-injected row is
                            // marked "✦ AI pick" instead.
                            subtitleExtra = if (isCurrent) {
                                "Now playing"
                            } else if (track.videoId in aiTrackIds) {
                                "✦ AI pick"
                            } else {
                                null
                            },
                            isActive = isCurrent,
                            isPlaying = isPlaying,
                            titleMaxLines = 2,
                        )
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
    }

    if (showSaveDialog) {
        AlertDialog(
            onDismissRequest = { showSaveDialog = false },
            title = { Text("Save queue as playlist") },
            text = {
                Column {
                    Text(
                        text = "${queue.size} songs will be saved as a new playlist.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(
                        value = playlistName,
                        onValueChange = { playlistName = it },
                        label = { Text("Playlist name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    showSaveDialog = false
                    onSaveAsPlaylist(playlistName)
                }) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showSaveDialog = false }) {
                    Text("Cancel")
                }
            },
        )
    }
}
