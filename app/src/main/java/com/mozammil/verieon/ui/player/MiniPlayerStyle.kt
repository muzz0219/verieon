package com.mozammil.verieon.ui.player

import com.mozammil.verieon.ui.skin.SkinRegistry

/**
 * Mini-player style picker (1 Dec 2026).
 *
 * The mini-player has one design per skin (see [MiniPlayer]): Aurora
 * glass, Orbit ring, spinning Vinyl disc, Deck card, Neon cut-corner
 * frame, Clean Light minimal, Waveform strip, Concert poster, Retro
 * Cassette tape, Frost glass. By default the mini-player follows the
 * current skin ("skin"); the Settings picker ("Mini player style",
 * Playback section) can pin one style for every skin instead. The
 * choice is a plain string in DataStore (`mini_player_style`),
 * default "skin", and applies immediately — [MiniPlayer] reads it
 * through MainViewModel, no new singleton.
 *
 * Pure JVM (no Compose runtime): the resolution and the option list
 * are unit-tested in MiniPlayerStyleTest.
 */
object MiniPlayerStyle {

    /** Stored value meaning "follow the current skin's own design". */
    const val SKIN_DEFAULT = "skin"

    /** DataStore key. */
    const val PREF_KEY = "mini_player_style"

    /** One picker option: a stored key + its display name. */
    data class Option(val key: String, val displayName: String)

    /** All picker options, in picker order: Skin default first. */
    val allOptions: List<Option> =
        listOf(Option(SKIN_DEFAULT, "Skin default")) +
            SkinRegistry.allSkins.map { skin -> Option(skin.key, skin.name) }

    /** Stored keys that name a real skin style. */
    val styleKeys: Set<String> = SkinRegistry.allSkins.map { it.key }.toSet()

    /** Display name for a stored value ("skin" -> "Skin default"). */
    fun displayName(stored: String?): String {
        if (stored.isNullOrBlank() || stored == SKIN_DEFAULT) return "Skin default"
        return SkinRegistry.forKey(stored).name
    }

    /**
     * Effective style key for a skin + stored override. "skin" (or a
     * blank / unknown stored value) resolves to the skin's own key,
     * so a bad stored value can never leave the mini-player styleless.
     */
    fun resolve(skinKey: String, stored: String?): String {
        if (stored.isNullOrBlank() || stored == SKIN_DEFAULT) return skinKey
        return if (stored in styleKeys) stored else skinKey
    }
}
