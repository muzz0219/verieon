package com.mozammil.verieon.ui.aurora

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.mozammil.verieon.ui.common.VerieonBottomSheet
import com.mozammil.verieon.ui.theme.DesignTokens
import kotlin.math.cos
import kotlin.math.sin

/**
 * Mood Dial UI (redesign Stage 2, Aurora).
 *
 * A circular colour dial: drag around it and the entire app's ambient
 * palette shifts in real time — clockwise warms toward gold/amber,
 * counter-clockwise cools toward violet/teal. The artwork stays the
 * same; only the light around it changes. Haptic ticks mark the 8
 * named stops, and the chosen offset is remembered per mood tag
 * (Focus / Workout / Night) by [MoodDialViewModel].
 *
 * The compact [MoodDialButton] lives on the player (top right, where
 * the mockup puts the glowing dial) and on Home; tapping it opens
 * the full [MoodDialSheet] with the big dial and the mood chips.
 */

/** Sweep colours, one per stop, clockwise from the top. */
private val DialSweepColors = listOf(
    Color(0xFFE8E0D0), // Artwork — warm neutral
    Color(0xFFFF7A29), // Ember
    Color(0xFFD4AF37), // Gold
    Color(0xFFF472B6), // Rose
    Color(0xFF9CA3AF), // Mono — grey
    Color(0xFF4C1D95), // Midnight — deep violet
    Color(0xFF0D9488), // Teal
    Color(0xFF7C4DFF), // Violet
)

/** One-line description per stop, shown under the dial. */
fun moodStopDescription(stop: MoodDialStop): String = when (stop) {
    MoodDialStop.ARTWORK -> "From the playing song — the light follows the artwork."
    MoodDialStop.EMBER -> "Warm ember glow."
    MoodDialStop.GOLD -> "Golden hour light."
    MoodDialStop.ROSE -> "Soft rose light."
    MoodDialStop.VIOLET -> "Cool violet light."
    MoodDialStop.TEAL -> "Deep teal light."
    MoodDialStop.MIDNIGHT -> "Dark violet night."
    MoodDialStop.MONO -> "No colour — monochrome light."
}

/** Marker position on a dial of [radiusPx], at dial angle [angleDegrees]. */
private fun markerOffset(angleDegrees: Float, radiusPx: Float): Offset {
    val radians = Math.toRadians(angleDegrees.toDouble())
    return Offset(
        x = (radiusPx * sin(radians)).toFloat(),
        y = (-radiusPx * cos(radians)).toFloat(),
    )
}

/**
 * The dial ring itself: a sweep-gradient circle with a gold marker
 * dot at the current angle. Dragging anywhere on the ring (or
 * inside it) moves the offset; releasing snaps to the nearest stop.
 */
@Composable
fun MoodDial(
    offset: Float,
    onOffsetLive: (Float) -> Unit,
    onOffsetCommitted: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    var lastTickStop by remember { mutableStateOf(stopForOffset(offset)) }
    // The gesture block outlives a recomposition, so it must read the
    // latest offset through updated state — never a stale closure.
    val currentOffset by rememberUpdatedState(offset)
    val sweep = remember {
        Brush.sweepGradient(DialSweepColors)
    }
    Box(
        modifier = modifier
            .size(248.dp)
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { startOffset ->
                        lastTickStop = stopForOffset(currentOffset)
                        val angle = angleForPoint(
                            dx = startOffset.x - size.width / 2f,
                            dy = startOffset.y - size.height / 2f,
                        )
                        onOffsetLive(offsetForAngle(angle))
                    },
                    onDragEnd = {
                        // Snap to the nearest named stop on release.
                        onOffsetCommitted(stopForOffset(currentOffset).offset)
                    },
                    onDragCancel = { onOffsetCommitted(stopForOffset(currentOffset).offset) },
                    onDrag = { change, _ ->
                        change.consume()
                        val angle = angleForPoint(
                            dx = change.position.x - size.width / 2f,
                            dy = change.position.y - size.height / 2f,
                        )
                        val next = offsetForAngle(angle)
                        val stop = stopForOffset(next)
                        if (stop != lastTickStop) {
                            lastTickStop = stop
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        onOffsetLive(next)
                    },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val radius = size.minDimension / 2f
            // Sweep gradients start at 3 o'clock; rotate the ring so
            // Artwork (0°) sits at the top like a clock.
            rotate(-90f, pivot = center) {
                drawCircle(
                    brush = sweep,
                    radius = radius,
                    center = center,
                    style = Stroke(width = 28.dp.toPx()),
                )
            }
            // Marker dot on the ring at the current angle.
            val marker = center + markerOffset(
                angleDegrees = angleForOffset(offset),
                radiusPx = radius,
            )
            drawCircle(
                color = Color.White,
                radius = 14.dp.toPx(),
                center = marker,
            )
            drawCircle(
                color = AuroraTokens.Gold,
                radius = 9.dp.toPx(),
                center = marker,
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = stopForOffset(offset).label,
                style = MaterialTheme.typography.titleLarge,
                color = Color.White,
                textAlign = TextAlign.Center,
            )
            Text(
                text = "Drag to shift the light",
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.7f),
                textAlign = TextAlign.Center,
            )
        }
    }
}

/** Compact dial button for the player top row and Home. */
@Composable
fun MoodDialButton(
    viewModel: MoodDialViewModel = hiltViewModel(),
    modifier: Modifier = Modifier,
) {
    val offset by viewModel.offset.collectAsState()
    val stop by viewModel.stop.collectAsState()
    val tag by viewModel.tag.collectAsState()
    var showSheet by remember { mutableStateOf(false) }
    val sweep = remember { Brush.sweepGradient(DialSweepColors) }
    IconButton(
        onClick = { showSheet = true },
        modifier = modifier
            .size(DesignTokens.MinTouchTarget)
            .semantics {
                contentDescription = "Mood Dial — ${stop.label} for ${tag.label}"
            },
    ) {
        Canvas(modifier = Modifier.size(36.dp)) {
            val radius = size.minDimension / 2f
            rotate(-90f, pivot = center) {
                drawCircle(
                    brush = sweep,
                    radius = radius,
                    center = center,
                    style = Stroke(width = 5.dp.toPx()),
                )
            }
            val marker = center + markerOffset(
                angleDegrees = angleForOffset(offset),
                radiusPx = radius - 2.dp.toPx(),
            )
            drawCircle(color = Color.White, radius = 6.dp.toPx(), center = marker)
            drawCircle(color = AuroraTokens.Gold, radius = 4.dp.toPx(), center = marker)
        }
    }
    if (showSheet) {
        MoodDialSheet(
            viewModel = viewModel,
            onDismiss = { showSheet = false },
        )
    }
}

/** The full dial sheet: big dial, mood chips, stop note, reset. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MoodDialSheet(
    viewModel: MoodDialViewModel = hiltViewModel(),
    onDismiss: () -> Unit,
) {
    val offset by viewModel.offset.collectAsState()
    val stop by viewModel.stop.collectAsState()
    val tag by viewModel.tag.collectAsState()
    // Polish build (30 Nov 2026): the shared VerieonBottomSheet —
    // full-expand state, drag handle, spring entrance — never a
    // bare ModalBottomSheet that pops in dead.
    VerieonBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF1D1A24),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = DesignTokens.ScreenPadding)
                .padding(bottom = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = "Mood Dial",
                style = MaterialTheme.typography.titleLarge,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Drag around the dial — the whole app's light follows. " +
                    "The artwork stays the same.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(16.dp))
            MoodDial(
                offset = offset,
                onOffsetLive = { viewModel.setOffsetLive(it) },
                onOffsetCommitted = { snapped ->
                    viewModel.setOffsetLive(snapped)
                    viewModel.commitOffset()
                },
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = moodStopDescription(stop),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(16.dp))
            // Mood tags: the offset is remembered per tag.
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MoodTag.entries.forEach { mood ->
                    FilterChip(
                        selected = mood == tag,
                        onClick = { viewModel.setTag(mood) },
                        label = { Text(mood.label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = AuroraTokens.Gold,
                            selectedLabelColor = Color.Black,
                        ),
                    )
                }
            }
            Text(
                text = "Remembered for ${tag.label} — switch moods and the " +
                    "light follows what you taught it.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 8.dp),
            )
            Spacer(modifier = Modifier.height(8.dp))
            TextButton(onClick = { viewModel.resetToArtwork() }) {
                Text("Reset to artwork")
            }
        }
    }
}
