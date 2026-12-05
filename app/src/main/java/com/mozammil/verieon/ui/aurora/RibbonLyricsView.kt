package com.mozammil.verieon.ui.aurora

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.mozammil.verieon.model.LrcParser
import com.mozammil.verieon.model.LyricLine
import com.mozammil.verieon.model.LyricsAnimationStyle
import com.mozammil.verieon.ui.player.DisplayLyricLine
import com.mozammil.verieon.ui.player.LyricsStatus
import com.mozammil.verieon.ui.player.LyricsViewModel
import com.mozammil.verieon.ui.theme.DesignTokens

/**
 * Ribbon lyrics (redesign Stage 2, Aurora).
 *
 * Synced lyrics are not a list — each line is a ribbon of text that
 * drifts upward and brightens as it is sung. The active line glows
 * gold at full size while past lines fade into the aurora; tapping a
 * ribbon seeks to that line.
 *
 * Same data source as the lyrics sheet ([LyricsViewModel] + the
 * existing [LrcParser.activeLineIndex]) — only the rendering is new.
 * Word-by-word highlight on the active ribbon: real per-word
 * timings when the file carries them, otherwise the line's words
 * spread by word length across its time window
 * ([LrcParser.wordsForLine]) — estimated timing, never presented
 * as measured.
 */
@Composable
fun RibbonLyricsView(
    viewModel: LyricsViewModel = hiltViewModel(),
    positionMs: Long,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsState()
    val textSizeSp by viewModel.textSizeSp.collectAsState()
    val autoScroll by viewModel.autoScroll.collectAsState()
    val tapToSeek by viewModel.tapToSeek.collectAsState()
    val display by viewModel.display.collectAsState()

    // v1.3 constellation: the star map replaces the ribbon list
    // when the lyrics animation style is Constellation — same
    // view model, same data, only the rendering changes.
    if (display.animation == LyricsAnimationStyle.CONSTELLATION) {
        ConstellationLyricsView(
            viewModel = viewModel,
            positionMs = positionMs,
            modifier = modifier,
        )
        return
    }
    // v1.3 needle: the word stack replaces the ribbon list the
    // same way — same view model, same data, only the rendering.
    if (display.animation == LyricsAnimationStyle.NEEDLE) {
        NeedleLyricsView(
            viewModel = viewModel,
            positionMs = positionMs,
            modifier = modifier,
        )
        return
    }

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
    // Auto-scroll keeps the active line in view with one line of
    // look-ahead — only on active-index change, so a manual scroll
    // is not yanked back on every position tick.
    LaunchedEffect(activeIndex) {
        val target = ribbonAutoScrollIndex(activeIndex)
        if (autoScroll && target >= 0) {
            listState.animateScrollToItem(target)
        }
    }

    Column(
        modifier = modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = "Lyrics",
            style = MaterialTheme.typography.titleLarge,
            color = Color.White,
            modifier = Modifier.padding(vertical = 8.dp),
        )
        when (val status = state.status) {
            LyricsStatus.Loading -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center,
                ) { CircularProgressIndicator(color = AuroraTokens.Gold) }
            }
            LyricsStatus.Empty -> {
                RibbonEmptyState(
                    message = "No lyrics found for this song",
                    detail = "Lyrics come from LRCLib — not every song has them yet.",
                    onRetry = { viewModel.refresh() },
                )
            }
            is LyricsStatus.Error -> {
                RibbonEmptyState(
                    message = status.message,
                    detail = null,
                    onRetry = { viewModel.refresh() },
                )
            }
            LyricsStatus.Ready -> {
                if (!state.isSynced) {
                    // Plain (unsynced) lyrics: the same ribbons, no
                    // active line — the user scrolls and reads.
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .padding(horizontal = DesignTokens.ScreenPadding),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        itemsIndexed(state.lines, key = { index, line ->
                            "${line.startMs}-$index"
                        }) { index, line ->
                            RibbonLine(
                                line = line,
                                index = index,
                                activeIndex = -1,
                                positionMs = positionMs,
                                nextStartMs = state.lines.getOrNull(index + 1)?.startMs,
                                textSizeSp = textSizeSp,
                                tapToSeek = false,
                                onSeek = {},
                            )
                        }
                        item { Spacer(modifier = Modifier.height(16.dp)) }
                    }
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .padding(horizontal = DesignTokens.ScreenPadding),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        itemsIndexed(state.lines, key = { index, line ->
                            "${line.startMs}-$index"
                        }) { index, line ->
                            RibbonLine(
                                line = line,
                                index = index,
                                activeIndex = activeIndex,
                                positionMs = positionMs,
                                nextStartMs = state.lines.getOrNull(index + 1)?.startMs,
                                textSizeSp = textSizeSp,
                                tapToSeek = tapToSeek,
                                onSeek = { viewModel.seekTo(line.startMs) },
                            )
                        }
                        item { Spacer(modifier = Modifier.height(16.dp)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun RibbonEmptyState(
    message: String,
    detail: String?,
    onRetry: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = DesignTokens.ScreenPadding, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyLarge,
            color = Color.White,
            textAlign = TextAlign.Center,
        )
        if (detail != null) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = detail,
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.7f),
                textAlign = TextAlign.Center,
            )
        }
        Spacer(modifier = Modifier.height(12.dp))
        OutlinedButton(onClick = onRetry) { Text("Retry") }
    }
}

/** One lyric ribbon: fades, scales and glows by distance from the sung line. */
@Composable
private fun RibbonLine(
    line: DisplayLyricLine,
    index: Int,
    activeIndex: Int,
    positionMs: Long,
    nextStartMs: Long?,
    textSizeSp: Int,
    tapToSeek: Boolean,
    onSeek: () -> Unit,
) {
    val isActive = isRibbonActive(index, activeIndex)
    val targetAlpha = ribbonAlpha(index, activeIndex)
    val alpha by animateFloatAsState(
        targetValue = targetAlpha,
        animationSpec = tween(
            durationMillis = DesignTokens.UiAnimationMs,
            easing = DesignTokens.StandardEasing,
        ),
        label = "ribbonAlpha",
    )
    val scale by animateFloatAsState(
        targetValue = ribbonScale(index, activeIndex),
        animationSpec = tween(
            durationMillis = DesignTokens.UiAnimationMs,
            easing = DesignTokens.StandardEasing,
        ),
        label = "ribbonScale",
    )
    // Within-line brightness ramp: the ribbon's glow brightens as
    // the line is sung, instead of flipping on all at once.
    val progress = ribbonLineProgress(line.startMs, nextStartMs, positionMs)
    val glowAlpha = if (isActive) 0.45f + 0.45f * progress else 0f
    val fontSize = (textSizeSp * if (isActive) 1f else 0.94f).sp
    // Word-by-word on the active ribbon: real timings when the file
    // carries them, otherwise the words spread by word length
    // across the line's time window (estimated). Sung words go gold, the word
    // being sung goes gold + bold, upcoming words stay dim white.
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
    val ribbonText = if (displayWords.isNotEmpty()) {
        buildAnnotatedString {
            displayWords.forEachIndexed { index, word ->
                when {
                    index == activeWord -> withStyle(
                        SpanStyle(
                            color = AuroraTokens.GoldText,
                            fontWeight = FontWeight.Bold,
                        ),
                    ) { append(word.text) }
                    index < activeWord -> withStyle(
                        SpanStyle(color = AuroraTokens.GoldText),
                    ) { append(word.text) }
                    else -> withStyle(
                        SpanStyle(color = Color.White.copy(alpha = 0.55f)),
                    ) { append(word.text) }
                }
                if (index < displayWords.lastIndex) append(" ")
            }
        }
    } else {
        null
    }
    Text(
        text = ribbonText ?: buildAnnotatedString { append(line.text) },
        fontSize = fontSize,
        fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
        color = if (isActive) AuroraTokens.GoldText else Color.White,
        textAlign = TextAlign.Center,
        style = MaterialTheme.typography.bodyLarge.copy(
            shadow = if (isActive) {
                Shadow(
                    color = AuroraTokens.Gold.copy(alpha = glowAlpha),
                    blurRadius = 16f,
                )
            } else {
                null
            },
        ),
        modifier = Modifier
            .fillMaxWidth()
            .alpha(alpha)
            .scale(scale)
            .then(if (tapToSeek) Modifier.clickable(onClick = onSeek) else Modifier)
            .padding(vertical = 10.dp),
    )
    line.translated?.let { translated ->
        Text(
            text = translated,
            fontSize = (textSizeSp - 4).coerceAtLeast(14).sp,
            color = Color.White.copy(alpha = 0.6f),
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .alpha(alpha)
                .padding(bottom = 4.dp),
        )
    }
}
