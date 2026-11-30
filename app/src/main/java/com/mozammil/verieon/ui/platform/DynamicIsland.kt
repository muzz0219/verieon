package com.mozammil.verieon.ui.platform

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.mozammil.verieon.data.innertube.ArtworkUrls
import com.mozammil.verieon.model.Track
import com.mozammil.verieon.ui.skin.LocalSkin

/**
 * Dynamic Island-style now-playing pill (fix/features-platform,
 * 1 Dec 2026 — Echo §1.6 "Dynamic Island-style support" parity,
 * own code).
 *
 * A floating pill at the top of the screen showing the ACTUAL
 * playing song (artwork dot, title, artist) with real play/pause
 * + next controls wired to the same PlayerManager the mini-player
 * uses. Tapping the pill opens the full player.
 *
 * It REPLACES the bottom mini-player while enabled (MainActivity
 * gates the mini-player off) — the same player, only the chrome
 * moves. Colours follow the active skin (surface + accent), so it
 * reads natively in all 10 skins.
 */
@Composable
fun DynamicIslandPill(
    track: Track,
    isPlaying: Boolean,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    onOpenPlayer: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val skin = LocalSkin.current
    Row(
        modifier = modifier
            .background(
                color = Color(skin.surfaceArgb),
                shape = RoundedCornerShape(24.dp),
            )
            .clip(RoundedCornerShape(24.dp))
            .clickable(onClick = onOpenPlayer)
            .padding(start = 6.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AsyncImage(
            model = ArtworkUrls.highResArtworkUrl(track.thumbnailUrl, track.videoId)
                ?: track.thumbnailUrl,
            contentDescription = "Album artwork for ${track.title}",
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape),
        )
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = track.title,
            style = MaterialTheme.typography.bodyMedium,
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        Text(
            text = " · ${track.artist}",
            style = MaterialTheme.typography.bodyMedium,
            color = Color.White.copy(alpha = 0.65f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        IconButton(
            onClick = onTogglePlayPause,
            modifier = Modifier.size(36.dp),
        ) {
            Icon(
                imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                contentDescription = if (isPlaying) "Pause" else "Play",
                tint = Color(skin.accentArgb),
            )
        }
        IconButton(
            onClick = onNext,
            modifier = Modifier.size(36.dp),
        ) {
            Icon(
                imageVector = Icons.Filled.SkipNext,
                contentDescription = "Next",
                tint = Color.White.copy(alpha = 0.85f),
            )
        }
    }
}
