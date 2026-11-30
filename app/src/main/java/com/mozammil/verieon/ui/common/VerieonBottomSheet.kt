package com.mozammil.verieon.ui.common

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer

/**
 * The app's ONE bottom sheet (polish build, 30 Nov 2026 — phone
 * verdict: the Library App sheet "no motion, nothing").
 *
 * Why the old sheets looked dead: every call site used a bare
 * `ModalBottomSheet(onDismissRequest = …)` with no explicit sheet
 * state, so Material3 opened each sheet at its default partial
 * anchor — a short sheet just popped into place with no visible
 * travel, no drag handle of its own, and no scrim fade the user
 * could perceive. Every sheet in the app now goes through here:
 *
 * - explicit `rememberModalBottomSheetState(skipPartiallyExpanded
 *   = true)` — the sheet always travels the full slide-up to its
 *   full height, never a half-pop;
 * - explicit `BottomSheetDefaults.DragHandle()` — the handle is
 *   always drawn, on every sheet;
 * - the content rides a short spring (rise + fade) on open, so the
 *   open is unmistakably alive even on a device whose window
 *   animations are muted;
 * - drag-to-dismiss with fling velocity, the smooth slide-down
 *   exit, and the animated scrim fade are Material3's own
 *   AnchoredDraggable behaviour, kept intact by wrapping
 *   `ModalBottomSheet` instead of re-implementing it.
 *
 * The full-screen player sheet in MainActivity keeps its own
 * hoisted state (it is driven by the player state machine, not a
 * fire-and-forget open) — it already opens fully expanded with
 * the same slide, so it is not routed through here.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VerieonBottomSheet(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    content: @Composable ColumnScope.() -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = sheetState,
        dragHandle = { BottomSheetDefaults.DragHandle() },
        containerColor = containerColor,
        modifier = modifier,
    ) {
        SheetEnterAnimation {
            content()
        }
    }
}

/**
 * Spring entrance for sheet content: a short rise + fade on open.
 * The sheet itself slides up on its own spring; this rides on top
 * so the open reads as one smooth settle, not two motions — the
 * rise is small (24 dp) and the spring is stiff, so it lands
 * within the sheet's own travel.
 */
@Composable
private fun ColumnScope.SheetEnterAnimation(
    content: @Composable ColumnScope.() -> Unit,
) {
    val enter = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        enter.animateTo(
            targetValue = 1f,
            animationSpec = spring(dampingRatio = 0.85f, stiffness = 500f),
        )
    }
    Column(
        modifier = Modifier.graphicsLayer {
            translationY = (1f - enter.value) * 24f * density
            alpha = 0.55f + 0.45f * enter.value
        },
    ) {
        content()
    }
}

/**
 * Spring entrance for plain `Dialog` popups (AvatarPicker,
 * Karaoke), which have no built-in enter animation — a bare
 * `Dialog` just appears. Scale + fade on a spring, the same
 * motion language as the sheets. `AlertDialog` already animates
 * natively (scale + fade), so it is left alone.
 *
 * `fullScreen = true` (Karaoke: a full-screen takeover) fades
 * only — scaling a full-screen surface would shrink the whole
 * screen, which reads as a bug, not motion.
 */
@Composable
fun DialogEnterAnimation(
    fullScreen: Boolean = false,
    content: @Composable () -> Unit,
) {
    val enter = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        enter.animateTo(
            targetValue = 1f,
            animationSpec = spring(dampingRatio = 0.85f, stiffness = 500f),
        )
    }
    Column(
        modifier = Modifier.graphicsLayer {
            val scale = if (fullScreen) 1f else 0.92f + 0.08f * enter.value
            scaleX = scale
            scaleY = scale
            alpha = enter.value
        },
    ) {
        content()
    }
}
