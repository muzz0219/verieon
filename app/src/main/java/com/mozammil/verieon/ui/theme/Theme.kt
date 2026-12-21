package com.mozammil.verieon.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import kotlin.math.roundToInt

import com.mozammil.verieon.model.ThemeMode
import com.mozammil.verieon.ui.skin.Skin
import com.mozammil.verieon.ui.skin.SkinRegistry

/**
 * The background / surface / on* values of one colour scheme, as
 * plain ARGB Longs — pure JVM, no Compose runtime, so
 * [ThemeColorsTest] can assert the contrast of the exact values the
 * app ships. [OctaveTheme] below is the only caller that turns
 * these into a [androidx.compose.material3.ColorScheme].
 */
data class SchemeSurfaceArgb(
    val background: Long,
    val surface: Long,
    val surfaceVariant: Long,
    val onBackground: Long,
    val onSurface: Long,
    val onSurfaceVariant: Long,
)

/**
 * Mix an ARGB colour toward white by [fraction] (0 = unchanged,
 * 1 = white). Alpha is preserved. Pure math, no Android/Compose
 * dependency — the light scheme derives each skin's light
 * background/surface from its dark colours this way, so every skin
 * keeps a hint of its hue in light mode instead of going plain
 * white.
 */
fun lightenArgb(argb: Long, fraction: Float): Long {
    val f = fraction.coerceIn(0f, 1f)
    val a = (argb shr 24) and 0xFF
    val r = (argb shr 16) and 0xFF
    val g = (argb shr 8) and 0xFF
    val b = argb and 0xFF
    fun mix(channel: Long): Long =
        (channel + (255 - channel) * f).roundToInt().coerceIn(0, 255).toLong()
    return (a shl 24) or (mix(r) shl 16) or (mix(g) shl 8) or mix(b)
}

/**
 * Dark-scheme surfaces for [skin]. Values are exactly what the app
 * shipped before the v1.2 light-mode fix: the skin's dark
 * background/surface (or true black when [pureBlack]), and the
 * Material 3 baseline dark on* roles (onBackground/onSurface
 * 0xFFE6E0E9, onSurfaceVariant 0xFFCAC4D0) that
 * `darkColorScheme()` uses when the caller does not pass them.
 * Dark-mode rendering must not change — this function is the
 * guarantee, and [ThemeColorsTest] pins it.
 */
fun darkSchemeSurfaceArgb(skin: Skin, pureBlack: Boolean): SchemeSurfaceArgb {
    val background = if (pureBlack) 0xFF000000 else skin.backgroundArgb
    val surface = if (pureBlack) 0xFF000000 else skin.surfaceArgb
    val surfaceVariant = if (pureBlack) 0xFF0A0A0A else skin.surfaceArgb
    return SchemeSurfaceArgb(
        background = background,
        surface = surface,
        surfaceVariant = surfaceVariant,
        onBackground = 0xFFE6E0E9,
        onSurface = 0xFFE6E0E9,
        onSurfaceVariant = 0xFFCAC4D0,
    )
}

/**
 * Light-scheme surfaces for [skin] (v1.2 light-mode fix). The
 * background/surface/surfaceVariant are the skin's dark colours
 * lightened toward white (88% / 82% / 74%) — each skin keeps a
 * hint of its hue in light mode, and the surfaces stay ordered
 * (background lightest, surfaceVariant darkest of the three) so
 * cards still read as cards. The on* roles are the Material 3
 * baseline light roles (onBackground/onSurface 0xFF1C1B1F,
 * onSurfaceVariant 0xFF49454F) — dark text on the light tinted
 * surfaces, with a usable contrast ratio (see [ThemeColorsTest]).
 * [monochrome] is strict black/white/grey, so it gets the plain
 * Material 3 light surfaces with no skin tint. [pureBlack] does
 * not apply here — it is a dark-mode-only setting.
 */
fun lightSchemeSurfaceArgb(skin: Skin, monochrome: Boolean): SchemeSurfaceArgb {
    val background = if (monochrome) {
        0xFFFFFBFE
    } else {
        lightenArgb(skin.backgroundArgb, 0.88f)
    }
    val surface = if (monochrome) {
        0xFFFFFBFE
    } else {
        lightenArgb(skin.surfaceArgb, 0.82f)
    }
    val surfaceVariant = if (monochrome) {
        0xFFE7E0EC
    } else {
        lightenArgb(skin.surfaceArgb, 0.74f)
    }
    return SchemeSurfaceArgb(
        background = background,
        surface = surface,
        surfaceVariant = surfaceVariant,
        onBackground = 0xFF1C1B1F,
        onSurface = 0xFF1C1B1F,
        onSurfaceVariant = 0xFF49454F,
    )
}

/**
 * Verieon theme (ARCHITECTURE.md §11). Dark-first, deep-purple default.
 * Slice 2.1 plumbing: the colour scheme is built from the chosen accent
 * ([accentKey], DataStore `accent_color`, default `deep_purple`) — the
 * accent drives `primary`; everything else stays the brand palette.
 *
 * Redesign Stage 1: [skin] supplies the background + surface. The
 * accent picker still drives `primary` — a skin never overrides the
 * user's accent choice. Aurora's background/surface are the classic
 * values, so Aurora renders exactly as before; the other nine skins
 * differ in background / surface / ambient tint only.
 *
 * Appearance core (Echo §9.5.1 #34–39, Dec 2026):
 * - [themeMode] + [followSystem]: Follow system (default) makes the
 *   app dark when the system is dark; Light / Dark force it. While
 *   follow-system is on, the mode choice is ignored.
 * - [pureBlack]: true-black (0xFF000000) background + surface in dark
 *   mode — AMOLED. Light mode is unaffected.
 * - [dynamicColor]: Material You palette from the wallpaper (Android
 *   12+ only; below that it is a no-op and the brand palette applies).
 * - [monochrome]: strict black/white/grey — primary, secondary and
 *   tertiary all become greys, in both modes. It overrides the accent
 *   and the dynamic palette.
 * - [bodyFontFamily] / [displayFontFamily]: the app font (see
 *   Type.typographyFor). Defaults reproduce the shipped Typography.
 */
@Composable
fun OctaveTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    // Dynamic colour is available on Android 12+ but defaults off so the
    // deep-purple brand palette stays consistent (dark-first theme).
    dynamicColor: Boolean = false,
    accentKey: String = "deep_purple",
    skin: Skin = SkinRegistry.DEFAULT,
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    followSystem: Boolean = true,
    pureBlack: Boolean = false,
    monochrome: Boolean = false,
    bodyFontFamily: FontFamily = FontFamily.Default,
    displayFontFamily: FontFamily = DisplayFont,
    content: @Composable () -> Unit,
) {
    val systemDark = isSystemInDarkTheme()
    val isDark = if (followSystem) {
        systemDark
    } else {
        when (themeMode) {
            ThemeMode.LIGHT -> false
            ThemeMode.DARK -> true
            ThemeMode.SYSTEM -> darkTheme
        }
    }

    val accent = accentForKey(accentKey)
    // v1.5.3 boss verdict: skin colour must be the MAIN colour on every
    // screen. Brand skins force theirs (Spotify green, YTM red — never
    // purple/grey); every other skin uses its own accent. The accent
    // picker no longer leaks deep-purple into Spotify/YTM screens.
    val skinPrimary = when (skin.key) {
        "spotify_minimal" -> Color(0xFF1DB954)
        "youtube_music" -> Color(0xFFFF0033)
        else -> Color(skin.accentArgb)
    }
    // Monochrome: greys only. Primary is a light grey in dark mode
    // (readable on black) and a dark grey in light mode.
    val monoPrimaryDark = Color(0xFFBDBDBD)
    val monoPrimaryLight = Color(0xFF424242)
    val monoSecondary = Color(0xFF9E9E9E)
    val monoTertiary = Color(0xFF757575)
    val primaryDark = if (monochrome) monoPrimaryDark else skinPrimary
    val primaryLight = if (monochrome) monoPrimaryLight else skinPrimary
    val secondaryDark = if (monochrome) monoSecondary else skinPrimary
    val secondaryLight = if (monochrome) monoSecondary else skinPrimary
    val tertiaryDark = if (monochrome) monoTertiary else skinPrimary
    val tertiaryLight = if (monochrome) monoTertiary else skinPrimary

    // Dark scheme — values from darkSchemeSurfaceArgb() (pinned by
    // ThemeColorsTest): exactly the pre-v1.2 values, so dark-mode
    // rendering does not change.
    val darkSurfaces = darkSchemeSurfaceArgb(skin, pureBlack)
    val darkScheme = darkColorScheme(
        primary = primaryDark,
        onPrimary = if (skin.key == "youtube_music") Color.White else Color.Black,
        primaryContainer = skinPrimary.copy(alpha = 0.22f),
        onPrimaryContainer = Color.White,
        secondaryContainer = skinPrimary.copy(alpha = 0.18f),
        onSecondaryContainer = Color.White,
        tertiaryContainer = skinPrimary.copy(alpha = 0.18f),
        onTertiaryContainer = Color.White,
        secondary = secondaryDark,
        tertiary = tertiaryDark,
        background = Color(darkSurfaces.background),
        surface = Color(darkSurfaces.surface),
        surfaceVariant = Color(darkSurfaces.surfaceVariant),
        onBackground = Color(darkSurfaces.onBackground),
        onSurface = Color(darkSurfaces.onSurface),
        onSurfaceVariant = Color(darkSurfaces.onSurfaceVariant),
    )
    // Light scheme — skin-tinted light surfaces from
    // lightSchemeSurfaceArgb() (v1.2 fix): the old code passed only
    // primary/secondary/tertiary and left background/surface at the
    // plain Material defaults, which is what made light mode clash
    // with the screens' hardcoded dark colours.
    val lightSurfaces = lightSchemeSurfaceArgb(skin, monochrome)
    val lightScheme = lightColorScheme(
        primary = primaryLight,
        onPrimary = Color.White,
        primaryContainer = skinPrimary.copy(alpha = 0.16f),
        onPrimaryContainer = Color(0xFF1C1B1F),
        secondaryContainer = skinPrimary.copy(alpha = 0.14f),
        onSecondaryContainer = Color(0xFF1C1B1F),
        tertiaryContainer = skinPrimary.copy(alpha = 0.14f),
        onTertiaryContainer = Color(0xFF1C1B1F),
        secondary = secondaryLight,
        tertiary = tertiaryLight,
        background = Color(lightSurfaces.background),
        surface = Color(lightSurfaces.surface),
        surfaceVariant = Color(lightSurfaces.surfaceVariant),
        onBackground = Color(lightSurfaces.onBackground),
        onSurface = Color(lightSurfaces.onSurface),
        onSurfaceVariant = Color(lightSurfaces.onSurfaceVariant),
    )

    val colorScheme = when {
        monochrome -> if (isDark) darkScheme else lightScheme
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (isDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        isDark -> darkScheme
        else -> lightScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = typographyFor(bodyFontFamily, displayFontFamily),
        content = {
            // Hotfix 2.4 — the root content had no Surface, so
            // LocalContentColor stayed at Compose's black default and
            // every Text without an explicit colour rendered black on
            // the near-black background (Diagnostics looked like a
            // huge empty void; Home had a big black void at the top).
            // Provide the theme's onBackground colour at the root so
            // uncoloured text is visible everywhere. Screens that use
            // a Surface keep their own content colour — a Surface
            // overrides this locally for its subtree — so cards, the
            // mini-player pill and sheets are unaffected.
            CompositionLocalProvider(
                LocalContentColor provides colorScheme.onBackground,
            ) {
                content()
            }
        },
    )
}
