package com.mozammil.verieon.ui.haptics

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import com.mozammil.verieon.model.HapticSettings
import com.mozammil.verieon.model.hapticAmplitude
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/**
 * Haptics (Echo §9.5.7 #101–106 — REA: the *idea* of a master
 * switch + intensity + per-gesture toggles comes from Echo; the
 * engine, amplitudes and wiring are Verieon's own code).
 *
 * One engine, driven by [HapticSettings]: the master switch gates
 * everything, the intensity scales the vibration amplitude
 * (Light 0.4× / Medium 0.75× / Strong 1.0× → 102 / 191 / 255),
 * and each gesture has its own toggle. No vibration ever fires
 * without a real user gesture behind it — nothing buzzes on a
 * timer, on load, or on its own.
 *
 * Wiring (all real call sites, no dead code):
 * - click(): NowPlayingScreen transport callbacks (covers all ten
 *   skins — they all go through the same callbacks) + Settings
 *   SwitchRow toggles.
 * - longPress(): Library multi-select long-press.
 * - sliderTick(): the shared SeekBarSection while scrubbing.
 * - edgeBump(): [ScrollEdgeHapticsEffect] on scrollable lists.
 */
class VerieonHaptics(
    private val vibrator: Vibrator?,
    settings: HapticSettings = HapticSettings(),
) {
    /** Live settings — the host updates this when the flow emits. */
    var settings: HapticSettings = settings

    private fun buzz(durationMs: Long, enabled: Boolean) {
        if (!settings.enabled || !enabled) return
        val vib = vibrator ?: return
        if (!vib.hasVibrator()) return
        // Hotfix 2 — crash log, 1 Dec 2026: vibrate() throws
        // SecurityException when android.permission.VIBRATE is not
        // declared (it was missing from the manifest), and that
        // killed the app on every tap / scroll edge. Haptics must
        // never crash the app — if the permission is absent, stay
        // silent instead. The manifest now declares VIBRATE, so
        // this catch is the belt to the manifest's braces.
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vib.vibrate(
                    VibrationEffect.createOneShot(
                        durationMs,
                        hapticAmplitude(settings.intensity),
                    ),
                )
            } else {
                @Suppress("DEPRECATION")
                vib.vibrate(durationMs)
            }
        } catch (_: SecurityException) {
            // No VIBRATE permission: skip this buzz, keep the app alive.
        }
    }

    /** Tap feedback (#103). */
    fun click() = buzz(CLICK_MS, settings.click)

    /** Long-press feedback (#104). */
    fun longPress() = buzz(LONG_PRESS_MS, settings.longPress)

    /** One tick while a slider is dragged (#106). */
    fun sliderTick() = buzz(SLIDER_TICK_MS, settings.slider)

    /** One bump when a list hits its top/bottom edge (#105). */
    fun edgeBump() = buzz(EDGE_BUMP_MS, settings.scrollEdge)

    companion object {
        const val CLICK_MS = 12L
        const val LONG_PRESS_MS = 30L
        const val SLIDER_TICK_MS = 8L
        const val EDGE_BUMP_MS = 15L

        /** No vibrator, everything off — the safe default. */
        val Disabled = VerieonHaptics(
            vibrator = null,
            settings = HapticSettings(enabled = false),
        )
    }
}

/**
 * The haptics engine for this composition. Hosts that own playback
 * or library UI provide a live instance (NowPlayingScreen,
 * LibraryScreen, SettingsScreen, AmbientModeScreen); anywhere else
 * the default is the disabled no-op, so reading it can never buzz.
 */
val LocalVerieonHaptics = staticCompositionLocalOf { VerieonHaptics.Disabled }

/** Build a [VerieonHaptics] from the current settings (rebuilt when they change). */
@Composable
fun rememberVerieonHaptics(settings: HapticSettings): VerieonHaptics {
    val context = LocalContext.current
    val engine = remember(context) {
        val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)
                ?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
        VerieonHaptics(vibrator)
    }
    engine.settings = settings
    return engine
}

private enum class ListEdge { TOP, MIDDLE, BOTTOM }

/**
 * Scroll-edge haptics (Echo #105): one bump when a scrolling list
 * arrives at its top or bottom edge, and only then — arriving from
 * the middle. A list that cannot scroll (everything fits) never
 * fires, and the first composition never fires: the starting edge
 * is recorded silently.
 */
@Composable
fun ScrollEdgeHapticsEffect(
    listState: LazyListState,
    haptics: VerieonHaptics = LocalVerieonHaptics.current,
) {
    var lastEdge by remember { mutableStateOf<ListEdge?>(null) }
    LaunchedEffect(listState) {
        snapshotFlow {
            val info = listState.layoutInfo
            val scrollable = info.totalItemsCount > info.visibleItemsInfo.size
            if (!scrollable) {
                ListEdge.MIDDLE
            } else if (!listState.canScrollBackward) {
                ListEdge.TOP
            } else if (!listState.canScrollForward) {
                ListEdge.BOTTOM
            } else {
                ListEdge.MIDDLE
            }
        }
            .map { it }
            .distinctUntilChanged()
            .collect { edge ->
                val previous = lastEdge
                lastEdge = edge
                // First emission only records the starting edge.
                if (previous != null && previous == ListEdge.MIDDLE && edge != ListEdge.MIDDLE) {
                    haptics.edgeBump()
                }
            }
    }
}
