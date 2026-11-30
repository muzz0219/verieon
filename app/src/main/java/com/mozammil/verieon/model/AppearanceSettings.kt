package com.mozammil.verieon.model

/**
 * Appearance core settings (Echo §9.5 items #34–78, REA method:
 * the *ideas* come from Echo's settings inventory; every value,
 * key and behaviour below is Verieon's own).
 *
 * Pure Kotlin, no Android/Compose imports — so the mapping math
 * is unit-testable on the JVM (see AppearanceSettingsTest).
 *
 * Defaults preserve the app's current look exactly: system theme
 * following, Verieon font (Cormorant headings + system body),
 * default launcher icon, default buttons/slider, swipe on at
 * 0.73 sensitivity, 100% density, high refresh rate on.
 */
enum class ThemeMode(val key: String) {
    SYSTEM("system"),
    LIGHT("light"),
    DARK("dark"),
    ;

    companion object {
        fun fromKey(key: String?): ThemeMode =
            entries.firstOrNull { it.key == key } ?: SYSTEM
    }
}

enum class AppFont(val key: String) {
    /** Current look: Cormorant headings, system body. */
    VERIEON("verieon"),
    /** Device sans everywhere, headings included. */
    SYSTEM("system"),
    /** Cormorant Garamond everywhere. */
    SERIF("serif"),
    /** User-imported TTF/OTF file (see CustomFontStore). */
    CUSTOM("custom"),
    ;

    companion object {
        fun fromKey(key: String?): AppFont =
            entries.firstOrNull { it.key == key } ?: VERIEON
    }
}

/**
 * Launcher icon (Echo §9.5.3 #45–47, Dec 2026 — FINAL user picks
 * 1 Dec 01:35, from icon-picker-sheets/numbered-list.md): FIFTEEN
 * designs. #1–2 are the Verieon designs; #6–57 are earlier
 * (Octave-era) designs he picked himself. The other 47 are NOT
 * in the picker.
 * - MARK_GREEN (default): the green-cyan V mark — the current
 *   final logo. It is MainActivity's own icon (no alias).
 * - NOTE: the original neon gold note, the app's previous logo.
 * - OPT_*: 13 earlier designs, each only resized to 256 px, never
 *   recoloured. None carries "Octave" text (verified visually on
 *   every one before shipping).
 * `alias` is the activity-alias class suffix (null = MainActivity
 * itself). A stored key for a design that no longer exists falls
 * back to MARK_GREEN.
 */
enum class AppIcon(val key: String, val alias: String? = null) {
    MARK_GREEN("mark_green"),
    NOTE("note", "IconNote"),
    OPT_CHROME_COPPER_NAVY("opt_chrome_copper_navy", "IconOptChromeCopperNavy"),
    OPT_CHROME_ICE("opt_chrome_ice", "IconOptChromeIce"),
    OPT_CHROME_SILVER_BLUE("opt_chrome_silver_blue", "IconOptChromeSilverBlue"),
    OPT_NEON_NOTE("opt_neon_note", "IconOptNeonNote"),
    OPT_PLAY_WAVE("opt_play_wave", "IconOptPlayWave"),
    OPT_NEON("opt_neon", "IconOptNeon"),
    OPT_NOTE("opt_note", "IconOptNote"),
    OPT_NOTE_GLOW("opt_note_glow", "IconOptNoteGlow"),
    OPT_ORB("opt_orb", "IconOptOrb"),
    OPT_PORTAL("opt_portal", "IconOptPortal"),
    OPT_VINYL("opt_vinyl", "IconOptVinyl"),
    OPT_VINYL_EQ_RING("opt_vinyl_eq_ring", "IconOptVinylEqRing"),
    OPT_VINYL_SWIRL("opt_vinyl_swirl", "IconOptVinylSwirl"),
    ;

    companion object {
        fun fromKey(key: String?): AppIcon =
            entries.firstOrNull { it.key == key } ?: MARK_GREEN
    }
}

enum class PlayerButtonsStyle(val key: String) {
    DEFAULT("default"),
    PRIMARY("primary"),
    TERTIARY("tertiary"),
    ;

    companion object {
        fun fromKey(key: String?): PlayerButtonsStyle =
            entries.firstOrNull { it.key == key } ?: DEFAULT
    }
}

enum class PlayerSliderStyle(val key: String) {
    DEFAULT("default"),
    WAVY("wavy"),
    SLIM("slim"),
    ;

    companion object {
        fun fromKey(key: String?): PlayerSliderStyle =
            entries.firstOrNull { it.key == key } ?: DEFAULT
    }
}

enum class DefaultOpenTab(val key: String, val route: String) {
    HOME("home", "home"),
    SEARCH("search", "search"),
    LIBRARY("library", "library"),
    ;

    companion object {
        fun fromKey(key: String?): DefaultOpenTab =
            entries.firstOrNull { it.key == key } ?: HOME
    }
}

/**
 * Default Library Songs-tab filter chip. Echo's list is
 * Library / Liked / Downloaded / Uploaded / Exported — Verieon
 * has no Uploaded or Exported song source (see LibraryOverview:
 * "Exported / Local / Taste Mix are omitted — no data"), so the
 * honest Verieon set is All (= Library) / Liked / Downloaded /
 * Played. Uploaded/Exported are NOT offered — no fake chip.
 */
enum class DefaultLibraryChip(val key: String) {
    ALL("library"),
    LIKED("liked"),
    DOWNLOADED("downloaded"),
    PLAYED("played"),
    ;

    companion object {
        fun fromKey(key: String?): DefaultLibraryChip =
            entries.firstOrNull { it.key == key } ?: ALL
    }
}

/**
 * UI density scale. Keys are the percentage labels shown in
 * Settings; the value multiplies both dp density and font scale.
 * Clamped to 0.50–1.00 — below 50% the layout breaks.
 */
fun densityScaleFor(key: String?): Float = when (key) {
    "85" -> 0.85f
    "75" -> 0.75f
    "65" -> 0.65f
    "55" -> 0.55f
    else -> 1.0f
}.coerceIn(0.5f, 1.0f)

/**
 * Swipe-to-skip threshold as a fraction of the swiped width.
 * Echo's default sensitivity is 0.73: higher sensitivity means a
 * SHORTER swipe counts. 0.73 → 0.188 of the width; 1.0 → 0.08;
 * 0.30 (lowest offered) → 0.36. Always in [0.08, 0.48].
 */
fun swipeRequiredFraction(sensitivity: Float): Float {
    val s = sensitivity.coerceIn(0f, 1f)
    return (0.08f + (1f - s) * 0.40f).coerceIn(0.08f, 0.48f)
}
