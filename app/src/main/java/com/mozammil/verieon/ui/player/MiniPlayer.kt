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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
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
 * Polish build (30 Nov 2026 — Echo-exact slim rebuild, measured
 * from the user's Echo reference screenshots): Echo's pill is
 * ~46 dp tall with ~35 dp art, ~11 sp title and no progress line;
 * ours was 58 dp with 44 dp art, 16 sp title and a gold progress
 * bar on its bottom edge, and read bulky. This build slims it to
 * 48 dp (36 dp art + 6 dp padding), 14 sp semibold title, 12 sp
 * artist, 20 dp controls, and drops the progress line entirely —
 * progress lives in the full player. The per-song artwork-colour
 * border tint and the per-skin art shapes are unchanged; playback
 * is untouched — this composable only reads player state.
 *
 * Library rebuild (30 Nov 2026): the bar is a SEPARATE floating
 * frosted pill above the pill nav again (Echo-like) — MainActivity
 * hosts [MiniPlayerContent] in its own floating Surface, and this
 * standalone [MiniPlayer] wrapper is kept for any other host. The
 * notification-permission ask lives here (in the content) so the
 * pill asks exactly like the floating one did.
 */
@Composable
fun MiniPlayer(
    viewModel: MainViewModel,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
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
        color = if (isAurora) {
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

    // Polish build (30 Nov 2026): the progress line is GONE —
    // Echo's mini-player carries no progress bar (progress lives
    // in the full player), and the gold line on the pill's bottom
    // edge was part of the bulky read. The pill border tint still
    // follows the playing song's artwork colour — that lives in
    // the [MiniPlayer] wrapper above. The art shape still varies
    // per skin (square Clean Light, rounded Frost, circle
    // elsewhere).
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
                    // Polish build (30 Nov 2026): art shrinks
                    // 44 → 36 dp — Echo's art is ~35 dp in a
                    // ~46 dp pill, and the 44 dp circle was a
                    // third of the bulk. Hi-res artwork stays:
                    // the 36 dp circle is ~108 px at 3x density.
                    model = ArtworkUrls.highResArtworkUrl(
                        current.thumbnailUrl,
                        current.videoId,
                    ),
                    contentDescription = null,
                    modifier = Modifier
                        .size(36.dp)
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
                        // Polish build (30 Nov 2026): bodyLarge
                        // (16 sp) → titleSmall semibold (14 sp) —
                        // Echo's title is ~11 sp; 14 sp is the
                        // legibility floor that still reads slim.
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.SemiBold,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = current.artist,
                        // Polish build (30 Nov 2026): bodyMedium
                        // (14 sp) → bodySmall (12 sp), same step
                        // down as the title.
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton(
                    onClick = { viewModel.togglePlayPause() },
                    modifier = Modifier.size(40.dp),
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = if (isPlaying) "Pause" else "Play",
                        // Polish build (30 Nov 2026): control
                        // icons 24 → 20 dp — Echo's glyphs are
                        // smaller than ours were; the 40 dp
                        // touch target stays comfortably tappable.
                        modifier = Modifier.size(20.dp),
                    )
                }
                IconButton(
                    onClick = { viewModel.next() },
                    modifier = Modifier.size(40.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.SkipNext,
                        contentDescription = "Next",
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
    }
}
