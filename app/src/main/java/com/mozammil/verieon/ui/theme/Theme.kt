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

import com.mozammil.verieon.model.ThemeMode
import com.mozammil.verieon.ui.skin.Skin
import com.mozammil.verieon.ui.skin.SkinRegistry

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
    // Monochrome: greys only. Primary is a light grey in dark mode
    // (readable on black) and a dark grey in light mode.
    val monoPrimaryDark = Color(0xFFBDBDBD)
    val monoPrimaryLight = Color(0xFF424242)
    val monoSecondary = Color(0xFF9E9E9E)
    val monoTertiary = Color(0xFF757575)
    val primaryDark = if (monochrome) monoPrimaryDark else accent.dark
    val primaryLight = if (monochrome) monoPrimaryLight else accent.light
    val secondaryDark = if (monochrome) monoSecondary else PurpleGrey80
    val secondaryLight = if (monochrome) monoSecondary else PurpleGrey40
    val tertiaryDark = if (monochrome) monoTertiary else Pink80
    val tertiaryLight = if (monochrome) monoTertiary else Pink40

    val darkScheme = darkColorScheme(
        primary = primaryDark,
        secondary = secondaryDark,
        tertiary = tertiaryDark,
        background = if (pureBlack) {
            Color.Black
        } else {
            Color(skin.backgroundArgb)
        },
        surface = if (pureBlack) {
            Color.Black
        } else {
            Color(skin.surfaceArgb)
        },
        surfaceVariant = if (pureBlack) {
            Color(0xFF0A0A0A)
        } else {
            Color(skin.surfaceArgb)
        },
    )
    val lightScheme = lightColorScheme(
        primary = primaryLight,
        secondary = secondaryLight,
        tertiary = tertiaryLight,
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
