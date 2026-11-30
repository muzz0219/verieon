package com.mozammil.verieon.ui.player

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.navigation.compose.hiltViewModel
import com.mozammil.verieon.model.LrcParser
import com.mozammil.verieon.model.LyricLine
import com.mozammil.verieon.ui.common.DialogEnterAnimation

/**
 * Karaoke mode (Slice 2.4, ARCHITECTURE.md §7.4 — user-approved
 * 29 Nov ~21:00): a full-screen sing-along view built on the
 * synced-lyrics engine. Large current line, upcoming lines dimmed,
 * word-by-word highlight, tap a line to seek. Same lyrics cache —
 * no new service.
 *
 * Word-by-word highlight uses real per-word timings where the
 * lyric file carries them, otherwise the words of the current line
 * spread evenly across the line's time window
 * ([LrcParser.wordsForLine]) — and the UI says the timing is
 * estimated in that case. Never a fake bouncing ball.
 */
@Composable
fun KaraokeDialog(
    viewModel: LyricsViewModel = hiltViewModel(),
    positionMs: Long,
    onClose: () -> Unit,
) {
    val state by viewModel.state.collectAsState()

    val lines = state.lines
    val activeIndex = if (state.isSynced) {
        LrcParser.activeLineIndex(
            lines.map { LyricLine(it.startMs, it.text, it.words) },
            positionMs,
        )
    } else {
        -1
    }
    val listState = rememberLazyListState()
    LaunchedEffect(activeIndex) {
        if (activeIndex >= 0) {
            listState.animateScrollToItem(maxOf(0, activeIndex - 1))
        }
    }

    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        // Polish build (30 Nov 2026): a bare Dialog just appears
        // — the shared entrance, fade-only here because this is a
        // full-screen takeover (scaling the whole screen would read
        // as a bug, not motion).
        DialogEnterAnimation(fullScreen = true) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp, vertical = 16.dp),
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Karaoke",
                        style = MaterialTheme.typography.titleLarge,
                    )
                    IconButton(onClick = onClose) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Close karaoke",
                        )
                    }
                }
                if (state.isSynced && !state.hasWordTimings) {
                    Text(
                        text = "Word-by-word timing is estimated from each line's timing for this song.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 4.dp),
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    verticalArrangement = Arrangement.spacedBy(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    itemsIndexed(lines, key = { index, line ->
                        "${line.startMs}-$index"
                    }) { index, line ->
                        val isActive = index == activeIndex
                        val isPast = index < activeIndex
                        val nextStartMs = lines.getOrNull(index + 1)?.startMs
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
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { viewModel.seekTo(line.startMs) }
                                .padding(vertical = 4.dp),
                        ) {
                            if (displayWords.isNotEmpty() && isActive) {
                                Text(
                                    text = buildAnnotatedString {
                                        displayWords.forEachIndexed { wordIndex, word ->
                                            when {
                                                wordIndex == activeWord -> withStyle(
                                                    SpanStyle(
                                                        color = MaterialTheme.colorScheme.primary,
                                                        fontWeight = FontWeight.Bold,
                                                    ),
                                                ) { append(word.text) }
                                                wordIndex < activeWord -> append(word.text)
                                                else -> withStyle(
                                                    SpanStyle(
                                                        color = MaterialTheme.colorScheme
                                                            .onSurfaceVariant,
                                                    ),
                                                ) { append(word.text) }
                                            }
                                            if (wordIndex < displayWords.lastIndex) append(" ")
                                        }
                                    },
                                    fontSize = 32.sp,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center,
                                )
                            } else {
                                Text(
                                    text = line.text,
                                    fontSize = if (isActive) 32.sp else 22.sp,
                                    fontWeight = if (isActive) {
                                        FontWeight.Bold
                                    } else {
                                        FontWeight.Normal
                                    },
                                    color = when {
                                        isActive -> MaterialTheme.colorScheme.onSurface
                                        isPast -> MaterialTheme.colorScheme.onSurfaceVariant.copy(
                                            alpha = 0.45f,
                                        )
                                        else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(
                                            alpha = 0.75f,
                                        )
                                    },
                                    textAlign = TextAlign.Center,
                                )
                            }
                            line.translated?.let { translated ->
                                Text(
                                    text = translated,
                                    fontSize = if (isActive) 20.sp else 16.sp,
                                    color = MaterialTheme.colorScheme.secondary,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    }
                }
                Text(
                    text = "Tap a line to jump to it",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                )
            }
        }
        }
    }
}
