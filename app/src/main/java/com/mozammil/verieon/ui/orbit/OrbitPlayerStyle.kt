// combinedClickable (centre tap + double-tap, queue dots, tool dots)
// is an experimental foundation API.
@file:OptIn(ExperimentalFoundationApi::class)

package com.mozammil.verieon.ui.orbit

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Downloading
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.Favorite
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.mozammil.verieon.data.innertube.ArtworkUrls
import com.mozammil.verieon.domain.player.RepeatMode
import com.mozammil.verieon.model.DownloadStatus
import com.mozammil.verieon.ui.ambient.blendArgb
import com.mozammil.verieon.ui.common.SongOverflowMenu
import com.mozammil.verieon.ui.player.AbLoopRow
import com.mozammil.verieon.ui.player.PlaybackErrorBlock
import com.mozammil.verieon.ui.player.PlayerStyleCallbacks
import com.mozammil.verieon.ui.player.PlayerStyleState
import com.mozammil.verieon.ui.player.SeekStepButtonsRow
import com.mozammil.verieon.ui.player.VolumeSlider
import com.mozammil.verieon.ui.player.formatTime
import com.mozammil.verieon.ui.player.seekBarGestures
import com.mozammil.verieon.ui.theme.DesignTokens
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Orbit player (redesign Stage 3, Direction 1 — ORBIT).
 *
 * A large circular artwork disc (72% of screen width) ringed by
 * three concentric orbit rings: inner = current-track progress,
 * middle = Up Next (one dot per upcoming song, in queue order),
 * outer = the album/playlist + five tool dots (Queue, Lyrics,
 * Download, Timer, EQ).
 *
 * - Orbit scrub: drag ALONG the inner ring — the progress arc
 *   follows the finger, haptic ticks every 10 seconds, the time
 *   readout floats at the ring's top; release seeks. This replaces
 *   the straight seek bar entirely.
 * - Fling: fling the disc left/right to skip (disc spins out, next
 *   track's disc spins in, 450 ms); a slow drag peeks the next disc.
 * - Queue dots: tap a dot to jump to that song; long-press a dot
 *   and drag it AROUND the ring to reorder (dots re-space with a
 *   spring; the list order follows via onMoveQueueItem).
 * - Centre tap = play/pause with a gold pulse ring; double-tap
 *   centre = like with a heart-burst from the disc edge.
 * - The disc rotates slowly — one revolution per track length,
 *   pausing with the music; it IS the progress indicator. The
 *   background glow crossfades to the new artwork's colours on
 *   track change (violet tinted by the artwork palette).
 *
 * Own code only. The queue / lyrics / timer / EQ sheets stay in
 * [com.mozammil.verieon.ui.player.NowPlayingScreen] and open through
 * the same callbacks as every other style.
 */

/** Tool dots on the outer ring, bottom arc, left to right. */
private data class ToolDot(
    val label: String,
    val angleDegrees: Float,
    val onClick: () -> Unit,
)

private const val MAX_RING_DOTS = 12
private const val FLING_COMMIT_DP = 80f
private const val PEEK_MAX_DP = 120f

@Composable
fun OrbitPlayerStyle(
    state: PlayerStyleState,
    callbacks: PlayerStyleCallbacks,
    modifier: Modifier = Modifier,
) {
    val track = state.track
    // Per-song colours (30 Nov 2026): the CONTROL accents follow
    // the playing song's artwork colour — rings, progress arc,
    // seek bar, play button, volume slider, queue/tool dots.
    // The skin keeps its layout + backgrounds; only the accent
    // changes per song. Fallback (art loading / no art) is the
    // skin accent, supplied as state.artColor's default.
    val song = state.artColor
    val onSong = state.onArtColor
    val durationMs = state.durationMs.coerceAtLeast(0L)
    val progress = if (durationMs > 0L) {
        (state.positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    val upcoming = remember(state.queue, state.currentIndex) {
        state.queue.drop(state.currentIndex + 1).take(MAX_RING_DOTS)
    }

    // Violet glow tinted by the artwork palette; crossfades on
    // track change (600 ms, the shared ambient crossfade).
    val violetArgb = 0xFF7C4DFFL
    val glowTarget = remember(state.artColor) {
        Color(
            blendArgb(
                state.artColor.toArgb().toLong() and 0xFFFFFFFFL,
                violetArgb,
                0.5f,
            ),
        )
    }
    val glowAnimated by androidx.compose.animation.animateColorAsState(
        targetValue = glowTarget,
        animationSpec = tween(
            durationMillis = DesignTokens.AmbientCrossfadeMs,
            easing = DesignTokens.StandardEasing,
        ),
        label = "orbitGlow",
    )

    // Scrub state: null when the finger is not on the ring.
    var scrubProgress by remember { mutableStateOf<Float?>(null) }
    // Fling / peek: the disc follows a slow drag, springs home.
    var dragOffsetXPx by remember { mutableFloatStateOf(0f) }
    val peekOffsetX by animateFloatAsState(
        targetValue = dragOffsetXPx,
        animationSpec = spring(
            stiffness = 300f,
            dampingRatio = 0.63f,
        ),
        label = "orbitPeek",
    )
    // Centre-tap gold pulse + double-tap heart burst.
    var pulseTrigger by remember { mutableIntStateOf(0) }
    var burstTrigger by remember { mutableIntStateOf(0) }
    var showBurst by remember { mutableStateOf(false) }
    val pulseScale = remember { Animatable(1f) }
    val pulseAlpha = remember { Animatable(0f) }
    LaunchedEffect(pulseTrigger) {
        if (pulseTrigger == 0) return@LaunchedEffect
        pulseScale.snapTo(1f)
        pulseAlpha.snapTo(0.55f)
        launch { pulseScale.animateTo(1.35f, tween(450, easing = LinearEasing)) }
        pulseAlpha.animateTo(0f, tween(450, easing = LinearEasing))
    }
    LaunchedEffect(burstTrigger) {
        if (burstTrigger == 0) return@LaunchedEffect
        showBurst = true
        delay(600)
        showBurst = false
    }
    val burstScale by animateFloatAsState(
        targetValue = if (showBurst) 1.2f else 0.6f,
        animationSpec = spring(stiffness = 300f, dampingRatio = 0.63f),
        label = "orbitBurst",
    )
    val burstAlpha by animateFloatAsState(
        targetValue = if (showBurst) 1f else 0f,
        animationSpec = tween(300),
        label = "orbitBurstAlpha",
    )

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        // Organisation pass (30 Nov 2026): the disc was width-capped
        // only, so on a short phone the disc + rings + title +
        // transport could overflow the screen. It is now capped by
        // the height left after the fixed content below it (~490 dp:
        // header, title/artist/album, seek bar + times, A–B row,
        // transport, paddings, plus the 156 dp of ring/dot space
        // around the disc), floored at 160 dp so the disc stays
        // recognisable.
        // No verticalScroll here on purpose: a scrolling parent
        // would fight the ring-scrub and fling gestures that live on
        // the disc box. The disc box's weight(1f, fill = false)
        // below stays as a second safety net — it clamps if the
        // volume slider or codec label shows.
        val discSize = minOf(
            maxWidth * OrbitTokens.DiscWidthFraction,
            (maxHeight - 490.dp).coerceAtLeast(160.dp),
            320.dp,
        )
        val density = LocalDensity.current
        val discRadiusPx = with(density) { discSize.toPx() } / 2f
        val innerRingPx = discRadiusPx + with(density) { OrbitTokens.InnerRingGap.toPx() }
        val middleRingPx = innerRingPx + with(density) { OrbitTokens.MiddleRingGap.toPx() }
        val outerRingPx = middleRingPx + with(density) { OrbitTokens.OuterRingGap.toPx() }
        val toolDotRadiusPx = with(density) { OrbitTokens.ToolDotSize.toPx() } / 2f
        val flingCommitPx = with(density) { FLING_COMMIT_DP.dp.toPx() }
        val peekMaxPx = with(density) { PEEK_MAX_DP.dp.toPx() }
        val dotHitPx = with(density) { 28.dp.toPx() }
        val haptics = LocalHapticFeedback.current

        // Background: near-black + the violet/artwork glow.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(OrbitTokens.Background),
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        0f to glowAnimated.copy(alpha = 0.38f),
                        0.55f to glowAnimated.copy(alpha = 0.12f),
                        1f to Color.Transparent,
                        center = Offset(
                            maxWidth.value * density.density / 2f,
                            maxHeight.value * density.density * 0.32f,
                        ),
                        radius = maxWidth.value * density.density * 0.75f,
                    ),
                ),
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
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
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Center,
                )
                // Verdict fix (30 Nov 2026): the header was back +
                // "Now Playing" + an empty 48 dp spacer — no
                // song-options control. The ⋮ opens the existing
                // song menu for the current track (Like / Add to
                // playlist / Download), the same menu track rows
                // use. Same fix as Aurora and Deck.
                SongOverflowMenu(track = track)
            }

            // ---- The disc + three rings ----
            var discBoxSize by remember { mutableStateOf(IntSize.Zero) }
            // Show lyrics (Echo #86): the Lyrics dot is left out
            // of the ring when the setting is off.
            val toolDots = buildList {
                add(ToolDot("Queue", 135f) { callbacks.onOpenQueue() })
                if (state.showLyrics) {
                    add(ToolDot("Lyrics", 157.5f) { callbacks.onOpenLyrics() })
                }
                add(ToolDot("Download", 180f) { callbacks.onDownloadAction() })
                add(ToolDot("Timer", 202.5f) { callbacks.onOpenTimer() })
                add(ToolDot("EQ", 225f) { callbacks.onOpenEq() })
            }
            // Dot centres in disc-box coordinates (for hit-testing
            // in the gesture layer, so a touch starting on a dot is
            // left to the dot itself).
            val dotCentres = remember(upcoming, discBoxSize) {
                if (discBoxSize == IntSize.Zero) emptyList()
                else {
                    val centre = Offset(
                        discBoxSize.width / 2f,
                        discBoxSize.height / 2f,
                    )
                    val queueCentres = upcoming.mapIndexed { index, _ ->
                        val angle = queueDotAngle(index, upcoming.size)
                        polarPoint(centre, middleRingPx, angle)
                    }
                    val toolCentres = toolDots.map { dot ->
                        polarPoint(centre, outerRingPx, dot.angleDegrees)
                    }
                    queueCentres + toolCentres
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .height(discSize + (OrbitTokens.InnerRingGap + OrbitTokens.MiddleRingGap + OrbitTokens.OuterRingGap) * 2 + OrbitTokens.ToolDotSize)
                    .onSizeChanged { discBoxSize = it }
                    .pointerInput(upcoming, durationMs, discBoxSize) {
                        awaitPointerEventScope {
                            while (true) {
                                val downEvent = awaitPointerEvent()
                                val down = downEvent.changes.firstOrNull {
                                    it.changedToDown()
                                } ?: continue
                                if (discBoxSize == IntSize.Zero) continue
                                val centre = Offset(
                                    discBoxSize.width / 2f,
                                    discBoxSize.height / 2f,
                                )
                                val dx = down.position.x - centre.x
                                val dy = down.position.y - centre.y
                                val dist = sqrt(dx * dx + dy * dy)
                                val onDot = dotCentres.any { dotCentre ->
                                    (dotCentre - down.position).getDistance() < dotHitPx
                                }
                                if (dist < discRadiusPx || onDot) {
                                    // Inside the disc or on a dot: the
                                    // child handlers own this gesture.
                                    // Wait it out without consuming.
                                    while (true) {
                                        val ev = awaitPointerEvent()
                                        if (ev.changes.none { it.pressed }) break
                                    }
                                    continue
                                }
                                if (dist <= middleRingPx + with(density) { 8.dp.toPx() }) {
                                    // ORBIT SCRUB on the inner ring.
                                    var lastProgress = angleToProgress(
                                        angleFromCenter(dx, dy),
                                    )
                                    scrubProgress = lastProgress
                                    down.consume()
                                    while (true) {
                                        val ev = awaitPointerEvent()
                                        val change = ev.changes.firstOrNull() ?: break
                                        if (!change.pressed) break
                                        val p = change.position
                                        val nextProgress = angleToProgress(
                                            angleFromCenter(
                                                p.x - centre.x,
                                                p.y - centre.y,
                                            ),
                                        )
                                        val ticks = tickSecondsCrossed(
                                            lastProgress,
                                            nextProgress,
                                            durationMs,
                                        )
                                        if (ticks.isNotEmpty()) {
                                            haptics.performHapticFeedback(
                                                HapticFeedbackType.TextHandleMove,
                                            )
                                        }
                                        lastProgress = nextProgress
                                        scrubProgress = nextProgress
                                        change.consume()
                                    }
                                    scrubProgress?.let { final ->
                                        callbacks.onSeekTo((final * durationMs).toLong())
                                    }
                                    scrubProgress = null
                                } else {
                                    // FLING zone (outer ring band):
                                    // horizontal drag to skip; a slow
                                    // drag peeks the next disc.
                                    var totalX = 0f
                                    down.consume()
                                    while (true) {
                                        val ev = awaitPointerEvent()
                                        val change = ev.changes.firstOrNull() ?: break
                                        if (!change.pressed) break
                                        totalX += change.position.x - change.previousPosition.x
                                        dragOffsetXPx = totalX.coerceIn(-peekMaxPx, peekMaxPx)
                                        change.consume()
                                    }
                                    dragOffsetXPx = 0f
                                    when {
                                        totalX < -flingCommitPx -> callbacks.onNext()
                                        totalX > flingCommitPx -> callbacks.onPrevious()
                                    }
                                }
                            }
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                // Rings + progress arc.
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val centre = Offset(size.width / 2f, size.height / 2f)
                    drawCircle(
                        color = OrbitTokens.RingDim,
                        radius = innerRingPx,
                        style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.dp.toPx()),
                    )
                    drawCircle(
                        color = OrbitTokens.RingViolet,
                        radius = middleRingPx,
                        style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.dp.toPx()),
                    )
                    drawCircle(
                        color = OrbitTokens.RingDim,
                        radius = outerRingPx,
                        style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.dp.toPx()),
                    )
                    // Progress arc on the inner ring, from the top.
                    val shownProgress = scrubProgress ?: progress
                    drawArc(
                        color = song,
                        startAngle = -90f,
                        sweepAngle = (shownProgress * 360f).coerceIn(0f, 360f),
                        useCenter = false,
                        style = androidx.compose.ui.graphics.drawscope.Stroke(
                            width = 3.dp.toPx(),
                        ),
                    )
                }

                // Scrub time readout, floating at the ring's top.
                scrubProgress?.let { scrub ->
                    val scrubMs = (scrub * durationMs).toLong()
                    Text(
                        text = "${formatTime(scrubMs)} / ${formatTime(durationMs)}",
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = song,
                        modifier = Modifier.align(Alignment.TopCenter),
                    )
                }

                // The disc: spins out/in on track change (450 ms).
                //
                // Verdict fix (30 Nov 2026): the disc used to rotate
                // by discRotationDegrees(progress) — a step function
                // of the coarse position ticks, recomposing the disc
                // subtree per tick, so it visibly jumped ("stutters
                // heavily"). It now turns on a time-based Animatable
                // at exactly one revolution per track length while
                // playing, freezing on pause; the value is read
                // inside graphicsLayer, so frames never recompose
                // the disc content. The progress ring (drawArc
                // above) stays the progress indicator. On track
                // change / pause-resume the angle re-syncs to
                // progress × 360° (a ≤2° snap, imperceptible).
                val discRotationAnim = remember { Animatable(0f) }
                LaunchedEffect(track.videoId) {
                    discRotationAnim.snapTo(discRotationDegrees(progress))
                }
                LaunchedEffect(state.isPlaying, track.videoId, durationMs) {
                    if (!state.isPlaying || durationMs <= 0L) return@LaunchedEffect
                    val startAngle = discRotationDegrees(progress)
                    discRotationAnim.snapTo(startAngle)
                    val remainingMs =
                        ((1f - progress) * durationMs).toLong().coerceAtLeast(1L)
                    discRotationAnim.animateTo(
                        targetValue = startAngle + 360f * (1f - progress),
                        animationSpec = tween(
                            durationMillis = remainingMs.toInt(),
                            easing = LinearEasing,
                        ),
                    )
                }
                Box(
                    modifier = Modifier
                        .offset { IntOffset(peekOffsetX.roundToInt(), 0) }
                        .size(discSize),
                    contentAlignment = Alignment.Center,
                ) {
                    AnimatedContent(
                        targetState = track.videoId,
                        transitionSpec = {
                            (fadeIn(tween(OrbitTokens.DiscSwapMs)) +
                                scaleIn(
                                    tween(OrbitTokens.DiscSwapMs),
                                    initialScale = 0.85f,
                                )) togetherWith
                                (fadeOut(tween(OrbitTokens.DiscSwapMs)) +
                                    scaleOut(
                                        tween(OrbitTokens.DiscSwapMs),
                                        targetScale = 0.85f,
                                    ))
                        },
                        label = "orbitDiscSwap",
                    ) { _ ->
                        AsyncImage(
                            model = state.hiresArtworkUrl,
                            contentDescription = "Album artwork for ${track.title}",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer { rotationZ = discRotationAnim.value }
                                .shadow(16.dp, CircleShape)
                                .clip(CircleShape)
                                .combinedClickable(
                                    onClick = {
                                        pulseTrigger++
                                        callbacks.onTogglePlayPause()
                                    },
                                    onDoubleClick = {
                                        burstTrigger++
                                        callbacks.onToggleLike()
                                    },
                                ),
                        )
                    }
                    // Gold pulse ring on centre tap.
                    if (pulseTrigger > 0) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    scaleX = pulseScale.value
                                    scaleY = pulseScale.value
                                    alpha = pulseAlpha.value
                                }
                                .border(2.dp, song, CircleShape),
                        )
                    }
                    // Heart burst from the disc edge on double-tap.
                    if (showBurst) {
                        Icon(
                            imageVector = Icons.Filled.Favorite,
                            contentDescription = null,
                            tint = song,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .offset(x = 8.dp, y = (-8).dp)
                                .size(36.dp)
                                .graphicsLayer {
                                    scaleX = burstScale
                                    scaleY = burstScale
                                    alpha = burstAlpha
                                },
                        )
                    }
                    // Centre play/pause glyph (quiet, over the art).
                    Icon(
                        imageVector = if (state.isPlaying) {
                            Icons.Filled.Pause
                        } else {
                            Icons.Filled.PlayArrow
                        },
                        contentDescription = if (state.isPlaying) "Pause" else "Play",
                        tint = Color.White.copy(alpha = 0.85f),
                        modifier = Modifier.size(44.dp),
                    )
                }

                // Middle-ring queue dots.
                upcoming.forEachIndexed { index, queueTrack ->
                    OrbitQueueDot(
                        accent = song,
                        videoId = queueTrack.videoId,
                        angleDegrees = queueDotAngle(index, upcoming.size),
                        ringRadiusPx = middleRingPx,
                        discBoxSize = discBoxSize,
                        queueIndex = state.currentIndex + 1 + index,
                        dotCount = upcoming.size,
                        onTap = {
                            callbacks.onPlayQueueAt(state.currentIndex + 1 + index)
                        },
                        onReorder = { from, to -> callbacks.onMoveQueueItem(from, to) },
                    )
                }

                // Outer-ring tool dots.
                toolDots.forEachIndexed { index, dot ->
                    val isDownloaded =
                        dot.label == "Download" &&
                            state.downloadState?.status == DownloadStatus.COMPLETED
                    val isDownloading =
                        dot.label == "Download" &&
                            (state.downloadState?.status == DownloadStatus.DOWNLOADING ||
                                state.downloadState?.status == DownloadStatus.QUEUED)
                    OrbitToolDot(
                        accent = song,
                        onAccent = onSong,
                        label = dot.label,
                        angleDegrees = dot.angleDegrees,
                        ringRadiusPx = outerRingPx,
                        discBoxSize = discBoxSize,
                        icon = when (dot.label) {
                            "Queue" -> Icons.AutoMirrored.Filled.QueueMusic
                            "Lyrics" -> Icons.Filled.MusicNote
                            "Download" -> if (isDownloaded) {
                                Icons.Filled.DownloadDone
                            } else if (isDownloading) {
                                Icons.Filled.Downloading
                            } else {
                                Icons.Filled.Download
                            }
                            "Timer" -> Icons.Filled.Timer
                            else -> Icons.Filled.Equalizer
                        },
                        active = isDownloaded,
                        onClick = dot.onClick,
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Title in serif, artist below, centred.
            Text(
                text = track.title,
                style = MaterialTheme.typography.titleLarge,
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                text = track.artist,
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.8f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            if (!track.album.isNullOrBlank()) {
                Text(
                    text = track.album,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.65f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            PlaybackErrorBlock(
                state = state,
                callbacks = callbacks,
                messageColor = Color(0xFFFF8A80),
            )

            Spacer(modifier = Modifier.height(4.dp))

            // Linear seek bar (30 Nov 2026, phone verdict on
            // "Baddek Eih"): the ring was the ONLY seek control and
            // scrubbing around a circle is too imprecise for jumping
            // to a spot in the song. The familiar straight bar now
            // sits under the disc, above the transport — tap to jump,
            // drag to scrub (same seekBarGestures contract as Deck /
            // Clean Light / Frost / Concert, verdict fix #4). It
            // shares the ring's scrubProgress state, so the two never
            // fight: dragging either one shows the scrub readout on
            // the ring and in the times below, releasing seeks. The
            // ring scrub, fling, queue dots and centre tap/double-tap
            // are untouched — the ring stays, the bar is an addition.
            // Appearance core (#55, Dec 2026): hide-the-slider hides
            // this linear bar (its times hide with it — the ring
            // keeps showing progress, so the position is never lost).
            val displayedProgress = scrubProgress ?: progress
            val displayedPositionMs = scrubProgress?.let {
                (it * durationMs).toLong()
            } ?: state.positionMs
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
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = formatTime(displayedPositionMs),
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.85f),
                    )
                    Text(
                        text = "-${formatTime((durationMs - displayedPositionMs).coerceAtLeast(0L))}",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.85f),
                    )
                }
            }
            }

            AbLoopRow(
                abLoop = state.abLoop,
                callbacks = callbacks,
                textColor = Color.White.copy(alpha = 0.75f),
                buttonColor = song,
            )

            // Transport: shuffle / prev / big gold play / next / repeat.
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = callbacks.onToggleShuffle) {
                    Icon(
                        imageVector = Icons.Filled.Shuffle,
                        contentDescription = "Shuffle",
                        tint = if (state.shuffleEnabled) {
                            song
                        } else {
                            Color.White.copy(alpha = 0.7f)
                        },
                    )
                }
                IconButton(onClick = callbacks.onPrevious) {
                    Icon(
                        imageVector = Icons.Filled.SkipPrevious,
                        contentDescription = "Previous",
                        tint = Color.White,
                        modifier = Modifier.size(32.dp),
                    )
                }
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .shadow(12.dp, CircleShape)
                        .clip(CircleShape)
                        .background(song, CircleShape)
                        .combinedClickable(onClick = callbacks.onTogglePlayPause),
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
                IconButton(onClick = callbacks.onNext) {
                    Icon(
                        imageVector = Icons.Filled.SkipNext,
                        contentDescription = "Next",
                        tint = Color.White,
                        modifier = Modifier.size(32.dp),
                    )
                }
                IconButton(onClick = callbacks.onCycleRepeatMode) {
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

/** Point on a circle: [centre] + [radius] at [angleDegrees] clockwise from the top. */
private fun polarPoint(centre: Offset, radiusPx: Float, angleDegrees: Float): Offset {
    val radians = (angleDegrees - 90f) * PI.toFloat() / 180f
    return Offset(
        centre.x + radiusPx * cos(radians),
        centre.y + radiusPx * sin(radians),
    )
}

/**
 * One queue dot on the middle ring. Tap jumps to that song;
 * long-press and drag it AROUND the ring to reorder — the dots
 * re-space with a spring and the list order follows.
 *
 * Drag bookkeeping: [slot] is the dot's slot right now (it changes
 * when the queue moves under the drag); [lastTargetSlot] remembers
 * the last slot a move was issued for, so a move is issued once
 * per slot crossed even if the queue flow has not recomposed yet.
 */
@Composable
private fun OrbitQueueDot(
    accent: Color,
    videoId: String,
    angleDegrees: Float,
    ringRadiusPx: Float,
    discBoxSize: IntSize,
    queueIndex: Int,
    dotCount: Int,
    onTap: () -> Unit,
    onReorder: (from: Int, to: Int) -> Unit,
) {
    val slot = dotIndexForAngle(angleDegrees, dotCount)
    // Live values for the drag handler: the gesture outlives the
    // recompositions that follow each move, so the handler reads
    // these through State (never a stale captured param). The
    // pointerInput itself is keyed on the track id, which is stable
    // across moves — a move must not restart (and cancel) the drag.
    val liveAngle by rememberUpdatedState(angleDegrees)
    val liveSlot by rememberUpdatedState(slot)
    val liveQueueIndex by rememberUpdatedState(queueIndex)
    var dragAngle by remember { mutableStateOf<Float?>(null) }
    var lastTargetSlot by remember(slot) { mutableIntStateOf(slot) }
    // The dot follows the finger while dragging, then springs to
    // its slot when the queue re-spaces.
    val animatedAngle by animateFloatAsState(
        targetValue = dragAngle ?: angleDegrees,
        animationSpec = spring(stiffness = 300f, dampingRatio = 0.63f),
        label = "orbitDotAngle",
    )
    // The dot's top-left in disc-box coordinates, tracked live so
    // the drag math uses the dot's real position, not a stale angle.
    var dotTopLeft by remember { mutableStateOf(Offset.Zero) }
    if (discBoxSize == IntSize.Zero) return
    val centre = Offset(discBoxSize.width / 2f, discBoxSize.height / 2f)
    val point = polarPoint(centre, ringRadiusPx, animatedAngle)
    val touchSizePx = with(LocalDensity.current) { 28.dp.toPx() }
    // Verdict fix (30 Nov 2026): the parent disc Box is
    // contentAlignment = Center, so a child is placed CENTRED first
    // and offset applies after — the old offset (point - size/2)
    // assumed origin placement, so every dot landed at
    // centre + point instead of point. The offset is now
    // point - centre, and the centre is clamped inside the box, so
    // a dot can never paint outside it even if the box is squeezed
    // on a short screen. (The same bug put the tool dots over the
    // transport row — Download on Repeat, EQ clipping Pause.)
    val clampedX = clampDotCoordinate(
        point.x,
        discBoxSize.width.toFloat(),
        touchSizePx / 2f,
    )
    val clampedY = clampDotCoordinate(
        point.y,
        discBoxSize.height.toFloat(),
        touchSizePx / 2f,
    )
    Box(
        modifier = Modifier
            .offset {
                IntOffset(
                    (clampedX - centre.x).roundToInt(),
                    (clampedY - centre.y).roundToInt(),
                )
            }
            .size(28.dp)
            .onGloballyPositioned { coords ->
                // The dot is a direct child of the disc box, so its
                // position in its parent IS disc-box coordinates.
                dotTopLeft = coords.positionInParent()
            }
            .pointerInput(videoId) {
                detectDragGesturesAfterLongPress(
                    onDragStart = {
                        lastTargetSlot = liveSlot
                        dragAngle = liveAngle
                    },
                    onDragEnd = { dragAngle = null },
                    onDragCancel = { dragAngle = null },
                    onDrag = { change, _ ->
                        change.consume()
                        val finger = Offset(
                            dotTopLeft.x + change.position.x,
                            dotTopLeft.y + change.position.y,
                        )
                        val fingerAngle = angleFromCenter(
                            finger.x - centre.x,
                            finger.y - centre.y,
                        )
                        dragAngle = fingerAngle
                        val targetSlot = dotIndexForAngle(fingerAngle, dotCount)
                        if (targetSlot != lastTargetSlot) {
                            val currentQueueIndex =
                                liveQueueIndex + (lastTargetSlot - liveSlot)
                            val toQueueIndex =
                                currentQueueIndex + (targetSlot - lastTargetSlot)
                            if (currentQueueIndex != toQueueIndex) {
                                onReorder(currentQueueIndex, toQueueIndex)
                            }
                            lastTargetSlot = targetSlot
                        }
                    },
                )
            }
            .combinedClickable(onClick = onTap),
        contentAlignment = Alignment.Center,
    ) {
        // The visible dot is smaller than its touch target.
        Box(
            modifier = Modifier
                .size(OrbitTokens.QueueDotSize)
                .clip(CircleShape)
                .background(accent, CircleShape)
                .border(1.dp, Color.Black.copy(alpha = 0.4f), CircleShape),
        )
    }
}

/** One tool dot on the outer ring (Queue / Lyrics / Download / Timer / EQ). */
@Composable
private fun OrbitToolDot(
    accent: Color,
    onAccent: Color,
    label: String,
    angleDegrees: Float,
    ringRadiusPx: Float,
    discBoxSize: IntSize,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    active: Boolean,
    onClick: () -> Unit,
) {
    if (discBoxSize == IntSize.Zero) return
    val centre = Offset(discBoxSize.width / 2f, discBoxSize.height / 2f)
    val point = polarPoint(centre, ringRadiusPx, angleDegrees)
    val dotSizePx = with(LocalDensity.current) { OrbitTokens.ToolDotSize.toPx() }
    // Verdict fix (30 Nov 2026): the parent disc Box is
    // contentAlignment = Center, so a child is placed CENTRED first
    // and offset applies after — the old offset (point - size/2)
    // assumed origin placement, so every dot landed at
    // centre + point instead of point. On the user's phone the
    // bottom-arc dots sat ~200 dp too low: Download over Repeat,
    // EQ clipping the gold pause button (screenshot measurements
    // match centre + point exactly). The offset is now
    // point - centre, and the centre is clamped inside the box, so
    // NO tool dot can ever overlap a transport control, even if
    // the box is squeezed on a short screen. The tap hit-test
    // (dotCentres) already used the intended positions, so taps
    // now land on the visible dots too.
    val clampedX = clampDotCoordinate(
        point.x,
        discBoxSize.width.toFloat(),
        dotSizePx / 2f,
    )
    val clampedY = clampDotCoordinate(
        point.y,
        discBoxSize.height.toFloat(),
        dotSizePx / 2f,
    )
    Box(
        modifier = Modifier
            .offset {
                IntOffset(
                    (clampedX - centre.x).roundToInt(),
                    (clampedY - centre.y).roundToInt(),
                )
            }
            .size(OrbitTokens.ToolDotSize)
            .clip(CircleShape)
            .background(
                if (active) {
                    accent
                } else {
                    OrbitTokens.Surface
                },
                CircleShape,
            )
            .border(
                1.dp,
                if (active) accent else accent.copy(alpha = 0.45f),
                CircleShape,
            )
            .combinedClickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (active) onAccent else Color.White,
            modifier = Modifier.size(18.dp),
        )
    }
}
