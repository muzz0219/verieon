package com.mozammil.verieon.ui.waveform

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mozammil.verieon.model.Track
import com.mozammil.verieon.ui.common.formatSongMeta
import com.mozammil.verieon.ui.theme.DesignTokens

/**
 * Waveform Live Up Next row (redesign Stage 4 — WAVEFORM LIVE).
 *
 * 64 dp tall with 12 dp vertical padding; a mini waveform icon
 * in place of artwork (as in the mockup's Up Next rows), title /
 * artist / meta each on their own line, and the current track
 * marked with a green left-edge bar + a "Now playing" label —
 * never just a tint. The mini waveform pulses while its track
 * is the current one.
 */
@Composable
fun WaveformQueueRow(
    track: Track,
    isCurrent: Boolean,
    isAi: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingContent: @Composable (() -> Unit)? = null,
    trailingContent: @Composable (() -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = DesignTokens.QueueRowMinHeight)
            .clip(WaveformTokens.RowRadius)
            .background(
                if (isCurrent) {
                    WaveformTokens.Green.copy(alpha = 0.12f)
                } else {
                    WaveformTokens.Surface
                },
                WaveformTokens.RowRadius,
            )
            .border(
                1.dp,
                if (isCurrent) {
                    WaveformTokens.Green
                } else {
                    WaveformTokens.LineFaint
                },
                WaveformTokens.RowRadius,
            )
            .clickable(onClick = onClick)
            .padding(
                start = 12.dp,
                end = 12.dp,
                top = DesignTokens.RowVerticalPadding,
                bottom = DesignTokens.RowVerticalPadding,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leadingContent != null) {
            leadingContent()
            Spacer(modifier = Modifier.width(4.dp))
        }
        MiniWaveformIcon(
            seed = track.videoId,
            isPlaying = isCurrent,
            modifier = Modifier.size(56.dp),
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                track.title,
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontWeight = FontWeight.SemiBold,
                ),
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (track.artist.isNotBlank()) {
                Text(
                    track.artist.uppercase(),
                    style = MaterialTheme.typography.bodySmall.copy(
                        letterSpacing = 1.sp,
                    ),
                    color = WaveformTokens.GreenText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            val meta = formatSongMeta(track)
            if (meta.isNotBlank()) {
                Text(
                    meta,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.6f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (isAi && !isCurrent) {
                Text(
                    text = "✦ AI pick",
                    style = MaterialTheme.typography.bodySmall,
                    color = WaveformTokens.Green,
                    maxLines = 1,
                )
            }
            if (isCurrent) {
                Text(
                    text = "Now playing",
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontWeight = FontWeight.Bold,
                    ),
                    color = WaveformTokens.Green,
                    maxLines = 1,
                )
            }
        }
        if (trailingContent != null) {
            Spacer(modifier = Modifier.width(8.dp))
            trailingContent()
        }
    }
}
