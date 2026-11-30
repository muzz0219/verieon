package com.mozammil.octave.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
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
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.mozammil.octave.model.Track
import com.mozammil.octave.ui.common.SongRow
import com.mozammil.octave.ui.theme.DesignTokens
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
    onPlayAt: (Int) -> Unit,
    onMove: (Int, Int) -> Unit,
    onRemove: (Int) -> Unit,
    onClear: () -> Unit,
    onSaveAsPlaylist: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var showMenu by remember { mutableStateOf(false) }
    var showSaveDialog by remember { mutableStateOf(false) }
    var playlistName by remember { mutableStateOf("Octave queue") }

    // Drag state, hoisted so the dragged row's offset survives the
    // recomposition that follows every swap.
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var draggedIndex by remember { mutableStateOf<Int?>(null) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        // Redesign Stage 2, Aurora: the queue slides up as a
        // frosted glass sheet over the aurora, not an opaque card.
        containerColor = if (aurora) {
            Color(0xFF1D1A24).copy(alpha = 0.82f)
        } else {
            androidx.compose.material3.MaterialTheme.colorScheme.surface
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
                text = if (queue.isEmpty()) "" else " · ${queue.size} songs",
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
                        playlistName = "Octave queue"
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
                text = "Tap a song to jump to it · long-press the handle to reorder",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
            )
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 480.dp)
                    .padding(horizontal = 8.dp),
            ) {
                itemsIndexed(queue, key = { _, track -> track.videoId }) { index, track ->
                    val isCurrent = index == currentIndex
                    val isDragged = index == draggedIndex
                    SongRow(
                        track = track,
                        onClick = { onPlayAt(index) },
                        modifier = Modifier
                            .fillMaxWidth()
                            // Redesign Stage 1, fix #4: rows are 64 dp
                            // tall minimum, with 12 dp vertical padding
                            // (the shared SongRow token) and 56 dp art.
                            // Title / artist / meta each on their own
                            // line (SongRow) — never sharing a line.
                            .heightIn(min = DesignTokens.QueueRowMinHeight)
                            .zIndex(if (isDragged) 1f else 0f)
                            .graphicsLayer {
                                translationY = if (isDragged) dragOffsetY else 0f
                            }
                            .background(
                                if (isCurrent) {
                                    accentColor.copy(alpha = 0.14f)
                                } else {
                                    Color.Transparent
                                },
                            )
                            // The current track is labelled, not just
                            // tinted: a gold bar down its left edge
                            // plus the "Now playing" line below (see
                            // subtitleExtra). The bar spans the full
                            // row height via drawBehind.
                            .drawBehind {
                                if (isCurrent) {
                                    drawRect(
                                        color = accentColor,
                                        size = Size(4.dp.toPx(), size.height),
                                    )
                                }
                            }
                            .animateItem(),
                        leadingContent = {
                            // Redesign Stage 1, fix #4: the drag grip
                            // is a full 48 dp touch target, not a bare
                            // 24 dp icon. The long-press drag gesture
                            // lives on the whole box.
                            Box(
                                modifier = Modifier
                                    .size(DesignTokens.DragGripSize)
                                    .pointerInput(track.videoId) {
                                        detectDragGesturesAfterLongPress(
                                            onDragStart = {
                                                draggedIndex = index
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
                                                val from = draggedIndex ?: return@detectDragGesturesAfterLongPress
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
                                    tint = if (isCurrent) {
                                        accentColor
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                )
                            }
                        },
                        trailingContent = {
                            IconButton(onClick = { onRemove(index) }) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Remove from queue",
                                )
                            }
                        },
                        subtitleExtra = if (isCurrent) "Now playing" else null,
                    )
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
