package com.mozammil.verieon.model

import com.mozammil.verieon.ui.appearance.AppIconManager
import org.junit.Assert.assertEquals
import org.junit.Test

/** Appearance core settings (Echo §9.5, Dec 2026) — pure-Kotlin
 *  mapping math, no Android runtime needed. */
class AppearanceSettingsTest {

    @Test
    fun themeModeDefaultsToSystem() {
        assertEquals(ThemeMode.SYSTEM, ThemeMode.fromKey(null))
        assertEquals(ThemeMode.SYSTEM, ThemeMode.fromKey(""))
        assertEquals(ThemeMode.SYSTEM, ThemeMode.fromKey("bogus"))
        assertEquals(ThemeMode.LIGHT, ThemeMode.fromKey("light"))
        assertEquals(ThemeMode.DARK, ThemeMode.fromKey("dark"))
    }

    @Test
    fun appFontDefaultsToVerieon() {
        assertEquals(AppFont.VERIEON, AppFont.fromKey(null))
        assertEquals(AppFont.VERIEON, AppFont.fromKey("bogus"))
        assertEquals(AppFont.SYSTEM, AppFont.fromKey("system"))
        assertEquals(AppFont.SERIF, AppFont.fromKey("serif"))
        assertEquals(AppFont.CUSTOM, AppFont.fromKey("custom"))
    }

    @Test
    fun appIconDefaultsToGreenMark() {
        // The current final logo — the green-cyan V mark — is the
        // default; an unknown stored key never strands the user.
        // A key for a dropped design (e.g. the old gold V mark or
        // the lockups) also falls back to the default.
        assertEquals(AppIcon.MARK_GREEN, AppIcon.fromKey(null))
        assertEquals(AppIcon.MARK_GREEN, AppIcon.fromKey("bogus"))
        assertEquals(AppIcon.MARK_GREEN, AppIcon.fromKey("mark_gold"))
        assertEquals(AppIcon.MARK_GREEN, AppIcon.fromKey("lockup_green"))
        assertEquals(AppIcon.NOTE, AppIcon.fromKey("note"))
        assertEquals(
            AppIcon.OPT_CHROME_COPPER_NAVY,
            AppIcon.fromKey("opt_chrome_copper_navy"),
        )
        assertEquals(AppIcon.OPT_NEON, AppIcon.fromKey("opt_neon"))
        assertEquals(AppIcon.OPT_VINYL_SWIRL, AppIcon.fromKey("opt_vinyl_swirl"))
    }

    @Test
    fun fifteenIconsExist() {
        // FINAL user picks 1 Dec 01:35 — 2 Verieon designs + 13
        // earlier designs. The other 47 are NOT in the picker.
        assertEquals(15, AppIcon.entries.size)
        // Every entry has a unique key and a unique alias (or none
        // for the default, which is MainActivity itself).
        assertEquals(15, AppIcon.entries.map { it.key }.toSet().size)
        assertEquals(
            14,
            AppIcon.entries.mapNotNull { it.alias }.toSet().size,
        )
        assertEquals(null, AppIcon.MARK_GREEN.alias)
    }

    @Test
    fun playerStyleDefaultsAreDefault() {
        assertEquals(PlayerButtonsStyle.DEFAULT, PlayerButtonsStyle.fromKey(null))
        assertEquals(PlayerButtonsStyle.PRIMARY, PlayerButtonsStyle.fromKey("primary"))
        assertEquals(PlayerButtonsStyle.TERTIARY, PlayerButtonsStyle.fromKey("tertiary"))
        assertEquals(PlayerSliderStyle.DEFAULT, PlayerSliderStyle.fromKey(null))
        assertEquals(PlayerSliderStyle.WAVY, PlayerSliderStyle.fromKey("wavy"))
        assertEquals(PlayerSliderStyle.SLIM, PlayerSliderStyle.fromKey("slim"))
    }

    @Test
    fun defaultTabAndChipDefaults() {
        assertEquals(DefaultOpenTab.HOME, DefaultOpenTab.fromKey(null))
        assertEquals(DefaultOpenTab.SEARCH, DefaultOpenTab.fromKey("search"))
        assertEquals(DefaultOpenTab.LIBRARY, DefaultOpenTab.fromKey("library"))
        assertEquals("home", DefaultOpenTab.HOME.route)
        assertEquals(DefaultLibraryChip.ALL, DefaultLibraryChip.fromKey(null))
        assertEquals(DefaultLibraryChip.LIKED, DefaultLibraryChip.fromKey("liked"))
        assertEquals(DefaultLibraryChip.DOWNLOADED, DefaultLibraryChip.fromKey("downloaded"))
        assertEquals(DefaultLibraryChip.PLAYED, DefaultLibraryChip.fromKey("played"))
        // No Uploaded/Exported chip — Verieon has no such source.
        assertEquals(4, DefaultLibraryChip.entries.size)
    }

    @Test
    fun densityScaleMapsKnownKeysAndClamps() {
        assertEquals(1.0f, densityScaleFor(null), 0.001f)
        assertEquals(1.0f, densityScaleFor("100"), 0.001f)
        assertEquals(0.85f, densityScaleFor("85"), 0.001f)
        assertEquals(0.75f, densityScaleFor("75"), 0.001f)
        assertEquals(0.65f, densityScaleFor("65"), 0.001f)
        assertEquals(0.55f, densityScaleFor("55"), 0.001f)
        assertEquals(1.0f, densityScaleFor("bogus"), 0.001f)
    }

    @Test
    fun swipeRequiredFractionMath() {
        // Default sensitivity 0.73 → 0.188 of the width.
        assertEquals(0.188f, swipeRequiredFraction(0.73f), 0.001f)
        // Maximum sensitivity → the shortest swipe (0.08).
        assertEquals(0.08f, swipeRequiredFraction(1.0f), 0.001f)
        // Lowest offered sensitivity (0.30) → 0.36 of the width.
        assertEquals(0.36f, swipeRequiredFraction(0.30f), 0.001f)
        // Out-of-range inputs clamp, never escape [0.08, 0.48].
        assertEquals(0.08f, swipeRequiredFraction(2.0f), 0.001f)
        assertEquals(0.48f, swipeRequiredFraction(-1.0f), 0.001f)
    }

    @Test
    fun dynamicIconSkinMapping() {
        // Gold skins get the copper-gold chrome note (the gold V
        // mark is not in the final 15), the tape skin gets the
        // original note, everything else keeps the green-cyan mark.
        assertEquals(
            AppIcon.OPT_CHROME_COPPER_NAVY,
            AppIconManager.skinIcon("aurora"),
        )
        assertEquals(
            AppIcon.OPT_CHROME_COPPER_NAVY,
            AppIconManager.skinIcon("orbit"),
        )
        assertEquals(
            AppIcon.OPT_CHROME_COPPER_NAVY,
            AppIconManager.skinIcon("deck"),
        )
        assertEquals(AppIcon.NOTE, AppIconManager.skinIcon("retro_cassette"))
        assertEquals(AppIcon.MARK_GREEN, AppIconManager.skinIcon("neon"))
        assertEquals(AppIcon.MARK_GREEN, AppIconManager.skinIcon(null))
        assertEquals(AppIcon.MARK_GREEN, AppIconManager.skinIcon("bogus"))
    }
}
