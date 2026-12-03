package com.mozammil.verieon.model

/**
 * Now Playing player styles (ARCHITECTURE.md §2/§9.1, user-ordered
 * 30 Nov 2026 — the user compared Verieon's player with Echo's
 * full-art screenshot and ordered a style picker).
 *
 * Own code only — the three layouts are Verieon's own designs; only
 * the *idea* (a full-art look, a Material look, an Apple-like look)
 * comes from the Echo reference. No Echo/InnerTubeX code or assets.
 *
 * Pure Kotlin, no Android dependency — the key mapping and the
 * background resolution below are unit-tested on the JVM in
 * [PlayerStyleTest].
 *
 * Settings (all in [com.mozammil.verieon.data.local.PreferencesStore]):
 * - `player_style` — which layout ([PlayerStyle], default MATERIAL:
 *   the look the app already had is preserved until the user picks
 *   otherwise).
 * - `player_background` — backdrop for Material + Apple
 *   ([PlayerBackground], default BLURRED_ARTWORK: the blurred-art
 *   backdrop the app already had).
 * - `artwork_size` — artwork card size ([ArtworkSize], default LARGE).
 * - `hide_thumbnail` — minimal mode, no artwork (default OFF).
 * - `crop_artwork` — crop the artwork to fill its card (default ON).
 * - `artwork_corner_radius` — card corner radius
 *   ([ArtworkCornerRadius], default MEDIUM).
 * - `show_volume_slider` — in-player volume slider (default ON).
 *
 * Mapping (documented here so the player-as-bottom-sheet slice
 * in Stage 2 can reuse it without re-reading the UI code):
 * - FULL_ART always uses the artwork as its full-screen background
 *   — `player_background`, `artwork_size`, `hide_thumbnail` and
 *   `crop_artwork` do not apply to it.
 * - Material + Apple use `player_background` for the backdrop.
 * - Liquid Glass ([liquid_glass], §11) is a Material-only treatment:
 *   it never applies to Apple (Apple is defined as the clean,
 *   non-glass look) and never to Full-art (the photo is the look).
 *   On Material it applies only on a non-minimal backdrop —
 *   "minimal" means minimal.
 * - Song colours (retired Ambient Mode, 30 Nov 2026) are always
 *   on in all three styles: the artwork colours drive the
 *   controls; in Full-art the bottom gradient is tinted from
 *   the artwork.
 */

/** The three Now Playing layouts. Stored as [key] in DataStore. */
enum class PlayerStyle(val key: String) {
    /** The look the app already had: Liquid Glass + Ambient colours. */
    MATERIAL("material"),

    /** Artwork as the full-screen edge-to-edge background. */
    FULL_ART("full_art"),

    /** Cleaner Apple-Music-like layout: big card, text below, controls below. */
    APPLE("apple");

    companion object {
        fun fromKey(key: String?): PlayerStyle =
            entries.firstOrNull { it.key == key } ?: MATERIAL
    }
}

/** Backdrop behind the player. Applies to Material + Apple only. */
enum class PlayerBackground(val key: String) {
    /** Artwork colours fading into the dark theme (the 2.1b gradient). */
    GRADIENT("gradient"),

    /** Blurred album art behind the player (the look the app already had). */
    BLURRED_ARTWORK("blurred_artwork"),

    /** Plain dark theme background — no artwork tint, no blur. */
    MINIMAL("minimal");

    companion object {
        fun fromKey(key: String?): PlayerBackground =
            entries.firstOrNull { it.key == key } ?: BLURRED_ARTWORK
    }
}

/** Artwork card size on Material + Apple (Full-art is always full-screen). */
enum class ArtworkSize(val key: String) {
    SMALL("small"),
    LARGE("large");

    companion object {
        fun fromKey(key: String?): ArtworkSize =
            entries.firstOrNull { it.key == key } ?: LARGE
    }
}

/** Artwork card corner radius on Material + Apple. */
enum class ArtworkCornerRadius(val key: String, val dp: Int) {
    SMALL("small", 8),
    MEDIUM("medium", 20),
    LARGE("large", 28);

    companion object {
        fun fromKey(key: String?): ArtworkCornerRadius =
            entries.firstOrNull { it.key == key } ?: MEDIUM
    }
}

/** The backdrop a style actually renders, after the mapping above. */
enum class PlayerBackdrop {
    /** Full-screen artwork (Full-art only). */
    ARTWORK_FULLSCREEN,

    /** Blurred album art (Liquid Glass backdrop when glass applies). */
    BLURRED_ARTWORK,

    /** Artwork-tinted vertical gradient. */
    GRADIENT,

    /** Plain dark theme background. */
    PLAIN,
}

/**
 * Which backdrop [style] renders for [background].
 * Full-art always renders the artwork, whatever the background
 * setting says; Material + Apple follow the setting.
 */
fun resolvePlayerBackdrop(
    style: PlayerStyle,
    background: PlayerBackground,
): PlayerBackdrop =
    when {
        style == PlayerStyle.FULL_ART -> PlayerBackdrop.ARTWORK_FULLSCREEN
        background == PlayerBackground.BLURRED_ARTWORK -> PlayerBackdrop.BLURRED_ARTWORK
        background == PlayerBackground.MINIMAL -> PlayerBackdrop.PLAIN
        else -> PlayerBackdrop.GRADIENT
    }

/**
 * Whether the Liquid Glass treatment applies. Only Material ever
 * gets glass, only when the user has it on, and never on a minimal
 * backdrop — minimal means minimal. Apple is the clean non-glass
 * look by definition; Full-art is the photo by definition.
 */
fun glassApplies(
    style: PlayerStyle,
    background: PlayerBackground,
    liquidGlass: Boolean,
): Boolean =
    liquidGlass &&
        style == PlayerStyle.MATERIAL &&
        background != PlayerBackground.MINIMAL
