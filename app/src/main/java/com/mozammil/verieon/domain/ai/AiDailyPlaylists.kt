package com.mozammil.verieon.domain.ai

import com.mozammil.verieon.data.local.PreferencesStore
import com.mozammil.verieon.data.repository.LibraryRepository
import com.mozammil.verieon.domain.smartqueue.SmartQueueScorer
import com.mozammil.verieon.domain.smartqueue.SmartQueueScorer.TrackFeatures
import com.mozammil.verieon.domain.smartqueue.SmartQueueScorer.TrackHistory
import com.mozammil.verieon.model.Track
import kotlinx.coroutines.flow.first
import java.time.LocalDate
import java.time.ZoneId

/**
 * Daily AI playlists (Echo REA §9.4 items 28–29 + §8.4).
 *
 * Echo refreshes its AI recommendations once a day (tracked by a
 * last-update day key) and saves "Taste Mix (Morning / Afternoon /
 * Evening / Night)" playlists from listening taste. Verieon does
 * the same with its own on-device Brain — the SmartQueueScorer
 * taste signals (liked, played often, played through, skips) —
 * so these playlists need NO API key at all. The LLM (via the
 * Verieon backend, key on the server) is only for lyrics
 * translation; the daily mixes are built from the listening
 * history that never leaves the phone.
 *
 * Two playlists, two jobs:
 * - "AI Recommendations" — top taste-ranked tracks the user has
 *   NOT heard in the last 7 days (rediscovery first), falling
 *   back to top taste overall. Refreshed daily.
 * - "Taste Mix (time of day)" — top taste overall, named for the
 *   hour it was built. Refreshed daily.
 *
 * Ranking is pure and deterministic: score every candidate
 * against a neutral "current" (no artist/album match, so only
 * taste signals count), drop repeatedly-skipped tracks, sort by
 * score, then play count. Nothing is invented — a track only
 * appears because the user liked it, played it, or played it
 * through.
 */
object AiDailyPlaylists {

    const val RECOMMENDATIONS_NAME = "AI Recommendations"
    const val MIX_SIZE = 25

    /** "Taste Mix (Morning)" etc. — Echo's time-of-day naming. */
    fun tasteMixName(hourOfDay: Int): String {
        val part = when (hourOfDay) {
            in 5..11 -> "Morning"
            in 12..16 -> "Afternoon"
            in 17..20 -> "Evening"
            else -> "Night"
        }
        return "Taste Mix ($part)"
    }

    fun todayKey(zone: ZoneId = ZoneId.systemDefault()): String =
        LocalDate.now(zone).toString()

    /**
     * Rank the user's own library by taste alone. [recentlyPlayedIds]
     * are the tracks heard in the last 7 days — the recommendations
     * mix prefers everything else (rediscovery), the Taste Mix does
     * not filter. Pure — unit-tested.
     */
    fun rankByTaste(
        liked: List<Track>,
        history: List<Pair<Track, TrackHistory>>,
        skipStats: Map<String, Pair<Int, Int>>,
        recentlyPlayedIds: Set<String> = emptySet(),
        preferUnplayedRecently: Boolean = false,
        maxResults: Int = MIX_SIZE,
    ): List<Track> {
        val neutralCurrent = TrackFeatures(videoId = "", title = "", artist = "", album = null)
        val historyById = history.associate { (track, h) -> track.videoId to h }
        val likedIds = liked.map { it.videoId }.toSet()
        val pool = (liked + history.map { it.first }).distinctBy { it.videoId }

        val scored = pool.mapNotNull { track ->
            val h = historyById[track.videoId] ?: TrackHistory(liked = track.videoId in likedIds)
            val (totalSkips, earlySkips) = skipStats[track.videoId] ?: (0 to 0)
            val full = h.copy(totalSkips = totalSkips, earlySkips = earlySkips)
            if (SmartQueueScorer.isRepeatedlySkipped(full)) return@mapNotNull null
            val score = SmartQueueScorer.score(
                candidate = TrackFeatures(
                    videoId = track.videoId,
                    title = track.title,
                    artist = track.artist,
                    album = track.album,
                ),
                current = neutralCurrent,
                history = full,
                track = track,
            )
            Triple(track, score.score, full.playCount)
        }
        val sorted = scored.sortedWith(
            compareByDescending<Triple<Track, Float, Int>> { it.second }
                .thenByDescending { it.third },
        )
        val ordered = if (preferUnplayedRecently) {
            val fresh = sorted.filter { it.first.videoId !in recentlyPlayedIds }
            val rest = sorted.filter { it.first.videoId in recentlyPlayedIds }
            fresh + rest
        } else {
            sorted
        }
        return ordered.take(maxResults).map { it.first }
    }
}

/**
 * Runs the daily refresh: when a toggle is on and the stored
 * last-update day is not today, rebuild that playlist from taste
 * and stamp today. Safe to call on every AI Hub open — it no-ops
 * when nothing is due. Never throws: a failed refresh leaves the
 * old playlist alone and reports false.
 */
class DailyPlaylistRefresher @javax.inject.Inject constructor(
    private val libraryRepository: LibraryRepository,
    private val preferencesStore: PreferencesStore,
) {

    /**
     * Refresh whatever is due. Returns the names of the playlists
     * that were actually rebuilt (empty when nothing was due or
     * when the library is too small to build from).
     */
    suspend fun refreshDue(): List<String> {
        val rebuilt = mutableListOf<String>()
        runCatching {
            val today = AiDailyPlaylists.todayKey()
            val liked = libraryRepository.likedSongs().first()
            val historyEntries = libraryRepository.historyEntries().first()
            if (liked.isEmpty() && historyEntries.isEmpty()) return@runCatching
            val skipStats = libraryRepository.skipStats()
                .mapValues { (_, s) -> s.totalSkips to s.earlySkips }
            val history = historyEntries.map { entry ->
                entry.track to TrackHistory(
                    playCount = entry.playCount,
                    completedLastPlay = entry.completed,
                    liked = entry.track.videoId in liked.map { it.videoId }.toSet(),
                )
            }

            if (preferencesStore.aiRecommendations.first()) {
                val lastDay = preferencesStore.aiRecommendationsLastDay.first()
                if (lastDay != today) {
                    val weekAgo = System.currentTimeMillis() - 7L * 24L * 60L * 60L * 1000L
                    val recentIds = historyEntries
                        .filter { it.playedAt >= weekAgo }
                        .map { it.track.videoId }.toSet()
                    val tracks = AiDailyPlaylists.rankByTaste(
                        liked = liked,
                        history = history,
                        skipStats = skipStats,
                        recentlyPlayedIds = recentIds,
                        preferUnplayedRecently = true,
                    )
                    if (tracks.isNotEmpty()) {
                        replacePlaylist(
                            name = AiDailyPlaylists.RECOMMENDATIONS_NAME,
                            tracks = tracks,
                            storedId = preferencesStore.aiRecommendationsPlaylistId.first(),
                            onNewId = { preferencesStore.setAiRecommendationsPlaylistId(it) },
                        )
                        preferencesStore.setAiRecommendationsLastDay(today)
                        rebuilt += AiDailyPlaylists.RECOMMENDATIONS_NAME
                    }
                }
            }

            if (preferencesStore.aiCreateFromTaste.first()) {
                val lastDay = preferencesStore.aiTasteLastDay.first()
                if (lastDay != today) {
                    val hour = java.time.LocalTime.now().hour
                    val name = AiDailyPlaylists.tasteMixName(hour)
                    val tracks = AiDailyPlaylists.rankByTaste(
                        liked = liked,
                        history = history,
                        skipStats = skipStats,
                    )
                    if (tracks.isNotEmpty()) {
                        replacePlaylist(
                            name = name,
                            tracks = tracks,
                            storedId = preferencesStore.aiTastePlaylistId.first(),
                            onNewId = { preferencesStore.setAiTastePlaylistId(it) },
                        )
                        preferencesStore.setAiTasteLastDay(today)
                        rebuilt += name
                    }
                }
            }
        }.getOrElse { /* never break the app for a playlist refresh */ }
        return rebuilt
    }

    /**
     * "Refresh now": rebuilds any enabled daily playlist today,
     * even if it was already built. Respects the toggles — a
     * disabled playlist is never built.
     */
    suspend fun forceRefresh(): List<String> {
        if (preferencesStore.aiRecommendations.first()) {
            preferencesStore.setAiRecommendationsLastDay("")
        }
        if (preferencesStore.aiCreateFromTaste.first()) {
            preferencesStore.setAiTasteLastDay("")
        }
        return refreshDue()
    }

    /** Rebuild one named playlist in place (same id, fresh tracks). */
    private suspend fun replacePlaylist(
        name: String,
        tracks: List<Track>,
        storedId: Long,
        onNewId: suspend (Long) -> Unit,
    ) {
        val existing = libraryRepository.playlists().first()
            .firstOrNull { it.id == storedId && it.name == name }
            ?: libraryRepository.playlists().first()
                .firstOrNull { it.name == name }
        val playlistId = if (existing != null) {
            existing.id
        } else {
            libraryRepository.createPlaylist(name).also { onNewId(it) }
        }
        val current = libraryRepository.playlistTracks(playlistId).first()
        for (track in current) {
            libraryRepository.removeFromPlaylist(playlistId, track.videoId)
        }
        libraryRepository.addTracksToPlaylist(playlistId, tracks)
    }
}
