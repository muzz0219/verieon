package com.mozammil.verieon.ui.player

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode as AnimationRepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Comment
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.mozammil.verieon.ui.haptics.LocalVerieonHaptics
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.mozammil.verieon.domain.player.RepeatMode
import com.mozammil.verieon.model.PlayerButtonsStyle
import com.mozammil.verieon.model.PlayerSliderStyle
import com.mozammil.verieon.model.swipeRequiredFraction
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

/** Format milliseconds as m:ss. Shared by the player screens. */
internal fun formatTime(ms: Long): String {
    val totalSeconds = (ms.coerceAtLeast(0L) / 1_000).toInt()
    return "%d:%02d".format(totalSeconds / 60, totalSeconds % 60)
}

/**
 * Like button (Slice F extraction — the code is byte-identical to
 * what NowPlayingScreen rendered before; only the state became
 * parameters). The heart-burst animation lives here too.
 *
 * The content descriptions ("Like" / "Unlike") are what the
 * regression test asserts on.
 */
@Composable
fun LikeButton(
    isLiked: Boolean,
    artColor: Color,
    heartScale: Animatable<Float, AnimationVector1D>,
    burstTrigger: Int,
    onToggleLike: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        IconButton(onClick = onToggleLike) {
            Icon(
                imageVector = if (isLiked) {
                    Icons.Filled.Favorite
                } else {
                    Icons.Outlined.FavoriteBorder
                },
                contentDescription = if (isLiked) "Unlike" else "Like",
                tint = if (isLiked) artColor else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier
                    .size(30.dp)
                    .scale(heartScale.value),
            )
        }
        HeartBurst(trigger = burstTrigger)
    }
}

/**
 * Seek bar + time labels (Slice F extraction). `sliderPosition` is
 * the in-progress drag position, or null while not dragging.
 *
 * Appearance core (Echo §9.5.4 #52–55, Dec 2026):
 * - [hidden]: the bar is gone, only the time labels remain.
 * - [style] WAVY: the track is a hand-drawn sine wave; SLIM: a
 *   2 dp line with a small thumb. Both are drawn + gestured by
 *   [StyledSeekTrack] (seekBarGestures, same tap/drag contract as
 *   the Slider). [squiggly] forces the wavy track whatever the
 *   style is (Echo's squiggly slider). DEFAULT keeps the Material
 *   Slider exactly as before.
 * - [showRemainingTime]: the right label is "-m:ss" remaining
 *   (Aurora) instead of the total duration.
 */
@Composable
fun SeekBarSection(
    positionMs: Long,
    durationMs: Long,
    sliderPosition: Float?,
    onSliderChange: (Float) -> Unit,
    onSeekFinished: () -> Unit,
    artColor: Color,
    modifier: Modifier = Modifier,
    style: PlayerSliderStyle = PlayerSliderStyle.DEFAULT,
    squiggly: Boolean = false,
    hidden: Boolean = false,
    showRemainingTime: Boolean = false,
    inactiveColor: Color? = null,
    // Aurora's time labels are white on the aurora; other styles
    // use onSurfaceVariant. Null keeps the default.
    labelColor: Color? = null,
) {
    Column(modifier = modifier) {
        val duration = durationMs.coerceAtLeast(0L)
        val displayedPosition = sliderPosition ?: positionMs.toFloat()
        if (!hidden) {
        // Slider haptics (Echo #106): one tick per 5 seconds of
        // scrubbing, gated by the haptics settings through
        // LocalVerieonHaptics (provided by NowPlayingScreen).
        val haptics = LocalVerieonHaptics.current
        var lastTickBucket by remember { mutableIntStateOf(-1) }
        val tickSlider: (Float) -> Unit = { value ->
            val bucket = (value / 5000f).toInt()
            if (bucket != lastTickBucket) {
                lastTickBucket = bucket
                haptics.sliderTick()
            }
            onSliderChange(value)
        }
            if (style == PlayerSliderStyle.DEFAULT && !squiggly) {
                Slider(
                    value = displayedPosition.coerceIn(0f, duration.toFloat().coerceAtLeast(1f)),
                    onValueChange = tickSlider,
                    onValueChangeFinished = onSeekFinished,
                    valueRange = 0f..duration.toFloat().coerceAtLeast(1f),
                    colors = SliderDefaults.colors(
                        thumbColor = artColor,
                        activeTrackColor = artColor,
                        inactiveTrackColor = inactiveColor
                            ?: artColor.copy(alpha = 0.25f),
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                StyledSeekTrack(
                    positionMs = positionMs,
                    durationMs = durationMs,
                    sliderPosition = sliderPosition,
                    onSliderChange = tickSlider,
                    onSeekFinished = onSeekFinished,
                    artColor = artColor,
                    wavy = style == PlayerSliderStyle.WAVY || squiggly,
                    inactiveColor = inactiveColor,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = formatTime(sliderPosition?.toLong() ?: positionMs),
                style = MaterialTheme.typography.bodySmall,
                color = labelColor ?: MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = if (showRemainingTime) {
                    val remaining = (duration - (sliderPosition?.toLong() ?: positionMs))
                        .coerceAtLeast(0L)
                    "-${formatTime(remaining)}"
                } else {
                    formatTime(duration)
                },
                style = MaterialTheme.typography.bodySmall,
                color = labelColor ?: MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * Hand-drawn seek track (Appearance core): a wavy sine track or a
 * slim 2 dp line, with a thumb dot at the playhead. Gestures are
 * [seekBarGestures] — tap seeks at once, horizontal drag scrubs
 * live and seeks on release, vertical movement never seeks — the
 * same contract as the Material Slider above.
 */
@Composable
fun StyledSeekTrack(
    positionMs: Long,
    durationMs: Long,
    sliderPosition: Float?,
    onSliderChange: (Float) -> Unit,
    onSeekFinished: () -> Unit,
    artColor: Color,
    wavy: Boolean,
    inactiveColor: Color? = null,
    modifier: Modifier = Modifier,
) {
    val duration = durationMs.coerceAtLeast(0L)
    val displayed = sliderPosition ?: positionMs.toFloat()
    val fraction = (displayed / duration.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
    val inactive = inactiveColor ?: artColor.copy(alpha = 0.25f)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(28.dp)
            .seekBarGestures(
                durationMs = duration,
                onScrub = { scrubFraction ->
                    // Null = finger lifted; the seek already fired
                    // through onSeekTo — nothing more to do.
                    scrubFraction?.let { onSliderChange(it * duration) }
                },
                onSeekTo = { ms ->
                    onSliderChange(ms.toFloat())
                    onSeekFinished()
                },
            )
            .clipToBounds(),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val widthPx = size.width
            val heightPx = size.height
            val centerY = heightPx / 2f
            val progressX = fraction * widthPx
            if (wavy) {
                val amplitude = 3.5.dp.toPx()
                val wavelength = 26.dp.toPx()
                val stroke = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round)
                fun wavePath(): Path = Path().apply {
                    moveTo(0f, centerY)
                    var x = 0f
                    while (x < widthPx) {
                        val nextX = (x + wavelength / 4f).coerceAtMost(widthPx)
                        val y = centerY + sin((x / wavelength) * 2f * PI.toFloat()) * amplitude
                        lineTo(nextX, y)
                        x = nextX
                    }
                }
                drawPath(wavePath(), inactive, style = stroke)
                clipRect(right = progressX) {
                    drawPath(wavePath(), artColor, style = stroke)
                }
            } else {
                val trackY = centerY
                drawLine(
                    inactive,
                    Offset(0f, trackY),
                    Offset(widthPx, trackY),
                    strokeWidth = 2.dp.toPx(),
                    cap = StrokeCap.Round,
                )
                drawLine(
                    artColor,
                    Offset(0f, trackY),
                    Offset(progressX, trackY),
                    strokeWidth = 2.dp.toPx(),
                    cap = StrokeCap.Round,
                )
            }
            // Thumb dot at the playhead.
            drawCircle(
                color = artColor,
                radius = if (wavy) 6.dp.toPx() else 5.dp.toPx(),
                center = Offset(progressX.coerceIn(0f, widthPx), centerY),
            )
        }
    }
}

/**
 * Swipe-to-skip gesture (Echo §9.5.4 #62–63 + #78, Dec 2026).
 * A horizontal drag past [swipeRequiredFraction] of the width
 * skips: swipe left → next, swipe right → previous. Only
 * horizontal movement counts — a vertical drag (scrolling the
 * player column, pulling the sheet down) is never consumed, so
 * the sheet dismiss and the column scroll keep working. The
 * inner gesture wins when nested (a skin's own horizontal drag
 * consumes first), so this never fights a skin's flick grammar.
 */
fun Modifier.swipeToSkip(
    enabled: Boolean,
    sensitivity: Float,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
): Modifier {
    if (!enabled) return this
    return this.pointerInput(sensitivity) {
        val requiredFraction = swipeRequiredFraction(sensitivity)
        awaitEachGesture {
            val down = awaitFirstDown()
            var totalDx = 0f
            var horizontal = false
            while (true) {
                val event = awaitPointerEvent()
                val change = event.changes.firstOrNull() ?: break
                if (!change.pressed) {
                    if (horizontal &&
                        abs(totalDx) > size.width * requiredFraction
                    ) {
                        if (totalDx < 0) onNext() else onPrevious()
                    }
                    break
                }
                val dx = change.position.x - down.position.x
                val dy = change.position.y - down.position.y
                totalDx = dx
                if (!horizontal &&
                    abs(dx) > viewConfiguration.touchSlop &&
                    abs(dx) > abs(dy)
                ) {
                    horizontal = true
                }
                if (horizontal) change.consume()
            }
        }
    }
}

/**
 * Wavy play/pause icon (Echo §9.5.4 #54, Dec 2026): while playing,
 * the icon gently bobs and breathes on a sine wave; paused it is
 * still. A static icon when [wavy] is off.
 */
@Composable
fun WavyPlayPauseIcon(
    isPlaying: Boolean,
    wavy: Boolean,
    tint: Color,
    size: Dp,
    modifier: Modifier = Modifier,
) {
    if (!wavy) {
        Icon(
            imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
            contentDescription = if (isPlaying) "Pause" else "Play",
            tint = tint,
            modifier = modifier.size(size),
        )
        return
    }
    val transition = rememberInfiniteTransition(label = "wavyPlayPause")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = LinearEasing),
            repeatMode = AnimationRepeatMode.Restart,
        ),
        label = "wavyPhase",
    )
    val bob = if (isPlaying) sin(phase) * 3f else 0f
    val breathe = if (isPlaying) 1f + 0.05f * sin(phase * 2f) else 1f
    Icon(
        imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
        contentDescription = if (isPlaying) "Pause" else "Play",
        tint = tint,
        modifier = modifier
            .size(size)
            .offset { IntOffset(0, bob.roundToInt()) }
            .scale(breathe),
    )
}

/**
 * Animated canvas over the player artwork (Echo §9.5.4 #64, Dec
 * 2026) — Verieon's own take: five equaliser bars dancing at the
 * bottom of the artwork while the song plays, settling low when
 * paused. No video, no network — pure Canvas, driven by
 * [isPlaying].
 */
@Composable
fun CanvasThumbnailOverlay(
    isPlaying: Boolean,
    color: Color,
    modifier: Modifier = Modifier,
) {
    val transition = rememberInfiniteTransition(label = "canvasThumbnail")
    // Five bars, five different periods — a fixed count, so the
    // animateFloat calls run in the same order every composition.
    val periods = listOf(620, 780, 540, 900, 700)
    val heights = periods.mapIndexed { index, period ->
        transition.animateFloat(
            initialValue = 0.25f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(period, easing = FastOutSlowInEasing),
                repeatMode = AnimationRepeatMode.Reverse,
            ),
            label = "canvasBar$index",
        )
    }
    Canvas(modifier = modifier) {
        val barCount = heights.size
        val gap = size.width * 0.04f
        val barWidth = (size.width - gap * (barCount + 1)) / barCount
        val maxHeight = size.height * 0.45f
        heights.forEachIndexed { index, heightState ->
            val h = if (isPlaying) heightState.value else 0.25f
            val left = gap + index * (barWidth + gap)
            drawRoundRect(
                color = color.copy(alpha = 0.85f),
                topLeft = Offset(left, size.height - h * maxHeight),
                size = androidx.compose.ui.geometry.Size(barWidth, h * maxHeight),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(
                    barWidth / 2f,
                    barWidth / 2f,
                ),
            )
        }
    }
}

/**
 * Animated canvas for album pages (Echo §9.5.4 #65, Dec 2026):
 * slow sine waves drifting behind the album cover. Decorative
 * only — it never touches playback.
 */
@Composable
fun AlbumCanvasBackdrop(
    color: Color,
    modifier: Modifier = Modifier,
) {
    val transition = rememberInfiniteTransition(label = "albumCanvas")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(6000, easing = LinearEasing),
            repeatMode = AnimationRepeatMode.Restart,
        ),
        label = "albumCanvasPhase",
    )
    Canvas(modifier = modifier) {
        val waves = listOf(
            Triple(0.32f, 0.10f, 90.dp.toPx()),
            Triple(0.22f, 0.16f, 60.dp.toPx()),
            Triple(0.14f, 0.24f, 40.dp.toPx()),
        )
        waves.forEachIndexed { index, (alpha, baseY, amplitude) ->
            val path = Path().apply {
                moveTo(0f, size.height * baseY)
                var x = 0f
                while (x <= size.width) {
                    val y = size.height * baseY +
                        sin((x / size.width) * 2f * PI.toFloat() + phase + index) * amplitude
                    lineTo(x, y)
                    x += 8f
                }
                lineTo(size.width, size.height)
                lineTo(0f, size.height)
                close()
            }
            drawPath(path, color.copy(alpha = alpha))
        }
    }
}

/**
 * Tap + horizontal-drag to seek, for the skins whose progress bar is
 * a custom-drawn line instead of a Material Slider.
 *
 * Phone-verdict fix #4 (30 Nov 2026, screenshot 1000251173): the
 * Deck skin's progress line was display-only — a plain Box with no
 * gesture at all — so tapping anywhere on it did nothing. Clean
 * Light and Frost had the same dead bar; the Concert dotted bar
 * only tapped, it never scrubbed. The Slider skins (Aurora /
 * Material / Full-art / Apple / Cassette / Vinyl / Neon /
 * Waveform) seek with a Slider, and the Orbit ring already seeks —
 * Orbit now ALSO uses this for the linear seek bar under the disc
 * (30 Nov 2026: ring-only seeking was too imprecise), sharing the
 * ring's scrub state.
 *
 * Behaviour (same contract as the Slider skins): a clean tap seeks
 * to the tapped fraction at once; a horizontal drag scrubs live
 * through [onScrub] (the caller shows that fraction until the
 * finger lifts) and seeks once on release. A drag that turns out
 * to be vertical — the user scrolling the player column, or
 * swiping the bottom sheet down — never seeks: it only counts as
 * a scrub while horizontal movement beats both the touch slop and
 * the vertical movement, and only a finger that never moved past
 * the slop counts as a tap. Nothing is consumed on a vertical
 * drag, so the column scroll and the sheet dismiss keep working.
 *
 * Attach it to a touch strip around the drawn line (line + time
 * numerals), never to the 3–4 dp line itself — the line alone is
 * too thin to hit reliably.
 */
fun Modifier.seekBarGestures(
    durationMs: Long,
    onScrub: (Float?) -> Unit,
    onSeekTo: (Long) -> Unit,
): Modifier = pointerInput(durationMs) {
    val touchSlop = viewConfiguration.touchSlop
    awaitEachGesture {
        val down = awaitFirstDown()
        var scrubbing = false
        var moved = false
        var fraction = (down.position.x / size.width).coerceIn(0f, 1f)
        while (true) {
            val event = awaitPointerEvent()
            val change = event.changes.firstOrNull() ?: break
            if (!change.pressed) {
                // Finger lifted.
                if (scrubbing) {
                    onSeekTo((fraction * durationMs).toLong())
                    onScrub(null)
                } else if (!moved) {
                    // A clean tap: seek to where it landed.
                    onSeekTo((fraction * durationMs).toLong())
                }
                // Otherwise it was a scroll — do nothing.
                break
            }
            val dx = change.position.x - down.position.x
            val dy = change.position.y - down.position.y
            if (abs(dx) > touchSlop || abs(dy) > touchSlop) moved = true
            if (!scrubbing && abs(dx) > touchSlop && abs(dx) > abs(dy)) {
                scrubbing = true
            }
            if (scrubbing) {
                fraction = (change.position.x / size.width).coerceIn(0f, 1f)
                onScrub(fraction)
                change.consume()
            }
        }
    }
}

/**
 * 10-second seek buttons (fix/player-audio, Echo #159). A slim row
 * shown under the transport controls when the setting is on — a
 * separate row, not two more buttons squeezed into the transport
 * row, so the five transport buttons never overflow a narrow
 * screen. Every skin and fallback style reuses this one row, so
 * the buttons look the same everywhere; only the tint follows the
 * skin. The taps go through [PlayerViewModel.seekBack10] /
 * [seekForward10], which honour the add-up setting (#160).
 */
@Composable
fun SeekStepButtonsRow(
    onSeekBack10: () -> Unit,
    onSeekForward10: () -> Unit,
    tint: Color,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(
            onClick = onSeekBack10,
            modifier = Modifier.size(48.dp),
        ) {
            Icon(
                imageVector = Icons.Filled.Replay10,
                contentDescription = "Back 10 seconds",
                tint = tint,
                modifier = Modifier.size(30.dp),
            )
        }
        Spacer(modifier = Modifier.width(32.dp))
        IconButton(
            onClick = onSeekForward10,
            modifier = Modifier.size(48.dp),
        ) {
            Icon(
                imageVector = Icons.Filled.Forward10,
                contentDescription = "Forward 10 seconds",
                tint = tint,
                modifier = Modifier.size(30.dp),
            )
        }
    }
}

/**
 * Transport row (Slice F extraction): shuffle, previous, big
 * central play/pause, next, repeat — always visible, nothing below
 * the fold. The content descriptions ("Play" / "Pause", "Previous",
 * "Next", "Shuffle on/off", "Repeat off/one/all") are what the
 * regression test asserts on.
 *
 * Appearance core (Echo §9.5.4 #51 + #54, Dec 2026):
 * - [buttonsStyle] PRIMARY tints prev/next + active states with
 *   the song colour; TERTIARY uses the theme tertiary colour for
 *   the play disc and the active states; DEFAULT is the shipped
 *   look (song-colour disc, un-tinted prev/next).
 * - [wavyPlayPause] animates the play/pause icon (see
 *   [WavyPlayPauseIcon]); off means a static icon.
 */
@Composable
fun TransportControls(
    isPlaying: Boolean,
    shuffleEnabled: Boolean,
    repeatMode: RepeatMode,
    artColor: Color,
    onArtColor: Color,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeatMode: () -> Unit,
    modifier: Modifier = Modifier,
    buttonsStyle: PlayerButtonsStyle = PlayerButtonsStyle.DEFAULT,
    wavyPlayPause: Boolean = true,
    /** Fix/player-audio (#159): show the 10-second seek buttons below the transport row. */
    showSeekButtons: Boolean = false,
    onSeekBack10: () -> Unit = {},
    onSeekForward10: () -> Unit = {},
) {
    // Transport: shuffle, previous, big central play/pause,
    // next, repeat — always visible, nothing below the fold.
    val tertiary = MaterialTheme.colorScheme.tertiary
    val discColor = when (buttonsStyle) {
        PlayerButtonsStyle.TERTIARY -> tertiary
        else -> artColor
    }
    val activeTint = when (buttonsStyle) {
        PlayerButtonsStyle.TERTIARY -> tertiary
        else -> artColor
    }
    val sideTint: Color? = when (buttonsStyle) {
        PlayerButtonsStyle.PRIMARY -> artColor
        PlayerButtonsStyle.TERTIARY -> tertiary
        PlayerButtonsStyle.DEFAULT -> null
    }
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
        IconButton(
            onClick = onToggleShuffle,
            modifier = Modifier.size(48.dp),
        ) {
            Icon(
                imageVector = Icons.Filled.Shuffle,
                contentDescription = if (shuffleEnabled) {
                    "Shuffle on"
                } else {
                    "Shuffle off"
                },
                tint = if (shuffleEnabled) {
                    activeTint
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier.size(26.dp),
            )
        }
        IconButton(
            onClick = onPrevious,
            modifier = Modifier.size(56.dp),
        ) {
            Icon(
                imageVector = Icons.Filled.SkipPrevious,
                contentDescription = "Previous",
                tint = sideTint ?: Color.Unspecified,
                modifier = Modifier.size(38.dp),
            )
        }
        Surface(
            color = discColor,
            shape = CircleShape,
            modifier = Modifier.size(72.dp),
        ) {
            IconButton(
                onClick = onTogglePlayPause,
                modifier = Modifier.fillMaxSize(),
            ) {
                WavyPlayPauseIcon(
                    isPlaying = isPlaying,
                    wavy = wavyPlayPause,
                    tint = onArtColor,
                    size = 42.dp,
                )
            }
        }
        IconButton(
            onClick = onNext,
            modifier = Modifier.size(56.dp),
        ) {
            Icon(
                imageVector = Icons.Filled.SkipNext,
                contentDescription = "Next",
                tint = sideTint ?: Color.Unspecified,
                modifier = Modifier.size(38.dp),
            )
        }
        IconButton(
            onClick = onCycleRepeatMode,
            modifier = Modifier.size(48.dp),
        ) {
            Icon(
                imageVector = when (repeatMode) {
                    RepeatMode.ONE -> Icons.Filled.RepeatOne
                    else -> Icons.Filled.Repeat
                },
                contentDescription = when (repeatMode) {
                    RepeatMode.OFF -> "Repeat off"
                    RepeatMode.ONE -> "Repeat one"
                    RepeatMode.ALL -> "Repeat all"
                },
                tint = if (repeatMode == RepeatMode.OFF) {
                    MaterialTheme.colorScheme.onSurfaceVariant
                } else {
                    activeTint
                },
                modifier = Modifier.size(26.dp),
            )
        }
        }
        // Fix/player-audio (#159): the 10-second seek buttons sit
        // below the transport row when the setting is on.
        if (showSeekButtons) {
            SeekStepButtonsRow(
                onSeekBack10 = onSeekBack10,
                onSeekForward10 = onSeekForward10,
                tint = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

/**
 * Heart-burst on like (ARCHITECTURE.md §11): six small hearts fly out
 * from the like button and fade. Hand-rolled Compose only — no
 * animation library. A new [trigger] value replays the burst.
 */
@Composable
private fun HeartBurst(trigger: Int, modifier: Modifier = Modifier) {
    if (trigger == 0) return
    key(trigger) {
        val progress = remember { Animatable(0f) }
        LaunchedEffect(Unit) {
            progress.animateTo(1f, tween(650, easing = FastOutSlowInEasing))
        }
        val p = progress.value
        Box(modifier = modifier, contentAlignment = Alignment.Center) {
            // (dx, dy) offsets in dp from the button centre.
            listOf(
                -36f to -28f, 36f to -28f, -44f to 6f,
                44f to 6f, -20f to -44f, 20f to -44f,
            ).forEach { (dx, dy) ->
                Icon(
                    imageVector = Icons.Filled.Favorite,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary.copy(
                        alpha = (1f - p).coerceIn(0f, 1f),
                    ),
                    modifier = Modifier
                        .size((14 * (1f - p * 0.4f)).dp)
                        .offset {
                            IntOffset((dx * p).roundToInt(), (dy * p).roundToInt())
                        },
                )
            }
        }
    }
}
