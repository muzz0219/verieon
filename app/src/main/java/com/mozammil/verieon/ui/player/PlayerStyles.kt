package com.mozammil.verieon.ui.player

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.net.Uri
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Comment
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Downloading
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.VolumeDown
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.mozammil.verieon.data.innertube.ArtworkUrls
import com.mozammil.verieon.domain.player.AbLoopState
import com.mozammil.verieon.domain.player.RepeatMode
import com.mozammil.verieon.model.ArtworkCornerRadius
import com.mozammil.verieon.model.ArtworkSize
import com.mozammil.verieon.model.AudioQuality
import com.mozammil.verieon.model.DownloadItem
import com.mozammil.verieon.model.DownloadStatus
import com.mozammil.verieon.model.LiquidGlassIntensity
import com.mozammil.verieon.model.PlayerBackdrop
import com.mozammil.verieon.model.PlayerBackground
import com.mozammil.verieon.model.PlayerButtonsStyle
import com.mozammil.verieon.model.PlayerSliderStyle
import com.mozammil.verieon.model.Track
import com.mozammil.verieon.ui.haptics.LocalVerieonHaptics
import kotlin.math.roundToInt

/**
 * Now Playing player styles (ARCHITECTURE.md §2/§9.1, user-ordered
 * 30 Nov 2026): Full-art / Material / Apple-style, one picker.
 *
 * Own code only — the layouts are Verieon's own; only the *idea* of
 * the three looks comes from the Echo reference (REA §2.4 P2–P5, P9).
 * Echo's "Video" tab and "Music Flow" tab are NOT copied — Verieon
 * is audio-only. No Echo/InnerTubeX code, assets or strings.
 *
 * Architecture (for the post-2.6 player-as-bottom-sheet slice):
 * each style is its OWN composable with the same clean interface —
 * [PlayerStyleState] in, [PlayerStyleCallbacks] out. [NowPlayingScreen]
 * is a thin switch over [com.mozammil.verieon.model.PlayerStyle]: it assembles the state from
 * [PlayerViewModel] (playback) + [PlayerStyleViewModel] (style
 * settings) and renders the selected style. The queue / lyrics /
 * timer / EQ sheets stay in [NowPlayingScreen] and are opened
 * through the same callbacks in every style — the Timer/EQ entries
 * are the ones Slice 2.5 wired, so all three styles get the real
 * 2.5 sheets, not placeholders.
 *
 * Mapping (see also com.mozammil.verieon.model.PlayerStyle):
 * - Full-art always uses the artwork as its full-screen background.
 *   Background, artwork size, hide-thumbnail and crop do not apply.
 * - Material + Apple use `player_background` for the backdrop.
 * - Liquid Glass is Material-only, and never on a minimal backdrop.
 * - Apple never shows the volume slider (Echo parity) and never
 *   gets the glass look — it is the clean layout by definition.
 * - Ambient Mode works with all three styles; in Full-art the
 *   bottom gradient is tinted from the artwork.
 */

// ------------------------------------------------------------------
// State + callbacks — the interface every style implements
// ------------------------------------------------------------------

/**
 * Everything a player style needs to render. Assembled in
 * [NowPlayingScreen] from [PlayerViewModel] + [PlayerStyleViewModel].
 * [codecLabel] is the resolved-stream line (e.g. "Opus 251 ·
 * ~160 kbps", plus a speed badge when ≠ 1×) — null when
 * `show_codec` is off or the stream is still resolving.
 */
data class PlayerStyleState(
    val track: Track,
    val isPlaying: Boolean,
    val positionMs: Long,
    val durationMs: Long,
    val isLiked: Boolean,
    /**
     * Download state for the current track (Slice 2.3) — null when
     * it was never downloaded. Drives the Download action in
     * [PlayerActionsRow]: Download / Downloading / Downloaded, and
     * the tap goes through [PlayerStyleCallbacks.onDownloadAction],
     * the same call the song menu makes.
     */
    val downloadState: DownloadItem?,
    val shuffleEnabled: Boolean,
    val repeatMode: RepeatMode,
    val error: String?,
    /**
     * Hotfix 2.3 — the Media3 code behind [error] as
     * "Code: NAME (n)" (Echo's `PlaybackError` shows the code under
     * the human sentence). Null when there is no error.
     */
    val errorCodeText: String?,
    val audioQuality: AudioQuality,
    val playbackSpeed: Float,
    val abLoop: AbLoopState,
    val codecLabel: String?,
    // Song colour: the playing song's dominant artwork colour,
    // ALWAYS on (Ambient Mode retired 30 Nov 2026 — no gate).
    // Fallback while art loads is the skin accent.
    val artColor: Color,
    val onArtColor: Color,
    val hiresArtworkUrl: String?,
    val backdrop: PlayerBackdrop,
    /** Liquid Glass on + not low-RAM + transparency not reduced. */
    val glassEnabled: Boolean,
    val glassTint: Color,
    val glassIntensity: LiquidGlassIntensity,
    val scrimAlpha: Float,
    val artworkSize: ArtworkSize,
    val hideThumbnail: Boolean,
    val cropArtwork: Boolean,
    val cornerRadius: ArtworkCornerRadius,
    val showVolumeSlider: Boolean,
    /**
     * Fix/player-audio (#159): 10-second seek buttons in the
     * player. Default false — the transport row is unchanged until
     * the user turns them on.
     */
    val showSeekButtons: Boolean = false,
    /**
     * Aurora (redesign Stage 2): the ambient palette published by
     * NowPlayingScreen plus the Mood Dial offset. Only the Aurora
     * style reads these — the other three styles ignore them, so
     * they default to plain dark / Artwork.
     */
    val auroraPalette: com.mozammil.verieon.ui.ambient.AmbientPalette =
        com.mozammil.verieon.ui.ambient.AmbientPalette.FALLBACK,
    val moodOffset: Float = 0f,
    /**
     * Orbit + Deck (redesign Stage 3): the queue and the current
     * index, so the Orbit ring dots and the Deck fan can jump to
     * and reorder queue items. Empty / 0 by default — the older
     * styles never read them.
     */
    val queue: List<Track> = emptyList(),
    val currentIndex: Int = 0,
    /**
     * YTM related recommendations for the playing song (real
     * radio page, seed removed). Only the YouTube Music style's
     * Popular / Discover / Deep cuts chips read it.
     */
    val relatedTracks: List<Track> = emptyList(),
    /**
     * Appearance core — player look (Echo §9.5.4, Dec 2026).
     * Defaults reproduce the shipped player exactly; the styles
     * read these live from PlayerStyleViewModel via
     * NowPlayingScreen. Every skin player receives the same state
     * — skins that render their own seek/transport read the fields
     * they can honour (hide slider everywhere, slider style where
     * the skin uses a plain Slider, buttons/wavy in the shared
     * TransportControls and Aurora).
     */
    val buttonsStyle: PlayerButtonsStyle = PlayerButtonsStyle.DEFAULT,
    val sliderStyle: PlayerSliderStyle = PlayerSliderStyle.DEFAULT,
    val squigglySlider: Boolean = false,
    val wavyPlayPause: Boolean = true,
    val hidePlayerSlider: Boolean = false,
    val swipeThumbnail: Boolean = true,
    val swipeSensitivity: Float = 0.73f,
    val canvasThumbnail: Boolean = false,
    val showCommentButton: Boolean = false,
    /**
     * Lyrics entry points (Echo #86–87): when Show lyrics is off,
     * the skins hide their Lyrics buttons; when Show lyrics on
     * player is off, Aurora hides its inline ribbon pill. Both
     * default ON — the player never shows a dead Lyrics button.
     */
    val showLyrics: Boolean = true,
    val showLyricsOnPlayer: Boolean = true,
)

/** Everything a player style can do — all user actions go through here. */
data class PlayerStyleCallbacks(
    val onBack: () -> Unit,
    val onTogglePlayPause: () -> Unit,
    val onNext: () -> Unit,
    val onPrevious: () -> Unit,
    val onToggleShuffle: () -> Unit,
    val onCycleRepeatMode: () -> Unit,
    val onToggleLike: () -> Unit,
    /**
     * Download action for the current track — the SAME call the song
     * menu makes (`SongMenuViewModel.downloadAction`): Download →
     * pause while running → resume → retry → remove when finished.
     * One download path, not two.
     */
    val onDownloadAction: () -> Unit,
    val onSeekTo: (Long) -> Unit,
    /**
     * Fix/player-audio (#159/#160): 10-second seek steps. Defaulted
     * to no-ops so older call sites keep compiling — only
     * NowPlayingScreen wires them, to the PlayerViewModel calls.
     */
    val onSeekBack10: () -> Unit = {},
    val onSeekForward10: () -> Unit = {},
    val onOpenQueue: () -> Unit,
    val onOpenLyrics: () -> Unit,
    val onOpenTimer: () -> Unit,
    val onOpenEq: () -> Unit,
    val onSetLoopA: () -> Unit,
    val onSetLoopB: () -> Unit,
    val onClearLoop: () -> Unit,
    /**
     * Hotfix 2.3 — the wired Retry (Echo's `PlaybackError` Retry):
     * re-opens the same item in place. Never the play/pause toggle.
     */
    val onRetryPlayback: () -> Unit,
    /**
     * Orbit + Deck (redesign Stage 3): jump to a queue item (Orbit
     * ring dot, Deck fan / list) and reorder the queue (Orbit
     * drag-around-the-ring, Deck drag-out-of-the-fan). Defaulted to
     * no-ops so the older styles and their tests keep compiling
     * unchanged — only NowPlayingScreen wires them, to the same
     * PlayerViewModel calls the queue sheet already uses.
     */
    val onPlayQueueAt: (Int) -> Unit = {},
    val onMoveQueueItem: (Int, Int) -> Unit = { _, _ -> },
    val onRemoveQueueItem: (Int) -> Unit = {},
    /**
     * Ringtone + trimmer: opens the trimmer dialog for the playing
     * song. Defaulted to a no-op like the queue callbacks — only
     * NowPlayingScreen wires it. The dialog resolves the local
     * file itself, so a stream-only song gets its honest
     * "download it first" state there.
     */
    val onOpenRingtone: () -> Unit = {},
    /**
     * Play a tapped recommendation list from [index] (YTM chips):
     * the tapped list becomes the queue, like YT Music.
     */
    val onPlayTrackList: (List<Track>, Int) -> Unit = { _, _ -> },
)

// ------------------------------------------------------------------
// Shared pieces (used by two or more styles)
// ------------------------------------------------------------------

/**
 * Hotfix 2.3 — the playback error block (Echo's `PlaybackError`):
 * the human sentence, the Media3 code underneath it
 * ("Code: NAME (n)"), and a Retry button that re-opens the same
 * item in place. Shared by all three styles so the error is never
 * a bare string again, and never a dead end. Module-visible (not
 * private) so the Aurora style in `ui.aurora` can reuse it too.
 */
@Composable
fun PlaybackErrorBlock(
    state: PlayerStyleState,
    callbacks: PlayerStyleCallbacks,
    messageColor: Color,
) {
    state.error?.let { message ->
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = messageColor,
            modifier = Modifier.fillMaxWidth(),
        )
        state.errorCodeText?.let { codeText ->
            Text(
                text = codeText,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        TextButton(onClick = callbacks.onRetryPlayback) {
            Text(text = "Retry")
        }
    }
}

/**
 * Like button with the heart-burst animation (Slice 2.2, §11).
 * Owns its animation state, so every style gets the burst without
 * [NowPlayingScreen] holding it. The burst fires only when the user
 * taps like — not when the screen first loads on an already-liked
 * song.
 */
@Composable
fun LikeButtonWithBurst(
    isLiked: Boolean,
    artColor: Color,
    onToggleLike: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val heartScale = remember { Animatable(1f) }
    var burstTrigger by remember { mutableIntStateOf(0) }
    var seenFirstLikeState by remember { mutableStateOf(false) }
    LaunchedEffect(isLiked) {
        if (!seenFirstLikeState) {
            seenFirstLikeState = true
            return@LaunchedEffect
        }
        if (isLiked) {
            burstTrigger++
            heartScale.animateTo(1.35f, tween(120))
            heartScale.animateTo(1f, tween(200))
        }
    }
    LikeButton(
        isLiked = isLiked,
        artColor = artColor,
        heartScale = heartScale,
        burstTrigger = burstTrigger,
        onToggleLike = onToggleLike,
        modifier = modifier,
    )
}

/** One action in the Queue / Lyrics / Timer / EQ row. */
@Composable
fun PlayerAction(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    tint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    labelColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.clickable(onClick = onClick),
    ) {
        IconButton(onClick = onClick, modifier = Modifier.size(44.dp)) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = tint,
                modifier = Modifier.size(24.dp),
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = labelColor,
        )
    }
}

/**
 * The action row — Queue, Lyrics, Download, Ringtone, Timer, EQ —
 * identical in all three styles. Queue opens the Up-next sheet;
 * Lyrics the lyrics sheet (2.4); Download starts / pauses /
 * resumes / retries / removes the offline download for the playing
 * song (2.3, same call as the song menu); Ringtone opens the
 * trimmer dialog for the playing song; Timer / EQ open the real
 * Slice 2.5 sheets through the callbacks [NowPlayingScreen] wires.
 *
 * Appearance core (Echo §9.5.4 #69, Dec 2026): when [showComment]
 * is on, a Comments action opens the track's YouTube comments in
 * the browser — Verieon has no comments backend of its own, so the
 * button goes where the comments actually live instead of opening
 * an empty sheet.
 */
@Composable
fun PlayerActionsRow(
    callbacks: PlayerStyleCallbacks,
    downloadState: DownloadItem?,
    tint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    labelColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    modifier: Modifier = Modifier,
    videoId: String? = null,
    showComment: Boolean = false,
    // Lyrics entry point (Echo #86): hidden when Show lyrics is
    // off, so the player never shows a dead Lyrics button.
    showLyrics: Boolean = true,
) {
    val context = LocalContext.current
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly,
    ) {
        PlayerAction(
            label = "Queue",
            icon = Icons.AutoMirrored.Filled.QueueMusic,
            onClick = callbacks.onOpenQueue,
            tint = tint,
            labelColor = labelColor,
        )
        if (showLyrics) {
            PlayerAction(
                label = "Lyrics",
                icon = Icons.Filled.MusicNote,
                onClick = callbacks.onOpenLyrics,
                tint = tint,
                labelColor = labelColor,
            )
        }
        // Download (Slice 2.3): always visible, label + icon follow
        // the state, so the button never promises what a tap will
        // not do. Completed shows in the accent colour; tapping a
        // finished download removes it (same as the song menu).
        PlayerAction(
            label = when (downloadState?.status) {
                DownloadStatus.COMPLETED -> "Downloaded"
                DownloadStatus.DOWNLOADING, DownloadStatus.QUEUED -> "Downloading"
                DownloadStatus.PAUSED -> "Paused"
                DownloadStatus.FAILED -> "Retry"
                null -> "Download"
            },
            icon = when (downloadState?.status) {
                DownloadStatus.COMPLETED -> Icons.Filled.DownloadDone
                DownloadStatus.DOWNLOADING, DownloadStatus.QUEUED ->
                    Icons.Filled.Downloading
                else -> Icons.Filled.Download
            },
            onClick = callbacks.onDownloadAction,
            tint = if (downloadState?.status == DownloadStatus.COMPLETED) {
                MaterialTheme.colorScheme.primary
            } else {
                tint
            },
            labelColor = if (downloadState?.status == DownloadStatus.COMPLETED) {
                MaterialTheme.colorScheme.primary
            } else {
                labelColor
            },
        )
        PlayerAction(
            label = "Ringtone",
            icon = Icons.Filled.MusicNote,
            onClick = callbacks.onOpenRingtone,
            tint = tint,
            labelColor = labelColor,
        )
        PlayerAction(
            label = "Timer",
            icon = Icons.Filled.Timer,
            onClick = callbacks.onOpenTimer,
            tint = tint,
            labelColor = labelColor,
        )
        if (showComment && videoId != null) {
            PlayerAction(
                label = "Comments",
                icon = Icons.Filled.Comment,
                onClick = {
                    val intent = Intent(
                        Intent.ACTION_VIEW,
                        Uri.parse("https://www.youtube.com/watch?v=$videoId"),
                    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    runCatching { context.startActivity(intent) }
                },
                tint = tint,
                labelColor = labelColor,
            )
        }
        PlayerAction(
            label = "EQ",
            icon = Icons.Filled.Equalizer,
            onClick = callbacks.onOpenEq,
            tint = tint,
            labelColor = labelColor,
        )
    }
}

/**
 * A–B loop row (Slice 2.5): loop one section for practice. Set A at
 * the current position, then B; the player loops A→B until cleared
 * or the track changes. Present in all three styles so the practice
 * tools are never style-gated.
 */
@Composable
fun AbLoopRow(
    abLoop: AbLoopState,
    callbacks: PlayerStyleCallbacks,
    textColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    buttonColor: Color = MaterialTheme.colorScheme.primary,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = when {
                abLoop.isActive -> "Loop ${formatTime(abLoop.pointA!!)} – " +
                    formatTime(abLoop.pointB!!)
                abLoop.isArmed -> "A set at ${formatTime(abLoop.pointA!!)} — set B"
                else -> "A–B loop"
            },
            style = MaterialTheme.typography.bodySmall,
            color = textColor,
            modifier = Modifier.weight(1f),
        )
        TextButton(
            onClick = callbacks.onSetLoopA,
            colors = androidx.compose.material3.ButtonDefaults.textButtonColors(
                contentColor = buttonColor,
            ),
        ) {
            Text("Set A")
        }
        TextButton(
            onClick = callbacks.onSetLoopB,
            enabled = abLoop.isArmed,
            colors = androidx.compose.material3.ButtonDefaults.textButtonColors(
                contentColor = buttonColor,
            ),
        ) {
            Text("Set B")
        }
        if (abLoop.isActive || abLoop.isArmed) {
            TextButton(
                onClick = callbacks.onClearLoop,
                colors = androidx.compose.material3.ButtonDefaults.textButtonColors(
                    contentColor = buttonColor,
                ),
            ) {
                Text("Clear")
            }
        }
    }
}

/**
 * In-player volume slider (Echo REA §2.4 P9). Sets the music stream
 * volume through [AudioManager] (`STREAM_MUSIC`) like a normal
 * player slider — flag 0, so no system volume UI pops up to fight
 * it; the slider itself is the UI. The value is read when the
 * slider first composes; hardware volume keys move the stream
 * without moving this slider until the next recomposition — the
 * slider is a control, not a meter.
 */
@Composable
fun VolumeSlider(
    iconTint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    sliderColor: Color = MaterialTheme.colorScheme.primary,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val audioManager = remember(context) {
        context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    }
    // Slider haptics (Echo #106): read the provided engine during
    // composition — reading it inside onValueChange would only see
    // the default (disabled) value.
    val haptics = LocalVerieonHaptics.current
    val maxVolume = remember(audioManager) {
        audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
    }
    var volume by remember {
        mutableStateOf(audioManager.getStreamVolume(AudioManager.STREAM_MUSIC))
    }
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Filled.VolumeDown,
            contentDescription = "Volume down",
            tint = iconTint,
            modifier = Modifier.size(24.dp),
        )
        Slider(
            value = volume.coerceIn(0, maxVolume).toFloat(),
            onValueChange = { value ->
                val next = value.roundToInt().coerceIn(0, maxVolume)
                // Slider haptics (Echo #106): one tick per volume step.
                if (next != volume) haptics.sliderTick()
                volume = next
                audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, next, 0)
            },
            valueRange = 0f..maxVolume.toFloat(),
            // Discrete steps so the slider lands on whole volume levels.
            steps = (maxVolume - 1).coerceAtLeast(0),
            colors = SliderDefaults.colors(
                thumbColor = sliderColor,
                activeTrackColor = sliderColor,
                inactiveTrackColor = sliderColor.copy(alpha = 0.25f),
            ),
            modifier = Modifier.weight(1f),
        )
        Icon(
            imageVector = Icons.Filled.VolumeUp,
            contentDescription = "Volume up",
            tint = iconTint,
            modifier = Modifier.size(24.dp),
        )
    }
}

// ------------------------------------------------------------------
// Backdrop — the resolved background behind Material / Apple
// ------------------------------------------------------------------

/**
 * Blurred artwork without the glass treatment: the blurred copy
 * (cached, downscaled — same blur as Liquid Glass) + the
 * contrast-guard scrim. Used when the backdrop is blurred artwork
 * but Liquid Glass is off or does not apply (Apple never gets
 * glass). Falls back to plain dark until the blur loads.
 */
@Composable
private fun BlurredArtworkBackdrop(
    artworkUrl: String?,
    intensity: LiquidGlassIntensity,
    scrimAlpha: Float,
    modifier: Modifier = Modifier,
) {
    val blurred = rememberBlurredArtwork(artworkUrl, intensity)
    Box(modifier = modifier.fillMaxSize()) {
        if (blurred != null) {
            Image(
                bitmap = blurred.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFF121212)),
            )
        }
        if (scrimAlpha > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = scrimAlpha)),
            )
        }
    }
}

/**
 * The backdrop behind Material / Apple, resolved from
 * [resolvePlayerBackdrop]. Full-art never calls this — it draws
 * its own full-screen artwork.
 *
 * - BLURRED_ARTWORK + glass → the Liquid Glass background (blur +
 *   tint + gloss + scrim); without glass, the plain blurred image.
 * - GRADIENT → the 2.1b artwork-tinted vertical gradient (plain
 *   dark when Ambient Mode is off).
 * - PLAIN → plain dark theme background.
 */
@Composable
fun PlayerBackdrop(
    state: PlayerStyleState,
    useGlassBackdrop: Boolean,
    modifier: Modifier = Modifier,
) {
    when (state.backdrop) {
        PlayerBackdrop.ARTWORK_FULLSCREEN -> {
            // Defensive: Material / Apple never resolve to this.
            Box(
                modifier = modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background),
            )
        }
        PlayerBackdrop.BLURRED_ARTWORK -> {
            if (useGlassBackdrop && state.glassEnabled) {
                LiquidGlassBackground(
                    artworkUrl = state.hiresArtworkUrl,
                    tint = state.glassTint,
                    intensity = state.glassIntensity,
                    scrimAlpha = state.scrimAlpha,
                    modifier = modifier,
                )
            } else {
                BlurredArtworkBackdrop(
                    artworkUrl = state.hiresArtworkUrl,
                    intensity = state.glassIntensity,
                    scrimAlpha = state.scrimAlpha,
                    modifier = modifier,
                )
            }
        }
        PlayerBackdrop.GRADIENT -> {
            // Song-colour gradient, always on (Ambient Mode retired).
            Box(
                modifier = modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                state.artColor.copy(alpha = 0.30f),
                                MaterialTheme.colorScheme.background,
                            ),
                        ),
                    ),
            )
        }
        PlayerBackdrop.PLAIN -> {
            Box(
                modifier = modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background),
            )
        }
    }
}

/** Artwork card size for Material / Apple (Full-art is full-screen). */
private fun artworkSizeFor(
    size: ArtworkSize,
    maxWidth: androidx.compose.ui.unit.Dp,
    maxHeight: androidx.compose.ui.unit.Dp,
): androidx.compose.ui.unit.Dp =
    when (size) {
        ArtworkSize.LARGE -> minOf(maxWidth * 0.92f, maxHeight * 0.40f, 340.dp)
        ArtworkSize.SMALL -> minOf(maxWidth * 0.60f, maxHeight * 0.28f, 220.dp)
    }

// ------------------------------------------------------------------
// Material style — the look the app already had, preserved as-is
// ------------------------------------------------------------------

/**
 * Material style: the current Now Playing look, moved here verbatim
 * from [NowPlayingScreen] (Liquid Glass + Ambient colours, the
 * artwork glow, the glass controls card). The 2.1b layout fix is
 * kept: a [BoxWithConstraints] sizes the artwork from the space
 * actually available (at most 40% of the height, 340 dp), and the
 * artwork sits in a `weight(1f)` box that absorbs all slack — so
 * the seek bar, transport row, action row and quality caption are
 * always laid out on one screen, nothing below the fold. The only
 * changes from the old body are the style-driven ones: the top row
 * gains the style switch button, the artwork honours the size /
 * hide / crop / corner-radius settings, and the backdrop + glass
 * card follow [PlayerStyleState.backdrop] (blurred artwork /
 * gradient / minimal) instead of assuming glass.
 */
@Composable
fun MaterialPlayerStyle(
    state: PlayerStyleState,
    callbacks: PlayerStyleCallbacks,
    modifier: Modifier = Modifier,
) {
    val track = state.track
    var sliderPosition by remember { mutableStateOf<Float?>(null) }
    var artworkUrl by remember(track.videoId, track.thumbnailUrl) {
        mutableStateOf(state.hiresArtworkUrl)
    }
    val contentScale = if (state.cropArtwork) ContentScale.Crop else ContentScale.Fit
    val cornerShape = RoundedCornerShape(state.cornerRadius.dp.dp)
    // The glass controls card stays off on a minimal backdrop —
    // minimal means minimal.
    val glassCardEnabled = state.glassEnabled && state.backdrop != PlayerBackdrop.PLAIN

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        PlayerBackdrop(state = state, useGlassBackdrop = true)
        val artSize = artworkSizeFor(state.artworkSize, maxWidth, maxHeight)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp)
                .padding(top = 8.dp, bottom = 16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = callbacks.onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                    )
                }
                Text(
                    text = "Now Playing",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Center,
                )
                // Spacer the size of the back button, so the title
                // stays centred. (The palette style-switch button
                // is removed: the skin now drives the player, 30 Nov
                // 2026 — there is no style to switch to in-player.)
                Spacer(modifier = Modifier.size(48.dp))
            }

            // Artwork + ambient glow (Ambient Mode only — off means
            // plain artwork on the backdrop). This box takes all
            // leftover space; when the screen is short it shrinks
            // instead of pushing the controls down.
            if (!state.hideThumbnail) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        // Appearance core (#62–63): swipe the artwork
                        // to skip tracks, at the chosen sensitivity.
                        .swipeToSkip(
                            enabled = state.swipeThumbnail,
                            sensitivity = state.swipeSensitivity,
                            onNext = callbacks.onNext,
                            onPrevious = callbacks.onPrevious,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    // Song-colour glow, always on (Ambient Mode retired).
                    Box(
                        modifier = Modifier
                            .size(artSize * 1.18f)
                            .background(
                                Brush.radialGradient(
                                    colors = listOf(
                                        state.artColor.copy(alpha = 0.55f),
                                        Color.Transparent,
                                    ),
                                ),
                                shape = CircleShape,
                            ),
                    )
                    Box(modifier = Modifier.size(artSize)) {
                        AsyncImage(
                            model = artworkUrl,
                            contentDescription = "Album artwork for ${track.title}",
                            contentScale = contentScale,
                            onError = {
                                ArtworkUrls.fallbackArtworkUrl(artworkUrl)?.let { fallback ->
                                    if (fallback != artworkUrl) artworkUrl = fallback
                                }
                            },
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(cornerShape),
                        )
                        // Appearance core (#64): animated canvas bars
                        // dancing at the bottom of the artwork.
                        if (state.canvasThumbnail) {
                            CanvasThumbnailOverlay(
                                isPlaying = state.isPlaying,
                                color = state.artColor,
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .fillMaxWidth()
                                    .height(56.dp),
                            )
                        }
                    }
                }
            } else {
                // Hide-thumbnail minimal mode: text + controls only.
                Spacer(modifier = Modifier.weight(1f))
            }

            // Title / artist / album + like, on one row.
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.Bold,
                        ),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = track.artist,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (!track.album.isNullOrBlank()) {
                        Text(
                            text = track.album,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                LikeButtonWithBurst(
                    isLiked = state.isLiked,
                    artColor = state.artColor,
                    onToggleLike = callbacks.onToggleLike,
                )
            }

            PlaybackErrorBlock(
                state = state,
                callbacks = callbacks,
                messageColor = MaterialTheme.colorScheme.error,
            )

            Spacer(modifier = Modifier.height(12.dp))

            SeekBarSection(
                positionMs = state.positionMs,
                durationMs = state.durationMs,
                sliderPosition = sliderPosition,
                onSliderChange = { sliderPosition = it },
                onSeekFinished = {
                    sliderPosition?.let { callbacks.onSeekTo(it.toLong()) }
                    sliderPosition = null
                },
                artColor = state.artColor,
                // Appearance core (#52–55): slider style, squiggly
                // track, hide-the-slider.
                style = state.sliderStyle,
                squiggly = state.squigglySlider,
                hidden = state.hidePlayerSlider,
            )

            AbLoopRow(abLoop = state.abLoop, callbacks = callbacks)

            state.codecLabel?.let { label ->
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            // Transport + actions sit on one surface: a layered
            // translucent glass card when Liquid Glass is on, a plain
            // container when it is off or degraded.
            GlassControlsCard(
                enabled = glassCardEnabled,
                tint = state.glassTint,
                intensity = state.glassIntensity,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = if (glassCardEnabled) 8.dp else 0.dp),
                ) {
                    TransportControls(
                        isPlaying = state.isPlaying,
                        shuffleEnabled = state.shuffleEnabled,
                        repeatMode = state.repeatMode,
                        artColor = state.artColor,
                        onArtColor = state.onArtColor,
                        onTogglePlayPause = callbacks.onTogglePlayPause,
                        onNext = callbacks.onNext,
                        onPrevious = callbacks.onPrevious,
                        onToggleShuffle = callbacks.onToggleShuffle,
                        onCycleRepeatMode = callbacks.onCycleRepeatMode,
                        // Appearance core (#51 + #54): button colour
                        // treatment + wavy play/pause.
                        buttonsStyle = state.buttonsStyle,
                        wavyPlayPause = state.wavyPlayPause,
                        showSeekButtons = state.showSeekButtons,
                        onSeekBack10 = callbacks.onSeekBack10,
                        onSeekForward10 = callbacks.onSeekForward10,
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    PlayerActionsRow(
                        callbacks = callbacks,
                        downloadState = state.downloadState,
                        // Appearance core (#69): Comments action.
                        videoId = state.track.videoId,
                        showComment = state.showCommentButton,
                        showLyrics = state.showLyrics,
                    )

                    if (state.showVolumeSlider) {
                        Spacer(modifier = Modifier.height(8.dp))
                        VolumeSlider(
                            sliderColor = state.artColor,
                            modifier = Modifier.padding(horizontal = 8.dp),
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = when (state.audioQuality) {
                    AudioQuality.HIGH -> "Best quality • up to ~160 kbps Opus"
                    AudioQuality.AUTO -> "Auto quality • best unless Data saver is on"
                    AudioQuality.BEST -> "Best available • up to ~256 kbps"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

// ------------------------------------------------------------------
// Full-art style — artwork as the full-screen background (Echo parity)
// ------------------------------------------------------------------

/**
 * Full-art style: the artwork fills the screen edge-to-edge (the
 * hi-res URL from 2.3d — never the 60 px thumb), with a subtle dark
 * gradient at the bottom for control readability. The gradient is
 * tinted from the artwork when Ambient Mode is on. Big transport
 * controls, volume slider, queue / lyrics / timer / EQ row, and
 * title/artist overlaid on the photo.
 *
 * Deliberately NOT copied from Echo: no "Video" tab, no "Music
 * Flow" tab — Verieon is audio-only; only the full-art look and
 * layout are the reference.
 */
@Composable
fun FullArtPlayerStyle(
    state: PlayerStyleState,
    callbacks: PlayerStyleCallbacks,
    modifier: Modifier = Modifier,
) {
    val track = state.track
    var sliderPosition by remember { mutableStateOf<Float?>(null) }
    var artworkUrl by remember(track.videoId, track.thumbnailUrl) {
        mutableStateOf(state.hiresArtworkUrl)
    }
    val white = Color.White
    val dimWhite = Color.White.copy(alpha = 0.85f)
    val faintWhite = Color.White.copy(alpha = 0.70f)
    // Bottom gradient: transparent at the top, song-tinted in the
    // middle (always on — Ambient Mode retired), near-black at the bottom.
    val bottomGradient = Brush.verticalGradient(
        0.0f to Color.Transparent,
        0.45f to Color.Transparent,
        0.68f to state.artColor.copy(alpha = 0.30f),
        1.0f to Color.Black.copy(alpha = 0.88f),
    )

    Box(
        // Appearance core (#62–63): the artwork IS the background
        // here, so the whole screen is the swipe surface.
        modifier = modifier
            .fillMaxSize()
            .swipeToSkip(
                enabled = state.swipeThumbnail,
                sensitivity = state.swipeSensitivity,
                onNext = callbacks.onNext,
                onPrevious = callbacks.onPrevious,
            ),
    ) {
        if (artworkUrl != null) {
            AsyncImage(
                model = artworkUrl,
                contentDescription = "Album artwork for ${track.title}",
                contentScale = ContentScale.Crop,
                onError = {
                    ArtworkUrls.fallbackArtworkUrl(artworkUrl)?.let { fallback ->
                        if (fallback != artworkUrl) artworkUrl = fallback
                    }
                },
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFF121212)),
            )
        }
        // Top shade so the top row stays readable over bright art.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(120.dp)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.Black.copy(alpha = 0.45f),
                            Color.Transparent,
                        ),
                    ),
                ),
        )
        // Bottom gradient for control readability.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(bottomGradient),
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp)
                .padding(top = 8.dp, bottom = 16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = callbacks.onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = white,
                    )
                }
                Text(
                    text = "Now Playing",
                    style = MaterialTheme.typography.titleMedium,
                    color = white,
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Center,
                )
                // Spacer the size of the back button — see above.
                Spacer(modifier = Modifier.size(48.dp))
            }

            Spacer(modifier = Modifier.weight(1f))

            Text(
                text = track.title,
                style = MaterialTheme.typography.titleLarge.copy(
                    fontWeight = FontWeight.Bold,
                ),
                color = white,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = track.artist,
                style = MaterialTheme.typography.bodyLarge,
                color = dimWhite,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!track.album.isNullOrBlank()) {
                Text(
                    text = track.album,
                    style = MaterialTheme.typography.bodyMedium,
                    color = faintWhite,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            PlaybackErrorBlock(
                state = state,
                callbacks = callbacks,
                messageColor = Color(0xFFFF8A80),
            )

            Spacer(modifier = Modifier.height(12.dp))

            SeekBarSection(
                positionMs = state.positionMs,
                durationMs = state.durationMs,
                sliderPosition = sliderPosition,
                onSliderChange = { sliderPosition = it },
                onSeekFinished = {
                    sliderPosition?.let { callbacks.onSeekTo(it.toLong()) }
                    sliderPosition = null
                },
                // White thumb/track: the art colour can be anything,
                // white always reads on the dark gradient.
                artColor = white,
                // Appearance core (#52–55).
                style = state.sliderStyle,
                squiggly = state.squigglySlider,
                hidden = state.hidePlayerSlider,
                inactiveColor = white.copy(alpha = 0.25f),
            )

            AbLoopRow(
                abLoop = state.abLoop,
                callbacks = callbacks,
                textColor = faintWhite,
                buttonColor = white,
            )

            if (state.showVolumeSlider) {
                Spacer(modifier = Modifier.height(4.dp))
                VolumeSlider(iconTint = white, sliderColor = white)
            }

            Spacer(modifier = Modifier.height(8.dp))

            LargeTransportControls(
                isPlaying = state.isPlaying,
                shuffleEnabled = state.shuffleEnabled,
                repeatMode = state.repeatMode,
                onTogglePlayPause = callbacks.onTogglePlayPause,
                onNext = callbacks.onNext,
                onPrevious = callbacks.onPrevious,
                onToggleShuffle = callbacks.onToggleShuffle,
                onCycleRepeatMode = callbacks.onCycleRepeatMode,
                // Appearance core (#51 + #54).
                buttonsStyle = state.buttonsStyle,
                wavyPlayPause = state.wavyPlayPause,
                artColor = state.artColor,
                showSeekButtons = state.showSeekButtons,
                onSeekBack10 = callbacks.onSeekBack10,
                onSeekForward10 = callbacks.onSeekForward10,
            )

            Spacer(modifier = Modifier.height(12.dp))

            PlayerActionsRow(
                callbacks = callbacks,
                downloadState = state.downloadState,
                tint = white,
                labelColor = faintWhite,
                // Appearance core (#69).
                videoId = state.track.videoId,
                showComment = state.showCommentButton,
                showLyrics = state.showLyrics,
            )

            state.codecLabel?.let { label ->
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodySmall,
                    color = faintWhite,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

/**
 * Big transport row for Full-art: larger play button (84 dp white
 * disc, black icon) and larger prev/next than [TransportControls].
 * Same icons, same content descriptions, same callbacks.
 */
@Composable
private fun LargeTransportControls(
    isPlaying: Boolean,
    shuffleEnabled: Boolean,
    repeatMode: RepeatMode,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeatMode: () -> Unit,
    modifier: Modifier = Modifier,
    // Appearance core (#51 + #54): PRIMARY re-tints the white disc
    // with the song colour; TERTIARY re-tints it to the theme
    // tertiary; DEFAULT keeps the white disc. Wavy animates the icon.
    buttonsStyle: PlayerButtonsStyle = PlayerButtonsStyle.DEFAULT,
    wavyPlayPause: Boolean = true,
    artColor: Color = Color.White,
    /** Fix/player-audio (#159): show the 10-second seek buttons below the transport row. */
    showSeekButtons: Boolean = false,
    onSeekBack10: () -> Unit = {},
    onSeekForward10: () -> Unit = {},
) {
    val discColor = when (buttonsStyle) {
        PlayerButtonsStyle.PRIMARY -> artColor
        PlayerButtonsStyle.TERTIARY -> MaterialTheme.colorScheme.tertiary
        PlayerButtonsStyle.DEFAULT -> Color.White
    }
    val discIconTint = when (buttonsStyle) {
        PlayerButtonsStyle.PRIMARY -> onArtworkColor(artColor)
        PlayerButtonsStyle.TERTIARY -> Color.White
        PlayerButtonsStyle.DEFAULT -> Color.Black
    }
    val sideTint = Color.White
    val sideDimTint = Color.White.copy(alpha = 0.55f)
    Column(modifier = modifier.fillMaxWidth()) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(
            onClick = onToggleShuffle,
            modifier = Modifier.size(52.dp),
        ) {
            Icon(
                imageVector = Icons.Filled.Shuffle,
                contentDescription = if (shuffleEnabled) "Shuffle on" else "Shuffle off",
                tint = if (shuffleEnabled) {
                    sideTint
                } else {
                    sideDimTint
                },
                modifier = Modifier.size(30.dp),
            )
        }
        IconButton(
            onClick = onPrevious,
            modifier = Modifier.size(64.dp),
        ) {
            Icon(
                imageVector = Icons.Filled.SkipPrevious,
                contentDescription = "Previous",
                tint = sideTint,
                modifier = Modifier.size(46.dp),
            )
        }
        Surface(
            color = discColor,
            shape = CircleShape,
            modifier = Modifier.size(84.dp),
        ) {
            IconButton(
                onClick = onTogglePlayPause,
                modifier = Modifier.fillMaxSize(),
            ) {
                WavyPlayPauseIcon(
                    isPlaying = isPlaying,
                    wavy = wavyPlayPause,
                    tint = discIconTint,
                    size = 50.dp,
                )
            }
        }
        IconButton(
            onClick = onNext,
            modifier = Modifier.size(64.dp),
        ) {
            Icon(
                imageVector = Icons.Filled.SkipNext,
                contentDescription = "Next",
                tint = sideTint,
                modifier = Modifier.size(46.dp),
            )
        }
        IconButton(
            onClick = onCycleRepeatMode,
            modifier = Modifier.size(52.dp),
        ) {
            Icon(
                imageVector = when (repeatMode) {
                    RepeatMode.ONE -> Icons.Filled.RepeatOne
                    else -> Icons.Filled.Repeat
                },
                contentDescription = when (repeatMode) {
                    RepeatMode.OFF -> "Repeat off"
                    RepeatMode.ONE -> "Repeat one"
                    RepeatMode.ALL -> "Repeat all"
                },
                tint = if (repeatMode == RepeatMode.OFF) {
                    sideDimTint
                } else {
                    sideTint
                },
                modifier = Modifier.size(30.dp),
            )
        }
    }
        // Fix/player-audio (#159): the 10-second seek buttons sit
        // below the transport row when the setting is on.
        if (showSeekButtons) {
            SeekStepButtonsRow(
                onSeekBack10 = onSeekBack10,
                onSeekForward10 = onSeekForward10,
                tint = Color.White,
            )
        }
    }
}

// ------------------------------------------------------------------
// Apple style — clean Apple-Music-like layout, no glass, no slider
// ------------------------------------------------------------------

/**
 * Apple style: a cleaner Apple-Music-like layout, distinct from
 * Material — large artwork card with a soft shadow, title/artist
 * centred below it, seek bar and controls below, no glass, no glow,
 * no volume slider (Echo parity: the slider is hidden on
 * Apple-style). The backdrop still follows `player_background`,
 * but the blurred-artwork backdrop is the plain blur, never the
 * glass treatment.
 */
@Composable
fun ApplePlayerStyle(
    state: PlayerStyleState,
    callbacks: PlayerStyleCallbacks,
    modifier: Modifier = Modifier,
) {
    val track = state.track
    var sliderPosition by remember { mutableStateOf<Float?>(null) }
    var artworkUrl by remember(track.videoId, track.thumbnailUrl) {
        mutableStateOf(state.hiresArtworkUrl)
    }
    val contentScale = if (state.cropArtwork) ContentScale.Crop else ContentScale.Fit
    val cornerShape = RoundedCornerShape(state.cornerRadius.dp.dp)

    Box(modifier = modifier.fillMaxSize()) {
        PlayerBackdrop(state = state, useGlassBackdrop = false)

        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val artSize = artworkSizeFor(state.artworkSize, maxWidth, maxHeight)

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 20.dp)
                    .padding(top = 8.dp, bottom = 16.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = callbacks.onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                        )
                    }
                    Text(
                        text = "Now Playing",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f),
                        textAlign = TextAlign.Center,
                    )
                    // Spacer the size of the back button — see above.
                    Spacer(modifier = Modifier.size(48.dp))
                }

                // Large artwork card with a soft shadow. The box
                // takes all leftover space; when the screen is short
                // it shrinks instead of pushing the controls down.
                if (!state.hideThumbnail) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            // Appearance core (#62–63): swipe the
                            // artwork to skip tracks.
                            .swipeToSkip(
                                enabled = state.swipeThumbnail,
                                sensitivity = state.swipeSensitivity,
                                onNext = callbacks.onNext,
                                onPrevious = callbacks.onPrevious,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(modifier = Modifier.size(artSize)) {
                            AsyncImage(
                                model = artworkUrl,
                                contentDescription = "Album artwork for ${track.title}",
                                contentScale = contentScale,
                                onError = {
                                    ArtworkUrls.fallbackArtworkUrl(artworkUrl)?.let { fallback ->
                                        if (fallback != artworkUrl) artworkUrl = fallback
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxSize()
                                    .shadow(8.dp, cornerShape)
                                    .clip(cornerShape),
                            )
                            // Appearance core (#64): animated canvas.
                            if (state.canvasThumbnail) {
                                CanvasThumbnailOverlay(
                                    isPlaying = state.isPlaying,
                                    color = state.artColor,
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .fillMaxWidth()
                                        .height(56.dp),
                                )
                            }
                        }
                    }
                } else {
                    // Hide-thumbnail minimal mode: text + controls only.
                    Spacer(modifier = Modifier.weight(1f))
                }

                // Title / artist / album, centred, with like at the side.
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = track.title,
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontWeight = FontWeight.Bold,
                            ),
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = track.artist,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (!track.album.isNullOrBlank()) {
                            Text(
                                text = track.album,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    LikeButtonWithBurst(
                        isLiked = state.isLiked,
                        artColor = state.artColor,
                        onToggleLike = callbacks.onToggleLike,
                    )
                }

                PlaybackErrorBlock(
                    state = state,
                    callbacks = callbacks,
                    messageColor = MaterialTheme.colorScheme.error,
                )

                Spacer(modifier = Modifier.height(12.dp))

                SeekBarSection(
                    positionMs = state.positionMs,
                    durationMs = state.durationMs,
                    sliderPosition = sliderPosition,
                    onSliderChange = { sliderPosition = it },
                    onSeekFinished = {
                        sliderPosition?.let { callbacks.onSeekTo(it.toLong()) }
                        sliderPosition = null
                    },
                    artColor = state.artColor,
                    // Appearance core (#52–55).
                    style = state.sliderStyle,
                    squiggly = state.squigglySlider,
                    hidden = state.hidePlayerSlider,
                )

                AbLoopRow(abLoop = state.abLoop, callbacks = callbacks)

                Spacer(modifier = Modifier.height(4.dp))

                TransportControls(
                    isPlaying = state.isPlaying,
                    shuffleEnabled = state.shuffleEnabled,
                    repeatMode = state.repeatMode,
                    artColor = state.artColor,
                    onArtColor = state.onArtColor,
                    onTogglePlayPause = callbacks.onTogglePlayPause,
                    onNext = callbacks.onNext,
                    onPrevious = callbacks.onPrevious,
                    onToggleShuffle = callbacks.onToggleShuffle,
                    onCycleRepeatMode = callbacks.onCycleRepeatMode,
                    // Appearance core (#51 + #54).
                    buttonsStyle = state.buttonsStyle,
                    wavyPlayPause = state.wavyPlayPause,
                    showSeekButtons = state.showSeekButtons,
                    onSeekBack10 = callbacks.onSeekBack10,
                    onSeekForward10 = callbacks.onSeekForward10,
                )

                Spacer(modifier = Modifier.height(8.dp))

                PlayerActionsRow(
                    callbacks = callbacks,
                    downloadState = state.downloadState,
                    // Appearance core (#69).
                    videoId = state.track.videoId,
                    showComment = state.showCommentButton,
                    showLyrics = state.showLyrics,
                )

                state.codecLabel?.let { label ->
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = label,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                Spacer(modifier = Modifier.height(4.dp))

                Text(
                    text = when (state.audioQuality) {
                        AudioQuality.HIGH -> "Best quality • up to ~160 kbps Opus"
                        AudioQuality.AUTO -> "Auto quality • best unless Data saver is on"
                        AudioQuality.BEST -> "Best available • up to ~256 kbps"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}
