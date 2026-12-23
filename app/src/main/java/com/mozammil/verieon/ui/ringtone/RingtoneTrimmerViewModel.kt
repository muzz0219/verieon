package com.mozammil.verieon.ui.ringtone

import android.content.Context
import android.media.MediaPlayer
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mozammil.verieon.data.repository.DownloadsRepository
import com.mozammil.verieon.domain.player.PlayerManager
import com.mozammil.verieon.domain.ringtone.AudioTrimmer
import com.mozammil.verieon.domain.ringtone.RingtoneInstaller
import com.mozammil.verieon.domain.ringtone.RingtoneRules
import com.mozammil.verieon.domain.ringtone.RingtoneStore
import com.mozammil.verieon.domain.ringtone.SoundType
import com.mozammil.verieon.model.Track
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

/**
 * Ringtone trimmer state machine (one per dialog open).
 *
 * Every phase is honest about what happened: [NoLocalFile] when
 * the song is stream-only (with a real Download action — the
 * streaming cache is chunked, not a file, so it is never
 * presented as trimmable), [NeedsPermission] when Android needs
 * the WRITE_SETTINGS grant first, [Done] only after the new
 * default was read back from the system and matched. No phase
 * ever claims a sound is set when it is not.
 */
sealed interface TrimmerPhase {
    data object Loading : TrimmerPhase

    /** Stream-only: no local file to trim. [downloadStarted] flips after the tap. */
    data class NoLocalFile(val downloadStarted: Boolean = false) : TrimmerPhase

    data class Ready(
        val durationMs: Long,
        val peaks: FloatArray,
        val startMs: Long,
        val endMs: Long,
    ) : TrimmerPhase

    data class Trimming(val progress: Float) : TrimmerPhase

    /** Trimmed file exists; Android needs the settings grant first. */
    data class NeedsPermission(val trimmedFile: File, val type: SoundType) : TrimmerPhase

    /** Verified set — [currentDefaultTitle] was read back from the system. */
    data class Done(val type: SoundType, val currentDefaultTitle: String?, val uri: Uri) :
        TrimmerPhase

    data class Failed(val message: String) : TrimmerPhase
}

@HiltViewModel
class RingtoneTrimmerViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val downloadsRepository: DownloadsRepository,
    private val ringtoneStore: RingtoneStore,
    private val playerManager: PlayerManager,
) : ViewModel() {

    private val _phase = MutableStateFlow<TrimmerPhase>(TrimmerPhase.Loading)
    val phase: StateFlow<TrimmerPhase> = _phase.asStateFlow()

    private val _selectedType = MutableStateFlow(SoundType.RINGTONE)
    val selectedType: StateFlow<SoundType> = _selectedType.asStateFlow()

    private val _previewPlaying = MutableStateFlow(false)
    val previewPlaying: StateFlow<Boolean> = _previewPlaying.asStateFlow()

    private var track: Track? = null
    private var sourceFile: File? = null
    private var previewPlayer: MediaPlayer? = null
    private var previewTicker: Job? = null

    /** Resolve the local file and decode the waveform. Call once per dialog open. */
    fun load(track: Track) {
        if (this.track?.videoId == track.videoId &&
            _phase.value !is TrimmerPhase.Loading
        ) return
        this.track = track
        stopPreview()
        _phase.value = TrimmerPhase.Loading
        viewModelScope.launch {
          try {
            val file = withContext(Dispatchers.IO) {
                downloadsRepository.localFileFor(track.videoId)
            }
            if (file == null) {
                _phase.value = TrimmerPhase.NoLocalFile()
                return@launch
            }
            sourceFile = file
            val (durationMs, peaks) = withContext(Dispatchers.IO) {
                val duration = AudioTrimmer.probeDurationMs(file)
                val peakArray = if (duration != null) {
                    AudioTrimmer.computePeaks(file, RingtoneRules.WAVEFORM_BUCKETS)
                } else {
                    null
                }
                duration to peakArray
            }
            if (durationMs == null || durationMs <= 0) {
                _phase.value = TrimmerPhase.Failed(
                    "Couldn't read this downloaded file — it may be damaged. Try downloading it again.",
                )
                return@launch
            }
            val (start, end) = RingtoneRules.defaultRange(durationMs)
            _phase.value = TrimmerPhase.Ready(
                durationMs = durationMs,
                peaks = peaks ?: FloatArray(RingtoneRules.WAVEFORM_BUCKETS) { 0.5f },
                startMs = start,
                endMs = end,
            )
          } catch (e: CancellationException) {
            throw e
          } catch (e: Exception) {
            _phase.value = TrimmerPhase.Failed(
                "Couldn't open the ringtone editor for this song: " + (e.message ?: "unknown error"),
            )
          }
        }
    }

    /** Download the song so it can be trimmed — the honest path for stream-only tracks. */
    fun downloadTrack() {
        val current = track ?: return
        downloadsRepository.enqueue(current)
        val phase = _phase.value
        if (phase is TrimmerPhase.NoLocalFile) {
            _phase.value = phase.copy(downloadStarted = true)
        }
    }

    fun setRange(startMs: Long, endMs: Long) {
        val phase = _phase.value as? TrimmerPhase.Ready ?: return
        val (start, end) = RingtoneRules.clampRange(startMs, endMs, phase.durationMs)
        _phase.value = phase.copy(startMs = start, endMs = end)
    }

    fun setType(type: SoundType) {
        _selectedType.value = type
    }

    /** Preview just the selected segment. Pauses the main player so the two never overlap. */
    fun startPreview() {
        val phase = _phase.value as? TrimmerPhase.Ready ?: return
        val file = sourceFile ?: return
        stopPreview()
        runCatching { playerManager.pause() }
        val player = MediaPlayer()
        previewPlayer = player
        try {
            player.setDataSource(file.path)
            player.setOnPreparedListener {
                it.seekTo(phase.startMs.toInt())
                it.start()
                _previewPlaying.value = true
                previewTicker = viewModelScope.launch {
                    while (true) {
                        delay(100)
                        val position = runCatching { player.currentPosition }.getOrNull()
                        if (position == null || !player.isPlaying) {
                            stopPreview()
                            return@launch
                        }
                        if (position >= phase.endMs) stopPreview()
                    }
                }
            }
            player.setOnCompletionListener { stopPreview() }
            player.setOnErrorListener { _, _, _ ->
                stopPreview()
                true
            }
            player.prepareAsync()
        } catch (_: Exception) {
            stopPreview()
        }
    }

    fun stopPreview() {
        previewTicker?.cancel()
        previewTicker = null
        runCatching { previewPlayer?.stop() }
        runCatching { previewPlayer?.release() }
        previewPlayer = null
        _previewPlaying.value = false
    }

    /**
     * Trim the selected segment into a real .m4a, then install it as
     * the selected system sound. Runs fully off the main thread.
     */
    fun trimAndSet() {
        val phase = _phase.value as? TrimmerPhase.Ready ?: return
        val currentTrack = track ?: return
        val file = sourceFile ?: return
        stopPreview()
        val type = _selectedType.value
        val output = try {
            ringtoneStore.newTrimmedFile(currentTrack.title)
        } catch (e: Exception) {
            _phase.value = TrimmerPhase.Failed(
                "Couldn't prepare a file for the clip: " + (e.message ?: "unknown error"),
            )
            return
        }
        _phase.value = TrimmerPhase.Trimming(0f)
        viewModelScope.launch {
          try {
            val trimmed = withContext(Dispatchers.IO) {
                AudioTrimmer.trimToAac(
                    input = file,
                    startMs = phase.startMs,
                    endMs = phase.endMs,
                    output = output,
                    onProgress = { progress ->
                        val current = _phase.value
                        if (current is TrimmerPhase.Trimming) {
                            _phase.value = current.copy(progress = progress)
                        }
                    },
                )
            }
            when (trimmed) {
                is AudioTrimmer.TrimResult.Failed -> {
                    _phase.value = TrimmerPhase.Failed(trimmed.message)
                }
                is AudioTrimmer.TrimResult.Success -> {
                    installTrimmed(trimmed.file, type)
                }
            }
          } catch (e: CancellationException) {
            throw e
          } catch (e: Exception) {
            _phase.value = TrimmerPhase.Failed(
                "Trimming failed: " + (e.message ?: "unknown error"),
            )
          }
        }
    }

    /** Install an already-trimmed file (also the retry after the settings grant). */
    fun installTrimmed(trimmedFile: File, type: SoundType) {
        val currentTrack = track ?: return
        viewModelScope.launch {
          try {
            val result = withContext(Dispatchers.IO) {
                RingtoneInstaller.install(context, trimmedFile, currentTrack.title, type)
            }
            when (result) {
                is RingtoneInstaller.InstallResult.Set -> {
                    _phase.value = TrimmerPhase.Done(
                        type = result.type,
                        currentDefaultTitle = result.currentDefaultTitle,
                        uri = result.uri,
                    )
                }
                RingtoneInstaller.InstallResult.NeedsWriteSettingsPermission -> {
                    _phase.value = TrimmerPhase.NeedsPermission(trimmedFile, type)
                }
                is RingtoneInstaller.InstallResult.Failed -> {
                    _phase.value = TrimmerPhase.Failed(result.message)
                }
            }
          } catch (e: CancellationException) {
            throw e
          } catch (e: Exception) {
            _phase.value = TrimmerPhase.Failed(
                "Setting the sound failed: " + (e.message ?: "unknown error"),
            )
          }
        }
    }

    fun openWriteSettings() {
        RingtoneInstaller.openWriteSettings(context)
    }

    /** Retry the install after the user returns from system settings. */
    fun retryAfterPermission() {
        val phase = _phase.value as? TrimmerPhase.NeedsPermission ?: return
        installTrimmed(phase.trimmedFile, phase.type)
    }

    override fun onCleared() {
        stopPreview()
        super.onCleared()
    }
}
