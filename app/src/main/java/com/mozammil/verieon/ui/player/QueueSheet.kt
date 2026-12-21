package com.mozammil.verieon.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.Sort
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
import com.mozammil.verieon.domain.player.QueueOps
import com.mozammil.verieon.domain.player.RepeatMode
import com.mozammil.verieon.ui.common.Artwork
import com.mozammil.verieon.ui.common.VerieonBottomSheet
import com.mozammil.verieon.ui.common.cleanArtistName
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.mozammil.verieon.model.DownloadItem
import com.mozammil.verieon.model.DownloadStatus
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
import com.mozammil.verieon.ui.ytmusic.YtMusicQueueRow
import com.mozammil.verieon.ui.theme.DesignTokens
import com.mozammil.verieon.ui.theme.DisplayFont
import com.mozammil.verieon.ui.vinyl.VinylQueueRow
import com.mozammil.verieon.ui.vinyl.VinylTokens
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

/**
 * Hotfix 2.2 — the full queue inside the player sheet (Echo parity,
 * behaviour only): the current track clearly highlighted, the up-next
 * list, drag to reorder (hold anywhere on a row), remove any item,
 * a menu with Clear + Save as playlist, tap any item to jump to it.
 * The per-row ⋮ menu holds Like + Download + Not interested +
 * Remove from queue (10 Dec 2026, boss order — Move up / Move down
 * removed; reordering is hold-and-drag only).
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
    /**
     * Echo queue header (1 Dec 2026, Echo queue reference): like
     * state of the current track, shuffle + repeat state for the
     * pills, and the pill actions. Defaulted so older call sites
     * keep compiling.
     */
    isLiked: Boolean = false,
    shuffleEnabled: Boolean = false,
    repeatMode: RepeatMode = RepeatMode.OFF,
    onToggleShuffle: () -> Unit = {},
    onCycleRepeatMode: () -> Unit = {},
    onStartRadio: () -> Unit = {},
    /**
     * v1.2 queue work (Dec 2026): the queue edit lock, persisted
     * in PreferencesStore via the PlayerViewModel — the sheet
     * reads it, the lock button writes it. Defaulted so older
     * call sites keep compiling.
     */
    queueLocked: Boolean = false,
    onToggleQueueLocked: () -> Unit = {},
    /**
     * Queue-menu fix (10 Dec 2026, boss order): the per-row ⋮ menu
     * gets Like + Download — the same flows SongOverflowMenu uses
     * (SongMenuViewModel.toggleLike / isLiked / downloadAction /
     * downloadState), so a queued song can be liked or downloaded
     * for offline without leaving the queue. Defaulted so older
     * call sites keep compiling.
     */
    onToggleLikeTrack: (Track) -> Unit = {},
    isLikedTrack: (String) -> Flow<Boolean> = { flowOf(false) },
    onDownloadTrack: (Track, DownloadItem?) -> Unit = { _, _ -> },
    downloadStateTrack: (String) -> Flow<DownloadItem?> = { flowOf(null) },
) {
    var showMenu by remember { mutableStateOf(false) }
    // Queue options are also reachable from the "Continue Playing"
    // header, so the sort menu needs its own anchor.
    var showSortMenu by remember { mutableStateOf(false) }
    var showSaveDialog by remember { mutableStateOf(false) }
    var playlistName by remember { mutableStateOf("Verieon queue") }
    // v1.2 queue work (Dec 2026): the sort order of the up-next
    // list — 0 = original order, 1 = title A–Z, 2 = artist A–Z.
    // An Int + a list, never a private enum (Kotlin FIR crashes
    // on private enums in Compose state). A manual drag or
    // move-up/down clears the sort back to original order.
    var queueSort by remember { mutableStateOf(0) }
    // The order the queue was in before the first sort of this
    // sheet open — "Original order" restores it. Captured lazily
    // so a sheet opened on an already-sorted queue still has a
    // way back; tracks that arrived after the capture (radio
    // pages) keep their relative order at the end.
    var originalOrder by remember { mutableStateOf<List<String>?>(null) }

    // Drag state, hoisted so the dragged row's offset survives the
    // recomposition that follows every swap.
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var draggedIndex by remember { mutableStateOf<Int?>(null) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }

    // v1.2 queue work (Dec 2026): the header count matches the
    // rows in the list — Echo's "7 songs" counts its list. The
    // list shows the WHOLE queue including the now-playing row
    // (gold bar + "Now playing"), so the old upcoming-only count
    // disagreed with what was on screen: 6 visible rows, "5
    // songs". The count and the total time now cover the listed
    // queue, so the header and the list always agree.
    val totalCount = queue.size
    val totalDurationSeconds = queue.sumOf { it.durationSeconds ?: 0L }
    val totalDurationText = if (totalDurationSeconds > 0) {
        val h = totalDurationSeconds / 3600
        val m = (totalDurationSeconds % 3600) / 60
        val s = totalDurationSeconds % 60
        if (h > 0) {
            "%d:%02d:%02d".format(h, m, s)
        } else {
            "%d:%02d".format(m, s)
        }
    } else {
        ""
    }

    // v1.2 queue work (Dec 2026): sorting the up-next list. The
    // playing track stays pinned at its index — only the songs
    // after it are reordered, through the existing onMove (one
    // PlayerManager.moveQueueItem per swap, via
    // QueueOps.reorderMoves, so the player timeline stays in
    // step and no new player API is needed). Sorting is an edit,
    // so the lock disables it at the menu (see QueueSortMenu).
    fun applyQueueSort(mode: Int) {
        if (currentIndex !in queue.indices) return
        if (mode != 0 && originalOrder == null) {
            originalOrder = queue.map { it.videoId }
        }
        val tail = queue.drop(currentIndex + 1)
        val desiredTail: List<Track> = when (mode) {
            1 -> tail.sortedBy { it.title.lowercase() }
            2 -> tail.sortedBy { cleanArtistName(it.artist).lowercase() }
            else -> {
                val original = originalOrder ?: return
                val byId = tail.associateBy { it.videoId }
                val restored = original.mapNotNull { byId[it] }
                val arrivedLater =
                    tail.filter { it.videoId !in original.toSet() }
                restored + arrivedLater
            }
        }
        val desiredOrder =
            (queue.take(currentIndex + 1) + desiredTail).map { it.videoId }
        QueueOps.reorderMoves(queue, desiredOrder).forEach { (from, to) ->
            onMove(from, to)
        }
        queueSort = mode
    }

    // A manual reorder (drag, move up/down) is no longer a sorted
    // order — the sort indicator goes back to original order.
    val onManualMove: (Int, Int) -> Unit = { from, to ->
        queueSort = 0
        onMove(from, to)
    }

    val isOrbit = skinKey == "orbit"
    val isDeck = skinKey == "deck"
    val isVinyl = skinKey == "vinyl_flow"
    val isCassette = skinKey == "retro_cassette"
    val isConcert = skinKey == "concert_stage"
    val isNeon = skinKey == "neon_grid"
    val isYtMusic = skinKey == "youtube_music"
    val isCleanLight = skinKey == "clean_light"
    val isFrost = skinKey == "frost"
    // Polish build (30 Nov 2026): the shared VerieonBottomSheet —
    // full-expand state, drag handle, spring entrance — never a
    // bare ModalBottomSheet that pops in dead. The per-skin frosted
    // container colour is unchanged.
    VerieonBottomSheet(
        onDismissRequest = onDismiss,
        // Phone verdict (1 Dec 2026): the sheet MUST be opaque.
        // The old translucent container (Aurora 0.82, the rest
        // 0.95) let the Now Playing screen behind bleed through
        // — the playing track's title/artist and the player
        // controls ghosted over the queue rows, and with the four
        // per-row action buttons squeezing the text column to
        // ~0 dp, nothing in the sheet was readable. The per-skin
        // hues are unchanged, only the alpha is gone.
        containerColor = when {
            aurora -> Color(0xFF1D1A24)
            isOrbit -> Color(0xFF0B0910)
            isDeck -> Color(0xFF101014)
            isVinyl -> Color(0xFF0B0F14)
            isCassette -> Color(0xFF14100B)
            isConcert -> Color(0xFF120B0B)
            isNeon -> Color(0xFF0A0A12)
            isYtMusic -> Color(0xFF030303)
            isCleanLight -> Color(0xFF1A1A1E)
            isFrost -> Color(0xFF0E1216)
            else -> androidx.compose.material3.MaterialTheme.colorScheme.surface
        },
    ) {
        // Echo queue header (1 Dec 2026, Echo queue reference):
        // the now-playing track on top — artwork, title, artist,
        // heart / lock / menu — then Shuffle / Repeat / Radio
        // pills. The old "Up next" header is gone: the count and
        // the total time live on the "Continue Playing" header
        // below, next to the rows they describe.
        val currentTrack = queue.getOrNull(currentIndex)
        if (currentTrack != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Artwork(
                    url = currentTrack.thumbnailUrl,
                    videoId = currentTrack.videoId,
                    cornerRadiusDp = 8.dp,
                    modifier = Modifier.size(56.dp),
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = currentTrack.title,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = DisplayFont,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (currentTrack.artist.isNotBlank()) {
                        Text(
                            text = cleanArtistName(currentTrack.artist),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                // Like the playing track (the heart-burst lives in
                // the player; here the heart just fills).
                CircleIconButton(
                    icon = if (isLiked) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                    description = if (isLiked) "Unlike" else "Like",
                    tint = if (isLiked) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                    onClick = onToggleLike,
                )
                // Queue edit lock (Echo has the same lock): while
                // locked, reorder and remove are disabled — the
                // queue can't be changed by accident. The lock is
                // persisted (v1.2, PreferencesStore via the
                // PlayerViewModel), so a locked queue stays locked
                // across a relaunch.
                CircleIconButton(
                    icon = if (queueLocked) Icons.Default.Lock else Icons.Default.LockOpen,
                    description = if (queueLocked) "Unlock queue" else "Lock queue",
                    tint = if (queueLocked) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                    onClick = onToggleQueueLocked,
                )
                Box {
                    CircleIconButton(
                        icon = Icons.Default.MoreVert,
                        description = "Queue options",
                        onClick = { showMenu = true },
                    )
                    QueueOptionsMenu(
                        expanded = showMenu,
                        onDismissRequest = { showMenu = false },
                        queueLocked = queueLocked,
                        queueEmpty = queue.isEmpty(),
                        onSaveClick = {
                            showMenu = false
                            showSaveDialog = true
                        },
                        onClearClick = {
                            showMenu = false
                            onClear()
                        },
                    )
                }
            }
        }

        // Shuffle / Repeat / Radio — Echo's flat text+icon
        // buttons, spread across the sheet (same-to-same with the
        // Echo queue reference). Shuffle and Repeat toggle the
        // player's own state; Repeat cycles OFF → ALL → ONE and
        // shows a "1" badge while it repeats one song; Radio
        // starts a radio from the playing track.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            QueueControl(
                label = "Shuffle",
                icon = Icons.Default.Shuffle,
                active = shuffleEnabled,
                accentColor = accentColor,
                modifier = Modifier.weight(1f),
                onClick = onToggleShuffle,
            )
            QueueControl(
                label = "Repeat",
                icon = Icons.Default.Repeat,
                active = repeatMode != RepeatMode.OFF,
                badgeText = if (repeatMode == RepeatMode.ONE) "1" else null,
                accentColor = accentColor,
                modifier = Modifier.weight(1f),
                onClick = onCycleRepeatMode,
            )
            QueueControl(
                label = "Radio",
                icon = Icons.Default.Radio,
                active = false,
                accentColor = accentColor,
                modifier = Modifier.weight(1f),
                onClick = onStartRadio,
            )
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
            // Echo queue header (1 Dec 2026): "Continue Playing /
            // Next in Queue" with the count and the total time of
            // the songs in the list below it (v1.2: the count
            // matches the listed rows). The old hint text is gone —
            // Echo has none, and the ⋮ menu + drag handle say
            // what the sheet does. The Sort icon opens the real
            // sort menu (original order / title / artist, v1.2);
            // the ⋮ in the now-playing header above keeps Save as
            // playlist / Clear queue.
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        text = "Continue Playing",
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontFamily = DisplayFont,
                        ),
                    )
                    Text(
                        text = "Next in Queue",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(modifier = Modifier.weight(1f))
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "$totalCount songs",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    if (totalDurationText.isNotBlank()) {
                        Text(
                            text = totalDurationText,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Box {
                    IconButton(onClick = { showSortMenu = true }) {
                        Icon(
                            imageVector = Icons.Default.Sort,
                            contentDescription = "Sort queue",
                        )
                    }
                    QueueSortMenu(
                        expanded = showSortMenu,
                        onDismissRequest = { showSortMenu = false },
                        currentSort = queueSort,
                        queueLocked = queueLocked,
                        onSortSelected = { mode ->
                            showSortMenu = false
                            applyQueueSort(mode)
                        },
                    )
                }
            }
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
                } else if (isNeon || isYtMusic) {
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
                // The drag grip, shared by all row styles: a full
                // 48 dp touch target showing the handle. It is a
                // visual affordance only now — the long-press-drag
                // lives on the whole row (see dragModifiers below),
                // so holding ANY song in the queue reorders it.
                // Boss order, 10 Dec 2026: "koi bhi song pr jo
                // queue pr rhega usko hold krke upper neeche kr
                // skte" — hold any queued song to move it up/down.
                val dragGrip: @Composable (Int, Track, Boolean) -> Unit =
                    { gripIndex, gripTrack, gripCurrent ->
                        Box(
                            modifier = Modifier
                                .size(DesignTokens.DragGripSize),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Default.DragHandle,
                                contentDescription = "Hold to reorder",
                                tint = when {
                                    gripCurrent -> accentColor
                                    queueLocked -> MaterialTheme.colorScheme.onSurfaceVariant.copy(
                                        alpha = 0.4f,
                                    )
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                        }
                    }
                // Queue readability fix (1 Dec 2026, phone
                // verdict): the old per-row actions were four
                // IconButtons — Move up, Move down, Not interested,
                // Remove — and Material3 IconButton enforces a
                // 48 dp minimum touch target, so the four buttons
                // ate ~192 dp of every row. Grip (48) + art (56) +
                // spacers + those 192 dp left the title/artist
                // column ~0 dp wide on a 360 dp phone: titles
                // wrapped mid-word, artists were clipped, and the
                // now-playing row showed no text at all. All four
                // actions now live behind one 48 dp ⋮ menu per row
                // (same actions, same enabled rules), so the text
                // column gets ~160 dp and titles/artists read in
                // full. Long-press drag still reorders. Shared by
                // all row styles so it works the same in every skin.
                //
                // Queue-menu fix (10 Dec 2026, boss order): Move up
                // / Move down are OUT of the menu — reordering is
                // hold-and-drag on the row itself now. The menu is
                // Like/Unlike + Download (the same flows the song
                // menu uses) + Not interested + Remove from queue.
                // Like and Download are not queue edits, so the
                // queue lock does not gate them; Not interested and
                // Remove stay lock-gated.
                val rowActions: @Composable (Int, Track) -> Unit = { rowIndex, rowTrack ->
                    var showRowMenu by remember { mutableStateOf(false) }
                    // Per-row like + download state — the same
                    // flows SongOverflowMenu reads, so the heart
                    // and the download label always agree with
                    // the rest of the app.
                    val likedFlow = remember(rowTrack.videoId) {
                        isLikedTrack(rowTrack.videoId)
                    }
                    val rowIsLiked by likedFlow.collectAsState(initial = false)
                    val downloadFlow = remember(rowTrack.videoId) {
                        downloadStateTrack(rowTrack.videoId)
                    }
                    val rowDownloadState by downloadFlow.collectAsState(initial = null)
                    Box {
                        IconButton(onClick = { showRowMenu = true }) {
                            Icon(
                                imageVector = Icons.Default.MoreVert,
                                contentDescription = "Queue item options",
                            )
                        }
                        DropdownMenu(
                            expanded = showRowMenu,
                            onDismissRequest = { showRowMenu = false },
                        ) {
                            DropdownMenuItem(
                                text = { Text(if (rowIsLiked) "Unlike" else "Like") },
                                onClick = {
                                    showRowMenu = false
                                    onToggleLikeTrack(rowTrack)
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = if (rowIsLiked) {
                                            Icons.Default.Favorite
                                        } else {
                                            Icons.Default.FavoriteBorder
                                        },
                                        contentDescription = null,
                                        tint = if (rowIsLiked) {
                                            accentColor
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                    )
                                },
                            )
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        when (rowDownloadState?.status) {
                                            DownloadStatus.COMPLETED -> "Remove download"
                                            DownloadStatus.DOWNLOADING -> "Pause download"
                                            DownloadStatus.QUEUED -> "Pause download"
                                            DownloadStatus.PAUSED -> "Resume download"
                                            DownloadStatus.FAILED -> "Retry download"
                                            null -> "Download"
                                        },
                                    )
                                },
                                onClick = {
                                    showRowMenu = false
                                    onDownloadTrack(rowTrack, rowDownloadState)
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = if (
                                            rowDownloadState?.status ==
                                            DownloadStatus.COMPLETED
                                        ) {
                                            Icons.Default.DownloadDone
                                        } else {
                                            Icons.Default.Download
                                        },
                                        contentDescription = null,
                                    )
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Not interested") },
                                onClick = {
                                    showRowMenu = false
                                    onNotInterested(rowTrack)
                                },
                                enabled = !queueLocked,
                            )
                            DropdownMenuItem(
                                text = { Text("Remove from queue") },
                                onClick = {
                                    showRowMenu = false
                                    onRemove(rowIndex)
                                },
                                enabled = !queueLocked,
                            )
                        }
                    }
                }
                itemsIndexed(queue, key = { idx, track -> "$idx-${track.videoId}" }) { index, track ->
                    val isCurrent = index == currentIndex
                    val isDragged = index == draggedIndex
                    // Shared drag-reorder modifiers: the dragged row
                    // follows the finger (translationY). Queue-menu
                    // fix (10 Dec 2026, boss order): the
                    // long-press-drag lives on the WHOLE row, not
                    // just the grip — hold any queued song and drag
                    // it up or down. A quick tap still plays the
                    // song (the long-press threshold separates tap
                    // from drag), and the queue lock still disables
                    // dragging. Same swap-on-crossing + edge
                    // auto-scroll as the old grip drag.
                    val dragModifiers = Modifier
                        .fillMaxWidth()
                        .heightIn(min = DesignTokens.QueueRowMinHeight)
                        .zIndex(if (isDragged) 1f else 0f)
                        .graphicsLayer {
                            translationY = if (isDragged) dragOffsetY else 0f
                        }
                        .pointerInput(index, track.videoId, queueLocked) {
                            detectDragGesturesAfterLongPress(
                                onDragStart = {
                                    // Queue edit lock: while locked
                                    // the row does not drag
                                    // (draggedIndex stays null, so
                                    // onDrag returns early below).
                                    if (!queueLocked) {
                                        draggedIndex = index
                                        dragOffsetY = 0f
                                    }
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
                                        onManualMove(from, target.index)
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
                        }
                    when (skinKey) {
                        "concert_stage" -> ConcertQueueRow(
                            track = track,
                            isCurrent = isCurrent,
                            isAi = track.videoId in aiTrackIds,
                            isPlaying = isPlaying,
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
                            isPlaying = isPlaying,
                            onClick = { onPlayAt(index) },
                            modifier = dragModifiers.animateItem(),
                            leadingContent = { dragGrip(index, track, isCurrent) },
                            trailingContent = { rowActions(index, track) },
                        )
                        "youtube_music" -> YtMusicQueueRow(
                            track = track,
                            isCurrent = isCurrent,
                            isAi = track.videoId in aiTrackIds,
                            isPlaying = isPlaying,
                            onClick = { onPlayAt(index) },
                            modifier = dragModifiers.animateItem(),
                            leadingContent = { dragGrip(index, track, isCurrent) },
                            trailingContent = { rowActions(index, track) },
                        )
                        "clean_light" -> CleanLightQueueRow(
                            track = track,
                            isCurrent = isCurrent,
                            isAi = track.videoId in aiTrackIds,
                            isPlaying = isPlaying,
                            onClick = { onPlayAt(index) },
                            modifier = dragModifiers.animateItem(),
                            leadingContent = { dragGrip(index, track, isCurrent) },
                            trailingContent = { rowActions(index, track) },
                        )
                        "frost" -> FrostQueueRow(
                            track = track,
                            isCurrent = isCurrent,
                            isAi = track.videoId in aiTrackIds,
                            isPlaying = isPlaying,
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
                                if (queueLocked && action != FlickAction.LIKE) return@DeckFlickCard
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
                                        onManualMove(index, target)
                                    }
                                    FlickAction.REMOVE -> onRemove(index)
                                    FlickAction.LIKE -> if (isCurrent) onToggleLike()
                                    FlickAction.MOVE_TO_END -> onManualMove(index, queue.lastIndex)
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
                                isPlaying = isPlaying,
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
                            isPlaying = isPlaying,
                            onClick = { onPlayAt(index) },
                            modifier = dragModifiers.animateItem(),
                            leadingContent = { dragGrip(index, track, isCurrent) },
                            trailingContent = { rowActions(index, track) },
                        )
                        "retro_cassette" -> CassetteQueueRow(
                            track = track,
                            isCurrent = isCurrent,
                            isAi = track.videoId in aiTrackIds,
                            isPlaying = isPlaying,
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
                            // Echo queue style (1 Dec 2026):
                            // one-line titles ("artist • duration"
                            // on the second line — see SongRow
                            // queueStyle), and the now-playing row
                            // is unmistakable — gold tint + "Now
                            // playing" label + pause bars on the
                            // artwork together (isActive draws them;
                            // isPlaying sets their state). A
                            // Brain-injected row is marked
                            // "✦ AI pick" instead.
                            subtitleExtra = if (isCurrent) {
                                "Now playing"
                            } else if (track.videoId in aiTrackIds) {
                                "✦ AI pick"
                            } else {
                                null
                            },
                            isActive = isCurrent,
                            isPlaying = isPlaying,
                            titleMaxLines = 1,
                            queueStyle = true,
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

/**
 * Echo queue header (1 Dec 2026): the round icon button used
 * for the heart / lock / ⋮ in the now-playing header row.
 */
@Composable
private fun CircleIconButton(
    icon: ImageVector,
    description: String,
    onClick: () -> Unit,
    tint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
) {
    IconButton(
        onClick = onClick,
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = description,
            tint = tint,
        )
    }
}

/**
 * v1.2 queue work (Dec 2026): one of the three Shuffle / Repeat /
 * Radio controls — Echo's flat text+icon buttons, equal width,
 * spread across the sheet (same-to-same with the Echo queue
 * reference). The active mode tints accent; Repeat One also
 * carries a small "1" badge. Radio is an action, so it never
 * shows an active state. Theme colours only, so it reads in
 * light and dark mode.
 */
@Composable
private fun QueueControl(
    label: String,
    icon: ImageVector,
    active: Boolean,
    accentColor: Color,
    modifier: Modifier = Modifier,
    badgeText: String? = null,
    onClick: () -> Unit,
) {
    val contentColor = if (active) {
        accentColor
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    Row(
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(24.dp))
            .clickable(onClick = onClick),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = contentColor,
            modifier = Modifier.size(20.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = contentColor,
        )
        if (badgeText != null) {
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = badgeText,
                style = MaterialTheme.typography.labelSmall,
                color = contentColor,
            )
        }
    }
}

/**
 * v1.2 queue work (Dec 2026): the real sort menu on the
 * "Continue Playing" header — Original order / Title (A–Z) /
 * Artist (A–Z), with a check on the active sort. Sorting is an
 * edit, so every option is disabled while the queue lock is on.
 * The sort is an Int (0/1/2) — never a private enum.
 */
@Composable
private fun QueueSortMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    currentSort: Int,
    queueLocked: Boolean,
    onSortSelected: (Int) -> Unit,
) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
    ) {
        QueueSortMenuItem(
            label = "Original order",
            selected = currentSort == 0,
            enabled = !queueLocked,
            onClick = { onSortSelected(0) },
        )
        QueueSortMenuItem(
            label = "Title (A–Z)",
            selected = currentSort == 1,
            enabled = !queueLocked,
            onClick = { onSortSelected(1) },
        )
        QueueSortMenuItem(
            label = "Artist (A–Z)",
            selected = currentSort == 2,
            enabled = !queueLocked,
            onClick = { onSortSelected(2) },
        )
    }
}

@Composable
private fun QueueSortMenuItem(
    label: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    DropdownMenuItem(
        text = { Text(label) },
        trailingIcon = {
            if (selected) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = null,
                )
            }
        },
        onClick = onClick,
        enabled = enabled,
    )
}

/**
 * Echo queue header (1 Dec 2026): the queue options menu —
 * Save as playlist / Clear queue. Two anchors share it: the ⋮
 * in the now-playing header and the Sort icon on the
 * "Continue Playing" header. Clear is disabled while the queue
 * edit lock is on.
 */
@Composable
private fun QueueOptionsMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    queueLocked: Boolean,
    queueEmpty: Boolean,
    onSaveClick: () -> Unit,
    onClearClick: () -> Unit,
) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
    ) {
        DropdownMenuItem(
            text = { Text("Save as playlist") },
            onClick = onSaveClick,
            enabled = !queueEmpty,
        )
        DropdownMenuItem(
            text = { Text("Clear queue") },
            onClick = onClearClick,
            enabled = !queueEmpty && !queueLocked,
        )
    }
}
