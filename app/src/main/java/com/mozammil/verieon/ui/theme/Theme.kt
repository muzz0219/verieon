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
import androidx.compose.ui.platform.LocalContext

import com.mozammil.verieon.ui.skin.Skin
import com.mozammil.verieon.ui.skin.SkinRegistry

/**
 * Verieon theme (ARCHITECTURE.md §11). Dark-first, deep-purple default.
 * Slice 2.1 plumbing: the colour scheme is built from the chosen accent
 * ([accentKey], DataStore `accent_color`, default `deep_purple`) — the
 * accent drives `primary`; everything else stays the brand palette.
 * The full picker surface (themes, AMOLED, monochrome) lands in Stage 3.
 *
 * Redesign Stage 1: [skin] supplies the background + surface. The
 * accent picker still drives `primary` — a skin never overrides the
 * user's accent choice. Aurora's background/surface are the classic
 * values, so Aurora renders exactly as before; the other nine skins
 * differ in background / surface / ambient tint only (TEMPORARY
 * FALLBACK — their full visuals land in their own skin stages).
 */
@Composable
fun OctaveTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    // Dynamic colour is available on Android 12+ but defaults off so the
    // deep-purple brand palette stays consistent (dark-first theme).
    dynamicColor: Boolean = false,
    accentKey: String = "deep_purple",
    skin: Skin = SkinRegistry.DEFAULT,
    content: @Composable () -> Unit,
) {
    val accent = accentForKey(accentKey)
    val darkScheme = darkColorScheme(
        primary = accent.dark,
        secondary = PurpleGrey80,
        tertiary = Pink80,
        background = androidx.compose.ui.graphics.Color(skin.backgroundArgb),
        surface = androidx.compose.ui.graphics.Color(skin.surfaceArgb),
    )
    val lightScheme = lightColorScheme(
        primary = accent.light,
        secondary = PurpleGrey40,
        tertiary = Pink40,
    )

    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> darkScheme
        else -> lightScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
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
