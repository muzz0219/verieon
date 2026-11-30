package com.mozammil.verieon.ui.player

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import com.mozammil.verieon.data.innertube.ArtworkUrls
import com.mozammil.verieon.ui.MainViewModel
import com.mozammil.verieon.ui.aurora.AuroraTokens
import com.mozammil.verieon.ui.cleanlight.CleanLightTokens
import com.mozammil.verieon.ui.frost.FrostTokens
import com.mozammil.verieon.ui.skin.LocalSkin

/**
 * Compact now-playing bar, floating just above the pill nav in the same
 * visual system (opaque, rounded, bordered — ARCHITECTURE.md §5/§11).
 * Tap opens the player bottom sheet (ARCHITECTURE.md §2, Stage 2
 * follow-up) — it no longer navigates to a `player` route, because
 * there isn't one any more.
 *
 * Slice 2.1b polish: bigger artwork, bolder title, a thin progress
 * line along the bottom edge, and a next button — same system as the
 * pill nav below it.
 *
 * Library rebuild (30 Nov 2026): the bar is a SEPARATE floating
 * frosted pill above the pill nav again (Echo-like) — MainActivity
 * hosts [MiniPlayerContent] in its own floating Surface, and this
 * standalone [MiniPlayer] wrapper is kept for any other host. The
 * notification-permission ask lives here (in the content) so the
 * pill asks exactly like the floating one did. The progress line
 * and the pill border tint follow the playing song's artwork
 * colour (see [rememberArtworkColor]); the skin accent is the
 * fallback while the art loads.
 */
@Composable
fun MiniPlayer(
    viewModel: MainViewModel,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    // Appearance core (#37, Dec 2026): true-black mini-player pill.
    pureBlack: Boolean = false,
) {
    // Redesign Stage 2, Aurora: the mini-player is a frosted glass
    // pill — translucent fill, hairline border, gold progress — the
    // same glass as every other Aurora panel.
    val isAurora = LocalSkin.current.key == "aurora"
    val isCleanLight = LocalSkin.current.key == "clean_light"
    val isFrost = LocalSkin.current.key == "frost"
    // Per-song tint (30 Nov 2026): the pill border follows the
    // playing song's artwork colour on the default skins; Aurora /
    // Frost / Clean Light keep their glass borders.
    val miniTrack by viewModel.currentTrack.collectAsState()
    val songColor = rememberArtworkColor(
        url = miniTrack?.let {
            ArtworkUrls.highResArtworkUrl(it.thumbnailUrl, it.videoId)
        },
        default = androidx.compose.ui.graphics.Color(LocalSkin.current.accentArgb),
    )
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = if (isCleanLight) {
            RoundedCornerShape(8.dp)
        } else if (isFrost) {
            RoundedCornerShape(16.dp)
        } else {
            RoundedCornerShape(28.dp)
        },
        color = if (pureBlack) {
            Color.Black
        } else if (isAurora) {
            AuroraTokens.GlassFillStrong
        } else if (isCleanLight) {
            CleanLightTokens.Surface
        } else if (isFrost) {
            FrostTokens.Surface
        } else {
            MaterialTheme.colorScheme.surface
        },
        tonalElevation = 4.dp,
        shadowElevation = 4.dp,
        border = BorderStroke(
            1.dp,
            if (isAurora) {
                AuroraTokens.GlassBorder
            } else if (isCleanLight) {
                CleanLightTokens.Hairline
            } else if (isFrost) {
                FrostTokens.FrostBorder
            } else {
                songColor.copy(alpha = 0.35f)
            },
        ),
    ) {
        MiniPlayerContent(
            viewModel = viewModel,
            onClick = onClick,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** The mini-player row + progress line, with no card of its own. */
@Composable
fun MiniPlayerContent(
    viewModel: MainViewModel,
    onClick: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val track by viewModel.currentTrack.collectAsState()
    val isPlaying by viewModel.isPlaying.collectAsState()
    val positionMs by viewModel.positionMs.collectAsState()
    val durationMs by viewModel.durationMs.collectAsState()
    val current = track ?: return

    // Slice 2.3d — POST_NOTIFICATIONS, asked once, in context, on
    // first play (ARCHITECTURE.md §7.2: ask on first play / first
    // download, never on launch). The MiniPlayer appears the moment
    // a song starts, on every screen that can start playback, so
    // this is the one choke point — no MainActivity change needed.
    // Same RequestPermission launcher pattern DownloadsScreen uses.
    // If denied, playback still works; only the media notification
    // is hidden by the system. The asked-flag lives on the
    // activity-scoped MainViewModel so navigation cannot re-prompt.
    val context = LocalContext.current
    val notificationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { /* Result is re-read from the permission state when needed. */ }
    LaunchedEffect(isPlaying) {
        if (!isPlaying) return@LaunchedEffect
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED
        if (
            NotificationPermissionGate.shouldRequestNotificationPermission(
                sdkInt = Build.VERSION.SDK_INT,
                granted = granted,
                alreadyAsked = viewModel.notificationPermissionAsked,
            )
        ) {
            viewModel.notificationPermissionAsked = true
            // Hotfix 2.1: launching the permission request can throw
            // (activity not in a valid state) — and this LaunchedEffect
            // runs on first play, so a throw here is a crash on every
            // first song. A failed ask just means no media
            // notification; playback is untouched.
            try {
                notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } catch (_: Throwable) {
            }
        }
    }

    val progress = if (durationMs > 0) {
        (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    // Per-song tint (30 Nov 2026): the progress line follows the
    // playing song's artwork colour in every skin — the old
    // per-skin token mapping (gold / amber / orange / ice) is
    // retired. Fallback while the art loads is the skin accent.
    // The art shape still varies per skin (square Clean Light,
    // rounded Frost, circle elsewhere).
    val songColor = rememberArtworkColor(
        url = ArtworkUrls.highResArtworkUrl(
            current.thumbnailUrl,
            current.videoId,
        ),
        default = androidx.compose.ui.graphics.Color(LocalSkin.current.accentArgb),
    )
    val isCleanLight = LocalSkin.current.key == "clean_light"
    val isFrost = LocalSkin.current.key == "frost"

    // Slice 2.3e: no Surface here — the caller owns the card (the
    // standalone MiniPlayer above, or the docked pill chrome in
    // MainActivity). The whole row is the tap target for the full
    // player; the play/next IconButtons keep their own clicks.
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
    ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AsyncImage(
                    // Hotfix 2.1: hi-res artwork everywhere — the 44dp
                    // circle is ~132px at 3x density, so the raw 60px
                    // thumb looked soft. Same rewrite as Artwork.kt.
                    // Organisation pass (30 Nov 2026, audit V3): the
                    // art shrinks 52 → 44 dp and the row padding
                    // 8 → 6 dp — the mini-player drops from ~70 dp
                    // to ~58 dp so the bottom chrome feels light.
                    model = ArtworkUrls.highResArtworkUrl(
                        current.thumbnailUrl,
                        current.videoId,
                    ),
                    contentDescription = null,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(
                            if (isCleanLight) {
                                RoundedCornerShape(8.dp)
                            } else if (isFrost) {
                                RoundedCornerShape(16.dp)
                            } else {
                                CircleShape
                            },
                        ),
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 12.dp),
                ) {
                    Text(
                        text = current.title,
                        // Organisation pass (30 Nov 2026, audit V3):
                        // titleMedium → bodyLarge Semibold — one step
                        // smaller, same weight, lighter row.
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontWeight = FontWeight.SemiBold,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = current.artist,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton(onClick = { viewModel.togglePlayPause() }) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = if (isPlaying) "Pause" else "Play",
                        // Organisation pass (30 Nov 2026, audit V3):
                        // control icons 28 → 24 dp.
                        modifier = Modifier.size(24.dp),
                    )
                }
                IconButton(onClick = { viewModel.next() }) {
                    Icon(
                        imageVector = Icons.Filled.SkipNext,
                        contentDescription = "Next",
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
            LinearProgressIndicator(
                progress = progress,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp),
                color = songColor,
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
            )
    }
}
