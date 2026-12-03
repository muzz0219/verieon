package com.mozammil.verieon.ui.common

import android.app.Activity
import android.content.pm.ActivityInfo
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

/**
 * Fullscreen helpers for the lyrics / Ambient Mode screens
 * (Echo #99 hide-status-bar on fullscreen lyrics, §9.5.9 Ambient
 * Mode). Plain WindowInsetsControllerCompat calls — no new
 * dependency, no Accompanist. Every hide is paired with a restore
 * on dispose by the caller.
 */

/** Hide (true) or show (false) the status bar on this activity. */
fun setStatusBarHidden(activity: Activity?, hidden: Boolean) {
    if (activity == null) return
    val controller = WindowInsetsControllerCompat(
        activity.window,
        activity.window.decorView,
    )
    if (hidden) {
        controller.hide(WindowInsetsCompat.Type.statusBars())
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
    } else {
        controller.show(WindowInsetsCompat.Type.statusBars())
    }
}

/**
 * Lock the activity to landscape and return the orientation value
 * to restore on dispose. Returns null when there is no activity.
 */
fun lockLandscape(activity: Activity?): Int? {
    if (activity == null) return null
    val previous = activity.requestedOrientation
    activity.requestedOrientation =
        ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
    return previous
}

/** Restore the orientation saved by [lockLandscape]. */
fun restoreOrientation(activity: Activity?, previous: Int?) {
    if (activity == null || previous == null) return
    activity.requestedOrientation = previous
}
