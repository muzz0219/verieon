package com.mozammil.verieon.data.innertube

import android.content.Context
import androidx.media3.exoplayer.upstream.DefaultBandwidthMeter
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Video quality choice for the Now Playing Video tab + Music Flow
 * (Hotfix 1, Dec 2026). Only itags the existing /player resolve
 * path can actually fetch are ever offered — progressive itag 22
 * (720p) and itag 18 (360p). Nothing here invents a quality: a
 * manual option appears only when its itag was served.
 */
enum class VideoQuality(val label: String) {
    AUTO("Auto"),
    P720("720p"),
    P360("360p"),
}

/**
 * The progressive video streams the /player chain served for one
 * song — at most one of each itag, null when that itag was not
 * served. Both come from the same winning client, so they share
 * one User-Agent / expiry window.
 */
data class VideoStreams(
    val video720: ResolvedStream?,
    val video360: ResolvedStream?,
) {
    val hasVideo: Boolean get() = video720 != null || video360 != null

    /** True when at least one stream is still fresh at [nowMs]. */
    fun hasFresh(nowMs: Long): Boolean =
        (video720?.isExpired(nowMs) == false) || (video360?.isExpired(nowMs) == false)

    /** Qualities this resolve can honestly offer (Auto + each fresh itag). */
    fun availableQualities(nowMs: Long): List<VideoQuality> {
        if (!hasFresh(nowMs)) return emptyList()
        return buildList {
            add(VideoQuality.AUTO)
            if (video720?.isExpired(nowMs) == false) add(VideoQuality.P720)
            if (video360?.isExpired(nowMs) == false) add(VideoQuality.P360)
        }
    }

    /**
     * Pick the stream for [quality] from the fresh streams only.
     * AUTO is adaptive: the 720p stream when the measured
     * bandwidth can sustain it, else 360p. An unknown estimate
     * (<= 0) takes the best available — the same 720p-first
     * behaviour as before the picker existed. A manual choice
     * falls back to the other fresh stream when its itag was not
     * served, so a pick never means "no video" while one exists.
     */
    fun pick(
        quality: VideoQuality,
        estimatedBandwidthBps: Long,
        nowMs: Long,
    ): ResolvedStream? {
        val hd = video720?.takeUnless { it.isExpired(nowMs) }
        val sd = video360?.takeUnless { it.isExpired(nowMs) }
        return when (quality) {
            VideoQuality.P720 -> hd ?: sd
            VideoQuality.P360 -> sd ?: hd
            VideoQuality.AUTO -> {
                if (estimatedBandwidthBps > 0 &&
                    estimatedBandwidthBps < AUTO_MIN_BANDWIDTH_BPS
                ) {
                    sd ?: hd
                } else {
                    hd ?: sd
                }
            }
        }
    }

    private companion object {
        /** 720p needs ~2.5 Mbps sustained; below that 360p stays smooth. */
        const val AUTO_MIN_BANDWIDTH_BPS = 2_500_000L
    }
}

/**
 * The user's video quality choice, shared by the Video tab and
 * Music Flow — one selection, both screens. In-memory: a fresh
 * launch starts on Auto. No persistence — Auto is the default
 * and the picker is one tap away on both screens.
 */
@Singleton
class VideoQualityStore @Inject constructor() {
    private val _selected = MutableStateFlow(VideoQuality.AUTO)
    val selected: StateFlow<VideoQuality> = _selected.asStateFlow()

    fun select(quality: VideoQuality) {
        _selected.value = quality
    }
}

/**
 * The app-wide ExoPlayer bandwidth estimate (bps) from the
 * singleton meter the players' data sources feed — real measured
 * throughput, not the link speed. <= 0 when nothing has been
 * measured yet.
 */
fun estimatedBandwidthBps(context: Context): Long =
    runCatching {
        DefaultBandwidthMeter.getSingletonInstance(context).bitrateEstimate
    }.getOrDefault(0L)
