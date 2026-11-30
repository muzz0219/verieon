package com.mozammil.verieon.ui.theme

import androidx.compose.ui.graphics.Color

// Deep-purple-led palette. Dark is the default (dark-first theme).
val Purple80 = Color(0xFFD0BCFF)
val PurpleGrey80 = Color(0xFFCCC2DC)
val Pink80 = Color(0xFFEFB8C8)

val Purple40 = Color(0xFF6650A4)
val PurpleGrey40 = Color(0xFF625B71)
val Pink40 = Color(0xFF7D5260)

// Verieon brand accents.
val DeepPurplePrimary = Color(0xFF7C4DFF)
val DeepPurplePrimaryDark = Color(0xFFB388FF)
val OctaveBackgroundDark = Color(0xFF121016)
val OctaveSurfaceDark = Color(0xFF1D1A24)

/**
 * Accent palette (ARCHITECTURE.md §9, Slice 2.1 plumbing). The key is
 * stored in DataStore (`accent_color`, default `deep_purple`); [Theme.kt]
 * builds the colour scheme from the chosen accent. Light / dark are the
 * base and the lighter variant of the same hue.
 */
data class AccentOption(
    val key: String,
    val label: String,
    val light: Color,
    val dark: Color,
)

val AccentOptions = listOf(
    AccentOption("deep_purple", "Deep Purple", Color(0xFF7C4DFF), Color(0xFFB388FF)),
    AccentOption("teal", "Teal", Color(0xFF00897B), Color(0xFF4DB6AC)),
    AccentOption("amber", "Amber", Color(0xFFFF8F00), Color(0xFFFFB300)),
    AccentOption("rose", "Rose", Color(0xFFD81B60), Color(0xFFF06292)),
    AccentOption("green", "Green", Color(0xFF43A047), Color(0xFF81C784)),
    AccentOption("blue", "Blue", Color(0xFF1E88E5), Color(0xFF64B5F6)),
)

fun accentForKey(key: String): AccentOption =
    AccentOptions.firstOrNull { it.key == key } ?: AccentOptions.first()
