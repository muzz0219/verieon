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
 * FIFTEEN designs (FINAL user picks 1 Dec 01:35 — see AppIcon):
 * the green-cyan V mark (default) and the original gold note,
 * plus 13 earlier designs he picked. Each alias is named by the
 * icon's `alias` field — one source of truth, no parallel map.
 * - MARK_GREEN (default): green-cyan V mark = MainActivity's own
 *   icon, no alias. Set by fix/verieon-logo-icon-v2; this picker
 *   builds on it.
 * - NOTE: original neon gold note → alias `.IconNote`.
 * - OPT_*: earlier designs → aliases `.IconOpt<Name>`.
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
 * skin — see [skinIcon]. The gold skins get the copper-gold chrome
 * note (the gold V mark is not in the final 15), the tape skin
 * gets the original note, the rest keep the green-cyan mark. The
 * mapping is fixed and documented here, not per-launch magic.
 */
object AppIconManager {

    /** Icon for a skin key, when dynamic icon is on. */
    fun skinIcon(skinKey: String?): AppIcon = when (skinKey) {
        "aurora", "orbit", "deck" -> AppIcon.OPT_CHROME_COPPER_NAVY
        "retro_cassette" -> AppIcon.NOTE
        else -> AppIcon.MARK_GREEN
    }

    private fun componentName(context: Context, icon: AppIcon): ComponentName =
        icon.alias?.let { suffix ->
            ComponentName(context, "com.mozammil.verieon.$suffix")
        } ?: ComponentName(context, MainActivity::class.java)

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
