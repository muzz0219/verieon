package com.mozammil.verieon.ui.player

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mozammil.verieon.data.innertube.SearchRepository
import com.mozammil.verieon.data.local.PreferencesStore
import com.mozammil.verieon.data.repository.LibraryRepository
import com.mozammil.verieon.domain.downloads.DownloadManager
import com.mozammil.verieon.domain.player.AlarmScheduler
import com.mozammil.verieon.domain.player.AutomixDebugInfo
import com.mozammil.verieon.domain.player.EqualizerManager
import com.mozammil.verieon.domain.player.FocusSound
import com.mozammil.verieon.domain.player.FocusSoundPlayer
import com.mozammil.verieon.domain.player.PlaybackRecovery
import com.mozammil.verieon.domain.player.PlayerManager
import com.mozammil.verieon.domain.player.SleepTimer
import com.mozammil.verieon.domain.player.SleepTimerDuration
import com.mozammil.verieon.model.AudioQuality
import com.mozammil.verieon.model.LiquidGlassIntensity
import com.mozammil.verieon.model.Track
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * ViewModel for the now-playing UI. Thin pass-through over
 * [PlayerManager]: it exposes the player's flows directly and
 * delegates all controls to it. Slice 2.2 adds the like state for
 * the current track (via [LibraryRepository]).
 *
 * [playerManager] is intentionally public: the queue list in
 * NowPlayingScreen taps through to `viewModel.playerManager.playQueue(...)`.
 *
 * Slice 2.5: the EQ screen, sleep timer / alarm sheet, A-B loop
 * and focus sounds are exposed here from the app-scoped singletons
 * ([EqualizerManager], [SleepTimer], [AlarmScheduler],
 * [FocusSoundPlayer]) — the same instances PlayerManager drives.
 */
@HiltViewModel
class PlayerViewModel @Inject constructor(
    val playerManager: PlayerManager,
    private val libraryRepository: LibraryRepository,
    private val preferencesStore: PreferencesStore,
    private val equalizerManager: EqualizerManager,
    private val sleepTimer: SleepTimer,
    private val alarmScheduler: AlarmScheduler,
    private val focusSoundPlayer: FocusSoundPlayer,
    private val downloadManager: DownloadManager,
    private val searchRepository: SearchRepository,
) : ViewModel() {

    val currentTrack = playerManager.currentTrack
    val isPlaying = playerManager.isPlaying
    val positionMs = playerManager.positionMs
    val durationMs = playerManager.durationMs
    val queue = playerManager.queue
    val currentIndex = playerManager.currentIndex

    /**
     * YouTube Music related recommendations for the playing song
     * (boss order 17 Dec): the real YTM radio ("Up next") page
     * for the current track, seed removed, de-duplicated. The
     * YTM player's Popular / Discover / Deep cuts chips slice
     * this list. Empty while loading or offline — chips then
     * fall back to the queue, never a blank list.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    val relatedTracks: StateFlow<List<Track>> = playerManager.currentTrack
        .flatMapLatest { track ->
            flow {
                emit(emptyList())
                if (track != null) {
                    val page = searchRepository.getRadioQueue(track.videoId)
                        .getOrNull()
                    val related = page?.tracks.orEmpty()
                        .filter { it.videoId != track.videoId }
                        .distinctBy { it.videoId }
                    emit(related)
                }
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList(),
        )

    /** Brain-injected tracks in the queue (AI mark in the sheet). */
    val aiQueuedIds = playerManager.aiQueuedIds
    val error = playerManager.error

    /** Hotfix 2.3 — the Media3 error code behind [error], if any. */
    val errorCode = playerManager.errorCode

    /** Hotfix 2.3 — the code as "Code: NAME (n)", or null when no error. */
    val errorCodeText: StateFlow<String?> = playerManager.errorCode
        .map { code -> code?.let { PlaybackRecovery.formatErrorCode(it) } }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = null,
        )

    /** Hotfix 2.3 — the wired Retry: re-opens the same item in place. */
    fun retryPlayback() = playerManager.retryPlayback()
    val shuffleEnabled = playerManager.shuffleEnabled
    val repeatMode = playerManager.repeatMode

    /**
     * v1.2 queue work (Dec 2026): the queue edit lock, persisted in
     * [PreferencesStore] — the sheet reads it, the lock button
     * writes it. Default unlocked.
     */
    val queueLocked: StateFlow<Boolean> = preferencesStore.queueLocked.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = false,
    )

    fun setQueueLocked(locked: Boolean) {
        viewModelScope.launch {
            runCatching { preferencesStore.setQueueLocked(locked) }
        }
    }

    /** Resolved stream for the current track (Slice 2.1c). */
    val currentStream = playerManager.currentStream

    /** A-B loop points (Slice 2.5). */
    val abLoop = playerManager.abLoop

    /** Sleep timer state (Slice 2.5). */
    val sleepTimerState = playerManager.sleepTimerState

    // --- Slice 2.5: equalizer (from EqualizerManager) -------------------

    val eqSupported = equalizerManager.supported
    val eqBands = equalizerManager.bands
    val eqPreset = equalizerManager.preset
    val eqBassBoost = equalizerManager.bassBoost
    val eqEnabled = equalizerManager.eqEnabled
    val nightMode = equalizerManager.nightMode
    val rememberEqForSong = equalizerManager.rememberForSong

    /** Playback speed 0.5–2.0 (Slice 2.5); Now Playing shows a badge when ≠ 1×. */
    val playbackSpeed = equalizerManager.speed

    // --- Slice 2.5: skip-silence / spatial (from PreferencesStore) -----

    val skipSilence: StateFlow<Boolean> = preferencesStore.skipSilence.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = false,
    )

    val skipSilenceMode: StateFlow<String> = preferencesStore.skipSilenceMode.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = "fade",
    )

    val spatialAudio: StateFlow<Boolean> = preferencesStore.spatialAudio.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = false,
    )

    val spatialWidth: StateFlow<Int> = preferencesStore.spatialWidth.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = 50,
    )

    // --- Slice 2.5: sleep timer settings ---------------------------------

    val shakeToExtendTimer: StateFlow<Boolean> = preferencesStore.shakeToExtendTimer.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = true,
    )

    val fadeOutSeconds: StateFlow<Int> = preferencesStore.fadeOutSeconds.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = 30,
    )

    // --- Slice 2.5: wake-up alarm config ---------------------------------

    val alarmEnabled: StateFlow<Boolean> = preferencesStore.alarmEnabled.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = false,
    )

    val alarmHour: StateFlow<Int> = preferencesStore.alarmHour.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = 7,
    )

    val alarmMinute: StateFlow<Int> = preferencesStore.alarmMinute.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = 0,
    )

    val alarmRepeatDaily: StateFlow<Boolean> = preferencesStore.alarmRepeatDaily.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = false,
    )

    // --- Slice 2.5: focus & sleep sounds ---------------------------------

    val focusLayers = focusSoundPlayer.layers

    /** Show the itag/codec/bitrate line (Slice 2.1c), default ON. */
    val showCodec: StateFlow<Boolean> = preferencesStore.showCodec.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = true,
    )

    /** Liquid Glass player look (Slice 2.1e), default ON. */
    val liquidGlass: StateFlow<Boolean> = preferencesStore.liquidGlass.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = true,
    )

    /** Liquid Glass intensity (Slice 2.1e), default MEDIUM. */
    val liquidGlassIntensity: StateFlow<LiquidGlassIntensity> =
        preferencesStore.liquidGlassIntensity.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = LiquidGlassIntensity.MEDIUM,
        )

    /** Tint the glass from the artwork (Slice 2.1e), default ON. */
    val liquidGlassTintFromArtwork: StateFlow<Boolean> =
        preferencesStore.liquidGlassTintFromArtwork.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = true,
        )

    /** Stream quality, for the "Best quality" caption (Slice 2.1b). */
    val audioQuality: StateFlow<AudioQuality> = preferencesStore.audioQuality.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = AudioQuality.HIGH,
    )

    /** Music Flow master switch (Dec 2026): hides the reel's tab + App-sheet row when off. */
    val musicFlowEnabled: StateFlow<Boolean> = preferencesStore.musicFlowEnabled.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = true,
    )

    // --- Player & Audio (fix/player-audio, Echo §9.6) -------------------

    /** #159 — 10-second seek buttons in the player. */
    val showSeekButtons: StateFlow<Boolean> = preferencesStore.showSeekButtons.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = false,
    )

    /** #174 — keep the screen on while the full player is open. */
    val keepScreenOn: StateFlow<Boolean> = preferencesStore.keepScreenOn.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = false,
    )

    /** #140 — whether the AutoMix debug overlay is shown. */
    val automixDebugOverlay: StateFlow<Boolean> =
        preferencesStore.automixDebugOverlay.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = false,
        )

    /** #140 — the overlay's live content (mode, duration, fallback). */
    val automixDebug: StateFlow<AutomixDebugInfo> = playerManager.automixDebug

    /** #152 — USB DAC connection state, for the Settings row. */
    val usbDacConnected: StateFlow<Boolean> = playerManager.usbDacConnected
    val usbDacName: StateFlow<String?> = playerManager.usbDacName

    /** #178 — audio-fallback events, shown as a toast in Now Playing. */
    val fallbackEvent = playerManager.fallbackEvent

    /** Whether the currently playing track is liked. */
    val isLiked: StateFlow<Boolean> = playerManager.currentTrack
        .flatMapLatest { track ->
            if (track == null) flowOf(false) else libraryRepository.isLiked(track.videoId)
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = false,
        )

    fun toggleLike() {
        val track = playerManager.currentTrack.value ?: return
        viewModelScope.launch {
            // Fix/player-audio (#163): auto-download on like — when
            // the toggle lands on LIKED and the setting is on, the
            // song downloads itself. Un-liking never cancels a
            // download; DownloadManager dedupes an existing one.
            val liked = runCatching { libraryRepository.toggleLike(track) }
                .getOrDefault(false)
            if (liked) {
                runCatching {
                    if (preferencesStore.autoDownloadOnLike.first()) {
                        downloadManager.enqueue(track)
                    }
                }
            }
        }
    }

    fun togglePlayPause() = playerManager.togglePlayPause()

    fun seekTo(ms: Long) = playerManager.seekTo(ms)

    /** Fix/player-audio (#159/#160): 10-second seek steps. */
    fun seekBack10() = playerManager.seekBy10(-1)

    fun seekForward10() = playerManager.seekBy10(1)

    fun next() = playerManager.next()

    fun previous() = playerManager.previous()

    fun toggleShuffle() = playerManager.toggleShuffle()

    fun cycleRepeatMode() = playerManager.cycleRepeatMode()

    fun playQueue(tracks: List<Track>, index: Int) = playerManager.playQueue(tracks, index)

    // Echo queue header (1 Dec 2026): the Radio pill starts a
    // radio from the playing track — same one-liner as
    // SearchViewModel.playRadio, mirrored here so the player
    // screen can use it.
    fun playRadio(track: Track) = playerManager.playRadioFromSearch(track)

    fun playTrack(track: Track) = playerManager.playTrack(track)

    /** Hotfix 2.2 — Echo-parity queue editing (QueueSheet). */
    fun moveQueueItem(from: Int, to: Int) = playerManager.moveQueueItem(from, to)

    fun removeQueueItem(index: Int) = playerManager.removeQueueItem(index)

    fun clearQueue() = playerManager.clearQueue()

    /** Queue rebuild — "Not Interested": exclude + remove from queue. */
    fun markNotInterested(track: Track) = playerManager.markNotInterested(track)

    /**
     * Queue feature — Add to queue / Play next / Add all to queue.
     * Appends to the real queue without starting playback.
     */
    fun enqueue(track: Track) = playerManager.enqueue(track)

    fun enqueueNext(track: Track) = playerManager.enqueueNext(track)

    fun enqueueAll(tracks: List<Track>) = playerManager.enqueueAll(tracks)

    /**
     * Save the current queue as a new playlist. A failure (e.g. a
     * broken library DB on an updated install) is swallowed — the
     * queue keeps playing; the playlist just does not appear.
     */
    fun saveQueueAsPlaylist(name: String) {
        val tracks = playerManager.queue.value
        if (tracks.isEmpty()) return
        val playlistName = name.trim().ifBlank { "Verieon queue" }
        viewModelScope.launch {
            runCatching {
                val id = libraryRepository.createPlaylist(playlistName)
                tracks.forEach { libraryRepository.addToPlaylist(id, it) }
            }
        }
    }

    // --- Slice 2.5 actions -------------------------------------------------

    fun setEqEnabled(enabled: Boolean) = equalizerManager.setEnabled(enabled)

    fun applyEqPreset(presetId: String) = equalizerManager.applyPreset(presetId)

    fun setEqBandLevel(bandIndex: Int, levelMillibels: Int) =
        equalizerManager.setBandLevel(bandIndex, levelMillibels)

    fun setEqBassBoost(strength: Int) = equalizerManager.setBassBoost(strength)

    fun setPlaybackSpeed(speed: Float) = equalizerManager.setSpeed(speed)

    fun setNightMode(enabled: Boolean) = equalizerManager.setNightMode(enabled)

    fun setRememberEqForSong(remember: Boolean) = equalizerManager.setRememberForSong(remember)

    fun setSkipSilence(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setSkipSilence(enabled) }
    }

    fun setSkipSilenceMode(mode: String) {
        viewModelScope.launch { preferencesStore.setSkipSilenceMode(mode) }
    }

    fun setSpatialAudio(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setSpatialAudio(enabled) }
    }

    fun setSpatialWidth(width: Int) {
        viewModelScope.launch { preferencesStore.setSpatialWidth(width) }
    }

    fun startSleepTimer(duration: SleepTimerDuration) = sleepTimer.start(duration)

    fun cancelSleepTimer() = sleepTimer.cancel()

    fun setShakeToExtendTimer(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setShakeToExtendTimer(enabled) }
    }

    fun setFadeOutSeconds(seconds: Int) {
        viewModelScope.launch { preferencesStore.setFadeOutSeconds(seconds) }
    }

    fun setLoopPointA() = playerManager.setLoopPointA()

    fun setLoopPointB() = playerManager.setLoopPointB()

    fun clearLoop() = playerManager.clearLoop()

    fun toggleFocusSound(sound: FocusSound) = focusSoundPlayer.toggle(sound)

    fun setFocusVolume(sound: FocusSound, volume: Float) =
        focusSoundPlayer.setVolume(sound, volume)

    /**
     * Save the alarm config and arm/cancel the system alarm.
     * Enabling arms it for the next occurrence of the time;
     * disabling cancels the pending alarm.
     */
    fun setAlarm(enabled: Boolean, hour: Int, minute: Int, repeatDaily: Boolean) {
        viewModelScope.launch {
            preferencesStore.setAlarm(enabled, hour, minute, repeatDaily)
            if (enabled) {
                alarmScheduler.scheduleFromSettings()
            } else {
                alarmScheduler.cancel()
            }
        }
    }
}
