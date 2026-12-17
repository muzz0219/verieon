package com.mozammil.verieon.ui.player

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import android.widget.Toast
import androidx.compose.material.icons.filled.Cast
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.outlined.FavoriteBorder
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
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
import com.mozammil.verieon.ui.spotify.SpotifyTokens
import com.mozammil.verieon.ui.vinyl.VinylTokens
import com.mozammil.verieon.ui.ytmusic.YtMusicTokens
import kotlin.math.PI
import kotlin.math.cos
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
 * progress treatment — while the pill stays standard-size and floating (72 dp
 * tall, 56 dp art). The style is the current skin's design by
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
 *   concentric record-surface rings across the pill, warm amber
 *   progress line — stays thin.
 * - Deck: 40 px bar, gold hairline = progress; card-like pill,
 *   double-frame card border, bold label-style title.
 * - Neon Grid: angular cut-corner frame, cyan glow border, square
 *   art — the pill splits into TWO tones taken from the playing
 *   song's own artwork palette (dominant + secondary), different
 *   for every song, never hardcoded.
 * - Clean Light: square 8 dp corners, airy spacing, bold title
 *   type — the title's blue underline IS the progress.
 * - Waveform Live: a thin wave strip fades along the bottom edge,
 *   text clean above, green.
 * - Concert Stage: poster-style art, glowing red ENCORE text,
 *   dotted progress line.
 * - Retro Cassette: the classic cassette mini-player — chunkier
 *   rounded tape-deck shape, "SIDE A" label chip, orange progress
 *   line, tape reels in the background.
 * - Frost: frosted glass, 16 dp rounded, ice-blue accents, thin
 *   ice-blue progress line, frost creeping in from the top.
 * - Spotify Minimal: the original Spotify mini player — floating
 *   rounded bar, background from the song's art, heart + play
 *   right, thin white progress line at the bottom, green accent.
 *
 * Progress treatments stay subtle (2 dp line max, or a ring
 * around the 56 dp artwork) — the pill stays standard size,
 * never bulky. (2 Dec 2026, his verdict: the 64 dp pill still
 * read small — a touch bigger now, ~72 dp tall with 56 dp art.)
 * Playback is untouched — this composable only reads player state.
 * The notification-permission ask lives in [MiniPlayerContent] so
 * the pill asks exactly like the floating one did.
 */

/** How this style shows playback progress (2 dp max, or a ring). */
private enum class ProgressKind {
    LINE, LINE_INSET, RING, WAVEFORM, DOTS, NONE,
    /** Clean Light: a blue underline under the title = progress. */
    UNDERLINE,
    /** Waveform Live (launch pick G — Fade): a thin wave strip along
     * the bottom edge, fading out, text clean above. */
    WAVE_FADE,
}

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
            accent = DeckTokens.Gold, // launch pick B — Felt line: a gold hairline = progress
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
            // Launch pick C — Underline: the blue underline under
            // the title IS the progress (drawn in the content).
            progressKind = ProgressKind.UNDERLINE,
        )
        "youtube_music" -> MiniPlayerChrome(
            // YT Music mini bar: full-width dark-grey bar, square
            // thumb, white icons, thin progress line.
            shape = RoundedCornerShape(0.dp),
            fill = YtMusicTokens.Surface,
            border = BorderStroke(0.dp, Color.Transparent),
            accent = Color.White,
            artShape = RoundedCornerShape(4.dp),
            artBorder = null,
            iconTint = Color.White,
            progressKind = ProgressKind.LINE,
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
        "spotify_minimal" -> MiniPlayerChrome(
            // Launch: the ORIGINAL Spotify mini player — a floating
            // rounded bar (not full-width), its background tinted
            // by the playing song's art, art left, title/artist
            // middle, heart + play/pause right, a thin white
            // progress line at the very bottom, green #1DB954 the
            // only accent. The fill is a dark blend of the song
            // colour into #121212 so it changes with every song.
            shape = RoundedCornerShape(12.dp),
            fill = lerp(SpotifyTokens.Background, songColor, 0.45f),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.06f)),
            accent = SpotifyTokens.Green,
            artShape = RoundedCornerShape(6.dp),
            artBorder = null,
            iconTint = Color.White,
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
    // Echo-style shrink (2 Dec 2026): when compact the pill
    // narrows to 0.62 so the Home + Search circles fit beside
    // it on the same row, and the like button hides — Echo's
    // shrunk player shows art + title + play + next only.
    compact: Boolean = false,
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
    // Launch (1 Dec 2026): the full palette (dominant + secondary)
    // — the Neon Grid two-tone split and the Spotify bar's tint
    // both come from the playing song's own artwork, so every song
    // colours them differently.
    val (songColor, songSecondaryColor) = rememberArtworkColors(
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
    val isSpotify = styleKey == "spotify_minimal"
    val isYtMusic = styleKey == "youtube_music"
    // Launch picks: Orbit's floating chip is 78% wide, Spotify's
    // floating bar 94% — both centred, never full-width.
    val pillWidth = if (compact) 0.62f else when (styleKey) {
        "orbit" -> 0.78f
        "spotify_minimal" -> 0.94f
        else -> 1f
    }

    // The outer Box centres the pill when it is narrower than the
    // screen (Orbit / Spotify); the caller modifier still owns the
    // horizontal padding and the bottom offset.
    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center,
    ) {
    Surface(
        modifier = Modifier
            .fillMaxWidth(pillWidth)
            .clickable(onClick = onClick),
        shape = if (isYtMusic) {
            RoundedCornerShape(0.dp)
        } else if (isCleanLight) {
            RoundedCornerShape(8.dp)
        } else if (isFrost) {
            RoundedCornerShape(16.dp)
        } else if (isSpotify) {
            RoundedCornerShape(12.dp)
        } else {
            RoundedCornerShape(28.dp)
        },
        color = if (isYtMusic) {
            YtMusicTokens.Surface
        } else if (pureBlack) {
            Color.Black
        } else if (isAurora) {
            AuroraTokens.GlassFillStrong
        } else if (isCleanLight) {
            CleanLightTokens.Surface
        } else if (isFrost) {
            FrostTokens.Surface
        } else if (isSpotify) {
            chrome.fill // dark blend of the song's art colour
        } else {
            MaterialTheme.colorScheme.surface
        },
        tonalElevation = 4.dp,
        shadowElevation = 4.dp,
        border = chrome.border,
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            // Per-skin background decoration, behind the content.
            when (styleKey) {
                "vinyl_flow" -> {
                    // Launch pick A — Grooves: concentric
                    // record-surface rings radiating from the disc.
                    Canvas(modifier = Modifier.matchParentSize()) {
                        val center = Offset(30.dp.toPx(), size.height / 2f)
                        val ringColor = VinylTokens.Amber.copy(alpha = 0.10f)
                        val stroke = 1.dp.toPx()
                        var radius = 26.dp.toPx()
                        while (radius < size.width) {
                            drawCircle(
                                color = ringColor,
                                radius = radius,
                                center = center,
                                style = Stroke(width = stroke),
                            )
                            radius += 16.dp.toPx()
                        }
                    }
                }
                "retro_cassette" -> {
                    // Launch pick A — Cassette: the tape window
                    // with its two reels, behind the title row.
                    Canvas(modifier = Modifier.matchParentSize()) {
                        val windowTop = size.height * 0.22f
                        val windowBottom = size.height * 0.78f
                        val windowLeft = 56.dp.toPx()
                        val windowRight = size.width - 56.dp.toPx()
                        val stroke = 1.dp.toPx()
                        drawRoundRect(
                            color = CassetteTokens.Orange.copy(alpha = 0.25f),
                            topLeft = Offset(windowLeft, windowTop),
                            size = Size(windowRight - windowLeft, windowBottom - windowTop),
                            cornerRadius = CornerRadius(6.dp.toPx()),
                            style = Stroke(width = stroke),
                        )
                        val reelY = (windowTop + windowBottom) / 2f
                        val reelR = 6.dp.toPx()
                        listOf(
                            windowLeft + (windowRight - windowLeft) * 0.3f,
                            windowLeft + (windowRight - windowLeft) * 0.7f,
                        ).forEach { reelX ->
                            drawCircle(
                                color = CassetteTokens.Orange.copy(alpha = 0.35f),
                                radius = reelR,
                                center = Offset(reelX, reelY),
                                style = Stroke(width = stroke),
                            )
                            // Three spokes on each reel.
                            for (i in 0..2) {
                                val angle = i * (2f * PI.toFloat() / 3f)
                                drawLine(
                                    color = CassetteTokens.Orange.copy(alpha = 0.35f),
                                    start = Offset(reelX, reelY),
                                    end = Offset(
                                        reelX + cos(angle) * reelR,
                                        reelY + sin(angle) * reelR,
                                    ),
                                    strokeWidth = stroke,
                                )
                            }
                        }
                    }
                }
                "frost" -> {
                    // Launch pick E — Frosted edge: frost creeping
                    // in from the top of the pill.
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .background(
                                Brush.verticalGradient(
                                    0f to Color.White.copy(alpha = 0.30f),
                                    0.45f to Color.Transparent,
                                ),
                            ),
                    )
                }
                "neon_grid" -> {
                    // Launch pick G — Two-tone split: the two halves
                    // are the playing song's own dominant + secondary
                    // artwork colours, so every song splits
                    // differently. Never hardcoded cyan/pink.
                    Row(modifier = Modifier.matchParentSize()) {
                        Box(
                            modifier = Modifier
                                .weight(0.55f)
                                .fillMaxHeight()
                                .background(songColor.copy(alpha = 0.30f)),
                        )
                        Box(
                            modifier = Modifier
                                .weight(0.45f)
                                .fillMaxHeight()
                                .background(songSecondaryColor.copy(alpha = 0.30f)),
                        )
                    }
                }
            }
            MiniPlayerContent(
                viewModel = viewModel,
                onClick = onClick,
                styleKey = styleKey,
                progressFraction = progressFraction,
                songColor = songColor,
                compact = compact,
                modifier = Modifier.fillMaxWidth(),
            )
            // Bottom-edge progress (line / inset line / dots / wave
            // fade). The ring lives around the artwork and the
            // underline lives under the title — both drawn in the
            // content.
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
                                // Spotify's progress line is white,
                                // not green — green is only the
                                // play/heart accent.
                                .background(
                                    if (isSpotify) Color.White else chrome.accent,
                                ),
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
                ProgressKind.WAVE_FADE -> {
                    // Launch pick G — Fade: a thin sine-wave strip
                    // along the bottom edge, its amplitude fading
                    // out left to right; the played part glows in
                    // the skin accent, the rest is a faint ghost.
                    Canvas(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp)
                            .height(7.dp),
                    ) {
                        val midY = size.height * 0.55f
                        val frequency = 0.045f
                        fun waveY(x: Float): Float {
                            val t = x / size.width
                            val amplitude = (1f - t) * size.height * 0.45f
                            return midY + sin(x * frequency) * amplitude
                        }
                        val ghost = Path()
                        ghost.moveTo(0f, waveY(0f))
                        var gx = 0f
                        while (gx <= size.width) {
                            ghost.lineTo(gx, waveY(gx))
                            gx += 2f
                        }
                        drawPath(
                            path = ghost,
                            color = Color.White.copy(alpha = 0.18f),
                            style = Stroke(width = 1.5.dp.toPx(), cap = StrokeCap.Round),
                        )
                        if (progressFraction > 0f) {
                            val played = Path()
                            val endX = size.width * progressFraction
                            played.moveTo(0f, waveY(0f))
                            var px = 0f
                            while (px <= endX) {
                                played.lineTo(px, waveY(px))
                                px += 2f
                            }
                            drawPath(
                                path = played,
                                color = chrome.accent,
                                style = Stroke(width = 1.5.dp.toPx(), cap = StrokeCap.Round),
                            )
                        }
                    }
                }
                else -> Unit
            }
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
    // Echo-style shrink (2 Dec 2026): the narrow pill hides the
    // like button — passed through from MiniPlayer's `compact`.
    compact: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val track by viewModel.currentTrack.collectAsState()
    val isPlaying by viewModel.isPlaying.collectAsState()
    val isLiked by viewModel.isLiked.collectAsState()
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
    val isSpotify = styleKey == "spotify_minimal"
    val isYtMusic = styleKey == "youtube_music"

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
                horizontal = if (isCleanLight || isYtMusic) 16.dp else 12.dp,
                // Thickness pick (2 Dec 2026, his choice: 56 dp
                // Thin): 44 dp art + 6 dp padding = 56 dp pill in
                // every skin.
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
                        modifier = Modifier.size(48.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Canvas(modifier = Modifier.size(48.dp)) {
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
                                .size(44.dp)
                                .clip(CircleShape),
                        )
                    }
                }
                isVinyl -> {
                    // Spinning disc: the art rotates while playing,
                    // with a black vinyl rim and a warm centre label.
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .graphicsLayer { rotationZ = discRotation.value },
                        contentAlignment = Alignment.Center,
                    ) {
                        AsyncImage(
                            model = artworkUrl,
                            contentDescription = null,
                            modifier = Modifier
                                .size(44.dp)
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
                                .size(12.dp)
                                .background(VinylTokens.Cream, CircleShape),
                        )
                    }
                }
                else -> {
                    AsyncImage(
                        model = artworkUrl,
                        contentDescription = null,
                        modifier = Modifier
                            .size(if (isYtMusic) 52.dp else 44.dp)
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
                    Row(verticalAlignment = Alignment.CenterVertically) {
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
                            color = if (isSpotify || isYtMusic) Color.White else Color.Unspecified,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (isConcert) {
                            // Launch pick D — Encore: glowing red
                            // ENCORE text beside the title.
                            Text(
                                text = "ENCORE",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 9.sp,
                                    letterSpacing = 2.sp,
                                    color = ConcertTokens.Red,
                                    shadow = Shadow(
                                        color = ConcertTokens.Red,
                                        blurRadius = 12f,
                                    ),
                                ),
                                modifier = Modifier.padding(start = 8.dp),
                            )
                        }
                    }
                }
                if (isCleanLight) {
                    // Launch pick C — Underline: the blue underline
                    // under the title IS the progress.
                    Spacer(modifier = Modifier.height(2.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(progressFraction.coerceAtLeast(0.03f))
                            .height(2.dp)
                            .background(CleanLightTokens.Accent),
                    )
                }
                Text(
                    text = current.artist,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isSpotify || isYtMusic) {
                        Color(0xFFAAAAAA)
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            // Launch (1 Dec 2026): the LIKE button in every skin's
            // mini player — a Spotify-style heart. A filled green
            // heart = liked; it persists through the Room liked-songs
            // store (MainViewModel.isLiked / toggleLike), so a like
            // survives an app restart — the same store the full
            // player and the Wave double-tap use. Hidden when
            // compact (Echo-style shrink): the narrow pill has no
            // room for it.
            if (isYtMusic) {
                IconButton(
                    onClick = {
                        Toast.makeText(context, "Cast is not available in Verieon yet", Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier.size(44.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Cast,
                        contentDescription = "Cast",
                        modifier = Modifier.size(24.dp),
                        tint = Color.White,
                    )
                }
            } else if (!compact) {
                IconButton(
                    onClick = { viewModel.toggleLike() },
                    modifier = Modifier.size(44.dp),
                ) {
                    Icon(
                        imageVector = if (isLiked) {
                            Icons.Filled.Favorite
                        } else {
                            Icons.Outlined.FavoriteBorder
                        },
                        contentDescription = if (isLiked) "Unlike" else "Like",
                        modifier = Modifier.size(20.dp),
                        tint = if (isLiked) SpotifyTokens.Green else chrome.iconTint,
                    )
                }
            }
            // Play / pause — the nav bar's big gold button MERGES
            // into the mini player while a song plays, so in every
            // skin except Spotify's own the play/pause IS the gold
            // filled button (dark icon on gold). Spotify keeps its
            // own plain white play icon.
            if (isSpotify || isYtMusic) {
                IconButton(
                    onClick = { viewModel.togglePlayPause() },
                    modifier = Modifier.size(44.dp),
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = if (isPlaying) "Pause" else "Play",
                        modifier = Modifier.size(if (isYtMusic) 34.dp else 22.dp),
                        tint = Color.White,
                    )
                }
            } else {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFD4AF37))
                        .clickable(onClick = { viewModel.togglePlayPause() }),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = if (isPlaying) "Pause" else "Play",
                        modifier = Modifier.size(22.dp),
                        tint = Color(0xFF1A1A1A),
                    )
                }
            }
            // Next — Orbit's floating chip and Spotify's bar have no
            // next button (their picks); the other skins keep it.
            if (!isOrbit && !isSpotify && !isYtMusic) {
                IconButton(
                    onClick = { viewModel.next() },
                    modifier = Modifier.size(44.dp),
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
}
