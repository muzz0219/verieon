package com.mozammil.verieon.domain.downloads

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings

/**
 * Battery-optimisation onboarding (Slice 2.3, ARCHITECTURE.md §7.3):
 * Xiaomi/Vivo/Oppo (and others) kill background services, which stops
 * downloads and background playback. The app asks once — on the first
 * download — and offers a one-tap path to the exemption screen.
 * Downloads still work without the exemption, just less reliably in
 * the background; the prompt says so honestly.
 *
 * Needs `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` (declared in the
 * manifest). Verieon is sideloaded, not a Play Store app, so the
 * direct exemption intent is acceptable here.
 */
object BatteryOptimisation {

    /** True when the system already leaves Verieon alone. */
    fun isExempt(context: Context): Boolean {
        val powerManager = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        return powerManager.isIgnoringBatteryOptimizations(context.packageName)
    }

    /** One-tap intent: the system's "don't optimise Verieon" screen. */
    fun exemptionIntent(context: Context): Intent =
        Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
            data = Uri.parse("package:${context.packageName}")
        }

    /** Fallback: the system list where the user can exempt Verieon by hand. */
    fun settingsIntent(): Intent =
        Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
}
