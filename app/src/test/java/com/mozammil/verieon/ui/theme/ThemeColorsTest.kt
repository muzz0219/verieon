package com.mozammil.verieon.ui.theme

import com.mozammil.verieon.ui.skin.SkinRegistry
import kotlin.math.pow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Light-mode theme colours (v1.2 fix, Dec 2026): the light scheme
 * must give every skin a skin-tinted light background/surface whose
 * text roles still read, and the dark scheme must resolve to
 * exactly the values the app shipped before the fix.
 *
 * Pure colour math on the ARGB Longs from [darkSchemeSurfaceArgb] /
 * [lightSchemeSurfaceArgb] — no Android framework, no Compose
 * runtime — so this runs as a plain JVM unit test. The composable
 * [OctaveTheme] builds its schemes from those same functions, so
 * what is asserted here is what the app ships.
 */
class ThemeColorsTest {

    /** WCAG relative luminance of an opaque ARGB colour. */
    private fun relativeLuminance(argb: Long): Double {
        fun linear(channel: Long): Double {
            val c = channel / 255.0
            return if (c <= 0.03928) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
        }
        val r = linear((argb shr 16) and 0xFF)
        val g = linear((argb shr 8) and 0xFF)
        val b = linear(argb and 0xFF)
        return 0.2126 * r + 0.7152 * g + 0.0722 * b
    }

    /** WCAG contrast ratio between two opaque ARGB colours. */
    private fun contrastRatio(first: Long, second: Long): Double {
        val lighter = maxOf(relativeLuminance(first), relativeLuminance(second))
        val darker = minOf(relativeLuminance(first), relativeLuminance(second))
        return (lighter + 0.05) / (darker + 0.05)
    }

    @Test
    fun `light scheme text reads on its surfaces for every skin`() {
        for (skin in SkinRegistry.allSkins) {
            val scheme = lightSchemeSurfaceArgb(skin, monochrome = false)
            assertTrue(
                "${skin.key}: onBackground vs background ratio " +
                    "${contrastRatio(scheme.onBackground, scheme.background)}",
                contrastRatio(scheme.onBackground, scheme.background) >= 4.5,
            )
            assertTrue(
                "${skin.key}: onSurface vs surface ratio " +
                    "${contrastRatio(scheme.onSurface, scheme.surface)}",
                contrastRatio(scheme.onSurface, scheme.surface) >= 4.5,
            )
            assertTrue(
                "${skin.key}: onSurfaceVariant vs surfaceVariant ratio " +
                    "${contrastRatio(scheme.onSurfaceVariant, scheme.surfaceVariant)}",
                contrastRatio(scheme.onSurfaceVariant, scheme.surfaceVariant) >= 4.5,
            )
        }
    }

    @Test
    fun `dark scheme text reads on its surfaces for every skin`() {
        for (skin in SkinRegistry.allSkins) {
            for (pureBlack in listOf(false, true)) {
                val scheme = darkSchemeSurfaceArgb(skin, pureBlack)
                assertTrue(
                    "${skin.key} pureBlack=$pureBlack: onBackground vs background ratio " +
                        "${contrastRatio(scheme.onBackground, scheme.background)}",
                    contrastRatio(scheme.onBackground, scheme.background) >= 4.5,
                )
                assertTrue(
                    "${skin.key} pureBlack=$pureBlack: onSurface vs surface ratio " +
                        "${contrastRatio(scheme.onSurface, scheme.surface)}",
                    contrastRatio(scheme.onSurface, scheme.surface) >= 4.5,
                )
                assertTrue(
                    "${skin.key} pureBlack=$pureBlack: onSurfaceVariant vs surfaceVariant ratio " +
                        "${contrastRatio(scheme.onSurfaceVariant, scheme.surfaceVariant)}",
                    contrastRatio(scheme.onSurfaceVariant, scheme.surfaceVariant) >= 4.5,
                )
            }
        }
    }

    @Test
    fun `dark scheme resolves to exactly the pre-fix values`() {
        for (skin in SkinRegistry.allSkins) {
            val scheme = darkSchemeSurfaceArgb(skin, pureBlack = false)
            assertEquals(
                "${skin.key}: dark background must stay the skin background",
                skin.backgroundArgb,
                scheme.background,
            )
            assertEquals(
                "${skin.key}: dark surface must stay the skin surface",
                skin.surfaceArgb,
                scheme.surface,
            )
            assertEquals(
                "${skin.key}: dark surfaceVariant must stay the skin surface",
                skin.surfaceArgb,
                scheme.surfaceVariant,
            )
            // Material 3 baseline dark on* roles.
            assertEquals(0xFFE6E0E9, scheme.onBackground)
            assertEquals(0xFFE6E0E9, scheme.onSurface)
            assertEquals(0xFFCAC4D0, scheme.onSurfaceVariant)

            val black = darkSchemeSurfaceArgb(skin, pureBlack = true)
            assertEquals(0xFF000000, black.background)
            assertEquals(0xFF000000, black.surface)
            assertEquals(0xFF0A0A0A, black.surfaceVariant)
        }
    }

    @Test
    fun `light scheme keeps a hint of the skin hue and stays ordered`() {
        for (skin in SkinRegistry.allSkins) {
            val light = lightSchemeSurfaceArgb(skin, monochrome = false)
            val dark = darkSchemeSurfaceArgb(skin, pureBlack = false)
            // Lighter than the dark scheme, but not plain white —
            // the skin tint survives.
            assertTrue(
                "${skin.key}: light background must be lighter than dark",
                relativeLuminance(light.background) > relativeLuminance(dark.background),
            )
            assertTrue(
                "${skin.key}: light background must not be plain white",
                light.background != 0xFFFFFFFFL,
            )
            assertTrue(
                "${skin.key}: light background luminance ${relativeLuminance(light.background)}",
                relativeLuminance(light.background) < 0.92,
            )
            // Surfaces stay ordered so cards still read as cards:
            // background lightest, surfaceVariant darkest.
            assertTrue(
                "${skin.key}: background must be lightest",
                relativeLuminance(light.background) >= relativeLuminance(light.surface),
            )
            assertTrue(
                "${skin.key}: surface must be lighter than surfaceVariant",
                relativeLuminance(light.surface) >= relativeLuminance(light.surfaceVariant),
            )
        }
    }

    @Test
    fun `monochrome light scheme has no skin tint`() {
        for (skin in SkinRegistry.allSkins) {
            val scheme = lightSchemeSurfaceArgb(skin, monochrome = true)
            assertEquals(0xFFFFFBFE, scheme.background)
            assertEquals(0xFFFFFBFE, scheme.surface)
            assertEquals(0xFFE7E0EC, scheme.surfaceVariant)
            assertTrue(
                "${skin.key}: monochrome onBackground must still read",
                contrastRatio(scheme.onBackground, scheme.background) >= 4.5,
            )
        }
    }

    @Test
    fun `lightenArgb mixes toward white and preserves alpha`() {
        assertEquals(0xFF000000, lightenArgb(0xFF000000, 0f))
        assertEquals(0xFFFFFFFF, lightenArgb(0xFF000000, 1f))
        assertEquals(0xFFFFFFFF, lightenArgb(0xFFFFFFFF, 0.5f))
        // Aurora background 0xFF121016 at 88%: R 18 -> 227, G 16 -> 226, B 22 -> 227.
        assertEquals(0xFFE3E2E3, lightenArgb(0xFF121016, 0.88f))
        val halfTransparent = lightenArgb(0x80121016, 0.5f)
        assertEquals(0x80L, (halfTransparent shr 24) and 0xFF)
    }
}
