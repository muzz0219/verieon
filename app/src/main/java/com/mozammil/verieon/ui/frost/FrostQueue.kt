package com.mozammil.verieon.ui.frost

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mozammil.verieon.model.Track
import com.mozammil.verieon.ui.common.Artwork
import com.mozammil.verieon.ui.common.formatQueueSubtitle
import com.mozammil.verieon.ui.common.ArtworkPauseOverlay
import com.mozammil.verieon.ui.theme.DesignTokens

/**
 * Frost Up Next row (redesign Stage 4, Direction 10 — FROST).
 *
 * A frosted-glass row, 68 dp tall with real 12 dp gaps (the
 * gaps live in the list, rows never touch): 56 dp ice-framed
 * art, serif title, cool grey-blue artist line, mono meta
 * line. The current row is labelled with an ice-blue "Now
 * playing" line plus a small snowflake — never just tinted —
 * and its border turns ice.
 */
@Composable
fun FrostQueueRow(
    track: Track,
    isCurrent: Boolean,
    isAi: Boolean = false,
    isPlaying: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingContent: @Composable (() -> Unit)? = null,
    trailingContent: @Composable (() -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = FrostTokens.QueueRowHeight)
            .clip(RoundedCornerShape(FrostTokens.CardRadius))
            .background(
                if (isCurrent) {
                    FrostTokens.GlassTop
                } else {
                    FrostTokens.Glass
                },
                RoundedCornerShape(FrostTokens.CardRadius),
            )
            .border(
                1.dp,
                if (isCurrent) {
                    FrostTokens.IceFrame
                } else {
                    FrostTokens.FrostBorder
                },
                RoundedCornerShape(FrostTokens.CardRadius),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = DesignTokens.RowVerticalPadding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leadingContent != null) {
            leadingContent()
            Spacer(modifier = Modifier.width(4.dp))
        }
        Artwork(
            url = track.thumbnailUrl,
            videoId = track.videoId,
            cornerRadiusDp = FrostTokens.ArtRadius,
            modifier = Modifier.size(56.dp),
            overlay = if (isCurrent && isPlaying) {
                { ArtworkPauseOverlay(modifier = Modifier.fillMaxSize()) }
            } else {
                null
            },
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                track.title,
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.SemiBold,
                ),
                color = FrostTokens.Ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val queueSubtitle = formatQueueSubtitle(track)
            if (queueSubtitle.isNotBlank()) {
                Text(
                    queueSubtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = FrostTokens.Muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (isAi && !isCurrent) {
                Text(
                    text = "✦ AI pick",
                    style = MaterialTheme.typography.bodySmall,
                    color = FrostTokens.IceText,
                    maxLines = 1,
                )
            }
            if (isCurrent) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    FrostSnowflake(
                        color = FrostTokens.Ice,
                        modifier = Modifier.size(12.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "Now playing",
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = FrostTokens.IceText,
                        maxLines = 1,
                    )
                }
            }
        }
        if (trailingContent != null) {
            Spacer(modifier = Modifier.width(8.dp))
            trailingContent()
        }
    }
}
