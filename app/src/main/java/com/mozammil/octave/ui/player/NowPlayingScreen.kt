package com.mozammil.octave.ui.player

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.mozammil.octave.data.innertube.ArtworkUrls
import com.mozammil.octave.data.innertube.displayLabel
import com.mozammil.octave.model.PlayerStyle
import com.mozammil.octave.model.resolvePlayerBackdrop
import com.mozammil.octave.ui.common.SongMenuViewModel
import com.mozammil.octave.ui.common.formatSongMeta

/**
 * Now-playing sheet content — a thin switch over the player style
 * (ARCHITECTURE.md §2/§9.1, user-ordered 30 Nov 2026).
 *
 * Player-as-bottom-sheet slice: this screen is NO LONGER a nav
 * route. MainActivity hosts it inside a full-height
 * `ModalBottomSheet`; [onBack] collapses that sheet (the in-player
 * back arrow animates the sheet closed, system Back / drag-down /
 * scrim dismiss it) — it never pops the nav stack and never exits
 * the app. Everything else is unchanged: the three style
 * composables, the shared sheets (queue / lyrics / karaoke /
 * Timer / EQ) and every callback work exactly as they did on the
 * old `player` route.
 *
 * This screen owns the shared pieces only: playback + style state,
 * the hi-res artwork URL (Slice 2.3d), the artwork-driven colours
 * (Ambient Mode, 2.1b/2.1c), the Liquid Glass gates (2.1e), and the
 * queue / lyrics / karaoke / timer / EQ sheets. The three layouts
 * live in [PlayerStyles] as their own composables
 * ([MaterialPlayerStyle], [FullArtPlayerStyle], [ApplePlayerStyle]),
 * each taking the same [PlayerStyleState] + [PlayerStyleCallbacks]
 * — so the post-2.6 player-as-bottom-sheet slice can reuse them
 * without touching this screen.
 *
 * The Timer / EQ entries in every style call the same callbacks
 * Slice 2.5 wired ([SleepTimerSheet] / [EqualizerSheet] below), so
 * all three styles get the real sheets, not placeholders.
 *
 * The Download button in the action row (all three styles) reuses
 * [SongMenuViewModel.downloadAction] — the exact call the song menu
 * makes — so there is one download path, not two.
 *
 * Material is the default style and preserves the old look exactly
 * (Liquid Glass + Ambient colours, the 2.1b layout fix that keeps
 * the transport controls on one screen).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NowPlayingScreen(
    viewModel: PlayerViewModel = hiltViewModel(),
    styleViewModel: PlayerStyleViewModel = hiltViewModel(),
    songMenuViewModel: SongMenuViewModel = hiltViewModel(),
    onBack: () -> Unit,
) {
    val currentTrack by viewModel.currentTrack.collectAsState()
    val isPlaying by viewModel.isPlaying.collectAsState()
    val positionMs by viewModel.positionMs.collectAsState()
    val durationMs by viewModel.durationMs.collectAsState()
    val queue by viewModel.queue.collectAsState()
    val currentIndex by viewModel.currentIndex.collectAsState()
    val error by viewModel.error.collectAsState()
    val isLiked by viewModel.isLiked.collectAsState()
    val audioQuality by viewModel.audioQuality.collectAsState()
    val shuffleEnabled by viewModel.shuffleEnabled.collectAsState()
    val repeatMode by viewModel.repeatMode.collectAsState()
    val currentStream by viewModel.currentStream.collectAsState()
    val ambientMode by viewModel.ambientMode.collectAsState()
    val showCodec by viewModel.showCodec.collectAsState()
    val liquidGlass by viewModel.liquidGlass.collectAsState()
    val glassIntensity by viewModel.liquidGlassIntensity.collectAsState()
    val tintFromArtwork by viewModel.liquidGlassTintFromArtwork.collectAsState()
    // Slice 2.5: A-B loop points + playback speed (badge when ≠ 1×).
    val abLoop by viewModel.abLoop.collectAsState()
    val playbackSpeed by viewModel.playbackSpeed.collectAsState()

    // Player style settings (PlayerStyleViewModel).
    val playerStyle by styleViewModel.playerStyle.collectAsState()
    val playerBackground by styleViewModel.playerBackground.collectAsState()
    val artworkSize by styleViewModel.artworkSize.collectAsState()
    val hideThumbnail by styleViewModel.hideThumbnail.collectAsState()
    val cropArtwork by styleViewModel.cropArtwork.collectAsState()
    val cornerRadius by styleViewModel.artworkCornerRadius.collectAsState()
    val showVolumeSlider by styleViewModel.showVolumeSlider.collectAsState()

    var showQueueSheet by remember { mutableStateOf(false) }
    // Lyrics sheet (Slice 2.4) + karaoke view. Timer / EQ open the
    // real Slice 2.5 sheets (sleep timer + alarm, full equalizer).
    // Starts closed: the ONLY opener is the Lyrics action
    // (onOpenLyrics below). No LaunchedEffect or default-true state
    // opens it — a sheet over the player means the user tapped
    // Lyrics. It dismisses by drag-down / tap-outside through
    // onDismissRequest, and its state is hoisted (lyricsSheetState)
    // so a dismiss is never fighting a freshly remembered state.
    var showLyricsSheet by remember { mutableStateOf(false) }
    val lyricsSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var showKaraoke by remember { mutableStateOf(false) }
    var showTimerSheet by remember { mutableStateOf(false) }
    var showEqSheet by remember { mutableStateOf(false) }

    val track = currentTrack
    if (track == null) {
        // Empty state: nothing has been played yet.
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp, vertical = 8.dp),
        ) {
            IconButton(onClick = onBack, modifier = Modifier.align(Alignment.Start)) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                )
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "Nothing playing — search for a song to start.",
                    style = MaterialTheme.typography.bodyLarge,
                    textAlign = TextAlign.Center,
                )
            }
        }
        return
    }

    // Download state for the Download button in the action row
    // (Slice 2.3): the SAME flow the song menu reads
    // (SongMenuViewModel.downloadState) — null = never downloaded.
    val downloadFlow = remember(track.videoId) {
        songMenuViewModel.downloadState(track.videoId)
    }
    val downloadState by downloadFlow.collectAsState(initial = null)

    // Slice 2.3d — hi-res artwork for the big card + glass backdrop.
    // The search thumb is usually only 60–120 px; the same image
    // serves at 540 px (googleusercontent rewrite, verified live)
    // and i.ytimg serves 1280x720 (maxresdefault). Small rows keep
    // the small thumbs — only the big surfaces upgrade.
    val hiresArtworkUrl = remember(track.videoId, track.thumbnailUrl) {
        ArtworkUrls.highResArtworkUrl(track.thumbnailUrl, track.videoId)
    }

    // Artwork-driven colours (glow + play button). Falls back to the
    // theme primary while the art loads or when there is no art.
    // Slice 2.1c: when Ambient Mode is OFF, the player uses the
    // default dark-theme colours — no artwork tint, no glow. The
    // colours adapt within the dark theme only, never a light
    // background. The artwork colour itself animates smoothly on
    // track change (see rememberArtworkColor).
    val defaultAccent = MaterialTheme.colorScheme.primary
    val rawArtColor = rememberArtworkColor(
        // Same hi-res URL the card displays, so Coil serves one
        // cached image for both the art and its colours.
        url = hiresArtworkUrl,
        default = defaultAccent,
    )
    val artColor = if (ambientMode) rawArtColor else defaultAccent
    val onArtColor = onArtworkColor(artColor)

    // Liquid Glass (Slice 2.1e): on by setting, off on low-RAM
    // devices and when the system asks for reduced transparency —
    // both degrade to the resolved backdrop below, no jank, no blur
    // work. The tint comes from the artwork only when Ambient Mode
    // supplies the colours and tint is on; otherwise neutral glass.
    val context = LocalContext.current
    val glassEnabled = liquidGlass &&
        !isLowRamDevice(context) &&
        !reduceTransparencyRequested(context)
    val glassTint = if (ambientMode && tintFromArtwork) {
        artColor
    } else {
        NEUTRAL_GLASS_TINT
    }
    // Contrast guard (beat-echo T10/C4): the scrim alpha that
    // brings white text over the tinted backdrop up to 4.5:1.
    // Recomputed only when the tint or intensity changes.
    val scrimAlpha = remember(glassTint, glassIntensity) {
        scrimAlphaForContrast(glassBackdropArgb(glassTint, glassIntensity))
    }

    // Resolved stream (Slice 2.1c, `show_codec`, default ON):
    // e.g. "Opus 251 · ~160 kbps". Null while the stream is still
    // resolving or when the setting is off. Slice 2.5 adds the speed
    // badge when the speed is not 1×.
    val codecLabel = if (showCodec) {
        currentStream?.let { stream ->
            val speedBadge = if (playbackSpeed != 1.0f) {
                " · ${"%.2f".format(playbackSpeed)}×"
            } else {
                ""
            }
            stream.format.displayLabel() + speedBadge
        }
    } else {
        null
    }

    val styleState = PlayerStyleState(
        track = track,
        isPlaying = isPlaying,
        positionMs = positionMs,
        durationMs = durationMs,
        isLiked = isLiked,
        downloadState = downloadState,
        shuffleEnabled = shuffleEnabled,
        repeatMode = repeatMode,
        error = error,
        audioQuality = audioQuality,
        playbackSpeed = playbackSpeed,
        abLoop = abLoop,
        codecLabel = codecLabel,
        artColor = artColor,
        onArtColor = onArtColor,
        ambientMode = ambientMode,
        hiresArtworkUrl = hiresArtworkUrl,
        backdrop = resolvePlayerBackdrop(playerStyle, playerBackground),
        glassEnabled = glassEnabled,
        glassTint = glassTint,
        glassIntensity = glassIntensity,
        scrimAlpha = scrimAlpha,
        artworkSize = artworkSize,
        hideThumbnail = hideThumbnail,
        cropArtwork = cropArtwork,
        cornerRadius = cornerRadius,
        showVolumeSlider = showVolumeSlider,
    )
    val styleCallbacks = PlayerStyleCallbacks(
        onBack = onBack,
        onTogglePlayPause = { viewModel.togglePlayPause() },
        onNext = { viewModel.next() },
        onPrevious = { viewModel.previous() },
        onToggleShuffle = { viewModel.toggleShuffle() },
        onCycleRepeatMode = { viewModel.cycleRepeatMode() },
        onToggleLike = { viewModel.toggleLike() },
        // Same call the song menu makes — one download path.
        onDownloadAction = { songMenuViewModel.downloadAction(track, downloadState) },
        onSeekTo = { viewModel.seekTo(it) },
        onOpenQueue = { showQueueSheet = true },
        onOpenLyrics = { showLyricsSheet = true },
        onOpenTimer = { showTimerSheet = true },
        onOpenEq = { showEqSheet = true },
        onSetLoopA = { viewModel.setLoopPointA() },
        onSetLoopB = { viewModel.setLoopPointB() },
        onClearLoop = { viewModel.clearLoop() },
    )

    // The thin switch: one style composable per layout, same state
    // + callbacks. The sheets below stay shared across styles.
    when (playerStyle) {
        PlayerStyle.MATERIAL -> MaterialPlayerStyle(
            state = styleState,
            callbacks = styleCallbacks,
        )
        PlayerStyle.FULL_ART -> FullArtPlayerStyle(
            state = styleState,
            callbacks = styleCallbacks,
        )
        PlayerStyle.APPLE -> ApplePlayerStyle(
            state = styleState,
            callbacks = styleCallbacks,
        )
    }

    if (showQueueSheet) {
        val sheetState = rememberModalBottomSheetState()
        ModalBottomSheet(
            onDismissRequest = { showQueueSheet = false },
            sheetState = sheetState,
        ) {
            Text(
                text = "Up next",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
            )
            // Empty queue, stated plainly instead of a blank sheet:
            // the list fills when a song is started from a list
            // (search / library / album) — the queue itself is built
            // there, this sheet only shows it.
            if (queue.isEmpty()) {
                Text(
                    text = "Nothing queued yet — play a song from search or " +
                        "your library and the next songs will appear here.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                )
            }
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 440.dp)
                    .padding(horizontal = 20.dp),
            ) {
                itemsIndexed(queue) { index, queuedTrack ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                viewModel.playQueue(queue, index)
                                showQueueSheet = false
                            }
                            .padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        // Hotfix 2.2, Job 8: artist and plays/views on
                        // separate lines — the old single line glued
                        // them ("… & A.M. Turaz219M plays") and chopped
                        // the result mid-word.
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = queuedTrack.title,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (index == currentIndex) {
                                    artColor
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (queuedTrack.artist.isNotBlank()) {
                                Text(
                                    text = queuedTrack.artist,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    // Word-wrapped: a long artist list
                                    // wraps at a word boundary instead
                                    // of being chopped mid-word.
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            val queueMeta = formatSongMeta(queuedTrack)
                            if (queueMeta.isNotBlank()) {
                                Text(
                                    text = queueMeta,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    if (showLyricsSheet) {
        // Hoisted state (declared above) + skipPartiallyExpanded:
        // the sheet opens fully, and one drag down — or a tap
        // outside — dismisses it cleanly, player still underneath.
        ModalBottomSheet(
            onDismissRequest = { showLyricsSheet = false },
            sheetState = lyricsSheetState,
        ) {
            LyricsSheetContent(
                positionMs = positionMs,
                onOpenKaraoke = {
                    showLyricsSheet = false
                    showKaraoke = true
                },
            )
            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    if (showKaraoke) {
        KaraokeDialog(
            positionMs = positionMs,
            onClose = { showKaraoke = false },
        )
    }

    // Slice 2.5 sheets (replacing the old "lands in Slice 2.5"
    // placeholder dialogs).
    if (showTimerSheet) {
        SleepTimerSheet(
            viewModel = viewModel,
            onDismiss = { showTimerSheet = false },
        )
    }

    if (showEqSheet) {
        EqualizerSheet(
            viewModel = viewModel,
            onDismiss = { showEqSheet = false },
        )
    }
}
