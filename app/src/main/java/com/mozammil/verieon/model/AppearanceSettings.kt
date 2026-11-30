package com.mozammil.verieon.model

/**
 * Appearance secondary settings (Echo §9.5.5–§9.5.7, §9.5.9 — REA:
 * the *idea* of each setting comes from Echo's inventory; every
 * value, key, default and behaviour here is Verieon's own code).
 *
 * Pure Kotlin, no Compose/Android dependency, so this file is
 * unit-tested on the JVM (AppearanceSettingsTest).
 *
 * What maps where:
 * - Auto-playlist visibility #79–85: the seven auto-playlist
 *   shelves. Liked / Downloaded are the always-present Library
 *   pills; Top / Bottom / Cached are the data-built auto-playlists;
 *   Exported / Uploaded have NO backing data in Verieon yet (no
 *   export feature, no local-file scan — see AutoPlaylists.kt), so
 *   their toggles persist and gate the shelf, but there is no shelf
 *   to hide until those features exist.
 * - Lyrics display #86–99: #100 romanization is owned by a separate
 *   agent and is deliberately absent here.
 * - Haptics #101–106: master + intensity + per-gesture toggles.
 * - Ambient Mode #120–129: Echo's landscape split-screen mode.
 */

/** One auto-playlist shelf, by the id Verieon builds it under. */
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
 * Default NONE — it preserves the look Verieon already had.
 */
enum class LyricsAnimationStyle(val key: String) {
    NONE("none"),
    FADE("fade"),
    SLIDE("slide"),
    GLOW("glow"),
    SCALE("scale"),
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
