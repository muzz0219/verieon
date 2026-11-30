package com.mozammil.verieon.ui.player

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CutCornerShape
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import com.mozammil.verieon.data.innertube.ArtworkUrls
import com.mozammil.verieon.ui.MainViewModel
import com.mozammil.verieon.ui.aurora.AuroraTokens
import com.mozammil.verieon.ui.cassette.CassetteTokens
import com.mozammil.verieon.ui.cleanlight.CleanLightTokens
import com.mozammil.verieon.ui.concert.ConcertTokens
import com.mozammil.verieon.ui.deck.DeckTokens
import com.mozammil.verieon.ui.frost.FrostTokens
import com.mozammil.verieon.ui.neon.NeonTokens
import com.mozammil.verieon.ui.orbit.OrbitTokens
import com.mozammil.verieon.ui.skin.LocalSkin
import com.mozammil.verieon.ui.vinyl.VinylTokens
import com.mozammil.verieon.ui.waveform.WaveformTokens
import kotlin.math.abs
import kotlin.math.sin

/**
 * Compact now-playing bar, floating just above the pill nav in the same
 * visual system (opaque, rounded, bordered — ARCHITECTURE.md §5/§11).
 * Tap opens the player bottom sheet (ARCHITECTURE.md §2, Stage 2
 * follow-up) — it no longer navigates to a `player` route, because
 * there isn't one any more.
 *
 * Per-skin redesign (1 Dec 2026): every skin gets its OWN mini-player
 * design — different shape, artwork treatment, button style and
 * progress treatment — while the pill stays slim and floating (48 dp
 * tall, 36 dp art). The style is the current skin's design by
 * default, or the pinned style from Settings → "Mini player style"
 * (see [MiniPlayerStyle]); the choice applies immediately because
 * this wrapper reads it from [MainViewModel.miniPlayerStyle].
 *
 * - Aurora: frosted glass pill, gold hairline border, circular art,
 *   thin gold progress line on the bottom edge.
 * - Orbit: circular art in a thin gold orbit ring; progress sweeps
 *   as a ring around the artwork (the unplayed ring is tinted with
 *   the song's artwork colour).
 * - Vinyl Flow: artwork as a small disc that spins while playing;
 *   warm amber progress line.
 * - Deck: card-like pill (20 dp), double-frame card border, bold
 *   label-style title; progress is an inset line tinted with the
 *   song's artwork colour.
 * - Neon Grid: angular cut-corner frame, cyan glow border, square
 *   art, thin neon progress line.
 * - Clean Light: square 8 dp corners, airy spacing, bold title
 *   type — no glow, no progress line, just clean type and spacing.
 * - Waveform Live: a tiny live waveform strip (bars light up with
 *   playback progress) between the text and the controls, green.
 * - Concert Stage: poster-style art with a red spotlight ring on
 *   the play button, dotted progress line.
 * - Retro Cassette: chunkier rounded tape-deck shape, "SIDE A"
 *   label chip, orange progress line.
 * - Frost: frosted glass, 16 dp rounded, ice-blue accents, thin
 *   ice-blue progress line.
 *
 * Progress treatments stay subtle and slim (2 dp line max, or a ring
 * around the 36 dp artwork) — the pill never gets taller or bulky.
 * Playback is untouched — this composable only reads player state.
 * The notification-permission ask lives in [MiniPlayerContent] so
 * the pill asks exactly like the floating one did.
 */

/** How this style shows playback progress (2 dp max, or a ring). */
private enum class ProgressKind { LINE, LINE_INSET, RING, WAVEFORM, DOTS, NONE }

/** The per-style chrome: shape, fill, border, accent, art, controls. */
private data class MiniPlayerChrome(
    val shape: Shape,
    val fill: Color,
    val border: BorderStroke,
    val accent: Color,
    val artShape: Shape,
    val artBorder: BorderStroke?,
    val iconTint: Color,
    val progressKind: ProgressKind,
)

@Composable
private fun chromeFor(styleKey: String, songColor: Color): MiniPlayerChrome {
    val onSurface = MaterialTheme.colorScheme.onSurface
    return when (styleKey) {
        "orbit" -> MiniPlayerChrome(
            shape = RoundedCornerShape(28.dp),
            fill = OrbitTokens.Surface,
            border = BorderStroke(1.dp, OrbitTokens.RingGold),
            accent = OrbitTokens.Gold,
            artShape = CircleShape,
            artBorder = null, // the orbit ring is drawn around the art instead
            iconTint = OrbitTokens.Gold,
            progressKind = ProgressKind.RING,
        )
        "vinyl_flow" -> MiniPlayerChrome(
            shape = RoundedCornerShape(28.dp),
            fill = VinylTokens.Surface,
            border = BorderStroke(1.dp, VinylTokens.CardBorder),
            accent = VinylTokens.Amber,
            artShape = CircleShape,
            artBorder = BorderStroke(2.dp, VinylTokens.VinylBlack),
            iconTint = VinylTokens.Amber,
            progressKind = ProgressKind.LINE,
        )
        "deck" -> MiniPlayerChrome(
            shape = RoundedCornerShape(20.dp),
            fill = DeckTokens.CardSurface,
            border = BorderStroke(1.dp, DeckTokens.CardBorder),
            accent = songColor, // deck progress follows the album art
            artShape = RoundedCornerShape(6.dp),
            artBorder = BorderStroke(1.dp, DeckTokens.CardBorder),
            iconTint = DeckTokens.Gold,
            progressKind = ProgressKind.LINE_INSET,
        )
        "neon_grid" -> MiniPlayerChrome(
            shape = CutCornerShape(16.dp),
            fill = NeonTokens.Surface,
            border = BorderStroke(1.5.dp, NeonTokens.Cyan),
            accent = NeonTokens.Cyan,
            artShape = RoundedCornerShape(2.dp),
            artBorder = BorderStroke(1.dp, NeonTokens.LineCyan),
            iconTint = NeonTokens.Cyan,
            progressKind = ProgressKind.LINE,
        )
        "clean_light" -> MiniPlayerChrome(
            shape = RoundedCornerShape(8.dp),
            fill = CleanLightTokens.Surface,
            border = BorderStroke(1.dp, CleanLightTokens.Hairline),
            accent = CleanLightTokens.Accent,
            artShape = RoundedCornerShape(8.dp),
            artBorder = null,
            iconTint = onSurface,
            progressKind = ProgressKind.NONE,
        )
        "waveform_live" -> MiniPlayerChrome(
            shape = RoundedCornerShape(16.dp),
            fill = WaveformTokens.Surface,
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f)),
            accent = WaveformTokens.Green,
            artShape = RoundedCornerShape(12.dp),
            artBorder = null,
            iconTint = WaveformTokens.Green,
            progressKind = ProgressKind.WAVEFORM,
        )
        "concert_stage" -> MiniPlayerChrome(
            shape = RoundedCornerShape(12.dp),
            fill = ConcertTokens.Surface,
            border = BorderStroke(1.dp, ConcertTokens.FrameBorder),
            accent = ConcertTokens.Red,
            artShape = RoundedCornerShape(6.dp),
            artBorder = BorderStroke(1.dp, ConcertTokens.FrameBorder),
            iconTint = ConcertTokens.Red,
            progressKind = ProgressKind.DOTS,
        )
        "retro_cassette" -> MiniPlayerChrome(
            shape = RoundedCornerShape(18.dp),
            fill = CassetteTokens.Surface,
            border = BorderStroke(1.dp, CassetteTokens.CardBorder),
            accent = CassetteTokens.Orange,
            artShape = RoundedCornerShape(10.dp),
            artBorder = BorderStroke(1.dp, CassetteTokens.Orange.copy(alpha = 0.55f)),
            iconTint = CassetteTokens.OrangeText,
            progressKind = ProgressKind.LINE,
        )
        "frost" -> MiniPlayerChrome(
            shape = RoundedCornerShape(16.dp),
            fill = FrostTokens.Surface,
            border = BorderStroke(1.dp, FrostTokens.FrostBorder),
            accent = FrostTokens.Ice,
            artShape = RoundedCornerShape(16.dp),
            artBorder = BorderStroke(1.dp, FrostTokens.Ice.copy(alpha = 0.4f)),
            iconTint = FrostTokens.Ice,
            progressKind = ProgressKind.LINE,
        )
        else -> MiniPlayerChrome( // aurora (default)
            shape = RoundedCornerShape(28.dp),
            fill = AuroraTokens.GlassFillStrong,
            border = BorderStroke(1.dp, AuroraTokens.GlassBorder),
            accent = AuroraTokens.Gold,
            artShape = CircleShape,
            artBorder = BorderStroke(1.dp, AuroraTokens.GoldBorder),
            iconTint = AuroraTokens.Gold,
            progressKind = ProgressKind.LINE,
        )
    }
}

@Composable
fun MiniPlayer(
    viewModel: MainViewModel,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    // Appearance core (#37, Dec 2026): true-black mini-player pill.
    pureBlack: Boolean = false,
) {
    // Style resolution (1 Dec 2026): the skin's own design, unless
    // Settings pinned a different one. Unknown stored values fall
    // back to the skin — see MiniPlayerStyle.resolve.
    val skinKey = LocalSkin.current.key
    val storedStyle by viewModel.miniPlayerStyle.collectAsState()
    val styleKey = MiniPlayerStyle.resolve(skinKey, storedStyle)

    val miniTrack by viewModel.currentTrack.collectAsState()
    val positionMs by viewModel.positionMs.collectAsState()
    val durationMs by viewModel.durationMs.collectAsState()
    val progressFraction = if (durationMs > 0) {
        (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    // Per-song tint: the pill border used to follow the playing
    // song's artwork colour; now each skin owns its border, and the
    // artwork colour lives on in the Orbit ring and the Deck
    // progress line — the player still matches the album art.
    val songColor = rememberArtworkColor(
        url = miniTrack?.let {
            ArtworkUrls.highResArtworkUrl(it.thumbnailUrl, it.videoId)
        },
        default = Color(LocalSkin.current.accentArgb),
    )
    val chrome = chromeFor(styleKey, songColor)

    // Appearance core: the Surface below branches on the style
    // being rendered (styleKey, not the skin — a pinned style wins).
    val isAurora = styleKey == "aurora"
    val isCleanLight = styleKey == "clean_light"
    val isFrost = styleKey == "frost"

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
        border = chrome.border,
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            MiniPlayerContent(
                viewModel = viewModel,
                onClick = onClick,
                styleKey = styleKey,
                progressFraction = progressFraction,
                songColor = songColor,
                modifier = Modifier.fillMaxWidth(),
            )
            // Bottom-edge progress (line / inset line / dots). The
            // ring lives around the artwork and the waveform strip
            // lives in the row — both are drawn in the content.
            when (chrome.progressKind) {
                ProgressKind.LINE -> {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .height(2.dp)
                            .clip(chrome.shape),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(progressFraction)
                                .fillMaxHeight()
                                .background(chrome.accent),
                        )
                    }
                }
                ProgressKind.LINE_INSET -> {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .padding(horizontal = 56.dp)
                            .height(2.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(progressFraction)
                                .fillMaxHeight()
                                .background(chrome.accent),
                        )
                    }
                }
                ProgressKind.DOTS -> {
                    Canvas(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp)
                            .height(5.dp),
                    ) {
                        val gap = 9.dp.toPx()
                        val radius = 1.6.dp.toPx()
                        var x = gap / 2f
                        while (x < size.width) {
                            drawCircle(
                                color = if (x / size.width <= progressFraction) {
                                    chrome.accent
                                } else {
                                    Color.White.copy(alpha = 0.25f)
                                },
                                radius = radius,
                                center = Offset(x, size.height / 2f),
                            )
                            x += gap
                        }
                    }
                }
                else -> Unit
            }
        }
    }
}

/** The mini-player row, with no card of its own. */
@Composable
fun MiniPlayerContent(
    viewModel: MainViewModel,
    onClick: () -> Unit = {},
    styleKey: String,
    progressFraction: Float,
    songColor: Color,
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

    val chrome = chromeFor(styleKey, songColor)
    val isCleanLight = styleKey == "clean_light"
    val isVinyl = styleKey == "vinyl_flow"
    val isOrbit = styleKey == "orbit"
    val isConcert = styleKey == "concert_stage"
    val isCassette = styleKey == "retro_cassette"
    val isDeck = styleKey == "deck"

    // Vinyl disc spin: a slow continuous rotation while playing
    // (one revolution per DiscSpinMs), frozen the moment playback
    // pauses — the Animatable holds its angle between plays.
    val discRotation = remember { Animatable(0f) }
    LaunchedEffect(isPlaying, isVinyl) {
        if (!isPlaying || !isVinyl) return@LaunchedEffect
        while (true) {
            discRotation.animateTo(
                targetValue = discRotation.value + 360f,
                animationSpec = tween(
                    durationMillis = VinylTokens.DiscSpinMs,
                    easing = LinearEasing,
                ),
            )
        }
    }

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
            modifier = Modifier.padding(
                horizontal = if (isCleanLight) 16.dp else 12.dp,
                vertical = 6.dp,
            ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // --- Artwork, per style ---------------------------------
            val artworkUrl = ArtworkUrls.highResArtworkUrl(
                current.thumbnailUrl,
                current.videoId,
            )
            when {
                isOrbit -> {
                    // Circular art wrapped in a thin gold orbit
                    // ring; progress sweeps around the artwork.
                    Box(
                        modifier = Modifier.size(40.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Canvas(modifier = Modifier.size(40.dp)) {
                            val stroke = 2.dp.toPx()
                            drawCircle(
                                color = songColor.copy(alpha = 0.3f),
                                radius = (size.minDimension - stroke) / 2f,
                                style = Stroke(width = stroke),
                            )
                            drawArc(
                                color = chrome.accent,
                                startAngle = -90f,
                                sweepAngle = 360f * progressFraction,
                                useCenter = false,
                                style = Stroke(
                                    width = stroke,
                                    cap = StrokeCap.Round,
                                ),
                                size = Size(
                                    size.width - stroke,
                                    size.height - stroke,
                                ),
                                topLeft = Offset(stroke / 2f, stroke / 2f),
                            )
                        }
                        AsyncImage(
                            model = artworkUrl,
                            contentDescription = null,
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape),
                        )
                    }
                }
                isVinyl -> {
                    // Spinning disc: the art rotates while playing,
                    // with a black vinyl rim and a warm centre label.
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .graphicsLayer { rotationZ = discRotation.value },
                        contentAlignment = Alignment.Center,
                    ) {
                        AsyncImage(
                            model = artworkUrl,
                            contentDescription = null,
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .then(
                                    if (chrome.artBorder != null) {
                                        Modifier.border(chrome.artBorder, CircleShape)
                                    } else {
                                        Modifier
                                    },
                                ),
                        )
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .background(VinylTokens.Cream, CircleShape),
                        )
                    }
                }
                else -> {
                    AsyncImage(
                        model = artworkUrl,
                        contentDescription = null,
                        modifier = Modifier
                            .size(36.dp)
                            .clip(chrome.artShape)
                            .then(
                                if (chrome.artBorder != null) {
                                    Modifier.border(chrome.artBorder, chrome.artShape)
                                } else {
                                    Modifier
                                },
                            ),
                    )
                }
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = if (isCleanLight) 16.dp else 12.dp),
            ) {
                if (isCassette) {
                    // Tape-deck label: the title carries a SIDE A chip.
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = current.title,
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontWeight = FontWeight.SemiBold,
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Surface(
                            color = CassetteTokens.Orange.copy(alpha = 0.18f),
                            shape = RoundedCornerShape(4.dp),
                        ) {
                            Text(
                                text = "SIDE A",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 8.sp,
                                    color = CassetteTokens.OrangeText,
                                ),
                                modifier = Modifier.padding(
                                    horizontal = 5.dp,
                                    vertical = 2.dp,
                                ),
                            )
                        }
                    }
                } else {
                    Text(
                        text = if (isDeck) current.title.uppercase() else current.title,
                        style = if (isCleanLight) {
                            MaterialTheme.typography.titleSmall.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                            )
                        } else if (isDeck) {
                            MaterialTheme.typography.titleSmall.copy(
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.5.sp,
                            )
                        } else {
                            MaterialTheme.typography.titleSmall.copy(
                                fontWeight = FontWeight.SemiBold,
                            )
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    text = current.artist,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            // Waveform Live: the tiny live strip is the progress
            // indication, sitting between the text and the controls.
            if (chrome.progressKind == ProgressKind.WAVEFORM) {
                WaveformStrip(
                    progressFraction = progressFraction,
                    isPlaying = isPlaying,
                    accent = chrome.accent,
                )
            }
            // Play / pause — Concert wraps it in a red spotlight ring.
            if (isConcert) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .border(1.5.dp, ConcertTokens.Red, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    IconButton(
                        onClick = { viewModel.togglePlayPause() },
                        modifier = Modifier.size(40.dp),
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                            contentDescription = if (isPlaying) "Pause" else "Play",
                            modifier = Modifier.size(20.dp),
                            tint = chrome.iconTint,
                        )
                    }
                }
            } else {
                IconButton(
                    onClick = { viewModel.togglePlayPause() },
                    modifier = Modifier.size(40.dp),
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = if (isPlaying) "Pause" else "Play",
                        modifier = Modifier.size(20.dp),
                        tint = chrome.iconTint,
                    )
                }
            }
            IconButton(
                onClick = { viewModel.next() },
                modifier = Modifier.size(40.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.SkipNext,
                    contentDescription = "Next",
                    modifier = Modifier.size(20.dp),
                    tint = chrome.iconTint,
                )
            }
        }
    }
}

/**
 * Waveform Live's progress: sixteen slim bars whose heights wobble
 * gently while playing; bars up to the playback position light up
 * in the skin green, the rest stay dim. 52 dp wide, 28 dp tall —
 * it fits inside the 48 dp pill without adding height.
 */
@Composable
private fun WaveformStrip(
    progressFraction: Float,
    isPlaying: Boolean,
    accent: Color,
) {
    val transition = rememberInfiniteTransition(label = "miniWaveform")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 6.28318f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "miniWaveformPhase",
    )
    val livePhase = if (isPlaying) phase else 0f
    Row(
        modifier = Modifier
            .width(52.dp)
            .height(28.dp)
            .padding(end = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(1.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        for (i in 0 until 16) {
            val base = 0.3f + 0.7f * abs(sin(i * 1.35f))
            val wobble = 0.75f + 0.25f * sin(livePhase + i * 0.9f)
            val barHeight = (base * wobble * 26f).dp
            val played = (i + 1) / 16f <= progressFraction
            Box(
                modifier = Modifier
                    .width(2.dp)
                    .height(barHeight)
                    .background(
                        if (played) accent else Color.White.copy(alpha = 0.22f),
                        RoundedCornerShape(1.dp),
                    ),
            )
        }
    }
}
