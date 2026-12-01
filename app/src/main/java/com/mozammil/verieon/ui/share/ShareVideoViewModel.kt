package com.mozammil.verieon.ui.share

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mozammil.verieon.data.innertube.InnerTubeClient
import com.mozammil.verieon.model.Track
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject

/**
 * Owns the 15-second share-video render for one song.
 *
 * The render takes ~15 seconds (the video is paced in real time) plus
 * the audio prep, so it runs in [viewModelScope] and reports progress
 * through [state]. The sheet cancels the job when it is dismissed —
 * a half-rendered file is never shared.
 */
@HiltViewModel
class ShareVideoViewModel @Inject constructor(
    private val innerTubeClient: InnerTubeClient,
) : ViewModel() {

    sealed interface GenerateState {
        data object Idle : GenerateState
        data class Rendering(val progress: Float) : GenerateState
        data class Ready(val file: File) : GenerateState
        data class Failed(val message: String) : GenerateState
    }

    private val _state = MutableStateFlow<GenerateState>(GenerateState.Idle)
    val state: StateFlow<GenerateState> = _state

    private var generateJob: Job? = null

    fun generate(context: Context, track: Track) {
        val current = _state.value
        if (current is GenerateState.Ready && current.file.exists()) return
        if (generateJob?.isActive == true) return
        _state.value = GenerateState.Rendering(0f)
        generateJob = viewModelScope.launch {
            val file = ShareVideoEncoder.generate(context, track, innerTubeClient) { progress ->
                _state.value = GenerateState.Rendering(progress)
            }
            _state.value = if (file != null) {
                GenerateState.Ready(file)
            } else {
                GenerateState.Failed(
                    "Couldn't make the video — check the connection and try again.",
                )
            }
        }
    }

    /** Stops a running render (sheet dismissed). */
    fun cancel() {
        generateJob?.cancel()
        generateJob = null
    }

    fun reset() {
        cancel()
        _state.value = GenerateState.Idle
    }
}
