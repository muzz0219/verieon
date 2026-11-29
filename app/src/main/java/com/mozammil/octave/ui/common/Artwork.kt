package com.mozammil.octave.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.mozammil.octave.data.innertube.ArtworkUrls

/**
 * Shared artwork image (ARCHITECTURE.md §11): Coil with crossfade, and
 * a MusicNote placeholder when the thumbnail is missing — never a
 * broken-image box.
 *
 * Hi-res (home-blur fix, 30 Nov 2026): every image loaded here goes
 * through [ArtworkUrls.highResArtworkUrl] — the raw search thumb is
 * usually only 60–120 px and goes blurry stretched into a card, while
 * the same image serves at 540 px (googleusercontent rewrite) or
 * 1280x720 (i.ytimg maxres). The source tops out at ~540 px, so this
 * is the biggest the source has — not an upscale, and no higher
 * resolution is claimed anywhere. [videoId] lets a missing thumbnail
 * fall back to the video's maxres image; without it only the thumb
 * itself is upgraded. The rewrite is idempotent, so callers that
 * already pass a hi-res URL are unaffected.
 */
@Composable
fun Artwork(
    url: String?,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    videoId: String? = null,
) {
    // Pure string rewrite, never throws (ArtworkUrls contract).
    val hiresUrl = remember(url, videoId) {
        ArtworkUrls.highResArtworkUrl(url, videoId)
    }
    if (hiresUrl.isNullOrBlank()) {
        Box(
            modifier = modifier
                .clip(RoundedCornerShape(8.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Filled.MusicNote,
                contentDescription = contentDescription,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    } else {
        AsyncImage(
            model = hiresUrl,
            contentDescription = contentDescription,
            modifier = modifier.clip(RoundedCornerShape(8.dp)),
            contentScale = ContentScale.Crop,
        )
    }
}
