package com.mozammil.verieon.ui.player

import android.app.Activity
import android.view.WindowManager
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.mozammil.verieon.data.innertube.ArtworkUrls
import com.mozammil.verieon.data.innertube.displayLabel
import com.mozammil.verieon.model.PlayerStyle
import com.mozammil.verieon.model.resolvePlayerBackdrop
import com.mozammil.verieon.ui.ambient.AmbientPalette
import com.mozammil.verieon.ui.ambient.LocalAmbientStore
import com.mozammil.verieon.ui.haptics.LocalVerieonHaptics
import com.mozammil.verieon.ui.haptics.rememberVerieonHaptics
import com.mozammil.verieon.ui.aurora.AuroraPlayerStyle
import com.mozammil.verieon.ui.aurora.MoodDialViewModel
import com.mozammil.verieon.ui.cassette.CassettePlayerStyle
import com.mozammil.verieon.ui.common.SongMenuViewModel
import com.mozammil.verieon.ui.common.VerieonBottomSheet
import com.mozammil.verieon.ui.common.prefetchNextTrackArtwork
import com.mozammil.verieon.ui.concert.ConcertPlayerStyle
import com.mozammil.verieon.ui.cleanlight.CleanLightPlayerStyle
import com.mozammil.verieon.ui.deck.DeckPlayerStyle
import com.mozammil.verieon.ui.neon.NeonPlayerStyle
import com.mozammil.verieon.ui.frost.FrostPlayerStyle
import com.mozammil.verieon.ui.orbit.OrbitPlayerStyle
import com.mozammil.verieon.ui.ytmusic.YtMusicPlayerStyle
import com.mozammil.verieon.domain.platform.WeatherViewModel
import com.mozammil.verieon.ui.platform.CanvasAnimation
import com.mozammil.verieon.ui.platform.WeatherOverlayPill
import com.mozammil.verieon.model.CanvasStyle
import com.mozammil.verieon.ui.skin.LocalSkin
import com.mozammil.verieon.ui.spotify.SpotifyPlayerStyle
import com.mozammil.verieon.ui.vinyl.VinylPlayerStyle
import com.mozammil.verieon.ui.ringtone.RingtoneTrimmerDialog
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * Now-playing sheet content — a thin switch over the ACTIVE SKIN
 * (ARCHITECTURE.md §2/§9.1, user-ordered 30 Nov 2026: the skin
 * drives the player layout — every skin renders its own player).
 *
 * Player-as-bottom-sheet slice: this screen is NO LONGER a nav
 * route. MainActivity hosts it inside a full-height
 * `ModalBottomSheet`; [onBack] collapses that sheet (the in-player
 * back arrow animates the sheet closed, system Back / drag-down /
 * scrim dismiss it) — it never pops the nav stack and never exits
 * the app. Everything else is unchanged: the ten per-skin player
 * layouts, the shared sheets (queue / lyrics / karaoke /
 * Timer / EQ) and every callback work exactly as they did on the
 * old `player` route.
 *
 * The old three-way `playerStyle` setting (Material / Full-art /
 * Apple) NO LONGER controls the layout — removed 30 Nov 2026 by
 * user order: the active skin picks the player, always. An
 * unknown skin key falls back to the Material layout (the same
 * layout, fixed — no setting picks it). The per-skin layouts live
 * in their skin packages as their own composables
 * ([AuroraPlayerStyle], [OrbitPlayerStyle], …), each taking the
 * same [PlayerStyleState] + [PlayerStyleCallbacks] — so the
 * post-2.6 player-as-bottom-sheet slice can reuse them
 * without touching this screen.
 *
 * This screen owns the shared pieces only: playback + style state,
 * the hi-res artwork URL (Slice 2.3d), the artwork-driven colours
 * (Ambient Mode, 2.1b/2.1c), the Liquid Glass gates (2.1e), and the
 * queue / lyrics / karaoke / timer / EQ sheets. The three shared
 * fallback layouts live in [PlayerStyles] as their own composables
 * ([MaterialPlayerStyle], [FullArtPlayerStyle], [ApplePlayerStyle]),
 * each taking the same [PlayerStyleState] + [PlayerStyleCallbacks]
 * — so the post-2.6 player-as-bottom-sheet slice can reuse them
 * without touching this screen. Only Material is still rendered
 * (as the unknown-skin fallback); Full-art and Apple are kept
 * for the unit-tested backdrop mapping, not for layout choice.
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
    moodDialViewModel: MoodDialViewModel = hiltViewModel(),
    weatherViewModel: WeatherViewModel = hiltViewModel(),
    onBack: () -> Unit,
    /**
     * Music Flow (Dec 2026): the player tab is an action, not a
     * state — tapping it collapses this sheet and opens the Flow
     * route (MainActivity wires the navigation).
     */
    onOpenMusicFlow: () -> Unit = {},
    /**
     * Which tab the sheet opens on (Dec 2026, Videos search tab):
     * a video result opens on the Video tab, everything else on
     * the Song tab. Keyed into `remember`, so a new open
     * re-initialises the tab; a manual tab switch while the sheet
     * is open is untouched (this value does not change then).
     */
    initialTab: PlayerTab = PlayerTab.SONG,
) {
    val currentTrack by viewModel.currentTrack.collectAsState()
    val isPlaying by viewModel.isPlaying.collectAsState()
    val positionMs by viewModel.positionMs.collectAsState()
    val durationMs by viewModel.durationMs.collectAsState()
    val queue by viewModel.queue.collectAsState()
    val currentIndex by viewModel.currentIndex.collectAsState()
    val relatedTracks by viewModel.relatedTracks.collectAsState()
    val aiQueuedIds by viewModel.aiQueuedIds.collectAsState()
    val error by viewModel.error.collectAsState()
    val errorCodeText by viewModel.errorCodeText.collectAsState()
    val isLiked by viewModel.isLiked.collectAsState()
    val audioQuality by viewModel.audioQuality.collectAsState()
    val shuffleEnabled by viewModel.shuffleEnabled.collectAsState()
    val repeatMode by viewModel.repeatMode.collectAsState()
    val queueLocked by viewModel.queueLocked.collectAsState()
    val currentStream by viewModel.currentStream.collectAsState()
    val showCodec by viewModel.showCodec.collectAsState()
    val liquidGlass by viewModel.liquidGlass.collectAsState()
    val glassIntensity by viewModel.liquidGlassIntensity.collectAsState()
    val tintFromArtwork by viewModel.liquidGlassTintFromArtwork.collectAsState()
    // Slice 2.5: A-B loop points + playback speed (badge when ≠ 1×).
    val abLoop by viewModel.abLoop.collectAsState()
    val playbackSpeed by viewModel.playbackSpeed.collectAsState()
    // Music Flow master switch (Dec 2026): the third tab hides when off.
    val musicFlowEnabled by viewModel.musicFlowEnabled.collectAsState()

    // Player backdrop + artwork settings (PlayerStyleViewModel).
    // The layout itself is skin-driven now — there is no
    // playerStyle read here any more (removed 30 Nov 2026).
    val playerBackground by styleViewModel.playerBackground.collectAsState()
    val artworkSize by styleViewModel.artworkSize.collectAsState()
    val hideThumbnail by styleViewModel.hideThumbnail.collectAsState()
    val cropArtwork by styleViewModel.cropArtwork.collectAsState()
    val cornerRadius by styleViewModel.artworkCornerRadius.collectAsState()
    val showVolumeSlider by styleViewModel.showVolumeSlider.collectAsState()
    // Appearance core — player look (Echo §9.5.4, Dec 2026).
    val buttonsStyle by styleViewModel.playerButtonsStyle.collectAsState()
    val sliderStyle by styleViewModel.playerSliderStyle.collectAsState()
    val squigglySlider by styleViewModel.squigglySlider.collectAsState()
    val wavyPlayPause by styleViewModel.wavyPlayPause.collectAsState()
    val hidePlayerSlider by styleViewModel.hidePlayerSlider.collectAsState()
    val swipeThumbnail by styleViewModel.swipeThumbnail.collectAsState()
    val swipeSensitivity by styleViewModel.swipeSensitivity.collectAsState()
    val canvasThumbnail by styleViewModel.canvasThumbnail.collectAsState()
    val showCommentButton by styleViewModel.showCommentButton.collectAsState()
    val playerSwipe by styleViewModel.playerSwipe.collectAsState()

    // Fix/player-audio: 10-second seek buttons (#159), keep-screen-on
    // (#174), AutoMix debug overlay (#140), audio-fallback toast
    // (#178). All default off — the player looks and behaves exactly
    // as before until the user turns one on.
    val showSeekButtons by viewModel.showSeekButtons.collectAsState()
    val keepScreenOn by viewModel.keepScreenOn.collectAsState()
    val automixDebugOverlay by viewModel.automixDebugOverlay.collectAsState()
    val automixDebug by viewModel.automixDebug.collectAsState()
    // fix/features-platform — canvas animation + weather overlay
    // (drawn once here, over every skin — no skin file changes).
    val canvasEnabled by styleViewModel.canvasAnimation.collectAsState()
    val canvasStyle by styleViewModel.canvasStyle.collectAsState()
    val weatherOverlayEnabled by styleViewModel.weatherOverlay.collectAsState()
    val weatherState by weatherViewModel.state.collectAsState()
    // Lyrics entry points (Echo #86–87) + haptics (Echo #101–106):
    // the state carries the flags into every skin, and the haptics
    // engine is provided to the whole player tree so the shared
    // controls (seek bar, lyrics sheet, karaoke) can tick too.
    val lyricsDisplay by styleViewModel.lyricsDisplay.collectAsState()
    val hapticSettings by styleViewModel.hapticSettings.collectAsState()
    val haptics = rememberVerieonHaptics(hapticSettings)

    var showQueueSheet by remember { mutableStateOf(false) }
    // Player tabs (Dec 2026, Echo's Song | Video | Music Flow):
    // SONG is the skin player below, VIDEO swaps in the video
    // surface, MUSIC FLOW is an action (opens the Flow route).
    var playerTab by remember(initialTab) { mutableStateOf(initialTab) }
    // Lyrics sheet (Slice 2.4) + karaoke view. Timer / EQ open the
    // real Slice 2.5 sheets (sleep timer + alarm, full equalizer).
    // Starts closed: the ONLY opener is the Lyrics action
    // (onOpenLyrics below). No LaunchedEffect or default-true state
    // opens it — a sheet over the player means the user tapped
    // Lyrics. It dismisses by drag-down / tap-outside through
    // onDismissRequest. The sheet is the shared VerieonBottomSheet
    // (polish build, 30 Nov 2026) — its state is remembered inside
    // the wrapper, fresh per open, so a dismiss never fights a
    // stale state.
    var showLyricsSheet by remember { mutableStateOf(false) }
    var showKaraoke by remember { mutableStateOf(false) }
    var showTimerSheet by remember { mutableStateOf(false) }
    var showEqSheet by remember { mutableStateOf(false) }
    var showRingtoneDialog by remember { mutableStateOf(false) }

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
    // Redesign Stage 1, fix #2: the big card now asks for 1080 px
    // (heroArtworkUrl) instead of 540 — the source serves 540 px
    // for most thumbs, 1280x720 via maxres; asking for 1080 gets
    // the largest the server will give, never an on-device upscale.
    // Small rows keep the 540 px thumbs — only the big surfaces
    // upgrade.
    val hiresArtworkUrl = remember(track.videoId, track.thumbnailUrl) {
        ArtworkUrls.heroArtworkUrl(track.thumbnailUrl, track.videoId)
    }

    // Artwork-driven colours (glow + play button + every control
    // accent). ALWAYS on, never gated behind a toggle (user order,
    // 30 Nov 2026 — per-song player colours): the colour is the
    // playing song's dominant artwork colour, extracted on-device
    // from the already-loaded Coil bitmap (see rememberArtworkColor).
    // It animates smoothly (600 ms) on track change. While the art
    // is still loading, or when there is no art, the fallback is
    // the SKIN's own accent — never a broken/blank look, never a
    // fixed theme colour. The colours adapt within the dark theme
    // only, never a light background.
    //
    // Redesign Stage 1 — ambient system: this screen publishes the
    // raw artwork colour into AmbientPaletteStore (the existing
    // extraction is reused — no second extractor), and Home + the
    // player glow derive from that store, so the whole app follows
    // the song. The skin's accent tints the published palette
    // (35%), so a skin change visibly shifts the light — but the
    // CONTROL accents below use the pure song colour ([artColor]).
    val skin = LocalSkin.current
    // YTM accent is white: as a loading fallback it washed the
    // player grey (boss screenshot). Its fallback is the red.
    val songFallback = if (skin.key == "youtube_music") {
        Color(0xFFC62828)
    } else {
        Color(skin.accentArgb)
    }
    val rawArtColor = rememberArtworkColor(
        // Same hi-res URL the card displays, so Coil serves one
        // cached image for both the art and its colours.
        url = hiresArtworkUrl,
        default = songFallback,
    )
    val ambientStore = LocalAmbientStore.current
    val context = LocalContext.current
    val reduceMotion = reduceMotionRequested(context)
    val reduceTransparency = reduceTransparencyRequested(context)
    LaunchedEffect(rawArtColor, skin) {
        ambientStore?.publish(
            artworkArgb = rawArtColor.toArgb().toLong() and 0xFFFFFFFFL,
            reduceMotion = reduceMotion,
            reduceTransparency = reduceTransparency,
            skinAccentArgb = skin.accentArgb,
        )
    }
    // The glow reads the published palette back (FALLBACK = plain
    // dark until the first publish lands). Outside the app tree the
    // store is absent and the raw artwork colour is used directly.
    val fallbackPaletteFlow = remember { MutableStateFlow(AmbientPalette.FALLBACK) }
    // The ambient palette (skin-tinted, 35%) is still read back
    // for the Aurora glow ([PlayerStyleState.auroraPalette]); the
    // CONTROL colour is the pure song colour — no gate, no blend.
    val ambientPalette by (ambientStore?.palette ?: fallbackPaletteFlow)
        .collectAsState()
    val artColor = rawArtColor
    val onArtColor = onArtworkColor(artColor)

    // Liquid Glass (Slice 2.1e): on by setting, off on low-RAM
    // devices and when the system asks for reduced transparency —
    // both degrade to the resolved backdrop below, no jank, no blur
    // work. The tint comes from the song colour whenever the
    // "tint from artwork" setting is on; otherwise neutral glass.
    // (Ambient Mode is retired — the song colour is always on.)
    // (`context`, `reduceMotion` and `reduceTransparency` are read
    // above, in the ambient block.)
    val glassEnabled = liquidGlass &&
        !isLowRamDevice(context) &&
        !reduceTransparency
    val glassTint = if (tintFromArtwork) {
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

    // Redesign Stage 1, fix #2: prefetch the NEXT track's hi-res
    // art while the current one plays, so the player never shows a
    // soft frame on a track change. Fire-and-forget; a failed
    // prefetch is harmless.
    val nextTrack = queue.getOrNull(currentIndex + 1)
    LaunchedEffect(nextTrack?.videoId) {
        if (nextTrack != null) {
            prefetchNextTrackArtwork(context, nextTrack.thumbnailUrl, nextTrack.videoId)
        }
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

    // Redesign Stage 2, Aurora: the Mood Dial offset shifts the
    // whole app's ambient palette; the player reads it live.
    val moodOffset by moodDialViewModel.offset.collectAsState()

    // Fix/player-audio (#174): keep the screen awake while the
    // player is open, only while the setting is on. The flag is
    // cleared when the screen leaves composition — the screen never
    // stays awake after the user leaves the player.
    val activity = context as? Activity
    DisposableEffect(keepScreenOn, activity) {
        val window = activity?.window
        if (keepScreenOn) {
            window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    // Fix/player-audio (#178): the player emits a fallback event
    // when a stream falls back to a lower format; the toast only
    // shows while the setting is on — the emission itself is gated
    // in PlayerManager, this collector just displays it.
    LaunchedEffect(Unit) {
        viewModel.fallbackEvent.collect { message ->
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        }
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
        errorCodeText = errorCodeText,
        audioQuality = audioQuality,
        playbackSpeed = playbackSpeed,
        abLoop = abLoop,
        codecLabel = codecLabel,
        artColor = artColor,
        onArtColor = onArtColor,
        hiresArtworkUrl = hiresArtworkUrl,
        backdrop = resolvePlayerBackdrop(PlayerStyle.MATERIAL, playerBackground),
        glassEnabled = glassEnabled,
        glassTint = glassTint,
        glassIntensity = glassIntensity,
        scrimAlpha = scrimAlpha,
        artworkSize = artworkSize,
        hideThumbnail = hideThumbnail,
        cropArtwork = cropArtwork,
        cornerRadius = cornerRadius,
        showVolumeSlider = showVolumeSlider,
        showSeekButtons = showSeekButtons,
        auroraPalette = ambientPalette,
        moodOffset = moodOffset,
        // Redesign Stage 3, Orbit + Deck: the queue and current
        // index, so the Orbit ring dots and the Deck fan can jump
        // to and reorder queue items.
        queue = queue,
        currentIndex = currentIndex,
        relatedTracks = relatedTracks,
        // Appearance core — player look (Echo §9.5.4, Dec 2026).
        buttonsStyle = buttonsStyle,
        sliderStyle = sliderStyle,
        squigglySlider = squigglySlider,
        wavyPlayPause = wavyPlayPause,
        hidePlayerSlider = hidePlayerSlider,
        swipeThumbnail = swipeThumbnail,
        swipeSensitivity = swipeSensitivity,
        canvasThumbnail = canvasThumbnail,
        showCommentButton = showCommentButton,
        showLyrics = lyricsDisplay.showLyrics,
        showLyricsOnPlayer = lyricsDisplay.showOnPlayer,
    )
    val styleCallbacks = PlayerStyleCallbacks(
        onBack = onBack,
        // Click haptics (Echo #103): every transport tap ticks
        // once, through the same callbacks all ten skins share —
        // one wiring point covers every player layout.
        onTogglePlayPause = { haptics.click(); viewModel.togglePlayPause() },
        onNext = { haptics.click(); viewModel.next() },
        onPrevious = { haptics.click(); viewModel.previous() },
        onToggleShuffle = { haptics.click(); viewModel.toggleShuffle() },
        onCycleRepeatMode = { haptics.click(); viewModel.cycleRepeatMode() },
        onToggleLike = { haptics.click(); viewModel.toggleLike() },
        // Same call the song menu makes — one download path.
        onDownloadAction = { songMenuViewModel.downloadAction(track, downloadState) },
        onSeekTo = { viewModel.seekTo(it) },
        // Fix/player-audio (#159/#160): 10-second seek steps,
        // add-up aware inside the ViewModel.
        onSeekBack10 = { viewModel.seekBack10() },
        onSeekForward10 = { viewModel.seekForward10() },
        onOpenQueue = { haptics.click(); showQueueSheet = true },
        onOpenLyrics = { haptics.click(); showLyricsSheet = true },
        onOpenTimer = { haptics.click(); showTimerSheet = true },
        onOpenEq = { haptics.click(); showEqSheet = true },
        onOpenRingtone = { showRingtoneDialog = true },
        onSetLoopA = { viewModel.setLoopPointA() },
        onSetLoopB = { viewModel.setLoopPointB() },
        onClearLoop = { viewModel.clearLoop() },
        onRetryPlayback = { viewModel.retryPlayback() },
        // Redesign Stage 3, Orbit + Deck: the same ViewModel calls
        // the queue sheet already uses — jump / move / remove.
        onPlayQueueAt = { index -> viewModel.playQueue(queue, index) },
        onMoveQueueItem = { from, to -> viewModel.moveQueueItem(from, to) },
        onRemoveQueueItem = { index -> viewModel.removeQueueItem(index) },
        onPlayTrackList = { tracks, index -> viewModel.playQueue(tracks, index) },
    )

    // Player tabs (Dec 2026, Echo's Song | Video | Music Flow):
    // one pill row above the player — the accent follows the
    // playing song (Echo-style, 2 Dec 2026: the whole player
    // takes the song's theme), the radius comes from the active
    // skin. The row stays visible on the Video tab so the user
    // can always switch back to Song.
    // Boss order (17 Dec 2026, later same day): Song | Video |
    // Flow tabs on top in EVERY skin including YouTube Music.
    // YTM accent is white (grey wash), so its selected tab is red.
    PlayerTabRow(
        selected = playerTab,
        musicFlowEnabled = true,
        accent = if (skin.key == "youtube_music") Color(0xFFC62828) else artColor,
        onAccent = if (skin.key == "youtube_music") Color.White else onArtColor,
        surface = Color(skin.surfaceArgb),
        cornerRadiusDp = skin.cardRadiusDp,
        onSelect = { tab ->
            if (tab == PlayerTab.MUSIC_FLOW) {
                onOpenMusicFlow()
            } else {
                playerTab = tab
            }
        },
    )

    // The thin switch: one player composable per SKIN, same state
    // + callbacks. The sheets below stay shared across skins.
    // Every skin renders its own player (Aurora full-screen
    // aurora + Mood Dial + ribbon lyrics; Orbit rings; Deck card
    // fan; Concert stage beams + gold poster + dotted progress;
    // Clean Light minimal pale player; Frost frosted glass;
    // Neon neon frames; Waveform live waveform; Vinyl spinning
    // disc; Cassette tape + reels). An unknown skin key falls
    // back to the fixed Material layout — no setting picks it.
    // The whole tree runs under the haptics provider, so the
    // shared controls (seek bar, lyrics sheet, karaoke) tick too.
    CompositionLocalProvider(LocalVerieonHaptics provides haptics) {
    //
    // fix/features-platform — the switch sits in a Box so the
    // canvas animation + weather overlay can layer over EVERY
    // skin without touching any skin file. The canvas is a plain
    // Canvas (no touch handling), so taps pass straight through
    // to the skin below; the weather pill only renders when real
    // data is available.
    // Appearance core (#78, Dec 2026): player swipe — a horizontal
    // swipe anywhere on the player skips tracks, at the chosen
    // sensitivity. It wraps every skin, so it works in all ten;
    // a skin's own horizontal gesture (Deck's flicks, Orbit's
    // ring) consumes first and wins, and vertical drags (sheet
    // dismiss, column scroll) are never consumed.
    // (Fix/player-audio #140: the Box hosts the AutoMix debug
    // overlay on top of whichever skin renders.)
    Box(modifier = Modifier.fillMaxSize()) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .swipeToSkip(
                enabled = playerSwipe,
                sensitivity = swipeSensitivity,
                onNext = { viewModel.next() },
                onPrevious = { viewModel.previous() },
            ),
    ) {
    // The Video tab replaces the skin player (the tab row above
    // stays): the video surface + its own transport, with the
    // audio handoff owned by VideoTab. It is checked FIRST, as a
    // sibling of the skin dispatch — never stacked with a player.
    // (Hotfix 3: the whole dispatch used to sit inside
    // `if (skin.key == "aurora")`, so every non-Aurora skin
    // rendered no player at all, Aurora fell through to the
    // Material layout, and the Aurora Video tab stacked VideoTab
    // on top of AuroraPlayerStyle.)
    if (playerTab == PlayerTab.VIDEO) {
        VideoTab(
            track = track,
            playerViewModel = viewModel,
            accent = artColor,
            cornerRadiusDp = skin.cardRadiusDp,
            onBackToSong = { playerTab = PlayerTab.SONG },
        )
    } else if (skin.key == "aurora") {
        AuroraPlayerStyle(
            state = styleState,
            callbacks = styleCallbacks,
        )
    } else if (skin.key == "orbit") {
        OrbitPlayerStyle(
            state = styleState,
            callbacks = styleCallbacks,
        )
    } else if (skin.key == "deck") {
        DeckPlayerStyle(
            state = styleState,
            callbacks = styleCallbacks,
        )
    } else if (skin.key == "concert_stage") {
        ConcertPlayerStyle(
            state = styleState,
            callbacks = styleCallbacks,
        )
    } else if (skin.key == "clean_light") {
        CleanLightPlayerStyle(
            state = styleState,
            callbacks = styleCallbacks,
        )
    } else if (skin.key == "frost") {
        FrostPlayerStyle(
            state = styleState,
            callbacks = styleCallbacks,
        )
    } else if (skin.key == "neon_grid") {
        NeonPlayerStyle(
            state = styleState,
            callbacks = styleCallbacks,
        )
    } else if (skin.key == "youtube_music") {
        YtMusicPlayerStyle(
            state = styleState,
            callbacks = styleCallbacks,
        )
    } else if (skin.key == "vinyl_flow") {
        VinylPlayerStyle(
            state = styleState,
            callbacks = styleCallbacks,
        )
    } else if (skin.key == "retro_cassette") {
        CassettePlayerStyle(
            state = styleState,
            callbacks = styleCallbacks,
        )
    } else if (skin.key == "spotify_minimal") {
        // Launch (1 Dec 2026): the 11th skin — the ORIGINAL Spotify
        // Now Playing look in our own code (see ui/spotify/).
        SpotifyPlayerStyle(
            state = styleState,
            callbacks = styleCallbacks,
        )
    } else {
        // Unknown skin key (cannot happen through the switcher —
        // Skin.forKey falls back to Aurora — but a stale stored
        // value must still render something): the fixed Material
        // layout, the same look as before the skin switch.
        MaterialPlayerStyle(
            state = styleState,
            callbacks = styleCallbacks,
        )
    }

        // Fix/player-audio (#140): AutoMix debug overlay — a small
        // readout pinned top-left, only while the setting is on.
        // It states the mode, the fade length actually in use, the
        // honest beat-analysis fallback and how many tracks are
        // preloaded — nothing it shows is estimated or invented.
        if (automixDebugOverlay) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(8.dp)
                    .background(
                        Color.Black.copy(alpha = 0.6f),
                        RoundedCornerShape(8.dp),
                    )
                    .padding(horizontal = 8.dp, vertical = 6.dp),
            ) {
                Text(
                    text = buildString {
                        append("AutoMix: ${automixDebug.mode}")
                        append(" · fade ${automixDebug.durationMs / 1000}s")
                        if (automixDebug.crossfadeActive) append(" · fading")
                        append("\n${automixDebug.fallbackReason}")
                        append("\nPreloaded: ${automixDebug.preloadedCount}")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White,
                )
            }
        }
    }

        // fix/features-platform — canvas animation over the skin
        // (low alpha, playback-driven) + the real-weather pill
        // floating over the top of the artwork zone.
        // Per-skin motion (2 Dec 2026): a skin with a matching
        // kept motion uses it; every other skin keeps the user's
        // global canvas style. OFF by default (2 Dec 2026, his
        // order) — the toggle in Settings → Appearance turns it on.
        if (canvasEnabled && skin.key != "youtube_music") {
            CanvasAnimation(
                isPlaying = isPlaying,
                style = CanvasStyle.motionForSkin(skin.key) ?: canvasStyle,
                primaryColor = artColor,
                accentColor = Color(skin.accentArgb),
                modifier = Modifier.fillMaxSize(),
            )
        }
        if (weatherOverlayEnabled && skin.key != "youtube_music") {
            WeatherOverlayPill(
                state = weatherState,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 56.dp),
            )
        }
    }

    if (showQueueSheet) {
        // Hotfix 2.2 — the full Echo-parity queue sheet (current
        // highlighted, drag to reorder, remove, Clear + Save as
        // playlist, tap to jump). The sheet lives in QueueSheet.kt;
        // this screen only hooks it in.
        QueueSheet(
            queue = queue,
            currentIndex = currentIndex,
            accentColor = artColor,
            aurora = skin.key == "aurora",
            skinKey = skin.key,
            isPlaying = isPlaying,
            aiTrackIds = aiQueuedIds,
            onPlayAt = { index -> viewModel.playQueue(queue, index); showQueueSheet = false },
            onMove = { from, to -> viewModel.moveQueueItem(from, to) },
            onRemove = { index -> viewModel.removeQueueItem(index) },
            onClear = { viewModel.clearQueue() },
            onSaveAsPlaylist = { name -> viewModel.saveQueueAsPlaylist(name) },
            onDismiss = { showQueueSheet = false },
            onNotInterested = { track -> viewModel.markNotInterested(track) },
            onToggleLike = { viewModel.toggleLike() },
            // Queue-menu fix (10 Dec 2026, boss order): the per-row
            // ⋮ menu gets Like + Download — the same
            // SongMenuViewModel flows the song menu uses, so the
            // heart and the download label agree with the rest of
            // the app. Move up / Move down are gone from the menu;
            // reordering is hold-and-drag on the row.
            onToggleLikeTrack = { track -> songMenuViewModel.toggleLike(track) },
            isLikedTrack = { videoId -> songMenuViewModel.isLiked(videoId) },
            onDownloadTrack = { track, state ->
                songMenuViewModel.downloadAction(track, state)
            },
            downloadStateTrack = { videoId ->
                songMenuViewModel.downloadState(videoId)
            },
            // Echo queue header (1 Dec 2026): the heart state,
            // the Shuffle / Repeat pill states and actions, and
            // Radio — a radio from the playing track. The sheet
            // stays open so the queue updates underneath.
            isLiked = isLiked,
            shuffleEnabled = shuffleEnabled,
            repeatMode = repeatMode,
            queueLocked = queueLocked,
            onToggleQueueLocked = { viewModel.setQueueLocked(!queueLocked) },
            onToggleShuffle = { viewModel.toggleShuffle() },
            onCycleRepeatMode = { viewModel.cycleRepeatMode() },
            onStartRadio = {
                queue.getOrNull(currentIndex)?.let { viewModel.playRadio(it) }
            },
        )
    }

    if (showLyricsSheet) {
        // Polish build (30 Nov 2026): the shared
        // VerieonBottomSheet — full-expand state, drag handle,
        // spring entrance — never a bare ModalBottomSheet that
        // pops in dead. The old hoisted lyricsSheetState is gone:
        // the sheet leaves composition on dismiss, so a fresh
        // state per open animates exactly the same.
        VerieonBottomSheet(
            onDismissRequest = { showLyricsSheet = false },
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

    // Ringtone + trimmer: the playing song, trimmed from its
    // downloaded file (or the honest stream-only state).
    if (showRingtoneDialog) {
        RingtoneTrimmerDialog(
            track = track,
            onDismiss = { showRingtoneDialog = false },
        )
    }
    }
    }

/**
 * Player tabs (Dec 2026, Echo's Song | Video | Music Flow). MUSIC_FLOW
 * is an action, never a selected state — tapping it opens the Flow
 * route (see NowPlayingScreen's onOpenMusicFlow).
 *
 * Public (not private/internal): the sheet state carries the tab a
 * video result requested ([PlayerSheetState.open]), and MainActivity
 * passes it in as the sheet's initial tab — a public API cannot
 * expose an internal type.
 */
enum class PlayerTab {
    SONG,
    VIDEO,
    MUSIC_FLOW,
}

/**
 * The skin-styled tab pill above the player. Accent, on-accent,
 * surface and radius all come from the active skin, so the row
 * reads as part of that skin — never a fixed theme colour. The
 * Music Flow tab hides when the master switch is off.
 */
@Composable
private fun PlayerTabRow(
    selected: PlayerTab,
    musicFlowEnabled: Boolean,
    accent: Color,
    onAccent: Color,
    surface: Color,
    cornerRadiusDp: Int,
    onSelect: (PlayerTab) -> Unit,
) {
    val tabs = buildList {
        add(PlayerTab.SONG to "Song")
        add(PlayerTab.VIDEO to "Video")
        if (musicFlowEnabled) add(PlayerTab.MUSIC_FLOW to "Flow")
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 8.dp)
            .clip(RoundedCornerShape(cornerRadiusDp.dp))
            .background(surface.copy(alpha = 0.6f))
            .padding(4.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
    ) {
        tabs.forEach { (tab, label) ->
            val active = selected == tab
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape((cornerRadiusDp - 4).coerceAtLeast(4).dp))
                    .background(if (active) accent else Color.Transparent)
                    .clickable { onSelect(tab) }
                    .padding(vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (active) {
                        onAccent
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = 1,
                )
            }
        }
    }
}
