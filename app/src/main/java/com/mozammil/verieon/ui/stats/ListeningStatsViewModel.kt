package com.mozammil.verieon.ui.stats

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mozammil.verieon.data.repository.LibraryRepository
import com.mozammil.verieon.domain.ai.ListeningStats
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

/**
 * Listening Summary + Wrapped data (Echo REA §9.16, items 339–340).
 *
 * One load reads the history table (play counts) and the ai_events
 * log (per-play timestamps) once, then computes all three views —
 * 7 days, 30 days, all time, and the current year's Wrapped —
 * with the pure [ListeningStats] calculator. Everything here is
 * local; nothing leaves the phone.
 */
@HiltViewModel
class ListeningStatsViewModel @Inject constructor(
    private val libraryRepository: LibraryRepository,
) : ViewModel() {

    private val _loading = MutableStateFlow(true)
    val loading: StateFlow<Boolean> = _loading

    private val _allTime = MutableStateFlow<ListeningStats.AllTimeStats?>(null)
    val allTime: StateFlow<ListeningStats.AllTimeStats?> = _allTime

    private val _week = MutableStateFlow<ListeningStats.PeriodStats?>(null)
    val week: StateFlow<ListeningStats.PeriodStats?> = _week

    private val _month = MutableStateFlow<ListeningStats.PeriodStats?>(null)
    val month: StateFlow<ListeningStats.PeriodStats?> = _month

    private val _wrapped = MutableStateFlow<ListeningStats.WrappedStats?>(null)
    val wrapped: StateFlow<ListeningStats.WrappedStats?> = _wrapped

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            _loading.value = true
            runCatching {
                val entries = libraryRepository.historyEntries().first()
                val plays = libraryRepository.playEvents()
                val completes = libraryRepository.completeEvents()
                val tracksById = entries.associate { it.track.videoId to it.track }
                val durationsById = entries.mapNotNull { entry ->
                    entry.track.durationSeconds?.let { entry.track.videoId to it }
                }.toMap()
                val now = System.currentTimeMillis()
                val dayMs = 24L * 60L * 60L * 1000L
                _allTime.value = ListeningStats.computeAllTime(entries)
                _week.value = ListeningStats.computePeriod(
                    playEvents = plays,
                    completeEvents = completes,
                    tracksById = tracksById,
                    durationsById = durationsById,
                    sinceMs = now - 7 * dayMs,
                    nowMs = now,
                )
                _month.value = ListeningStats.computePeriod(
                    playEvents = plays,
                    completeEvents = completes,
                    tracksById = tracksById,
                    durationsById = durationsById,
                    sinceMs = now - 30 * dayMs,
                    nowMs = now,
                )
                _wrapped.value = ListeningStats.computeWrapped(
                    playEvents = plays,
                    completeEvents = completes,
                    tracksById = tracksById,
                    durationsById = durationsById,
                    year = LocalDate.now().year,
                    nowMs = now,
                )
            }
            _loading.value = false
        }
    }
}

/** "20 h 15 min" / "45 min" — shared by Summary and Wrapped. */
fun formatMinutes(minutes: Long): String {
    if (minutes < 60) return "$minutes min"
    val hours = minutes / 60
    val rest = minutes % 60
    return if (rest == 0L) "$hours h" else "$hours h $rest min"
}
