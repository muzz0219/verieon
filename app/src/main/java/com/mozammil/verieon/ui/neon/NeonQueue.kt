package com.mozammil.verieon.ui.neon

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mozammil.verieon.data.innertube.ArtworkUrls
import com.mozammil.verieon.model.Track
import com.mozammil.verieon.ui.common.Artwork
import com.mozammil.verieon.ui.common.formatSongMeta
import com.mozammil.verieon.ui.theme.DesignTokens

/**
 * Neon Grid Up Next row (redesign Stage 4 — NEON GRID).
 *
 * 64 dp tall with 12 dp vertical padding, 56 dp sharp-cornered
 * art, title / artist / meta each on their own line, and the
 * current track marked with a cyan left-edge bar + a magenta
 * "NOW PLAYING" label — never just a tint. A small waveform
 * strip pulses under the current track while it plays.
 */
@Composable
fun NeonQueueRow(
    track: Track,
    isCurrent: Boolean,
    isAi: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingContent: @Composable (() -> Unit)? = null,
    trailingContent: @Composable (() -> Unit)? = null,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = DesignTokens.QueueRowMinHeight)
            .clip(NeonTokens.CardCut)
            .background(
                if (isCurrent) {
                    NeonTokens.Cyan.copy(alpha = 0.12f)
                } else {
                    NeonTokens.Surface
                },
                NeonTokens.CardCut,
            )
            .border(
                1.dp,
                if (isCurrent) {
                    NeonTokens.Cyan
                } else {
                    NeonTokens.LineCyan
                },
                NeonTokens.CardCut,
            )
            .clickable(onClick = onClick),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        start = 12.dp,
                        end = 12.dp,
                        top = DesignTokens.RowVerticalPadding,
                        bottom = if (isCurrent) 4.dp else DesignTokens.RowVerticalPadding,
                    ),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (leadingContent != null) {
                    leadingContent()
                    Spacer(modifier = Modifier.width(4.dp))
                }
                Artwork(
                    url = track.thumbnailUrl,
                    videoId = track.videoId,
                    sizePx = ArtworkUrls.ROW_SIZE,
                    cornerRadiusDp = 0.dp,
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
                            track.artist,
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.75f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    val meta = formatSongMeta(track)
                    if (meta.isNotBlank()) {
                        Text(
                            meta,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = FontFamily.Monospace,
                            ),
                            color = Color.White.copy(alpha = 0.6f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (isAi && !isCurrent) {
                        Text(
                            text = "✦ AI pick",
                            style = MaterialTheme.typography.bodySmall,
                            color = NeonTokens.MagentaText,
                            maxLines = 1,
                        )
                    }
                    if (isCurrent) {
                        Text(
                            text = "Now playing",
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                            ),
                            color = NeonTokens.MagentaText,
                            maxLines = 1,
                        )
                    }
                }
                if (trailingContent != null) {
                    Spacer(modifier = Modifier.width(8.dp))
                    trailingContent()
                }
            }
            if (isCurrent) {
                NeonWaveformStrip(
                    seed = track.videoId,
                    isPlaying = true,
                    barCount = 32,
                    barColor = NeonTokens.Magenta,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 80.dp, end = 12.dp, bottom = 8.dp),
                )
            }
        }
    }
}
