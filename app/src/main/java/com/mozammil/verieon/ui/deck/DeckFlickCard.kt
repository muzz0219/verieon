package com.mozammil.verieon.ui.deck

import android.widget.Toast
import androidx.compose.animation.core.animateOffsetAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/**
 * The four-way flick, as a card wrapper (redesign Stage 3,
 * Direction 3 — DECK).
 *
 * The card follows the finger; a coloured edge + label reveal the
 * action as you drag (gold = play, violet = queue, grey-red =
 * dismiss/remove). Release past the threshold commits with a
 * haptic tick + a one-line toast; release short springs home
 * (stiffness ~300, damping ~22 — the deck spring).
 *
 * [axis] keeps the flick out of the parent scroll's way: cards in
 * a horizontal row flick VERTICAL only, rows in a vertical list
 * flick HORIZONTAL only, and the player fan (no scroll parent)
 * flicks BOTH ways. Actions the surface cannot perform are not
 * offered — see [deckActionFor] — so the card springs home for
 * them instead of promising a dead gesture.
 */
enum class FlickAxis { HORIZONTAL, VERTICAL, BOTH }

private fun edgeColor(action: FlickAction): Color = when (action) {
    FlickAction.PLAY,
    FlickAction.PLAY_NEXT,
    FlickAction.NEXT_TRACK,
    FlickAction.PREVIOUS_TRACK,
    FlickAction.LIKE -> DeckTokens.Gold
    FlickAction.ADD_TO_QUEUE -> DeckTokens.Violet
    FlickAction.DISMISS,
    FlickAction.REMOVE,
    FlickAction.MOVE_TO_END -> Color(0xFFB0524F)
    FlickAction.NONE -> Color.Transparent
}

private fun edgeLabel(action: FlickAction): String = when (action) {
    FlickAction.PLAY -> "Play"
    FlickAction.PLAY_NEXT -> "Next"
    FlickAction.ADD_TO_QUEUE -> "Queue"
    FlickAction.LIKE -> "Liked"
    FlickAction.DISMISS -> "Not now"
    FlickAction.REMOVE -> "Remove"
    FlickAction.MOVE_TO_END -> "Later"
    FlickAction.NEXT_TRACK -> "Next track"
    FlickAction.PREVIOUS_TRACK -> "Previous"
    FlickAction.NONE -> ""
}

private fun toastText(action: FlickAction, itemTitle: String): String = when (action) {
    FlickAction.PLAY -> "Playing $itemTitle"
    FlickAction.PLAY_NEXT -> "Playing next: $itemTitle"
    FlickAction.ADD_TO_QUEUE -> "Queued: $itemTitle"
    FlickAction.LIKE -> "Liked $itemTitle"
    FlickAction.DISMISS -> "Hidden for today: $itemTitle"
    FlickAction.REMOVE -> "Removed $itemTitle"
    FlickAction.MOVE_TO_END -> "Moved to the end: $itemTitle"
    FlickAction.NEXT_TRACK -> "Next track"
    FlickAction.PREVIOUS_TRACK -> "Previous track"
    FlickAction.NONE -> ""
}

@Composable
fun DeckFlickCard(
    surface: FlickSurface,
    enabledActions: Set<FlickAction>,
    itemTitle: String,
    onCommit: (FlickAction) -> Unit,
    modifier: Modifier = Modifier,
    axis: FlickAxis = FlickAxis.BOTH,
    content: @Composable () -> Unit,
) {
    var dragOffset by remember { mutableStateOf(Offset.Zero) }
    // The card chases the finger on the deck spring and settles
    // home on release — cards overshoot slightly and settle.
    val animatedOffset by animateOffsetAsState(
        targetValue = dragOffset,
        animationSpec = spring(
            stiffness = DECK_SPRING_STIFFNESS,
            dampingRatio = deckDampingRatio(),
        ),
        label = "deckFlickOffset",
    )
    val density = LocalDensity.current
    val thresholdPx = with(density) { FLICK_THRESHOLD_DP.dp.toPx() }
    val haptics = LocalHapticFeedback.current
    val context = LocalContext.current

    val liveDirection = resolveFlickDirection(
        animatedOffset.x,
        animatedOffset.y,
        thresholdPx,
    )
    val liveAction = deckActionFor(liveDirection, surface)
        .takeIf { it in enabledActions } ?: FlickAction.NONE

    fun commitOrSpring() {
        val action = deckActionFor(
            resolveFlickDirection(dragOffset.x, dragOffset.y, thresholdPx),
            surface,
        ).takeIf { it in enabledActions } ?: FlickAction.NONE
        dragOffset = Offset.Zero
        if (action != FlickAction.NONE) {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            Toast.makeText(context, toastText(action, itemTitle), Toast.LENGTH_SHORT).show()
            onCommit(action)
        }
    }

    val dragModifier = when (axis) {
        FlickAxis.HORIZONTAL -> Modifier.pointerInput(surface, enabledActions) {
            detectHorizontalDragGestures(
                onDragEnd = { commitOrSpring() },
                onDragCancel = { dragOffset = Offset.Zero },
                onHorizontalDrag = { change, dragAmount ->
                    change.consume()
                    dragOffset = dragOffset.copy(x = dragOffset.x + dragAmount)
                },
            )
        }
        FlickAxis.VERTICAL -> Modifier.pointerInput(surface, enabledActions) {
            detectVerticalDragGestures(
                onDragEnd = { commitOrSpring() },
                onDragCancel = { dragOffset = Offset.Zero },
                onVerticalDrag = { change, dragAmount ->
                    change.consume()
                    dragOffset = dragOffset.copy(y = dragOffset.y + dragAmount)
                },
            )
        }
        FlickAxis.BOTH -> Modifier.pointerInput(surface, enabledActions) {
            detectDragGestures(
                onDragEnd = { commitOrSpring() },
                onDragCancel = { dragOffset = Offset.Zero },
                onDrag = { change, dragAmount ->
                    change.consume()
                    dragOffset += dragAmount
                },
            )
        }
    }

    Box(modifier = modifier) {
        // Edge reveal behind the card, while dragging.
        if (liveAction != FlickAction.NONE) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(edgeColor(liveAction), RoundedCornerShape(16.dp)),
                contentAlignment = when (liveDirection) {
                    FlickDirection.RIGHT -> Alignment.CenterStart
                    FlickDirection.LEFT -> Alignment.CenterEnd
                    FlickDirection.UP -> Alignment.BottomCenter
                    FlickDirection.DOWN -> Alignment.TopCenter
                    FlickDirection.NONE -> Alignment.Center
                },
            ) {
                Text(
                    text = edgeLabel(liveAction),
                    style = MaterialTheme.typography.bodyMedium.copy(
                        color = Color.Black,
                    ),
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .offset {
                    IntOffset(
                        animatedOffset.x.roundToInt(),
                        animatedOffset.y.roundToInt(),
                    )
                }
                .then(dragModifier),
        ) {
            content()
        }
    }
}
