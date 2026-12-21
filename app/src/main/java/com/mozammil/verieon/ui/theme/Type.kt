package com.mozammil.verieon.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.mozammil.verieon.R

/**
 * DisplayFont — Cormorant Garamond Bold, bundled from Google Fonts
 * (OFL-licensed, `res/font/cormorant_garamond_bold.ttf`, latin subset,
 * weight 700 — verified: usWeightClass 700, OFL licence URL in the
 * name table). Serif display face for headings only; body text stays
 * in the system sans so the two tiers can never blend. The serif
 * matches the "Verieon" wordmark in the logo.
 *
 * Declared BEFORE Typography: top-level vals initialise in file
 * order, and Typography reads DisplayFont.
 */
val DisplayFont = FontFamily(Font(R.font.cormorant_garamond_bold, FontWeight.Bold))

/**
 * Audiowide — bundled from Google Fonts (OFL-licensed,
 * `res/font/audiowide.ttf`, regular 400 — verified: copyright
 * Brian J. Bonislawsky / Astigmatic, OFL licence). The user-picked
 * face (option D) for the "Verieon" wordmark in the splash intro
 * (1 Dec 2026): white, letters popping in staggered. Used ONLY by
 * the splash wordmark — DisplayFont stays the heading face
 * everywhere else.
 */
val Audiowide = FontFamily(Font(R.font.audiowide))

/**
 * VerieonSans — Roboto, bundled from Google Fonts (Apache 2.0,
 * `res/font/roboto_regular.ttf` 400, `roboto_medium.ttf` 500,
 * `roboto_bold.ttf` 700 — latin subset, the standard Android sans).
 * The VERIEON app-font default's body face (1 Dec 2026): body text
 * used to be [FontFamily.Default], which is whatever sans the
 * phone's system font is — on a phone with a handwriting system
 * font installed, every body/label/button in the app rendered in
 * handwriting while only the bundled Cormorant headings looked
 * standard. A bundled face makes the body identical on every
 * phone, whatever the user installed as their system font. The
 * SYSTEM app-font option still offers the device font for users
 * who want it; SemiBold (600) resolves to the nearest bundled
 * weight (Medium/Bold).
 */
val VerieonSans = FontFamily(
    Font(R.font.roboto_regular, FontWeight.Normal),
    Font(R.font.roboto_medium, FontWeight.Medium),
    Font(R.font.roboto_bold, FontWeight.Bold),
)

// Settings typography (30 Nov fix — the Settings screen was a wall of
// text: headings and body all in the same Default sans, same weight, so
// nothing read as a heading). Three tiers, two fonts:
//   1. Display headings — Cormorant Garamond Bold, a serif that matches
//      the gold serif "Verieon" wordmark in the logo. Screen titles
//      (titleLarge) and section headings (titleMedium).
//   2. Sub-headings — system sans, SemiBold (titleSmall). In-card group
//      labels such as "Audio quality" / "Player style".
//   3. Body — system sans, Regular (bodyLarge / bodyMedium). Row titles,
//      explanations and subtitles, in onSurface / onSurfaceVariant.
// Headings and body can never blend again: different font family,
// different size, different weight — and section headings also take the
// accent (primary) colour, applied at the call site.
val Typography = Typography(
    displayLarge = TextStyle(fontFamily = DisplayFont, fontWeight = FontWeight.Bold, fontSize = 40.sp, lineHeight = 46.sp),
    displayMedium = TextStyle(fontFamily = DisplayFont, fontWeight = FontWeight.Bold, fontSize = 34.sp, lineHeight = 40.sp),
    displaySmall = TextStyle(fontFamily = DisplayFont, fontWeight = FontWeight.Bold, fontSize = 30.sp, lineHeight = 36.sp),
    headlineLarge = TextStyle(fontFamily = VerieonSans, fontWeight = FontWeight.Bold, fontSize = 28.sp, lineHeight = 34.sp),
    headlineMedium = TextStyle(fontFamily = VerieonSans, fontWeight = FontWeight.Bold, fontSize = 24.sp, lineHeight = 30.sp),
    headlineSmall = TextStyle(fontFamily = VerieonSans, fontWeight = FontWeight.Bold, fontSize = 20.sp, lineHeight = 26.sp),
    bodySmall = TextStyle(fontFamily = VerieonSans, fontWeight = FontWeight.Normal, fontSize = 12.sp, lineHeight = 16.sp),
    labelLarge = TextStyle(fontFamily = VerieonSans, fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 20.sp),
    labelMedium = TextStyle(fontFamily = VerieonSans, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 24.sp,
        letterSpacing = 0.5.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.25.sp,
    ),
    titleLarge = TextStyle(
        fontFamily = DisplayFont,
        fontWeight = FontWeight.Bold,
        fontSize = 26.sp,
        lineHeight = 32.sp,
        letterSpacing = 0.2.sp,
    ),
    titleMedium = TextStyle(
        fontFamily = DisplayFont,
        fontWeight = FontWeight.Bold,
        fontSize = 18.sp,
        lineHeight = 24.sp,
        letterSpacing = 0.2.sp,
    ),
    titleSmall = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp,
        letterSpacing = 0.15.sp,
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.5.sp,
    ),
)

/**
 * Appearance core — app font (Echo §9.5.2 #43–44, Dec 2026).
 *
 * [typographyFor] rebuilds the whole type scale in one font
 * family. `bodyFamily` drives body/label/titleSmall; `displayFamily`
 * drives the big headings (titleLarge/titleMedium):
 * - VERIEON (default): Cormorant headings, bundled Roboto body
 *   ([VerieonSans]) — identical on every phone, whatever the
 *   device font is.
 * - SYSTEM: device sans everywhere, headings included.
 * - SERIF: Cormorant Garamond everywhere.
 * - CUSTOM: the user-imported font everywhere (falls back to
 *   VERIEON when the file is missing or unreadable — a deleted
 *   font file must never leave the app fontless).
 */
fun typographyFor(
    bodyFamily: FontFamily,
    displayFamily: FontFamily,
): Typography = Typography(
    displayLarge = TextStyle(fontFamily = displayFamily, fontWeight = FontWeight.Bold, fontSize = 40.sp, lineHeight = 46.sp),
    displayMedium = TextStyle(fontFamily = displayFamily, fontWeight = FontWeight.Bold, fontSize = 34.sp, lineHeight = 40.sp),
    displaySmall = TextStyle(fontFamily = displayFamily, fontWeight = FontWeight.Bold, fontSize = 30.sp, lineHeight = 36.sp),
    headlineLarge = TextStyle(fontFamily = bodyFamily, fontWeight = FontWeight.Bold, fontSize = 28.sp, lineHeight = 34.sp),
    headlineMedium = TextStyle(fontFamily = bodyFamily, fontWeight = FontWeight.Bold, fontSize = 24.sp, lineHeight = 30.sp),
    headlineSmall = TextStyle(fontFamily = bodyFamily, fontWeight = FontWeight.Bold, fontSize = 20.sp, lineHeight = 26.sp),
    bodySmall = TextStyle(fontFamily = bodyFamily, fontWeight = FontWeight.Normal, fontSize = 12.sp, lineHeight = 16.sp),
    labelLarge = TextStyle(fontFamily = bodyFamily, fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 20.sp),
    labelMedium = TextStyle(fontFamily = bodyFamily, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp),
    bodyLarge = TextStyle(
        fontFamily = bodyFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 24.sp,
        letterSpacing = 0.5.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = bodyFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.25.sp,
    ),
    titleLarge = TextStyle(
        fontFamily = displayFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 26.sp,
        lineHeight = 32.sp,
        letterSpacing = 0.2.sp,
    ),
    titleMedium = TextStyle(
        fontFamily = displayFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 18.sp,
        lineHeight = 24.sp,
        letterSpacing = 0.2.sp,
    ),
    titleSmall = TextStyle(
        fontFamily = bodyFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp,
        letterSpacing = 0.15.sp,
    ),
    labelSmall = TextStyle(
        fontFamily = bodyFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.5.sp,
    ),
)

/**
 * Great Vibes — signature-style handwriting, bundled from Google Fonts
 * (OFL-licensed, `res/font/great_vibes.ttf`). Used only for the splash
 * screen credit (ARCHITECTURE.md Rule 0.7). The user's final pick;
 * no other display font is used for the credit.
 */
val GreatVibes = FontFamily(Font(R.font.great_vibes))
