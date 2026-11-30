package com.mozammil.verieon.ui.appearance

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import com.mozammil.verieon.MainActivity
import com.mozammil.verieon.model.AppIcon

/**
 * Launcher app icon (Echo §9.5.3 #45–47, Dec 2026) — own code,
 * real activity-alias switching, no fake picker.
 *
 * Five designs (user order 1 Dec 01:15 — all five logo designs in
 * `verieon-logo/`, each only resized to 512 px, never recoloured):
 * - MARK_GREEN (default): green-cyan V mark = MainActivity's own
 *   icon, no alias. A separate agent (fix/verieon-logo-icon-v2)
 *   is setting this same default; this picker builds on it.
 * - NOTE: original neon gold note → alias `.IconNote`.
 * - MARK_GOLD: gold V mark → alias `.IconMarkGold`.
 * - LOCKUP_GREEN: green-cyan lockup → alias `.IconLockupGreen`.
 * - LOCKUP_GOLD: gold lockup → alias `.IconLockupGold`.
 *
 * How it works: each alias carries the same MAIN/LAUNCHER
 * intent-filter as MainActivity with its own `android:icon`.
 * Exactly one component is enabled at a time; [sync] flips the
 * [PackageManager] component states with `DONT_KILL_APP`, so the
 * app keeps running and the launcher picks up the new icon on its
 * next refresh (some launchers need an app restart — Settings
 * says so honestly).
 *
 * [dynamicIcon] (Echo #46): while on, the icon follows the active
 * skin — see [skinIcon]. Gold skins get the gold mark, the tape
 * skin gets the original note, the rest keep the green-cyan mark.
 * The mapping is fixed and documented here, not per-launch magic.
 */
object AppIconManager {

    const val ALIAS_NOTE = "com.mozammil.verieon.IconNote"
    const val ALIAS_MARK_GOLD = "com.mozammil.verieon.IconMarkGold"
    const val ALIAS_LOCKUP_GREEN = "com.mozammil.verieon.IconLockupGreen"
    const val ALIAS_LOCKUP_GOLD = "com.mozammil.verieon.IconLockupGold"

    /** Icon for a skin key, when dynamic icon is on. */
    fun skinIcon(skinKey: String?): AppIcon = when (skinKey) {
        "aurora", "orbit", "deck" -> AppIcon.MARK_GOLD
        "retro_cassette" -> AppIcon.NOTE
        else -> AppIcon.MARK_GREEN
    }

    private fun componentName(context: Context, icon: AppIcon): ComponentName =
        when (icon) {
            AppIcon.MARK_GREEN -> ComponentName(context, MainActivity::class.java)
            AppIcon.NOTE -> ComponentName(context, ALIAS_NOTE)
            AppIcon.MARK_GOLD -> ComponentName(context, ALIAS_MARK_GOLD)
            AppIcon.LOCKUP_GREEN -> ComponentName(context, ALIAS_LOCKUP_GREEN)
            AppIcon.LOCKUP_GOLD -> ComponentName(context, ALIAS_LOCKUP_GOLD)
        }

    /** Is this icon's component currently enabled? */
    fun isActive(context: Context, icon: AppIcon): Boolean {
        val pm = context.packageManager
        val state = pm.getComponentEnabledSetting(componentName(context, icon))
        // DEFAULT means "use the manifest value": MainActivity is
        // enabled in the manifest, every alias is disabled there.
        // So DEFAULT counts as active only for MARK_GREEN.
        return when (state) {
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> true
            PackageManager.COMPONENT_ENABLED_STATE_DEFAULT ->
                icon == AppIcon.MARK_GREEN
            else -> false
        }
    }

    /**
     * Switch to [icon] — a no-op when it is already active, so the
     * MainViewModel collect that calls this on every skin/icon
     * change does not hammer the PackageManager. Returns true when
     * a switch actually happened.
     */
    fun sync(context: Context, icon: AppIcon): Boolean {
        if (isActive(context, icon)) return false
        val pm = context.packageManager
        // Enable the target first, then disable the others — the
        // launcher never sees zero enabled entry points.
        pm.setComponentEnabledSetting(
            componentName(context, icon),
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
            PackageManager.DONT_KILL_APP,
        )
        AppIcon.entries.filter { it != icon }.forEach { other ->
            pm.setComponentEnabledSetting(
                componentName(context, other),
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                PackageManager.DONT_KILL_APP,
            )
        }
        return true
    }
}
