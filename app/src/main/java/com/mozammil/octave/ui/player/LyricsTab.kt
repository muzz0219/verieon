package com.mozammil.octave.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.mozammil.octave.domain.lyrics.TranslationTone
import com.mozammil.octave.model.LrcParser
import com.mozammil.octave.model.LyricLine

/**
 * Lyrics tab (Slice 2.4, ARCHITECTURE.md §7.4): synced lines
 * highlight + auto-scroll with `positionMs`, tap a line to seek,
 * plain lyrics scrollable, honest empty state. Translation lines
 * sit under the original; romanized lines sit under the original
 * too, labelled "approximate".
 *
 * Word-by-word highlight only happens where the lyric file carries
 * word timings — otherwise the line highlights as a whole, and the
 * UI says word sync is not available. Never a fake bouncing ball.
 */
@Composable
fun LyricsSheetContent(
    viewModel: LyricsViewModel = hiltViewModel(),
    positionMs: Long,
    onOpenKaraoke: () -> Unit,
) {
    val state by viewModel.state.collectAsState()
    val romanizeGlobal by viewModel.romanizeGlobal.collectAsState()
    val romanizeOverride by viewModel.romanizeShown.collectAsState()
    val textSizeSp by viewModel.textSizeSp.collectAsState()
    val autoScroll by viewModel.autoScroll.collectAsState()
    val tapToSeek by viewModel.tapToSeek.collectAsState()
    val toneKey by viewModel.translationTone.collectAsState()
    val pendingDisclosure by viewModel.pendingDisclosureTarget.collectAsState()

    val romanizeOn = romanizeOverride ?: romanizeGlobal
    val activeIndex = if (state.isSynced) {
        LrcParser.activeLineIndex(
            state.lines.map {
                LyricLine(it.startMs, it.text, it.words)
            },
            positionMs,
        )
    } else {
        -1
    }
    val listState = rememberLazyListState()
    // Auto-scroll keeps the active line in view (two lines of
    // look-ahead). Only on active-index change, so a manual scroll
    // is not yanked back on every position tick.
    LaunchedEffect(activeIndex) {
        if (autoScroll && activeIndex >= 0) {
            listState.animateScrollToItem(maxOf(0, activeIndex - 1))
        }
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = "Lyrics",
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
        )

        // Controls: romanize toggle (per-track), translation, karaoke.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (state.romanizedAvailable) {
                FilterChip(
                    selected = romanizeOn,
                    onClick = { viewModel.toggleRomanize() },
                    label = { Text(if (romanizeOn) "Romanized" else "Original script") },
                )
            }
            if (state.isSynced) {
                FilterChip(
                    selected = false,
                    onClick = onOpenKaraoke,
                    label = { Text("Karaoke") },
                )
            }
        }
        if (romanizeOn && state.romanizedAvailable) {
            Text(
                text = "Romanized (approximate) — best-effort Roman Hindi, not a perfect transliteration.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
            )
        }

        // Translation row.
        if (state.status == LyricsStatus.Ready) {
            TranslationRow(
                enabled = state.translationEnabled,
                target = state.translationTarget,
                loading = state.translationLoading,
                toneKey = toneKey,
                onPickTarget = { viewModel.requestTranslation(it) },
                onTurnOff = { viewModel.turnTranslationOff() },
                onTone = { viewModel.setTranslationTone(it) },
            )
            state.translationError?.let { error ->
                Text(
                    text = error,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                )
            }
        }

        when (val status = state.status) {
            LyricsStatus.Loading -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp),
                    contentAlignment = Alignment.Center,
                ) { CircularProgressIndicator() }
            }
            LyricsStatus.Empty -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = "No lyrics found for this song",
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Lyrics come from LRCLib — not every song has them yet.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedButton(onClick = { viewModel.refresh() }) {
                        Text("Retry")
                    }
                }
            }
            is LyricsStatus.Error -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = status.message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedButton(onClick = { viewModel.refresh() }) {
                        Text("Retry")
                    }
                }
            }
            LyricsStatus.Ready -> {
                if (state.isSynced && !state.hasWordTimings) {
                    Text(
                        text = "Word-by-word sync is not available for this song — lines highlight instead.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                    )
                }
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 460.dp)
                        .padding(horizontal = 20.dp),
                ) {
                    itemsIndexed(state.lines, key = { index, line ->
                        "${line.startMs}-$index"
                    }) { index, line ->
                        val isActive = state.isSynced && index == activeIndex
                        LyricLineRow(
                            line = line,
                            isActive = isActive,
                            positionMs = positionMs,
                            textSizeSp = textSizeSp,
                            tapToSeek = tapToSeek && state.isSynced,
                            onSeek = { viewModel.seekTo(line.startMs) },
                        )
                    }
                    item { Spacer(modifier = Modifier.height(16.dp)) }
                }
            }
        }
    }

    pendingDisclosure?.let {
        AlertDialog(
            onDismissRequest = { viewModel.dismissDisclosure() },
            title = { Text("Translation sends lyrics away") },
            text = {
                Text(
                    "Lyrics text is sent to a translation service. " +
                        "Turn it on only if you are fine with that.",
                )
            },
            confirmButton = {
                TextButton(onClick = { viewModel.confirmDisclosure() }) {
                    Text("Turn on")
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.dismissDisclosure() }) {
                    Text("Not now")
                }
            },
        )
    }
}

@Composable
private fun TranslationRow(
    enabled: Boolean,
    target: String?,
    loading: Boolean,
    toneKey: String,
    onPickTarget: (String) -> Unit,
    onTurnOff: () -> Unit,
    onTone: (TranslationTone) -> Unit,
) {
    Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = target == "hi",
                onClick = {
                    if (target == "hi") onTurnOff() else onPickTarget("hi")
                },
                label = { Text("Translate to Hindi") },
            )
            FilterChip(
                selected = target == "en",
                onClick = {
                    if (target == "en") onTurnOff() else onPickTarget("en")
                },
                label = { Text("Translate to English") },
            )
        }
        if (loading) {
            Text(
                text = "Translating…",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (enabled) {
            Spacer(modifier = Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Tone:",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.CenterVertically),
                )
                TranslationTone.entries.forEach { tone ->
                    FilterChip(
                        selected = tone.key == toneKey,
                        onClick = { onTone(tone) },
                        label = { Text(tone.key.replaceFirstChar { it.uppercase() }) },
                    )
                }
            }
            Text(
                text = "Translation is on — lyric text is sent to a translation service.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun LyricLineRow(
    line: DisplayLyricLine,
    isActive: Boolean,
    positionMs: Long,
    textSizeSp: Int,
    tapToSeek: Boolean,
    onSeek: () -> Unit,
) {
    val activeWord = if (isActive && line.words.isNotEmpty()) {
        LrcParser.activeWordIndex(
            LyricLine(line.startMs, line.text, line.words),
            positionMs,
        )
    } else {
        -1
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .then(
                if (tapToSeek) {
                    Modifier.clickable(onClick = onSeek)
                } else {
                    Modifier
                },
            )
            .then(
                if (isActive) {
                    Modifier.background(MaterialTheme.colorScheme.surfaceVariant)
                } else {
                    Modifier
                },
            )
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        if (line.words.isNotEmpty() && isActive) {
            Text(
                text = buildAnnotatedString {
                    line.words.forEachIndexed { index, word ->
                        if (index == activeWord) {
                            withStyle(
                                SpanStyle(
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold,
                                ),
                            ) { append(word.text) }
                        } else {
                            append(word.text)
                        }
                        if (index < line.words.lastIndex) append(" ")
                    }
                },
                fontSize = textSizeSp.sp,
                fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                color = if (isActive) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
        } else {
            Text(
                text = line.text,
                fontSize = textSizeSp.sp,
                fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                color = if (isActive) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
        }
        line.romanized?.let { romanized ->
            Text(
                text = romanized,
                fontSize = (textSizeSp - 4).coerceAtLeast(14).sp,
                fontStyle = FontStyle.Italic,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        line.translated?.let { translated ->
            Text(
                text = translated,
                fontSize = (textSizeSp - 4).coerceAtLeast(14).sp,
                color = MaterialTheme.colorScheme.secondary,
            )
        }
    }
}
