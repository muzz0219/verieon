package com.mozammil.verieon.ui.orbit

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.mozammil.verieon.model.Track
import com.mozammil.verieon.ui.common.SongRow
import com.mozammil.verieon.ui.theme.DesignTokens

/**
 * Orbit Up Next row (redesign Stage 3, Direction 1 — ORBIT).
 *
 * 64 dp tall with 12 dp vertical padding, 56 dp circular art,
 * title / artist / meta each on their own line (the shared
 * [SongRow]), and the current track marked with a gold left-edge
 * bar + "Now playing" label — never just a tint. Ring-dot
 * dragging is the primary reorder (on the player); the list keeps
 * long-press drag as the accessible alternative (owned by
 * [com.mozammil.verieon.ui.player.QueueSheet]).
 */
@Composable
fun OrbitQueueRow(
    track: Track,
    isCurrent: Boolean,
    isPlaying: Boolean = false,
    isAi: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingContent: @Composable (() -> Unit)? = null,
    trailingContent: @Composable (() -> Unit)? = null,
) {
    SongRow(
        track = track,
        onClick = onClick,
        modifier = modifier
            .heightIn(min = DesignTokens.QueueRowMinHeight)
            .background(
                if (isCurrent) {
                    OrbitTokens.Gold.copy(alpha = 0.14f)
                } else {
                    Color.Transparent
                },
            )
            .drawBehind {
                if (isCurrent) {
                    drawRect(
                        color = OrbitTokens.Gold,
                        size = Size(4.dp.toPx(), size.height),
                    )
                }
            },
        leadingContent = leadingContent,
        trailingContent = trailingContent,
        // Queue rebuild (30 Nov 2026): 2-line titles so the full
        // title + version is readable; the now-playing row carries
        // the gold tint + "Now playing" label + playing-indicator
        // bars together, and a Brain-injected row is marked AI.
        // Echo queue style (1 Dec 2026): one-line titles and
        // "artist • duration" on the second line instead — see
        // SongRow queueStyle — with pause bars on the artwork.
        subtitleExtra = if (isCurrent) {
            "Now playing"
        } else if (isAi) {
            "✦ AI pick"
        } else {
            null
        },
        isActive = isCurrent,
        isPlaying = isPlaying,
        titleMaxLines = 1,
        queueStyle = true,
        circularArt = true,
    )
}
