package com.mozammil.verieon.ui.common

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil.Coil
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.mozammil.verieon.data.innertube.ArtworkUrls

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
 *
 * Redesign Stage 1, fix #2: [sizePx] picks the requested size —
 * [ArtworkUrls.ROW_SIZE] (540) for 56–64 dp rows (the default) and
 * [ArtworkUrls.HERO_SIZE] (1080) for hero / large surfaces. A
 * maxres load that 404s (a video with no maxres image) falls back
 * to `hqdefault.jpg` once, via [ArtworkUrls.fallbackArtworkUrl] —
 * the fallback is kept (never dropped) per the spec.
 */
@Composable
fun Artwork(
    url: String?,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    videoId: String? = null,
    sizePx: Int = ArtworkUrls.ROW_SIZE,
    // Redesign Stage 2, Aurora: shelf art uses 16 dp corners; the
    // default 8 dp keeps every existing caller exactly as before.
    cornerRadiusDp: androidx.compose.ui.unit.Dp = 8.dp,
    /**
     * Echo queue style (1 Dec 2026): an overlay drawn on top of the
     * art — the queue rows pass the pause-bars overlay for the row
     * that is actually playing. Null (default) keeps every existing
     * caller exactly as before.
     */
    overlay: (@Composable androidx.compose.foundation.layout.BoxScope.() -> Unit)? = null,
) {
    // Pure string rewrite, never throws (ArtworkUrls contract).
    val hiresUrl = remember(url, videoId, sizePx) {
        if (sizePx >= ArtworkUrls.HERO_SIZE) {
            ArtworkUrls.heroArtworkUrl(url, videoId)
        } else {
            ArtworkUrls.rowArtworkUrl(url, videoId)
        }
    }
    // One fallback step: maxres 404 -> hqdefault. Guarded so a
    // second failure does not loop the model forever.
    var model by remember(hiresUrl) { mutableStateOf<String?>(hiresUrl) }
    var fellBack by remember(hiresUrl) { mutableStateOf(false) }
    // The clip lives on the outer box so an overlay (pause bars)
    // is clipped to the same corners as the art itself.
    Box(
        modifier = modifier.clip(RoundedCornerShape(cornerRadiusDp)),
        contentAlignment = Alignment.Center,
    ) {
        if (model.isNullOrBlank()) {
            Box(
                modifier = Modifier.fillMaxSize()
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
                model = model,
                contentDescription = contentDescription,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
                onError = {
                    if (!fellBack) {
                        fellBack = true
                        ArtworkUrls.fallbackArtworkUrl(model)?.let { model = it }
                    }
                },
            )
        }
        overlay?.invoke(this)
    }
}

/**
 * Pause bars on artwork (Echo queue reference, 1 Dec 2026): the
 * now-playing row's artwork carries two white pause bars over a
 * dark scrim, so the playing track reads at a glance. Callers pass
 * it as [Artwork]'s overlay (or wrap any square art with it) only
 * when the row is the one actually playing.
 */
@Composable
fun ArtworkPauseOverlay(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.background(Color.Black.copy(alpha = 0.45f)),
        contentAlignment = Alignment.Center,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            Box(
                modifier = Modifier
                    .size(width = 4.dp, height = 18.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(Color.White),
            )
            Box(
                modifier = Modifier
                    .size(width = 4.dp, height = 18.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(Color.White),
            )
        }
    }
}

/**
 * Prefetch one artwork URL into Coil's memory + disk cache (redesign
 * Stage 1, fix #2): the next track's hi-res art is fetched while the
 * current track plays, so the player never shows a soft frame on a
 * track change. Fire-and-forget — a failed prefetch is harmless, the
 * normal load still happens when the art is shown.
 */
fun prefetchArtwork(context: Context, url: String?) {
    if (url.isNullOrBlank()) return
    runCatching {
        val request = ImageRequest.Builder(context)
            .data(url)
            .memoryCachePolicy(CachePolicy.ENABLED)
            .diskCachePolicy(CachePolicy.ENABLED)
            .build()
        Coil.imageLoader(context).enqueue(request)
    }
}

/** Convenience: prefetch the next track's hero art from its thumb + videoId. */
fun prefetchNextTrackArtwork(context: Context, thumbnailUrl: String?, videoId: String?) {
    prefetchArtwork(context, ArtworkUrls.heroArtworkUrl(thumbnailUrl, videoId))
}
