package com.mozammil.verieon.ui.cassette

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mozammil.verieon.model.Track
import com.mozammil.verieon.ui.common.formatDuration
import com.mozammil.verieon.ui.common.formatSongMeta
import com.mozammil.verieon.ui.theme.DesignTokens

/**
 * Retro Cassette Up Next row (redesign Stage 4 — RETRO CASSETTE).
 *
 * A dashed track-list row, 68 dp tall with 12 dp vertical
 * padding: numbered index, mini tape icon, title in caps /
 * artist / meta on separate lines, mono duration on the right.
 * The current track is labelled, not just tinted — an orange
 * left-edge bar plus a "NOW PLAYING • SIDE A" line. Reorder by
 * the drag grip (owned by
 * [com.mozammil.verieon.ui.player.QueueSheet]).
 */
@Composable
fun CassetteQueueRow(
    track: Track,
    isCurrent: Boolean,
    isAi: Boolean = false,
    index: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingContent: @Composable (() -> Unit)? = null,
    trailingContent: @Composable (() -> Unit)? = null,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = CassetteTokens.QueueRowHeight)
            .clip(RoundedCornerShape(CassetteTokens.CardRadius))
            .background(
                if (isCurrent) {
                    CassetteTokens.SurfaceTop
                } else {
                    Color.Transparent
                },
                RoundedCornerShape(CassetteTokens.CardRadius),
            )
            .border(
                1.dp,
                if (isCurrent) {
                    CassetteTokens.Orange.copy(alpha = 0.6f)
                } else {
                    CassetteTokens.DashedBorder.copy(alpha = 0.5f)
                },
                RoundedCornerShape(CassetteTokens.CardRadius),
            )
            .drawBehind {
                if (isCurrent) {
                    drawRect(
                        color = CassetteTokens.Orange,
                        size = Size(4.dp.toPx(), size.height),
                    )
                }
            }
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = DesignTokens.RowVerticalPadding),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (leadingContent != null) {
                leadingContent()
                Spacer(modifier = Modifier.width(4.dp))
            }
            Text(
                text = "${index + 1}.",
                style = MaterialTheme.typography.titleMedium.copy(
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                ),
                color = CassetteTokens.OrangeText,
                modifier = Modifier.width(28.dp),
            )
            CassetteMiniTape(modifier = Modifier.size(width = 56.dp, height = 40.dp))
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    track.title.uppercase(),
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = CassetteTokens.Cream,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (track.artist.isNotBlank()) {
                    Text(
                        track.artist,
                        style = MaterialTheme.typography.bodyMedium,
                        color = CassetteTokens.Cream.copy(alpha = 0.75f),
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
                        color = CassetteTokens.Cream.copy(alpha = 0.6f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (isAi && !isCurrent) {
                    Text(
                        text = "✦ AI pick",
                        style = MaterialTheme.typography.bodySmall,
                        color = CassetteTokens.OrangeText,
                        maxLines = 1,
                    )
                }
                if (isCurrent) {
                    Text(
                        text = "Now playing • Side A",
                        style = MaterialTheme.typography.bodySmall,
                        color = CassetteTokens.OrangeText,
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
}

/** Mono duration, for the player label's corners. */
fun cassetteFormatDuration(seconds: Long?): String =
    if (seconds == null) "" else formatDuration(seconds)
