package com.mozammil.verieon.ui.player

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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.mozammil.verieon.data.lyrics.LyricsProviders
import coil.compose.AsyncImage
import com.mozammil.verieon.domain.lyrics.TranslationTone
import com.mozammil.verieon.model.LrcParser
import com.mozammil.verieon.model.LyricLine
import com.mozammil.verieon.model.LyricsAnimationStyle
import com.mozammil.verieon.model.LyricsDisplaySettings
import com.mozammil.verieon.model.lyricsLineHeightSp
import com.mozammil.verieon.ui.aurora.ConstellationLyricsView
import com.mozammil.verieon.ui.aurora.NeedleLyricsView
import com.mozammil.verieon.ui.haptics.ScrollEdgeHapticsEffect

/**
 * Lyrics tab (Slice 2.4, ARCHITECTURE.md §7.4): synced lines
 * highlight + auto-scroll with `positionMs`, tap a line to seek,
 * plain lyrics scrollable, honest empty state. Translation lines
 * sit under the original.
 *
 * Word-by-word highlight: real per-word timings when the lyric
 * file carries them, otherwise the words of the active line are
 * spread by word length across the line's time window
 * ([LrcParser.wordsForLine]) — and the UI says the timing is
 * estimated in that case. Never a fake bouncing ball, never a
 * claim of measured timing that is not there.
 *
 * Display settings (Echo #86–99, applied here): position (#89),
 * line spacing (#91), glow (#92), standard blur (#94), swipe to
 * change song (#97), thumbnail play/pause (#98). Animation style
 * (#88) drives the active-line motion. #93 (Apple blur) and #99
 * (hide status bar) belong to the fullscreen karaoke view.
 */
@Composable
fun LyricsSheetContent(
    viewModel: LyricsViewModel = hiltViewModel(),
    positionMs: Long,
    onOpenKaraoke: () -> Unit,
) {
    val state by viewModel.state.collectAsState()
    val textSizeSp by viewModel.textSizeSp.collectAsState()
    val autoScroll by viewModel.autoScroll.collectAsState()
    val tapToSeek by viewModel.tapToSeek.collectAsState()
    val toneKey by viewModel.translationTone.collectAsState()
    val pendingDisclosure by viewModel.pendingDisclosureTarget.collectAsState()
    val romanizationSettings by viewModel.romanizationSettings.collectAsState()
    val perTrackRomanize by viewModel.perTrackRomanize.collectAsState()
    val display by viewModel.display.collectAsState()
    val track by viewModel.currentTrack.collectAsState()
    val isPlaying by viewModel.isPlaying.collectAsState()

    // v1.3 constellation: the lyrics sheet is the surface the user
    // actually opens, so the star map must switch here as well as
    // in the ribbon panel — same style value, same view model.
    val isConstellation = display.animation == LyricsAnimationStyle.CONSTELLATION
    // v1.3 needle: same rule — the word stack replaces the line
    // list here too, not only in the ribbon panel.
    val isNeedle = display.animation == LyricsAnimationStyle.NEEDLE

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
    // Scroll-edge haptics (Echo #105): one bump at the top/bottom
    // of the lyrics list. Gated by the haptics settings through
    // LocalVerieonHaptics (provided by NowPlayingScreen).
    ScrollEdgeHapticsEffect(listState)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            // Swipe lyrics to change song (Echo #97).
            .lyricsSwipeToChange(
                enabled = display.swipeToChange,
                onNext = { viewModel.next() },
                onPrevious = { viewModel.previous() },
            ),
    ) {
        // Standard lyrics blur (Echo #94): blurred artwork behind
        // the sheet. Off means the plain sheet background.
        if (display.blurStandard) {
            BlurredLyricsBackdrop(
                artworkUrl = track?.thumbnailUrl,
                intensity = com.mozammil.verieon.model.LiquidGlassIntensity.MEDIUM,
                scrimAlpha = 0.72f,
            )
            // Per-track romanize (Echo's per-track toggle): tap to
            // cycle follow-settings → force on → force off.
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(
                    selected = viewModel.isRomanizing(),
                    onClick = { viewModel.cyclePerTrackRomanize() },
                    label = {
                        Text(
                            when (perTrackRomanize) {
                                true -> "Romanize: on for this song"
                                false -> "Romanize: off for this song"
                                null -> "Romanize"
                            },
                        )
                    },
                )
            }
            state.translationError?.let { error ->
                Text(
                    text = error,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                )
            }
        }
        Column(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = "Lyrics",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
            )

            // Lyrics thumbnail play/pause (Echo #98): a small
            // artwork + title row with a working play/pause button.
            // Off means no thumbnail row at all.
            if (display.thumbnailPlayPause && track != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AsyncImage(
                        model = track!!.thumbnailUrl,
                        contentDescription = "Album artwork for ${track!!.title}",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(8.dp)),
                    )
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 12.dp),
                    ) {
                        Text(
                            text = track!!.title,
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                        )
                        Text(
                            text = track!!.artist,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                    IconButton(onClick = { viewModel.togglePlayPause() }) {
                        Icon(
                            imageVector = if (isPlaying) {
                                Icons.Filled.Pause
                            } else {
                                Icons.Filled.PlayArrow
                            },
                            contentDescription = if (isPlaying) "Pause" else "Play",
                        )
                    }
                }
            }

            // Controls: karaoke (synced lyrics only).
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (state.isSynced) {
                    FilterChip(
                        selected = false,
                        onClick = onOpenKaraoke,
                        label = { Text("Karaoke") },
                    )
                }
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
                if (romanizationSettings.asMain &&
                    state.lines.any { it.romanized != null }
                ) {
                    Text(
                        text = "Romanized lines use estimated word-by-word timing.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                    )
                }
                    if (isConstellation) {
                        // The star map replaces the line list here:
                        // fixed height matching the list's max, so
                        // the sheet keeps its size and the map's
                        // internal weight(1f) areas get a bounded
                        // height. The sheet's own "Lyrics" title
                        // stays above, so the map hides its copy.
                        ConstellationLyricsView(
                            viewModel = viewModel,
                            positionMs = positionMs,
                            showTitle = false,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(460.dp),
                        )
                    } else if (isNeedle) {
                        // The word stack replaces the line list
                        // here too — same fixed height, same
                        // hidden title, same view model.
                        NeedleLyricsView(
                            viewModel = viewModel,
                            positionMs = positionMs,
                            showTitle = false,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(460.dp),
                        )
                    } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 460.dp)
                            .padding(horizontal = 20.dp),
                        horizontalAlignment = lyricsHorizontalAlignment(display.position),
                    ) {
                        itemsIndexed(state.lines, key = { index, line ->
                            "${line.startMs}-$index"
                        }) { index, line ->
                            val isActive = state.isSynced && index == activeIndex
                            LyricLineRow(
                                line = line,
                                isActive = isActive,
                                positionMs = positionMs,
                                nextStartMs = state.lines.getOrNull(index + 1)?.startMs,
                                textSizeSp = textSizeSp,
                                display = display,
                                tapToSeek = tapToSeek && state.isSynced,
                                onSeek = { viewModel.seekTo(line.startMs) },
                            )
                        }
                        item { Spacer(modifier = Modifier.height(16.dp)) }
                    }
                    }
                // Provider credit (Unison's attribution included).
                state.provider?.let { providerId ->
                    Text(
                        text = "Lyrics via ${LyricsProviders.displayName(providerId)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                    )
                }
                state.attribution?.let { attribution ->
                    Text(
                        text = attribution,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                    )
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
    nextStartMs: Long?,
    textSizeSp: Int,
    display: LyricsDisplaySettings,
    tapToSeek: Boolean,
    onSeek: () -> Unit,
) {
    // Words to highlight on the active line: real per-word timings
    // when the file carries them, otherwise the line's words spread
    // by word length across its time window (estimated — the UI says so).
    val displayWords = if (isActive) {
        LrcParser.wordsForLine(
            LyricLine(line.startMs, line.text, line.words),
            nextStartMs,
        )
    } else {
        emptyList()
    }
    val activeWord = if (isActive && displayWords.isNotEmpty()) {
        LrcParser.activeWordIndex(
            LyricLine(line.startMs, line.text, displayWords),
            positionMs,
        )
    } else {
        -1
    }
    // Animation style (#88): fade / slide / scale on the active
    // line; NONE leaves today's static highlight untouched.
    val visuals = rememberLyricsLineVisuals(isActive, display.animation)
    val density = LocalDensity.current
    // Glow (#92): a coloured shadow on the active line's text.
    // GLOW animation adds the same shadow — the toggle is the
    // switch, the animation is the motion.
    val glowOn = display.glow || display.animation == LyricsAnimationStyle.GLOW
    val glowShadow = if (glowOn && isActive) {
        Shadow(
            color = MaterialTheme.colorScheme.primary,
            offset = Offset.Zero,
            blurRadius = 18f,
        )
    } else {
        null
    }
    val lineHeight = lyricsLineHeightSp(textSizeSp, display.lineSpacing).sp
    val fontSize = (textSizeSp * visuals.fontScale).sp
    val textAlign = lyricsTextAlign(display.position)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                alpha = visuals.alpha
                translationX = with(density) { visuals.offsetXDps.dp.toPx() }
            }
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
        horizontalAlignment = lyricsHorizontalAlignment(display.position),
    ) {
        if (displayWords.isNotEmpty() && isActive) {
            Text(
                text = buildAnnotatedString {
                    displayWords.forEachIndexed { index, word ->
                        when {
                            index == activeWord -> withStyle(
                                SpanStyle(
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold,
                                    shadow = glowShadow,
                                ),
                            ) { append(word.text) }
                            index < activeWord -> withStyle(
                                SpanStyle(color = MaterialTheme.colorScheme.onSurface),
                            ) { append(word.text) }
                            else -> withStyle(
                                SpanStyle(
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                ),
                            ) { append(word.text) }
                        }
                        if (index < displayWords.lastIndex) append(" ")
                    }
                },
                fontSize = fontSize,
                lineHeight = lineHeight,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = textAlign,
            )
        } else {
            Text(
                text = line.text,
                fontSize = fontSize,
                lineHeight = lineHeight,
                fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                color = if (isActive) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                textAlign = textAlign,
                style = MaterialTheme.typography.bodyLarge.copy(shadow = glowShadow),
            )
        }
        line.translated?.let { translated ->
            Text(
                text = translated,
                fontSize = (textSizeSp - 4).coerceAtLeast(14).sp,
                lineHeight = lineHeight,
                color = MaterialTheme.colorScheme.secondary,
                textAlign = textAlign,
            )
        }
        line.romanized?.let { romanized ->
            Text(
                text = romanized,
                fontSize = (textSizeSp - 4).coerceAtLeast(14).sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
