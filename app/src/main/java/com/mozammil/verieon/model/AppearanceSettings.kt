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
enum class AutoPlaylistId(val id: String) {
    LIKED("liked"),
    DOWNLOADED("downloaded"),
    EXPORTED("exported"),
    TOP("top"),
    BOTTOM("bottom"),
    CACHED("cached"),
    UPLOADED("uploaded"),
}

/**
 * Auto-playlist visibility (Echo #79–85). All default ON — Echo's
 * defaults are ON for Liked / Downloaded / Exported / Top / Bottom /
 * Cached; Uploaded's default was unverified in the inventory, and ON
 * matches the rest.
 */
data class AutoPlaylistVisibility(
    val showLiked: Boolean = true,
    val showDownloaded: Boolean = true,
    val showExported: Boolean = true,
    val showTop: Boolean = true,
    val showBottom: Boolean = true,
    val showCached: Boolean = true,
    val showUploaded: Boolean = true,
) {
    /** Whether the shelf with this id is visible. */
    fun isVisible(id: String): Boolean = when (id) {
        AutoPlaylistId.LIKED.id -> showLiked
        AutoPlaylistId.DOWNLOADED.id -> showDownloaded
        AutoPlaylistId.EXPORTED.id -> showExported
        AutoPlaylistId.TOP.id -> showTop
        AutoPlaylistId.BOTTOM.id -> showBottom
        AutoPlaylistId.CACHED.id -> showCached
        AutoPlaylistId.UPLOADED.id -> showUploaded
        else -> true
    }
}

/**
 * Keep only the visible auto-playlists. The filter is pure so the
 * Library can apply it to the built list without touching the
 * builders — a hidden shelf is dropped, never faked as empty.
 */
fun filterAutoPlaylists(
    playlists: List<com.mozammil.verieon.domain.library.AutoPlaylist>,
    visibility: AutoPlaylistVisibility,
): List<com.mozammil.verieon.domain.library.AutoPlaylist> =
    playlists.filter { visibility.isVisible(it.id) }

/** Lyrics text position (Echo #89). Default LEFT. */
enum class LyricsPosition(val key: String) {
    LEFT("left"),
    CENTER("center"),
    RIGHT("right"),
    ;

    companion object {
        fun fromKey(key: String?): LyricsPosition =
            entries.firstOrNull { it.key == key } ?: LEFT
    }
}

/**
 * Lyrics animation style (Echo #88). Verieon's own small set —
 * Echo lists ten styles (None / Fade / Glow / Slide / Karaoke /
 * Apple / Apple V2 / EchoMusic 1 / Lyrics V2 / Metro Lyrics); each
 * of these five is a real rendering change in LyricLineRow /
 * KaraokeDialog, not a relabel:
 * - NONE: the active line highlights instantly (today's look).
 * - FADE: inactive lines dim, the active line fades in.
 * - SLIDE: the active line slides in from the side.
 * - GLOW: the active line gets a coloured glow shadow.
 * - SCALE: the active line grows (EchoMusic 1-style enlargement).
 * - CONSTELLATION: words float as a star map and light up as
 *   they're sung (v1.3, Verci-style) — a whole new lyrics view,
 *   not a line treatment; see ConstellationLyricsView.
 * - NEEDLE: one word per line, stacked vertically — the word
 *   being sung is the largest and lowest, older words above it
 *   smaller and dimmer, over heavily blurred album art (v1.3,
 *   needlemac-style); see NeedleLyricsView.
 * Default NONE in the data class; the stored-settings flow
 * defaults an *unset* key skin-aware (v1.3): CONSTELLATION on
 * every skin except Spotify, which keeps FADE — so fresh installs
 * see the star map unless they are on the default Spotify skin,
 * while any stored choice — including an explicit NONE — is
 * respected and never overridden.
 */
enum class LyricsAnimationStyle(val key: String) {
    NONE("none"),
    FADE("fade"),
    SLIDE("slide"),
    GLOW("glow"),
    SCALE("scale"),
    CONSTELLATION("constellation"),
    NEEDLE("needle"),
    ;

    companion object {
        fun fromKey(key: String?): LyricsAnimationStyle =
            entries.firstOrNull { it.key == key } ?: NONE
    }
}

/** Haptic intensity (Echo #102): Light 0.4× / Medium 0.75× / Strong 1.0×. */
enum class HapticIntensity(val key: String, val factor: Float) {
    LIGHT("light", 0.4f),
    MEDIUM("medium", 0.75f),
    STRONG("strong", 1.0f),
    ;

    companion object {
        fun fromKey(key: String?): HapticIntensity =
            entries.firstOrNull { it.key == key } ?: MEDIUM
    }
}

/**
 * Vibration amplitude (0–255) for an intensity. Android's
 * VibrationEffect amplitude is linear 1–255, so the factor scales
 * directly: Light 102, Medium 191, Strong 255.
 */
fun hapticAmplitude(intensity: HapticIntensity): Int =
    (255f * intensity.factor).toInt().coerceIn(1, 255)

/** Haptics settings (Echo #101–106). */
data class HapticSettings(
    /** Master switch (#101). Default ON. */
    val enabled: Boolean = true,
    /** Intensity (#102). Default MEDIUM. */
    val intensity: HapticIntensity = HapticIntensity.MEDIUM,
    /** Vibration on taps (#103). Default ON. */
    val click: Boolean = true,
    /** Vibration on long press (#104). Default ON. */
    val longPress: Boolean = true,
    /** Vibration when a list hits its edge (#105). Default ON. */
    val scrollEdge: Boolean = true,
    /** Vibration while dragging sliders (#106). Default ON. */
    val slider: Boolean = true,
)

/**
 * Lyrics display settings (Echo #86–99, minus #100 romanization).
 * Text size / auto-scroll / tap-to-seek already exist as separate
 * PreferencesStore keys and stay where they are.
 */
data class LyricsDisplaySettings(
    /** #86 Show lyrics — the lyrics view on the player. Default ON. */
    val showLyrics: Boolean = true,
    /** #87 Show lyrics on player — the inline lyrics panel on the full player. Default ON. */
    val showOnPlayer: Boolean = true,
    /** #88 Animation style. Default NONE. */
    val animation: LyricsAnimationStyle = LyricsAnimationStyle.NONE,
    /** #89 Text position. Default LEFT. */
    val position: LyricsPosition = LyricsPosition.LEFT,
    /** #91 Line spacing multiplier (range 1.0–4.0×). Default 1.3×. */
    val lineSpacing: Float = 1.3f,
    /** #92 Glow effect on the active line. Default OFF. */
    val glow: Boolean = false,
    /** #93 Apple Music lyrics blur — background blur in the fullscreen lyrics view. Default ON. */
    val blurApple: Boolean = true,
    /** #94 Standard lyrics blur — background blur in the standard lyrics view. Default OFF. */
    val blurStandard: Boolean = false,
    /** #97 Swipe lyrics to change song. Default OFF. */
    val swipeToChange: Boolean = false,
    /** #98 Play/pause control on the lyrics thumbnail. Default OFF. */
    val thumbnailPlayPause: Boolean = false,
    /** #99 Hide status bar on fullscreen lyrics. Default OFF. */
    val hideStatusBar: Boolean = false,
)

/** Line height in sp for a lyric line: size × spacing (Echo #91). */
fun lyricsLineHeightSp(textSizeSp: Int, lineSpacing: Float): Float =
    textSizeSp * lineSpacing.coerceIn(1.0f, 4.0f)

/** Ambient Mode settings (Echo #120–129). */
data class AmbientSettings(
    /** #120 Album-art scale in Ambient Mode (0.5–1.5×). Default 1.0×. */
    val artSize: Float = 1.0f,
    /** #121 Show the current title. Default ON. */
    val showSongName: Boolean = true,
    /** #122 Show the current artist. Default ON. */
    val showArtistName: Boolean = true,
    /** #123 Show synced lyrics. Default ON. */
    val showLyrics: Boolean = true,
    /** #124 Show the artwork. Default ON. */
    val showArt: Boolean = true,
    /** #125 Artwork fills the whole ambient screen. Default OFF. */
    val fullScreenArt: Boolean = false,
    /** #126 Gap between artwork and lyrics, dp (0–64). Default 16 dp. */
    val artLyricsSpacingDp: Int = 16,
    /** #127 Lyrics size in Ambient Mode, sp (16–40). Default 24 sp. */
    val lyricsFontSizeSp: Int = 24,
    /** #128 Lyrics spacing in Ambient Mode (1.0–4.0×). Default 1.3×. */
    val lyricsLineSpacing: Float = 1.3f,
    /** #129 Lyrics animation in Ambient Mode. Default FADE. */
    val lyricsAnimation: LyricsAnimationStyle = LyricsAnimationStyle.FADE,
)
