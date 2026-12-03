package com.mozammil.verieon.ui.appearance

import com.mozammil.verieon.R
import com.mozammil.verieon.model.AppIcon

/**
 * Icon-picker display data (Appearance core, Echo §9.5.3, Dec
 * 2026). Lives in the UI layer — not in the model enum — so the
 * model stays pure Kotlin (see AppearanceSettings.kt) and the
 * unit tests stay JVM-only. The preview uses the same mipmap
 * asset the launcher alias shows, so what you see is what the
 * home screen gets.
 *
 * Order is the picker order: the two Verieon designs first, then
 * the 13 earlier designs in the user's numbered order (#6, #9,
 * #14, #19, #20, #43, #44, #49, #51, #52, #54, #55, #57).
 */
/**
 * The launcher-alias asset for an icon (Appearance core, Echo
 * §9.5.3, Dec 2026). This is the resource the manifest
 * activity-alias points at — it is NOT loadable by Compose: on
 * API 26+ the NOTE and OPT_* names resolve to mipmap-anydpi-v26
 * adaptive-icon XML, and painterResource() throws
 * "Only VectorDrawables and rasterized asset types are supported"
 * on those (hotfix 2, crash log 1 Dec 2026 — Settings crashed on
 * open). Use [previewRes] for any on-screen preview instead.
 */
fun AppIcon.iconRes(): Int = when (this) {
    AppIcon.MARK_GREEN -> R.mipmap.ic_launcher_foreground
    AppIcon.NOTE -> R.mipmap.ic_launcher_note
    AppIcon.OPT_CHROME_COPPER_NAVY -> R.mipmap.ic_launcher_opt_chrome_copper_navy
    AppIcon.OPT_CHROME_ICE -> R.mipmap.ic_launcher_opt_chrome_ice
    AppIcon.OPT_CHROME_SILVER_BLUE -> R.mipmap.ic_launcher_opt_chrome_silver_blue
    AppIcon.OPT_NEON_NOTE -> R.mipmap.ic_launcher_opt_neon_note
    AppIcon.OPT_PLAY_WAVE -> R.mipmap.ic_launcher_opt_play_wave
    AppIcon.OPT_NEON -> R.mipmap.ic_launcher_opt_neon
    AppIcon.OPT_NOTE -> R.mipmap.ic_launcher_opt_note
    AppIcon.OPT_NOTE_GLOW -> R.mipmap.ic_launcher_opt_note_glow
    AppIcon.OPT_ORB -> R.mipmap.ic_launcher_opt_orb
    AppIcon.OPT_PORTAL -> R.mipmap.ic_launcher_opt_portal
    AppIcon.OPT_VINYL -> R.mipmap.ic_launcher_opt_vinyl
    AppIcon.OPT_VINYL_EQ_RING -> R.mipmap.ic_launcher_opt_vinyl_eq_ring
    AppIcon.OPT_VINYL_SWIRL -> R.mipmap.ic_launcher_opt_vinyl_swirl
}

/**
 * The icon-picker preview asset (hotfix 2, crash log 1 Dec 2026):
 * a plain raster copy of the same art in res/drawable/, under a
 * name nothing shadows — painterResource() loads PNG/JPG/WEBP
 * fine. Same pixels as the alias asset, so what you see is what
 * the home screen gets. The aliases themselves are untouched.
 */
fun AppIcon.previewRes(): Int = when (this) {
    AppIcon.MARK_GREEN -> R.drawable.icon_preview_mark_green
    AppIcon.NOTE -> R.drawable.icon_preview_note
    AppIcon.OPT_CHROME_COPPER_NAVY -> R.drawable.icon_preview_opt_chrome_copper_navy
    AppIcon.OPT_CHROME_ICE -> R.drawable.icon_preview_opt_chrome_ice
    AppIcon.OPT_CHROME_SILVER_BLUE -> R.drawable.icon_preview_opt_chrome_silver_blue
    AppIcon.OPT_NEON_NOTE -> R.drawable.icon_preview_opt_neon_note
    AppIcon.OPT_PLAY_WAVE -> R.drawable.icon_preview_opt_play_wave
    AppIcon.OPT_NEON -> R.drawable.icon_preview_opt_neon
    AppIcon.OPT_NOTE -> R.drawable.icon_preview_opt_note
    AppIcon.OPT_NOTE_GLOW -> R.drawable.icon_preview_opt_note_glow
    AppIcon.OPT_ORB -> R.drawable.icon_preview_opt_orb
    AppIcon.OPT_PORTAL -> R.drawable.icon_preview_opt_portal
    AppIcon.OPT_VINYL -> R.drawable.icon_preview_opt_vinyl
    AppIcon.OPT_VINYL_EQ_RING -> R.drawable.icon_preview_opt_vinyl_eq_ring
    AppIcon.OPT_VINYL_SWIRL -> R.drawable.icon_preview_opt_vinyl_swirl
}

fun AppIcon.displayTitle(): String = when (this) {
    AppIcon.MARK_GREEN -> "Verieon mark — green-cyan"
    AppIcon.NOTE -> "Original gold note"
    AppIcon.OPT_CHROME_COPPER_NAVY -> "Chrome note — copper navy"
    AppIcon.OPT_CHROME_ICE -> "Chrome note — ice"
    AppIcon.OPT_CHROME_SILVER_BLUE -> "Chrome note — silver blue"
    AppIcon.OPT_NEON_NOTE -> "Neon note"
    AppIcon.OPT_PLAY_WAVE -> "Play wave"
    AppIcon.OPT_NEON -> "Neon waveform"
    AppIcon.OPT_NOTE -> "Note — blue gradient"
    AppIcon.OPT_NOTE_GLOW -> "Note glow"
    AppIcon.OPT_ORB -> "Orb"
    AppIcon.OPT_PORTAL -> "Portal"
    AppIcon.OPT_VINYL -> "Vinyl"
    AppIcon.OPT_VINYL_EQ_RING -> "Vinyl EQ ring"
    AppIcon.OPT_VINYL_SWIRL -> "Vinyl swirl"
}

fun AppIcon.displaySubtitle(): String = when (this) {
    AppIcon.MARK_GREEN -> "The current logo (default)"
    AppIcon.NOTE -> "The app's previous logo"
    else -> "Earlier design"
}
