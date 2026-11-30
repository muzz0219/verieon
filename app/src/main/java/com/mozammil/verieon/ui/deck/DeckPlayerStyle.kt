package com.mozammil.verieon.ui.deck

import android.widget.Toast
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Downloading
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.mozammil.verieon.domain.player.RepeatMode
import com.mozammil.verieon.model.DownloadStatus
import com.mozammil.verieon.ui.common.SongOverflowMenu
import com.mozammil.verieon.ui.player.AbLoopRow
import com.mozammil.verieon.ui.player.LyricsSheetContent
import com.mozammil.verieon.ui.player.PlaybackErrorBlock
import com.mozammil.verieon.ui.player.PlayerStyleCallbacks
import com.mozammil.verieon.ui.player.PlayerStyleState
import com.mozammil.verieon.ui.player.SeekStepButtonsRow
import com.mozammil.verieon.ui.player.VolumeSlider
import com.mozammil.verieon.ui.player.formatTime
import com.mozammil.verieon.ui.player.seekBarGestures
import com.mozammil.verieon.ui.theme.DesignTokens
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Deck player (redesign Stage 3, Direction 3 — DECK).
 *
 * The current track is the top card of a fanned deck; the next
 * three tracks peek out behind it, rotated -8°, -4°, +4°.
 * Swiping the top card left flicks to the next track (the fan
 * re-deals with a spring); tapping the fan spreads it into the
 * full Up Next list; dragging a peek card OUT of the fan and
 * dropping it up/down reorders the queue one step. Title/artist
 * sit on a "label card" below the fan (record-sleeve-back style)
 * with the seek bar as a thin gold line across it and mono time
 * numerals at its corners. Transport: big gold play chip, smaller
 * prev/next chips, shuffle/repeat as corner pips on the label
 * card. Queue / Lyrics / Download / Timer / EQ are five small
 * cards in a row that FLIP on tap (3D card-flip, 300 ms): Lyrics
 * flips the artwork card over to show synced lines on its back;
 * Queue flips the fan into a list.
 *
 * Motion: spring physics everywhere (stiffness ~300, damping ~22);
 * cards overshoot slightly and settle; nothing fades without moving.
 *
 * Own code only. The queue / timer / EQ sheets stay in
 * [com.mozammil.verieon.ui.player.NowPlayingScreen] and open through
 * the same callbacks as every other style.
 */

private enum class FanFace { ARTWORK, LYRICS, QUEUE }

private const val FAN_HEIGHT_DP = 340
private const val FAN_SWIPE_COMMIT_DP = 80f
private const val FAN_DROP_COMMIT_DP = 40f

@Composable
fun DeckPlayerStyle(
    state: PlayerStyleState,
    callbacks: PlayerStyleCallbacks,
    modifier: Modifier = Modifier,
) {
    val track = state.track
    // Per-song colours (30 Nov 2026): the CONTROL accents follow
    // the playing song's artwork colour — shuffle/repeat, seek
    // fill, play chip, volume slider, A-B loop. The skin keeps its
    // card-fan layout; the flip-card backs stay gold (the Deck
    // card-back motif). Fallback is the skin accent.
    val song = state.artColor
    val onSong = state.onArtColor
    val durationMs = state.durationMs.coerceAtLeast(0L)
    val progress = if (durationMs > 0L) {
        (state.positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    // Phone-verdict fix #4 (30 Nov 2026): the in-progress scrub
    // fraction, or null while not scrubbing — same contract as the
    // Slider skins' sliderPosition. The line and times below show
    // it while a drag is in flight; the seek itself lands on
    // release (see seekBarGestures).
    var scrubProgress by remember { mutableStateOf<Float?>(null) }
    val displayedProgress = scrubProgress ?: progress
    val displayedPositionMs = scrubProgress?.let {
        (it * durationMs).toLong()
    } ?: state.positionMs
    val nextThree = remember(state.queue, state.currentIndex) {
        state.queue.drop(state.currentIndex + 1).take(3)
    }
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val context = LocalContext.current

    // Which face the fan shows; flips with a 3D rotation.
    var fanFace by remember { mutableStateOf(FanFace.ARTWORK) }
    val fanFlip = remember { Animatable(0f) }
    var flipping by remember { mutableStateOf(false) }
    fun flipFanTo(face: FanFace) {
        if (flipping || fanFace == face) return
        flipping = true
        scope.launch {
            fanFlip.animateTo(90f, tween(150))
            fanFace = face
            fanFlip.animateTo(180f, tween(150))
            fanFlip.snapTo(0f)
            flipping = false
        }
    }
    fun flipFanBack() {
        if (flipping || fanFace == FanFace.ARTWORK) return
        flipFanTo(FanFace.ARTWORK)
    }

    // Organisation pass (30 Nov 2026): Deck was the only skin
    // without a scroll safety net — a fixed 340 dp fan + label card
    // + transport + five 64 dp flip cards in a non-scrolling Column
    // (~758 dp of fixed content, same fault class as the old Concert
    // verdict #2). The fan now takes the height left after the rest
    // of the content (~434 dp: header, label card, A–B row,
    // transport, tool cards, paddings), floored at 200 dp so the fan
    // stays usable, and the column scrolls as a safety net (e.g.
    // when the volume slider / codec label are on). Same pattern as
    // Clean Light / Frost / Concert. The seek fix below is untouched.
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val fanHeight = (maxHeight - 434.dp).coerceIn(200.dp, FAN_HEIGHT_DP.dp)

        // Felt background + a subtle artwork-tinted glow.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(DeckTokens.Felt),
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to state.artColor.copy(alpha = 0.20f),
                        0.45f to state.artColor.copy(alpha = 0.06f),
                        1f to Color.Transparent,
                    ),
                ),
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = DesignTokens.ScreenPadding)
                .padding(top = 8.dp, bottom = 16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = callbacks.onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = Color.White,
                    )
                }
                Text(
                    text = "Now Playing",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                    ),
                    color = Color.White,
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Center,
                )
                // Verdict fix (30 Nov 2026): the header was back +
                // "Now Playing" + an empty 48 dp spacer — no
                // song-options control. The ⋮ opens the existing
                // song menu for the current track (Like / Add to
                // playlist / Download), the same menu track rows
                // use. Same fix as Aurora and Orbit.
                SongOverflowMenu(track = track)
            }

            // ---- The fan (or its flipped faces) ----
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(fanHeight)
                    .graphicsLayer {
                        rotationY = fanFlip.value
                        cameraDistance = 12f * density.density
                    },
                contentAlignment = Alignment.Center,
            ) {
                when (fanFace) {
                    FanFace.ARTWORK -> DeckFan(
                        state = state,
                        callbacks = callbacks,
                        nextThree = nextThree,
                        fanHeight = fanHeight,
                    )
                    FanFace.LYRICS -> Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(fanHeight)
                            .clip(RoundedCornerShape(DeckTokens.CardRadius))
                            .background(
                                DeckTokens.CardSurface,
                                RoundedCornerShape(DeckTokens.CardRadius),
                            )
                            .border(
                                1.dp,
                                DeckTokens.CardBorder,
                                RoundedCornerShape(DeckTokens.CardRadius),
                            )
                            .clickable { flipFanBack() },
                    ) {
                        LyricsSheetContent(
                            positionMs = state.positionMs,
                            onOpenKaraoke = { flipFanBack() },
                        )
                    }
                    FanFace.QUEUE -> DeckFanQueueList(
                        state = state,
                        callbacks = callbacks,
                        onClose = { flipFanBack() },
                        fanHeight = fanHeight,
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // ---- Label card (record-sleeve back) ----
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(DeckTokens.CardRadius))
                    .background(
                        DeckTokens.CardSurface,
                        RoundedCornerShape(DeckTokens.CardRadius),
                    )
                    .border(
                        1.dp,
                        DeckTokens.CardBorder,
                        RoundedCornerShape(DeckTokens.CardRadius),
                    )
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // Corner pips: shuffle / repeat, like card indices.
                    IconButton(
                        onClick = callbacks.onToggleShuffle,
                        modifier = Modifier.size(36.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Shuffle,
                            contentDescription = "Shuffle",
                            tint = if (state.shuffleEnabled) {
                                song
                            } else {
                                Color.White.copy(alpha = 0.7f)
                            },
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.Bold,
                        ),
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(
                        onClick = callbacks.onCycleRepeatMode,
                        modifier = Modifier.size(36.dp),
                    ) {
                        Icon(
                            imageVector = if (state.repeatMode == RepeatMode.ONE) {
                                Icons.Filled.RepeatOne
                            } else {
                                Icons.Filled.Repeat
                            },
                            contentDescription = "Repeat",
                            tint = if (state.repeatMode != RepeatMode.OFF) {
                                song
                            } else {
                                Color.White.copy(alpha = 0.7f)
                            },
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                Text(
                    text = track.artist,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.8f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(modifier = Modifier.height(8.dp))
                // Seek bar: a thin gold line across the label card.
                // Phone-verdict fix #4 (30 Nov 2026, screenshot
                // 1000251173): this line was display-only — tapping
                // anywhere on it did nothing. It is now a tap +
                // drag scrubber (see seekBarGestures): the line, the
                // time numerals and the gap between them are one
                // touch strip, so the 3 dp line itself never has to
                // be hit pixel-perfect. No height changes — the
                // strip is exactly the line + spacer + numerals
                // that were already there, so the label card keeps
                // its size.
                // Appearance core (#55, Dec 2026): hide-the-slider
                // hides this bar (times hide with it).
                if (!state.hidePlayerSlider) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .seekBarGestures(
                            durationMs = durationMs,
                            onScrub = { scrubProgress = it },
                            onSeekTo = callbacks.onSeekTo,
                        ),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp)
                            .background(Color.White.copy(alpha = 0.2f)),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(displayedProgress)
                                .height(3.dp)
                                .background(song),
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    // Mono time numerals at the corners.
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = formatTime(displayedPositionMs),
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = FontFamily.Monospace,
                            ),
                            color = Color.White.copy(alpha = 0.85f),
                        )
                        Text(
                            text = "-${formatTime((durationMs - displayedPositionMs).coerceAtLeast(0L))}",
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = FontFamily.Monospace,
                            ),
                            color = Color.White.copy(alpha = 0.85f),
                        )
                    }
                }
            }
            }

            PlaybackErrorBlock(
                state = state,
                callbacks = callbacks,
                messageColor = Color(0xFFFF8A80),
            )

            Spacer(modifier = Modifier.height(4.dp))

            AbLoopRow(
                abLoop = state.abLoop,
                callbacks = callbacks,
                textColor = Color.White.copy(alpha = 0.75f),
                buttonColor = song,
            )

            // Transport: big gold play chip, smaller prev/next chips.
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(DeckTokens.CardSurface, CircleShape)
                        .border(1.dp, DeckTokens.CardBorder, CircleShape)
                        .clickable(onClick = callbacks.onPrevious),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Filled.SkipPrevious,
                        contentDescription = "Previous",
                        tint = Color.White,
                        modifier = Modifier.size(30.dp),
                    )
                }
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .shadow(12.dp, CircleShape)
                        .clip(CircleShape)
                        .background(song, CircleShape)
                        .clickable(onClick = callbacks.onTogglePlayPause),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (state.isPlaying) {
                            Icons.Filled.Pause
                        } else {
                            Icons.Filled.PlayArrow
                        },
                        contentDescription = if (state.isPlaying) "Pause" else "Play",
                        tint = onSong,
                        modifier = Modifier.size(40.dp),
                    )
                }
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(DeckTokens.CardSurface, CircleShape)
                        .border(1.dp, DeckTokens.CardBorder, CircleShape)
                        .clickable(onClick = callbacks.onNext),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Filled.SkipNext,
                        contentDescription = "Next",
                        tint = Color.White,
                        modifier = Modifier.size(30.dp),
                    )
                }
            }

            // Fix/player-audio (#159): 10-second seek buttons.
            if (state.showSeekButtons) {
                SeekStepButtonsRow(
                    onSeekBack10 = callbacks.onSeekBack10,
                    onSeekForward10 = callbacks.onSeekForward10,
                    tint = Color.White,
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Five flip cards: Queue / Lyrics / Download / Timer / EQ.
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                DeckToolFlipCard(
                    label = "Queue",
                    icon = Icons.AutoMirrored.Filled.QueueMusic,
                    onAction = {
                        if (fanFace == FanFace.QUEUE) flipFanBack()
                        else flipFanTo(FanFace.QUEUE)
                    },
                    modifier = Modifier.weight(1f),
                )
                // Show lyrics (Echo #86): the Lyrics flip card is
                // hidden when the setting is off.
                if (state.showLyrics) {
                    DeckToolFlipCard(
                        label = "Lyrics",
                        icon = Icons.Filled.MusicNote,
                        onAction = {
                            if (fanFace == FanFace.LYRICS) flipFanBack()
                            else flipFanTo(FanFace.LYRICS)
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
                DeckToolFlipCard(
                    label = when (state.downloadState?.status) {
                        DownloadStatus.COMPLETED -> "Saved"
                        DownloadStatus.DOWNLOADING, DownloadStatus.QUEUED -> "Saving"
                        DownloadStatus.PAUSED -> "Paused"
                        DownloadStatus.FAILED -> "Retry"
                        null -> "Download"
                    },
                    icon = when (state.downloadState?.status) {
                        DownloadStatus.COMPLETED -> Icons.Filled.DownloadDone
                        DownloadStatus.DOWNLOADING, DownloadStatus.QUEUED ->
                            Icons.Filled.Downloading
                        else -> Icons.Filled.Download
                    },
                    onAction = callbacks.onDownloadAction,
                    modifier = Modifier.weight(1f),
                )
                DeckToolFlipCard(
                    label = "Timer",
                    icon = Icons.Filled.Timer,
                    onAction = callbacks.onOpenTimer,
                    modifier = Modifier.weight(1f),
                )
                DeckToolFlipCard(
                    label = "EQ",
                    icon = Icons.Filled.Equalizer,
                    onAction = callbacks.onOpenEq,
                    modifier = Modifier.weight(1f),
                )
            }

            if (state.showVolumeSlider) {
                Spacer(modifier = Modifier.height(8.dp))
                VolumeSlider(
                    iconTint = Color.White,
                    sliderColor = song,
                )
            }

            state.codecLabel?.let { label ->
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.7f),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

/**
 * The fan: the top card + the next three peeking out behind it.
 * Swipe the top card left to flick to the next track (the fan
 * re-deals with a spring); tap the fan to spread it into the full
 * Up Next list. Long-press a peek card and drag it up/down to
 * reorder the queue one step.
 */
@Composable
private fun DeckFan(
    state: PlayerStyleState,
    callbacks: PlayerStyleCallbacks,
    nextThree: List<com.mozammil.verieon.model.Track>,
    fanHeight: Dp,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val context = LocalContext.current
    var dragOffsetXPx by remember { mutableFloatStateOf(0f) }
    // The top card follows a slow drag and springs home on release.
    val peekOffsetX by animateFloatAsState(
        targetValue = dragOffsetXPx,
        animationSpec = spring(
            stiffness = DECK_SPRING_STIFFNESS,
            dampingRatio = deckDampingRatio(),
        ),
        label = "deckFanPeek",
    )
    val swipeCommitPx = with(density) { FAN_SWIPE_COMMIT_DP.dp.toPx() }
    val peekMaxPx = with(density) { 120.dp.toPx() }
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(fanHeight),
        contentAlignment = Alignment.Center,
    ) {
        val cardWidth = minOf(maxWidth * 0.78f, 320.dp)
        val cardHeight = fanHeight - 24.dp
        // Peek cards behind (drawn first, so the top card covers them).
        nextThree.forEachIndexed { index, peekTrack ->
            DeckPeekCard(
                track = peekTrack,
                rotationDegrees = FAN_PEEK_ROTATIONS_DEGREES[index],
                yOffset = ((index + 1) * 14).dp,
                cardWidth = cardWidth,
                cardHeight = cardHeight,
                queueIndex = state.currentIndex + 1 + index,
                firstUpcomingIndex = state.currentIndex + 1,
                queueSize = state.queue.size,
                onJump = { callbacks.onPlayQueueAt(state.currentIndex + 1 + index) },
                onReorder = { from, to ->
                    callbacks.onMoveQueueItem(from, to)
                    Toast.makeText(
                        context,
                        "Moved ${peekTrack.title}",
                        Toast.LENGTH_SHORT,
                    ).show()
                },
            )
        }
        // Top card: swipe left/right to skip, tap for the full list.
        Box(
            modifier = Modifier
                .width(cardWidth)
                .height(cardHeight)
                .offset { IntOffset(peekOffsetX.roundToInt(), 0) }
                .shadow(16.dp, RoundedCornerShape(DeckTokens.PlayerCardRadius))
                .clip(RoundedCornerShape(DeckTokens.PlayerCardRadius))
                .pointerInput(state.currentIndex) {
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            when {
                                dragOffsetXPx < -swipeCommitPx -> callbacks.onNext()
                                dragOffsetXPx > swipeCommitPx -> callbacks.onPrevious()
                            }
                            dragOffsetXPx = 0f
                        },
                        onDragCancel = { dragOffsetXPx = 0f },
                        onHorizontalDrag = { change, dragAmount ->
                            change.consume()
                            dragOffsetXPx =
                                (dragOffsetXPx + dragAmount).coerceIn(-peekMaxPx, peekMaxPx)
                        },
                    )
                }
                .clickable { callbacks.onOpenQueue() },
        ) {
            AsyncImage(
                model = state.hiresArtworkUrl,
                contentDescription = "Album artwork for ${state.track.title}",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/**
 * One peek card behind the top card. Tap jumps to it; long-press
 * and drag it out of the fan and drop it up (one step earlier in
 * the queue) or down (one step later).
 */
@Composable
private fun DeckPeekCard(
    track: com.mozammil.verieon.model.Track,
    rotationDegrees: Float,
    yOffset: androidx.compose.ui.unit.Dp,
    cardWidth: androidx.compose.ui.unit.Dp,
    cardHeight: androidx.compose.ui.unit.Dp,
    queueIndex: Int,
    /** Queue index of the first upcoming track — a peek card never moves before it. */
    firstUpcomingIndex: Int,
    queueSize: Int,
    onJump: () -> Unit,
    onReorder: (from: Int, to: Int) -> Unit,
) {
    val density = LocalDensity.current
    val dropCommitPx = with(density) { FAN_DROP_COMMIT_DP.dp.toPx() }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    val animatedOffsetY by androidx.compose.animation.core.animateFloatAsState(
        targetValue = dragOffsetY,
        animationSpec = spring(
            stiffness = DECK_SPRING_STIFFNESS,
            dampingRatio = deckDampingRatio(),
        ),
        label = "deckPeekDrag",
    )
    Box(
        modifier = Modifier
            .width(cardWidth)
            .height(cardHeight)
            .offset(y = yOffset)
            .offset { IntOffset(0, animatedOffsetY.roundToInt()) }
            .graphicsLayer { rotationZ = rotationDegrees }
            .shadow(8.dp, RoundedCornerShape(DeckTokens.PlayerCardRadius))
            .clip(RoundedCornerShape(DeckTokens.PlayerCardRadius))
            .pointerInput(track.videoId) {
                detectDragGesturesAfterLongPress(
                    onDragEnd = {
                        // Drop up = one step earlier, drop down = one
                        // step later — only inside the upcoming range.
                        val target = when {
                            dragOffsetY < -dropCommitPx -> queueIndex - 1
                            dragOffsetY > dropCommitPx -> queueIndex + 1
                            else -> null
                        }
                        dragOffsetY = 0f
                        if (target != null &&
                            target in firstUpcomingIndex until queueSize &&
                            target != queueIndex
                        ) {
                            onReorder(queueIndex, target)
                        }
                    },
                    onDragCancel = { dragOffsetY = 0f },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        dragOffsetY += dragAmount.y
                    },
                )
            }
            .clickable(onClick = onJump),
    ) {
        AsyncImage(
            model = com.mozammil.verieon.data.innertube.ArtworkUrls.heroArtworkUrl(
                track.thumbnailUrl,
                track.videoId,
            ),
            contentDescription = "Album artwork for ${track.title}",
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.25f)),
        )
    }
}

/** The fan flipped into a list: the queue as Deck cards. */
@Composable
private fun DeckFanQueueList(
    state: PlayerStyleState,
    callbacks: PlayerStyleCallbacks,
    onClose: () -> Unit,
    fanHeight: Dp,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .height(fanHeight)
            .clip(RoundedCornerShape(DeckTokens.CardRadius))
            .background(DeckTokens.CardSurface, RoundedCornerShape(DeckTokens.CardRadius))
            .border(1.dp, DeckTokens.CardBorder, RoundedCornerShape(DeckTokens.CardRadius))
            .padding(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Up next",
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.Bold,
                ),
                color = Color.White,
                modifier = Modifier.weight(1f),
            )
            // Organisation pass (30 Nov 2026): the hint used to
            // share this Row with no maxLines/ellipsis, so it could
            // wrap or squeeze the title on a narrow phone. It now
            // takes at most its half of the row, one line, ellipsised.
            Text(
                text = "Tap a card to play · tap Queue again to flip back",
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.7f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.End,
                modifier = Modifier.weight(1f, fill = false),
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(DeckTokens.QueueCardGap),
            modifier = Modifier.fillMaxWidth(),
        ) {
            itemsIndexed(state.queue, key = { _, item -> item.videoId }) { index, item ->
                DeckQueueRow(
                    track = item,
                    isCurrent = index == state.currentIndex,
                    onClick = {
                        callbacks.onPlayQueueAt(index)
                        onClose()
                    },
                )
            }
        }
    }
}

/**
 * One flip card (Queue / Lyrics / Download / Timer / EQ): a 3D
 * card-flip (300 ms) on tap, then the action. The back is solid
 * gold while the card is over.
 */
@Composable
private fun DeckToolFlipCard(
    label: String,
    icon: ImageVector,
    onAction: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val rotation = remember { Animatable(0f) }
    var flipping by remember { mutableStateOf(false) }
    val showBack = rotation.value in 90f..270f
    val density = LocalDensity.current
    Box(
        modifier = modifier
            .height(64.dp)
            .graphicsLayer {
                rotationY = rotation.value
                cameraDistance = 12f * density.density
            }
            .clip(RoundedCornerShape(DeckTokens.CardRadius))
            .background(
                if (showBack) DeckTokens.Gold else DeckTokens.CardSurface,
                RoundedCornerShape(DeckTokens.CardRadius),
            )
            .border(
                1.dp,
                if (showBack) DeckTokens.Gold else DeckTokens.CardBorder,
                RoundedCornerShape(DeckTokens.CardRadius),
            )
            .clickable {
                if (flipping) return@clickable
                flipping = true
                scope.launch {
                    rotation.animateTo(180f, tween(DeckTokens.FlipMs / 2))
                    onAction()
                    rotation.animateTo(360f, tween(DeckTokens.FlipMs / 2))
                    rotation.snapTo(0f)
                    flipping = false
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (showBack) Color.Black else Color.White,
                modifier = Modifier.size(22.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (showBack) Color.Black else Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
