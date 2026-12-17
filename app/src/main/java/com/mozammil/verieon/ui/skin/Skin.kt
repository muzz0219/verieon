package com.mozammil.verieon.ui.skin

import androidx.compose.runtime.staticCompositionLocalOf

/**
 * Skin registry (redesign Stage 1 — directions-spec.md).
 *
 * A skin is a theme + layout system (colours, shapes, type, spacing
 * tokens) over the existing PlayerStyleState / PlayerStyleCallbacks
 * contract and the shared SongRow / Artwork components. Eleven skins:
 * Aurora (default), Orbit, Vinyl Flow, Deck, Neon Grid, Clean Light,
 * Waveform Live, Concert Stage, Retro Cassette, Frost, Spotify
 * Minimal (the 11th skin — the original Spotify look, reimplemented
 * in our own code, see `ui/spotify/`).
 *
 * Stage 1 ships the ARCHITECTURE only: the registry, the persisted
 * selection, the switcher, and the per-skin background / surface /
 * ambient-tint tokens that apply immediately across Home / Player /
 * Search / Library / Settings. Stage 2 builds Aurora's full visuals
 * (living aurora background, Mood Dial, ribbon lyrics, hero-card
 * Home, glass player — `ui/aurora/`). Stage 3 builds Orbit's and
 * Deck's full visuals (`ui/orbit/`, `ui/deck/`). Stage 4 builds
 * the other seven skins' full visuals (`ui/neon/`,
 * `ui/cleanlight/`, `ui/waveform/`, `ui/concert/`, `ui/frost/`,
 * `ui/vinyl/`, `ui/cassette/`) — every skin now has
 * [Skin.visualsReady] = true and renders its own layout and
 * shapes. (Before Stage 4, an unbuilt skin was a TEMPORARY
 * FALLBACK: it rendered with Aurora's layout and shapes,
 * differing only in background / surface / ambient tint.)
 * No skin is unselectable and no skin crashes; an unknown
 * stored key falls back to Aurora.
 *
 * Own code only — no Echo code or screens copied. Ad-free, full
 * catalogue, English-only UI, splash credit and logo untouched.
 *
 * Colours are ARGB Longs on purpose: the registry and its tests are
 * pure JVM, no Compose runtime needed. UI converts with
 * `Color(argb)` at the call site.
 */
data class Skin(
    /** Stable key, persisted in DataStore (`skin`). */
    val key: String,
    /** Display name in the Appearance switcher. */
    val name: String,
    /** One-line description in the switcher. */
    val description: String,
    /** App background for this skin (dark-first in every skin). */
    val backgroundArgb: Long,
    /** Card / surface colour for this skin. */
    val surfaceArgb: Long,
    /** Signature accent — tints the ambient glow, never the user's
     * accent-colour setting (that picker keeps working). */
    val accentArgb: Long,
    /** Preview swatches shown in the switcher (background, surface,
     * accent). */
    val previewArgb: List<Long>,
    /**
     * True only when this skin's full visuals are built. Stage 2:
     * Aurora only — its living background, Mood Dial, ribbon lyrics,
     * hero-card Home and glass player are built (see
     * `ui/aurora/`). Stage 3 adds Orbit and Deck (`ui/orbit/`,
     * `ui/deck/`). Stage 4 adds the other seven
     * (`ui/neon/`, `ui/cleanlight/`, `ui/waveform/`,
     * `ui/concert/`, `ui/frost/`, `ui/vinyl/`, `ui/cassette/`) —
     * all ten skins are true now. Launch (1 Dec 2026) adds the
     * 11th skin, Spotify Minimal (`ui/spotify/`), also true.
     */
    val visualsReady: Boolean,
    /**
     * Aurora tokens (redesign Stage 2): the gold accent, the glass
     * fill, and the radii — held here as ARGB / dp so they stay
     * testable on the JVM, mirrored in
     * [com.mozammil.verieon.ui.aurora.AuroraTokens]. The defaults are
     * Aurora's values; the other skins keep them until their own
     * stages set their own tokens.
     */
    val goldArgb: Long = 0xFFD4AF37,
    val glassArgb: Long = 0xFFFFFFFF,
    val cardRadiusDp: Int = 16,
    val playerRadiusDp: Int = 24,
    val heroRadiusDp: Int = 24,
)

object SkinRegistry {
    val AURORA = Skin(
        key = "aurora",
        name = "Aurora",
        description = "Living light — every song paints the screen in its own colours.",
        backgroundArgb = 0xFF121016,
        surfaceArgb = 0xFF1D1A24,
        accentArgb = 0xFF7C4DFF,
        previewArgb = listOf(0xFF121016, 0xFF1D1A24, 0xFF7C4DFF),
        visualsReady = true,
    )

    // Stage 3: Orbit's visuals are built — circular artwork, the
    // orbit-ring player (scrub / fling / queue dots), the Now
    // orbiting hero and orbit lanes on Home, planet Settings, the
    // gold-ringed search pill (see `ui/orbit/`).
    val ORBIT = Skin(
        key = "orbit",
        name = "Orbit",
        description = "Your music is a solar system — every song orbits the one playing now.",
        backgroundArgb = 0xFF0B0910,
        surfaceArgb = 0xFF171320,
        accentArgb = 0xFFD4AF37,
        previewArgb = listOf(0xFF0B0910, 0xFF171320, 0xFFD4AF37),
        visualsReady = true,
    )

    // Stage 4: Vinyl Flow's visuals are built — spinning disc,
    // warm grooves, amber progress line, disc-art rows (see
    // `ui/vinyl/`).
    val VINYL_FLOW = Skin(
        key = "vinyl_flow",
        name = "Vinyl Flow",
        description = "The record keeps spinning — warm grooves, flowing motion.",
        backgroundArgb = 0xFF0B0F14,
        surfaceArgb = 0xFF141B22,
        accentArgb = 0xFF2DD4BF,
        previewArgb = listOf(0xFF0B0F14, 0xFF141B22, 0xFF2DD4BF),
        visualsReady = true,
    )

    // Stage 3: Deck's visuals are built — the four-way flick
    // grammar, the fanned-deck player (fan / label card / flip
    // cards), "Deal me something" on Home, card decks, the deck of
    // Settings cards, the fan of suggestion cards (see `ui/deck/`).
    val DECK = Skin(
        key = "deck",
        name = "Deck",
        description = "Music is a deck of cards — flick through it, stack it, play it.",
        backgroundArgb = 0xFF101014,
        surfaceArgb = 0xFF1D1A24,
        accentArgb = 0xFFD4AF37,
        previewArgb = listOf(0xFF101014, 0xFF1D1A24, 0xFFD4AF37),
        visualsReady = true,
    )

    // Stage 4: Neon Grid's visuals are built — angular cut-corner
    // frames, cyan/magenta neon, mono-caps wordmark, double-framed
    // hero, glowing cyan play disc (see `ui/neon/`).
    val NEON_GRID = Skin(
        key = "neon_grid",
        name = "Neon Grid",
        description = "Retro-future neon — glowing lines on midnight black.",
        backgroundArgb = 0xFF0A0A12,
        surfaceArgb = 0xFF14142A,
        accentArgb = 0xFF00E5FF,
        previewArgb = listOf(0xFF0A0A12, 0xFF14142A, 0xFF00E5FF),
        visualsReady = true,
    )

    // Stage 4: Clean Light's visuals are built — airy minimal,
    // huge bold type, pale accents on dark charcoal (see
    // `ui/cleanlight/`). Dark-first design keeps every skin dark —
    // Clean Light is the light-inspired take (lighter surfaces,
    // airy spacing) without a light mode.
    val CLEAN_LIGHT = Skin(
        key = "clean_light",
        name = "Clean Light",
        description = "Airy and minimal — light-inspired surfaces, still dark-first.",
        backgroundArgb = 0xFF1A1A1E,
        surfaceArgb = 0xFF26262C,
        accentArgb = 0xFF64B5F6,
        previewArgb = listOf(0xFF1A1A1E, 0xFF26262C, 0xFF64B5F6),
        visualsReady = true,
    )

    // Boss order 17 Dec 2026: Waveform Live removed, replaced by
    // the YouTube Music skin (see `ui/ytmusic/`).
    val YOUTUBE_MUSIC = Skin(
        key = "youtube_music",
        name = "YouTube Music",
        description = "Black canvas, song mixes, artwork-tinted background — the YouTube Music look.",
        backgroundArgb = 0xFF030303,
        surfaceArgb = 0xFF212121,
        accentArgb = 0xFFFFFFFF,
        previewArgb = listOf(0xFF030303, 0xFF212121, 0xFFFFFFFF),
        visualsReady = true,
    )

    // Stage 4: Concert Stage's visuals are built — stage beams,
    // red spotlight ring, gold-framed poster, dotted progress
    // (see `ui/concert/`).
    val CONCERT_STAGE = Skin(
        key = "concert_stage",
        name = "Concert Stage",
        description = "Front-row energy — stage lights, crowd heat, big moments.",
        backgroundArgb = 0xFF120B0B,
        surfaceArgb = 0xFF221414,
        accentArgb = 0xFFFF5252,
        previewArgb = listOf(0xFF120B0B, 0xFF221414, 0xFFFF5252),
        visualsReady = true,
    )

    // Stage 4: Retro Cassette's visuals are built — tape deck,
    // dashed track-list rows, SIDE A labels, orange progress line
    // (see `ui/cassette/`).
    val RETRO_CASSETTE = Skin(
        key = "retro_cassette",
        name = "Retro Cassette",
        description = "Tape-hiss nostalgia — warm browns and amber, side A forever.",
        backgroundArgb = 0xFF14100B,
        surfaceArgb = 0xFF241C12,
        accentArgb = 0xFFFF8F00,
        previewArgb = listOf(0xFF14100B, 0xFF241C12, 0xFFFF8F00),
        visualsReady = true,
    )

    // Stage 4: Frost's visuals are built — frosted glass, ice
    // frames, serif wordmark, snowflake accents (see `ui/frost/`).
    val FROST = Skin(
        key = "frost",
        name = "Frost",
        description = "Cool glass and ice blue — crisp, calm, quietly bright.",
        backgroundArgb = 0xFF0E1216,
        surfaceArgb = 0xFF18222B,
        accentArgb = 0xFF7DD3FC,
        previewArgb = listOf(0xFF0E1216, 0xFF18222B, 0xFF7DD3FC),
        visualsReady = true,
    )

    // Launch (1 Dec 2026): the 11th skin — Spotify Minimal, the
    // ORIGINAL Spotify look in our own code (user order: "Spotify
    // wala skin pura 100% hmko copy chahiye original Spotify ka").
    // Home #121212 with greeting + 2-col quick tiles + square-card
    // shelves, big-art full player with the green circular play
    // button, and Spotify's own nav (Home / Search / Your Library).
    // Green #1DB954 is the only accent. This IS the default skin
    // (boss order). See `ui/spotify/`.
    val SPOTIFY_MINIMAL = Skin(
        key = "spotify_minimal",
        name = "Spotify Minimal",
        description = "The original Spotify look — dark, green, minimal.",
        backgroundArgb = 0xFF121212,
        surfaceArgb = 0xFF181818,
        accentArgb = 0xFF1DB954,
        previewArgb = listOf(0xFF121212, 0xFF181818, 0xFF1DB954),
        visualsReady = true,
    )

    /** All eleven skins, in switcher order. */
    val allSkins: List<Skin> = listOf(
        AURORA,
        ORBIT,
        VINYL_FLOW,
        DECK,
        NEON_GRID,
        CLEAN_LIGHT,
        YOUTUBE_MUSIC,
        CONCERT_STAGE,
        RETRO_CASSETTE,
        FROST,
        SPOTIFY_MINIMAL,
    )

    /** Default skin. */
    // Main default skin (2 Dec 2026, his order: Spotify is the main
    // default from v11 — the most familiar look for new users).
    // A getter, not an initializer: SPOTIFY_MINIMAL is declared
    // below, so an initializer here would read it before it exists.
    val DEFAULT: Skin get() = SPOTIFY_MINIMAL

    /**
     * Skin for a stored key. Unknown / blank keys fall back to
     * the default — a bad stored value can never leave the app skinless.
     */
    fun forKey(key: String?): Skin {
        if (key.isNullOrBlank()) return DEFAULT
        // Waveform Live was removed (17 Dec 2026); its users land
        // on its replacement, YouTube Music.
        if (key == "waveform_live") return YOUTUBE_MUSIC
        return allSkins.firstOrNull { it.key == key } ?: DEFAULT
    }
}

/** Current skin, provided at the app root (MainActivity). */
val LocalSkin = staticCompositionLocalOf { SkinRegistry.DEFAULT }
