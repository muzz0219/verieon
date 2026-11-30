package com.mozammil.verieon.ui.player

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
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
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.mozammil.verieon.domain.player.RepeatMode
import kotlin.math.roundToInt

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
) {
    Column(modifier = modifier) {
        val duration = durationMs.coerceAtLeast(0L)
        val displayedPosition = sliderPosition ?: positionMs.toFloat()
        Slider(
            value = displayedPosition.coerceIn(0f, duration.toFloat().coerceAtLeast(1f)),
            onValueChange = onSliderChange,
            onValueChangeFinished = onSeekFinished,
            valueRange = 0f..duration.toFloat().coerceAtLeast(1f),
            colors = SliderDefaults.colors(
                thumbColor = artColor,
                activeTrackColor = artColor,
                inactiveTrackColor = artColor.copy(alpha = 0.25f),
            ),
            modifier = Modifier.fillMaxWidth(),
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = formatTime(sliderPosition?.toLong() ?: positionMs),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = formatTime(duration),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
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
) {
    // Transport: shuffle, previous, big central play/pause,
    // next, repeat — always visible, nothing below the fold.
    Row(
        modifier = modifier.fillMaxWidth(),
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
                    artColor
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
                modifier = Modifier.size(38.dp),
            )
        }
        Surface(
            color = artColor,
            shape = CircleShape,
            modifier = Modifier.size(72.dp),
        ) {
            IconButton(
                onClick = onTogglePlayPause,
                modifier = Modifier.fillMaxSize(),
            ) {
                Icon(
                    imageVector = if (isPlaying) {
                        Icons.Filled.Pause
                    } else {
                        Icons.Filled.PlayArrow
                    },
                    contentDescription = if (isPlaying) "Pause" else "Play",
                    tint = onArtColor,
                    modifier = Modifier.size(42.dp),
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
                    artColor
                },
                modifier = Modifier.size(26.dp),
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
