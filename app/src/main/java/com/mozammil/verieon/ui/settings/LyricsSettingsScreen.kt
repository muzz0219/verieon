package com.mozammil.verieon.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import com.mozammil.verieon.data.lyrics.LyricsProviders
import com.mozammil.verieon.domain.lyrics.TranslationTone
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.mozammil.verieon.ui.haptics.LocalVerieonHaptics
import com.mozammil.verieon.ui.haptics.rememberVerieonHaptics
import com.mozammil.verieon.ui.theme.DesignTokens
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.IconButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

/**
 * Lyrics settings (settings-hub reorg, 1 Dec 2026): providers,
 * translation, text size, auto-scroll, tap-to-seek and romanization
 * — moved verbatim out of the old single-scroll Settings screen.
 * The lyrics-display rows live in Appearance.
 */
@Composable
fun LyricsSettingsScreen(
    viewModel: SettingsViewModel = hiltViewModel(),
    onBack: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val lyricsTranslation by viewModel.lyricsTranslation.collectAsState()
    val lyricsTextSize by viewModel.lyricsTextSize.collectAsState()
    val lyricsAutoScroll by viewModel.lyricsAutoScroll.collectAsState()
    val lyricsTapToSeek by viewModel.lyricsTapToSeek.collectAsState()
    val translationTone by viewModel.translationTone.collectAsState()
    val translationDisclosureShown by viewModel.translationDisclosureShown.collectAsState()
    val lyricsProvidersEnabled by viewModel.lyricsProvidersEnabled.collectAsState()
    val lyricsProviderOrder by viewModel.lyricsProviderOrder.collectAsState()
    val lyricsFetchFaster by viewModel.lyricsFetchFaster.collectAsState()
    val betterLyricsApiKey by viewModel.betterLyricsApiKey.collectAsState()
    val romanizationSettings by viewModel.romanizationSettings.collectAsState()
    val hapticSettings by viewModel.hapticSettings.collectAsState()
    val haptics = rememberVerieonHaptics(hapticSettings)
    var showTranslationDisclosure by remember { mutableStateOf(false) }

private enum class LyricsTab(val label: String) {
    DISPLAY("Display"),
    TRANSLATION("Translation"),
    PROVIDERS("Providers"),
    ROMANIZATION("Romanization");
}
    val (selectedTab, setSelectedTab) = remember { mutableStateOf(LyricsTab.DISPLAY) }

    CompositionLocalProvider(LocalVerieonHaptics provides haptics) {
        Box(modifier = modifier.fillMaxSize()) {
            SettingsBackground()
        Column(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier.padding(
                    horizontal = DesignTokens.ScreenPadding,
                    top = 16.dp,
                    bottom = 8.dp,
                ),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Filled.ArrowBack, contentDescription = "Back")
                    }
                    Text(
                        text = "Lyrics",
                        style = MaterialTheme.typography.titleLarge,
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    "Providers, translation, text and romanization.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            ScrollableTabRow(
                selectedTabIndex = selectedTab.ordinal,
                edgePadding = DesignTokens.ScreenPadding,
            ) {
                LyricsTab.entries.forEach { tab ->
                    Tab(
                        selected = selectedTab == tab,
                        onClick = { setSelectedTab(tab) },
                        text = { Text(tab.label) },
                    )
                }
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(
                        horizontal = DesignTokens.ScreenPadding,
                        vertical = 16.dp,
                    ),
                verticalArrangement = Arrangement.spacedBy(DesignTokens.SectionGap),
            ) {
                when (selectedTab) {
                    LyricsTab.DISPLAY -> SettingsSection(title = "Display") {
                    SwitchRow(
                        title = "Auto-scroll lyrics",
                        icon = Icons.Filled.Lyrics,
                        subtitle = "Follow the song — the active line stays in view.",
                        checked = lyricsAutoScroll,
                        onCheckedChange = { viewModel.setLyricsAutoScroll(it) },
                    )
                    HubDivider()
                    SwitchRow(
                        title = "Tap a line to seek",
                        icon = Icons.Filled.TouchApp,
                        subtitle = "Tap any synced line to jump to that part of the song.",
                        checked = lyricsTapToSeek,
                        onCheckedChange = { viewModel.setLyricsTapToSeek(it) },
                    )
                    HubDivider()
                    HubSubheader("Lyrics text size")
                    Spacer(modifier = Modifier.height(8.dp))
                    AudioQualityRow(
                        title = "Small",
                        subtitle = "18 sp",
                        selected = lyricsTextSize == 18,
                        onClick = { viewModel.setLyricsTextSize(18) },
                    )
                    AudioQualityRow(
                        title = "Default",
                        subtitle = "24 sp",
                        selected = lyricsTextSize == 24,
                        onClick = { viewModel.setLyricsTextSize(24) },
                    )
                    AudioQualityRow(
                        title = "Large",
                        subtitle = "30 sp",
                        selected = lyricsTextSize == 30,
                        onClick = { viewModel.setLyricsTextSize(30) },
                    )
                    HubDivider()
                    }
                    LyricsTab.TRANSLATION -> SettingsSection(title = "Translation") {
                    SwitchRow(
                        title = "Translate lyrics",
                        icon = Icons.Filled.Translate,
                        subtitle = "Show Hindi/English translations under the original. " +
                            "Lyrics text is sent to a translation service.",
                        checked = lyricsTranslation,
                        onCheckedChange = { enabled ->
                            if (enabled && !translationDisclosureShown) {
                                showTranslationDisclosure = true
                            } else {
                                viewModel.setLyricsTranslation(enabled)
                            }
                        },
                    )
                    if (lyricsTranslation) {
                        HubDivider()
                        HubSubheader("Translation tone")
                        Text(
                            "One tone for every translation — Neutral as written, " +
                                "Formal, or Casual.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        TranslationTone.entries.forEach { tone ->
                            AudioQualityRow(
                                title = tone.key.replaceFirstChar { it.uppercase() },
                                subtitle = when (tone) {
                                    TranslationTone.NEUTRAL -> "As translated, unchanged"
                                    TranslationTone.FORMAL -> "Full forms — do not, cannot, I am"
                                    TranslationTone.CASUAL -> "Contracted — don't, can't, I'm"
                                },
                                selected = translationTone == tone.key,
                                onClick = { viewModel.setTranslationTone(tone) },
                            )
                        }
                    }
                    }
                    LyricsTab.PROVIDERS -> SettingsSection(title = "Providers") {
                    // Lyrics providers (Echo §9.9 #228–237): the fetch chain.
                    // Each toggle really enables/disables that provider; the
                    // ↑ ↓ buttons reorder the chain and the fetch honours
                    // the new order on the next song.
                    Text(
                        "Lyrics providers",
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(
                        "Tried in order — the first provider with lyrics wins. " +
                            "Turn one off to skip it entirely.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    lyricsProviderOrder.forEachIndexed { index, providerId ->
                        val info = LyricsProviders.info(providerId) ?: return@forEachIndexed
                        val enabled = lyricsProvidersEnabled[providerId] ?: info.defaultEnabled
                        ProviderOrderRow(
                            title = info.displayName,
                            subtitle = info.note,
                            checked = enabled,
                            onCheckedChange = { viewModel.setLyricsProviderEnabled(providerId, it) },
                            canMoveUp = index > 0,
                            canMoveDown = index < lyricsProviderOrder.lastIndex,
                            onMoveUp = { viewModel.moveLyricsProvider(providerId, -1) },
                            onMoveDown = { viewModel.moveLyricsProvider(providerId, 1) },
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    SwitchRow(
                        title = "Fetch faster lyrics",
                        subtitle = "Ask all providers at once and take whichever " +
                            "answers first, ignoring the order above.",
                        checked = lyricsFetchFaster,
                        onCheckedChange = { viewModel.setLyricsFetchFaster(it) },
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        "BetterLyrics API key (optional)",
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(
                        "Only needed when BetterLyrics has no cached copy of a " +
                            "song — cached lyrics need no key. Stored on this phone only.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    // Local state, committed on focus loss (proxy pattern) —
                    // no DataStore write per keystroke.
                    var apiKey by remember(betterLyricsApiKey) {
                        mutableStateOf(betterLyricsApiKey)
                    }
                    OutlinedTextField(
                        value = apiKey,
                        onValueChange = { apiKey = it },
                        label = { Text("BetterLyrics API key") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .onFocusChanged {
                                if (!it.hasFocus) viewModel.setBetterLyricsApiKey(apiKey.trim())
                            },
                    )
                    }
                    LyricsTab.ROMANIZATION -> SettingsSection(title = "Romanization") {
                    // Romanization (Echo §9.9 #100 + #238–251).
                    Text(
                        "Romanization",
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(
                        "Show non-Latin lyrics in Latin letters. Done on this " +
                            "phone, nothing is sent anywhere.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    SwitchRow(
                        title = "Romanize lyrics",
                        subtitle = "Master switch — romanization only shows when this is on.",
                        checked = romanizationSettings.masterEnabled,
                        onCheckedChange = { viewModel.setRomanizeMaster(it) },
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    listOf(
                        "japanese" to "Japanese",
                        "korean" to "Korean",
                        "chinese" to "Chinese",
                        "hindi" to "Hindi",
                        "punjabi" to "Punjabi",
                        "russian" to "Russian",
                        "ukrainian" to "Ukrainian",
                        "serbian" to "Serbian",
                        "bulgarian" to "Bulgarian",
                        "belarusian" to "Belarusian",
                        "kyrgyz" to "Kyrgyz",
                        "macedonian" to "Macedonian",
                    ).forEach { (key, label) ->
                        val enabled = when (key) {
                            "japanese" -> romanizationSettings.japanese
                            "korean" -> romanizationSettings.korean
                            "chinese" -> romanizationSettings.chinese
                            "hindi" -> romanizationSettings.hindi
                            "punjabi" -> romanizationSettings.punjabi
                            "russian" -> romanizationSettings.russian
                            "ukrainian" -> romanizationSettings.ukrainian
                            "serbian" -> romanizationSettings.serbian
                            "bulgarian" -> romanizationSettings.bulgarian
                            "belarusian" -> romanizationSettings.belarusian
                            "kyrgyz" -> romanizationSettings.kyrgyz
                            else -> romanizationSettings.macedonian
                        }
                        SwitchRow(
                            title = "Romanize: $label",
                            subtitle = "Romanize $label lyrics when the master switch is on.",
                            checked = enabled,
                            onCheckedChange = { viewModel.setRomanizeLanguage(key, it) },
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                    SwitchRow(
                        title = "Romanize as main",
                        subtitle = "Show the romanized lyrics as the main text, " +
                            "with the original script underneath.",
                        checked = romanizationSettings.asMain,
                        onCheckedChange = { viewModel.setRomanizeAsMain(it) },
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    SwitchRow(
                        title = "Romanize Cyrillic by line",
                        subtitle = "Transliterate each Cyrillic line on its own " +
                            "instead of the whole block at once.",
                        checked = romanizationSettings.cyrillicByLine,
                        onCheckedChange = { viewModel.setRomanizeCyrillicByLine(it) },
                    )
                    }
                }
            }
        }
        }
    }

    if (showTranslationDisclosure) {
        AlertDialog(
            onDismissRequest = { showTranslationDisclosure = false },
            title = { Text("Translation sends lyrics away", style = MaterialTheme.typography.titleMedium) },
            text = {
                Text("Lyrics text is sent to a translation service.")
            },
            confirmButton = {
                TextButton(onClick = {
                    showTranslationDisclosure = false
                    viewModel.setTranslationDisclosureShown(true)
                    viewModel.setLyricsTranslation(true)
                }) { Text("Turn on") }
            },
            dismissButton = {
                TextButton(onClick = { showTranslationDisclosure = false }) {
                    Text("Not now")
                }
            },
        )
    }
}
