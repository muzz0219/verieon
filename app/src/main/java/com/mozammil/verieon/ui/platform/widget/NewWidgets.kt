package com.mozammil.verieon.ui.platform.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.net.Uri
import android.os.Build
import android.view.View
import android.widget.RemoteViews
import com.mozammil.verieon.MainActivity
import com.mozammil.verieon.R
import com.mozammil.verieon.model.LrcParser
import com.mozammil.verieon.model.LyricLine
import com.mozammil.verieon.model.Track
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale

/**
 * The seven-widget family (12 Dec 2026, boss order — OPTIONS.md
 * 1/2/3/5/6/7/8; option 4 is the existing hero widget):
 *
 * - [NowPlayingWidgetProvider] 4x1 bar: cover, title/artist,
 *   progress, heart, prev/play/next.
 * - [RecentlyPlayedWidgetProvider] 4x2: current song on top, row
 *   of the last 5 distinct history tracks (tap = play that track).
 * - [RoundCoverWidgetProvider] 2x2: code-drawn circular cover with
 *   accent progress ring + play/pause glyph (tap disc = toggle),
 *   heart, title/artist.
 * - [MiniPillWidgetProvider] 2x1: cover, title/artist, play/pause.
 * - [BigCoverWidgetProvider] 2x2: big cover, title/artist, heart,
 *   prev/play/next.
 * - [LyricsWidgetProvider] 4x2: cover/title/artist/heart, current
 *   synced lyric line + next two (cached lyrics only — a widget
 *   refresh never triggers a network lyrics fetch), controls,
 *   progress. No cached synced lyrics = title/artist big instead.
 * - [QueueWidgetProvider] 4x2: "Up next" — current row + next 3
 *   (tap a queued row = jump to it, tap current = open app), heart.
 *
 * Same rules as PlayerWidget.kt / HeroWidget.kt
 * (fix/widget-cover-errors): a fully static placeholder is pushed
 * synchronously from onUpdate, every refresh step is guarded so
 * nothing ever throws into the launcher, text/state pushes first
 * and covers follow in a second push, covers load through
 * [PlayerWidgetUpdater.artworkCandidates] and are hard-capped
 * before they reach RemoteViews, and the design is fixed neutral
 * ([WidgetTheme.ACCENT]) — widgets never follow the in-app skin.
 *
 * Playback code is untouched: taps go through the shared
 * [PlayerWidgetActionReceiver] into the existing [PlayerManager]
 * paths (toggle/next/previous/like/playTrack/jumpTo).
 */

/** The seven new widget kinds: provider class + layout, one place. */
internal enum class NewWidgetKind(
    val provider: Class<out AppWidgetProvider>,
    val layoutId: Int,
) {
    NOW_PLAYING(NowPlayingWidgetProvider::class.java, R.layout.widget_now_playing),
    RECENTLY_PLAYED(RecentlyPlayedWidgetProvider::class.java, R.layout.widget_recently_played),
    ROUND_COVER(RoundCoverWidgetProvider::class.java, R.layout.widget_round_cover),
    MINI_PILL(MiniPillWidgetProvider::class.java, R.layout.widget_mini_pill),
    BIG_COVER(BigCoverWidgetProvider::class.java, R.layout.widget_big_cover),
    LYRICS(LyricsWidgetProvider::class.java, R.layout.widget_lyrics),
    QUEUE(QueueWidgetProvider::class.java, R.layout.widget_queue),
}

/** One queue row: the track, its real queue index, current or not. */
private data class QueueRow(
    val track: Track,
    /** Index into PlayerManager.queue; -1 when there is no queue. */
    val queueIndex: Int,
    val isCurrent: Boolean,
)

/** One snapshot of everything the seven widgets show. */
private data class NewWidgetsSnapshot(
    val track: Track? = null,
    val title: String = PlayerWidgetUpdater.EMPTY_TITLE,
    val artist: String = PlayerWidgetUpdater.EMPTY_ARTIST,
    val isPlaying: Boolean = false,
    val isLiked: Boolean = false,
    /** 0..1, position at the last refresh (no per-second ticker). */
    val progressFraction: Float = 0f,
    /** Last 5 distinct history tracks, current excluded. */
    val recent: List<Track> = emptyList(),
    /** Current + next 3 queue rows. */
    val queueRows: List<QueueRow> = emptyList(),
    /** Current lyric line + next two; null = show title/artist big. */
    val lyricLines: List<String>? = null,
) {
    val hasTrack: Boolean get() = track != null
}

/** Covers for one push, aligned with the snapshot's lists. */
private data class NewWidgetsCovers(
    val main: Bitmap? = null,
    val recent: List<Bitmap?> = emptyList(),
    val queue: List<Bitmap?> = emptyList(),
)

object NewWidgetsUpdater {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    /**
     * Cover caps. Main cover 256px RGB_565 = 131 KB; recently-played
     * adds 5 x 128px (164 KB) and queue 4 x 96px (74 KB) — every
     * widget's RemoteViews parcel stays far under the ~1 MB Binder
     * limit even with all covers present.
     */
    internal const val MAIN_COVER_PX = 256
    internal const val RECENT_COVER_PX = 128
    internal const val QUEUE_COVER_PX = 96

    /** Disc bitmap edge (round cover); 256px ARGB_8888 = 262 KB. */
    internal const val DISC_PX = 256

    // Per-URL cover cache (key = size + candidate list), so a
    // play/pause/like refresh reuses covers instead of flashing the
    // logo while Coil reloads, and the same cover shared by several
    // widgets loads once. Bounded: eldest evicted past the cap.
    private const val COVER_CACHE_MAX = 32
    private val coverCache = LinkedHashMap<String, Bitmap>()

    private fun coverCacheKey(urls: List<String>, size: Int): String =
        "$size|${urls.joinToString("|")}"

    @Synchronized
    private fun cachedCover(urls: List<String>, size: Int): Bitmap? =
        if (urls.isEmpty()) null else coverCache[coverCacheKey(urls, size)]

    @Synchronized
    private fun cacheCover(urls: List<String>, size: Int, bitmap: Bitmap) {
        if (urls.isEmpty()) return
        coverCache[coverCacheKey(urls, size)] = bitmap
        while (coverCache.size > COVER_CACHE_MAX) {
            coverCache.remove(coverCache.keys.first())
        }
    }

    /** Fire-and-forget refresh for all seven widgets. Never throws. */
    fun requestUpdate(context: Context) {
        val appContext = context.applicationContext
        scope.launch {
            runCatching { updateAll(appContext) }
                .onFailure { runCatching { updateFallback(appContext) } }
        }
    }

    /**
     * Refresh every placed widget of the seven. Two-step like the
     * existing widgets: text/state first (cached covers included,
     * logo placeholder where a cover is still loading), then a
     * second push once the missing covers land — a slow or dead
     * artwork URL never holds the widgets hostage. Only covers a
     * placed widget actually shows are loaded. Never throws.
     */
    suspend fun updateAll(context: Context) {
        try {
            val placed = placedKinds(context)
            if (placed.isEmpty()) return
            val snapshot = readSnapshot(context)
            pushAll(context, placed, snapshot, coversFromCache(snapshot))
            val covers = loadCovers(context, placed, snapshot)
            if (covers != null) pushAll(context, placed, snapshot, covers)
        } catch (t: Throwable) {
            updateFallback(context)
        }
    }

    /** Push the static placeholder to every placed widget. Never throws. */
    fun updateFallback(context: Context) {
        for (kind in NewWidgetKind.entries) {
            pushProvider(context, kind, snapshot = null, covers = NewWidgetsCovers())
        }
    }

    private fun placedKinds(context: Context): Set<NewWidgetKind> = runCatching {
        val manager = AppWidgetManager.getInstance(context)
        NewWidgetKind.entries.filter { kind ->
            manager.getAppWidgetIds(ComponentName(context, kind.provider)).isNotEmpty()
        }.toSet()
    }.getOrDefault(emptySet())

    private fun pushAll(
        context: Context,
        placed: Set<NewWidgetKind>,
        snapshot: NewWidgetsSnapshot,
        covers: NewWidgetsCovers,
    ) {
        for (kind in placed) pushProvider(context, kind, snapshot, covers)
    }

    /**
     * One provider, fully guarded: if building or parcelling the
     * live views throws (Binder size, exotic host), retry once with
     * the static placeholder instead of leaving the error panel.
     */
    private fun pushProvider(
        context: Context,
        kind: NewWidgetKind,
        snapshot: NewWidgetsSnapshot?,
        covers: NewWidgetsCovers,
    ) {
        runCatching {
            val manager = AppWidgetManager.getInstance(context)
            val component = ComponentName(context, kind.provider)
            if (manager.getAppWidgetIds(component).isEmpty()) return
            val views = if (snapshot == null) {
                buildPlaceholderViews(context, kind)
            } else {
                buildViews(context, kind, snapshot, covers)
            }
            manager.updateAppWidget(component, views)
        }.onFailure {
            runCatching {
                val manager = AppWidgetManager.getInstance(context)
                val component = ComponentName(context, kind.provider)
                if (manager.getAppWidgetIds(component).isEmpty()) return
                manager.updateAppWidget(component, buildPlaceholderViews(context, kind))
            }
        }
    }

    // -----------------------------------------------------------------
    // Snapshot
    // -----------------------------------------------------------------

    /**
     * Snapshot from the PlayerManager StateFlows via the shared
     * [HeroWidgetEntryPoint] (same source of truth the app UI
     * reads), plus history for recently-played, the queue for
     * up-next, and CACHED lyrics only ([LyricsRepository.lyricsFlow]
     * is a Room read — the widget never triggers a network fetch).
     * Every step is guarded: building PlayerManager constructs the
     * whole Hilt graph, so any failure degrades that piece to its
     * empty state, never kills the update.
     */
    private suspend fun readSnapshot(context: Context): NewWidgetsSnapshot {
        val entryPoint = runCatching {
            EntryPointAccessors.fromApplication(context, HeroWidgetEntryPoint::class.java)
        }.getOrNull() ?: return NewWidgetsSnapshot()
        val playerManager = runCatching { entryPoint.playerManager() }.getOrNull()
        val track = runCatching { playerManager?.currentTrack?.value }.getOrNull()
        val positionMs = runCatching {
            playerManager?.positionMs?.value ?: 0L
        }.getOrDefault(0L).coerceAtLeast(0L)
        val durationMs = runCatching {
            playerManager?.durationMs?.value ?: 0L
        }.getOrDefault(0L)
        val liked = if (track != null) {
            runCatching {
                withTimeoutOrNull(2_000) {
                    entryPoint.libraryRepository().isLiked(track.videoId).first()
                }
            }.getOrNull() ?: false
        } else {
            false
        }
        val recent = runCatching {
            val history = withTimeoutOrNull(2_000) {
                entryPoint.libraryRepository().history().first()
            }.orEmpty()
            distinctRecent(history, track?.videoId)
        }.getOrDefault(emptyList())
        val queueRows = runCatching {
            val queue = playerManager?.queue?.value.orEmpty()
            val currentIndex = playerManager?.currentIndex?.value ?: 0
            queueRows(queue, currentIndex, track)
        }.getOrDefault(emptyList())
        val lyricLines = if (track != null) {
            runCatching {
                val entity = withTimeoutOrNull(2_000) {
                    entryPoint.lyricsRepository().lyricsFlow(track.videoId).first()
                }
                val synced = entity?.syncedLrc?.let { LrcParser.parse(it) }.orEmpty()
                lyricLinesAt(synced, positionMs)
            }.getOrNull()
        } else {
            null
        }
        return NewWidgetsSnapshot(
            track = track,
            title = track?.title?.ifBlank { PlayerWidgetUpdater.EMPTY_TITLE }
                ?: PlayerWidgetUpdater.EMPTY_TITLE,
            artist = track?.artist?.ifBlank { "Unknown artist" }
                ?: PlayerWidgetUpdater.EMPTY_ARTIST,
            isPlaying = runCatching { playerManager?.isPlaying?.value ?: false }
                .getOrDefault(false),
            isLiked = liked,
            progressFraction = if (durationMs > 0) {
                (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
            } else {
                0f
            },
            recent = recent,
            queueRows = queueRows,
            lyricLines = lyricLines,
        )
    }

    /** First 5 distinct history tracks, current track excluded. Pure. */
    internal fun distinctRecent(history: List<Track>, currentVideoId: String?): List<Track> =
        history.asSequence()
            .filter { it.videoId.isNotBlank() && it.videoId != currentVideoId }
            .distinctBy { it.videoId }
            .take(5)
            .toList()

    /** Current + next 3 queue rows. Pure. */
    internal fun queueRows(
        queue: List<Track>,
        currentIndex: Int,
        currentTrack: Track?,
    ): List<QueueRow> {
        if (queue.isEmpty()) {
            return if (currentTrack != null) {
                listOf(QueueRow(currentTrack, queueIndex = -1, isCurrent = true))
            } else {
                emptyList()
            }
        }
        val start = currentIndex.coerceIn(0, queue.lastIndex)
        val end = minOf(start + 3, queue.lastIndex)
        return (start..end).map { index ->
            QueueRow(queue[index], queueIndex = index, isCurrent = index == start)
        }
    }

    /**
     * Current synced line + next two at [positionMs]; before the
     * first line, the first three lines (upcoming). Null when there
     * are no synced lines — the widget falls back to title/artist.
     * Pure.
     */
    internal fun lyricLinesAt(lines: List<LyricLine>, positionMs: Long): List<String>? {
        if (lines.isEmpty()) return null
        val active = LrcParser.activeLineIndex(lines, positionMs)
        val start = if (active < 0) 0 else active
        return List(3) { offset -> lines.getOrNull(start + offset)?.text.orEmpty() }
    }

    /** m:ss for queue durations; empty when unknown. Pure. */
    internal fun formatDuration(durationSeconds: Long?): String {
        if (durationSeconds == null || durationSeconds <= 0) return ""
        val minutes = durationSeconds / 60
        val seconds = durationSeconds % 60
        return "%d:%02d".format(Locale.US, minutes, seconds)
    }

    // -----------------------------------------------------------------
    // Covers
    // -----------------------------------------------------------------

    private fun mainCoverUrls(track: Track?): List<String> =
        if (track == null) {
            emptyList()
        } else {
            PlayerWidgetUpdater.artworkCandidates(
                track.thumbnailUrl,
                track.videoId,
                MAIN_COVER_PX,
            )
        }

    private fun coversFromCache(snapshot: NewWidgetsSnapshot): NewWidgetsCovers =
        NewWidgetsCovers(
            main = cachedCover(mainCoverUrls(snapshot.track), MAIN_COVER_PX),
            recent = snapshot.recent.map { track ->
                cachedCover(
                    PlayerWidgetUpdater.artworkCandidates(
                        track.thumbnailUrl,
                        track.videoId,
                        RECENT_COVER_PX,
                    ),
                    RECENT_COVER_PX,
                )
            },
            queue = snapshot.queueRows.map { row ->
                cachedCover(
                    PlayerWidgetUpdater.artworkCandidates(
                        row.track.thumbnailUrl,
                        row.track.videoId,
                        QUEUE_COVER_PX,
                    ),
                    QUEUE_COVER_PX,
                )
            },
        )

    /**
     * Load every cover a placed widget needs that is not cached yet,
     * in parallel. Returns null when nothing new loaded (the first
     * push already shows everything there is to show).
     */
    private suspend fun loadCovers(
        context: Context,
        placed: Set<NewWidgetKind>,
        snapshot: NewWidgetsSnapshot,
    ): NewWidgetsCovers? {
        val needMain = placed.any { it != NewWidgetKind.QUEUE }
        val needRecent = NewWidgetKind.RECENTLY_PLAYED in placed
        val needQueue = NewWidgetKind.QUEUE in placed
        val before = coversFromCache(snapshot)
        val covers = coroutineScope {
            val main = async {
                if (needMain) loadCover(context, snapshot.track, MAIN_COVER_PX) else null
            }
            val recent = snapshot.recent.map { track ->
                async {
                    if (needRecent) loadCover(context, track, RECENT_COVER_PX) else null
                }
            }
            val queue = snapshot.queueRows.map { row ->
                async {
                    if (needQueue) loadCover(context, row.track, QUEUE_COVER_PX) else null
                }
            }
            NewWidgetsCovers(
                main = main.await(),
                recent = recent.awaitAll(),
                queue = queue.awaitAll(),
            )
        }
        // Keep already-cached covers for slots this round did not
        // (re)load, so the second push never drops a visible cover.
        val merged = NewWidgetsCovers(
            main = covers.main ?: before.main,
            recent = snapshot.recent.indices.map { covers.recent.getOrNull(it) ?: before.recent.getOrNull(it) },
            queue = snapshot.queueRows.indices.map { covers.queue.getOrNull(it) ?: before.queue.getOrNull(it) },
        )
        return if (merged == before) null else merged
    }

    private suspend fun loadCover(context: Context, track: Track?, size: Int): Bitmap? {
        if (track == null) return null
        val urls = runCatching {
            PlayerWidgetUpdater.artworkCandidates(
                track.thumbnailUrl,
                track.videoId,
                size,
            )
        }.getOrDefault(emptyList())
        if (urls.isEmpty()) return null
        cachedCover(urls, size)?.let { return it }
        val bitmap = runCatching {
            PlayerWidgetUpdater.loadArtworkBitmap(context, urls, size)
        }.getOrNull() ?: return null
        val capped = runCatching {
            PlayerWidgetUpdater.capBitmap(bitmap, size)
        }.getOrDefault(bitmap)
        cacheCover(urls, size, capped)
        return capped
    }

    // -----------------------------------------------------------------
    // Views
    // -----------------------------------------------------------------

    /**
     * Fully static RemoteViews: no Hilt, no Room, no network —
     * deliverable synchronously from onUpdate and as the last
     * resort from any failure. Taps are wired so the widget works
     * even before the first live refresh lands.
     */
    fun buildPlaceholderViews(context: Context, kind: NewWidgetKind): RemoteViews =
        buildViews(context, kind, NewWidgetsSnapshot(), NewWidgetsCovers())

    private fun buildViews(
        context: Context,
        kind: NewWidgetKind,
        snapshot: NewWidgetsSnapshot,
        covers: NewWidgetsCovers,
    ): RemoteViews {
        val views = RemoteViews(context.packageName, kind.layoutId)
        runCatching {
            when (kind) {
                NewWidgetKind.NOW_PLAYING -> buildNowPlaying(context, views, snapshot, covers)
                NewWidgetKind.RECENTLY_PLAYED -> buildRecentlyPlayed(context, views, snapshot, covers)
                NewWidgetKind.ROUND_COVER -> buildRoundCover(context, views, snapshot, covers)
                NewWidgetKind.MINI_PILL -> buildMiniPill(context, views, snapshot, covers)
                NewWidgetKind.BIG_COVER -> buildBigCover(context, views, snapshot, covers)
                NewWidgetKind.LYRICS -> buildLyrics(context, views, snapshot, covers)
                NewWidgetKind.QUEUE -> buildQueue(context, views, snapshot, covers)
            }
        }
        return views
    }

    private fun buildNowPlaying(
        context: Context,
        views: RemoteViews,
        snapshot: NewWidgetsSnapshot,
        covers: NewWidgetsCovers,
    ) {
        setCover(views, R.id.np_artwork, covers.main)
        views.setTextViewText(R.id.np_title, snapshot.title)
        views.setTextViewText(R.id.np_artist, snapshot.artist)
        setProgress(views, R.id.np_progress, snapshot.progressFraction)
        setHeart(views, R.id.np_like, snapshot)
        views.setOnClickPendingIntent(
            R.id.np_like,
            actionPendingIntent(context, PlayerWidgetActions.ACTION_LIKE),
        )
        views.setOnClickPendingIntent(
            R.id.np_previous,
            actionPendingIntent(context, PlayerWidgetActions.ACTION_PREVIOUS),
        )
        setPlayPause(context, views, R.id.np_play_pause, snapshot.isPlaying)
        views.setOnClickPendingIntent(
            R.id.np_next,
            actionPendingIntent(context, PlayerWidgetActions.ACTION_NEXT),
        )
        views.setOnClickPendingIntent(R.id.np_root, openAppPendingIntent(context))
    }

    private fun buildRecentlyPlayed(
        context: Context,
        views: RemoteViews,
        snapshot: NewWidgetsSnapshot,
        covers: NewWidgetsCovers,
    ) {
        setCover(views, R.id.rp_artwork, covers.main)
        views.setTextViewText(R.id.rp_title, snapshot.title)
        views.setTextViewText(
            R.id.rp_subtitle,
            if (snapshot.hasTrack) "Now playing" else PlayerWidgetUpdater.EMPTY_ARTIST,
        )
        setPlayPause(context, views, R.id.rp_play_pause, snapshot.isPlaying)
        val containers = intArrayOf(
            R.id.rp_recent_0, R.id.rp_recent_1, R.id.rp_recent_2,
            R.id.rp_recent_3, R.id.rp_recent_4,
        )
        val coverIds = intArrayOf(
            R.id.rp_cover_0, R.id.rp_cover_1, R.id.rp_cover_2,
            R.id.rp_cover_3, R.id.rp_cover_4,
        )
        val titleIds = intArrayOf(
            R.id.rp_recent_title_0, R.id.rp_recent_title_1, R.id.rp_recent_title_2,
            R.id.rp_recent_title_3, R.id.rp_recent_title_4,
        )
        for (index in containers.indices) {
            val track = snapshot.recent.getOrNull(index)
            if (track == null) {
                views.setViewVisibility(containers[index], View.GONE)
            } else {
                views.setViewVisibility(containers[index], View.VISIBLE)
                setCover(views, coverIds[index], covers.recent.getOrNull(index))
                views.setTextViewText(titleIds[index], track.title)
                views.setOnClickPendingIntent(
                    containers[index],
                    playTrackPendingIntent(context, track),
                )
            }
        }
        views.setOnClickPendingIntent(R.id.rp_root, openAppPendingIntent(context))
    }

    private fun buildRoundCover(
        context: Context,
        views: RemoteViews,
        snapshot: NewWidgetsSnapshot,
        covers: NewWidgetsCovers,
    ) {
        runCatching {
            views.setImageViewBitmap(
                R.id.rc_disc,
                buildDiscBitmap(context, covers.main, snapshot.isPlaying, snapshot.progressFraction),
            )
        }.onFailure {
            views.setImageViewResource(
                R.id.rc_disc,
                if (snapshot.isPlaying) android.R.drawable.ic_media_pause
                else android.R.drawable.ic_media_play,
            )
        }
        views.setOnClickPendingIntent(
            R.id.rc_disc,
            actionPendingIntent(context, PlayerWidgetActions.ACTION_TOGGLE),
        )
        setHeart(views, R.id.rc_like, snapshot, goneWhenNoTrack = false)
        views.setOnClickPendingIntent(
            R.id.rc_like,
            actionPendingIntent(context, PlayerWidgetActions.ACTION_LIKE),
        )
        views.setTextViewText(R.id.rc_title, snapshot.title)
        views.setTextViewText(R.id.rc_artist, snapshot.artist)
        views.setOnClickPendingIntent(R.id.rc_root, openAppPendingIntent(context))
    }

    private fun buildMiniPill(
        context: Context,
        views: RemoteViews,
        snapshot: NewWidgetsSnapshot,
        covers: NewWidgetsCovers,
    ) {
        setCover(views, R.id.mp_artwork, covers.main)
        views.setTextViewText(R.id.mp_title, snapshot.title)
        views.setTextViewText(R.id.mp_artist, snapshot.artist)
        setPlayPause(context, views, R.id.mp_play_pause, snapshot.isPlaying)
        views.setOnClickPendingIntent(R.id.mp_root, openAppPendingIntent(context))
    }

    private fun buildBigCover(
        context: Context,
        views: RemoteViews,
        snapshot: NewWidgetsSnapshot,
        covers: NewWidgetsCovers,
    ) {
        setCover(views, R.id.bc_artwork, covers.main)
        views.setTextViewText(R.id.bc_title, snapshot.title)
        views.setTextViewText(R.id.bc_artist, snapshot.artist)
        setHeart(views, R.id.bc_like, snapshot)
        views.setOnClickPendingIntent(
            R.id.bc_like,
            actionPendingIntent(context, PlayerWidgetActions.ACTION_LIKE),
        )
        views.setOnClickPendingIntent(
            R.id.bc_previous,
            actionPendingIntent(context, PlayerWidgetActions.ACTION_PREVIOUS),
        )
        setPlayPause(context, views, R.id.bc_play_pause, snapshot.isPlaying)
        views.setOnClickPendingIntent(
            R.id.bc_next,
            actionPendingIntent(context, PlayerWidgetActions.ACTION_NEXT),
        )
        views.setOnClickPendingIntent(R.id.bc_root, openAppPendingIntent(context))
    }

    private fun buildLyrics(
        context: Context,
        views: RemoteViews,
        snapshot: NewWidgetsSnapshot,
        covers: NewWidgetsCovers,
    ) {
        setCover(views, R.id.ly_artwork, covers.main)
        views.setTextViewText(R.id.ly_title, snapshot.title)
        views.setTextViewText(R.id.ly_artist, snapshot.artist)
        setHeart(views, R.id.ly_like, snapshot)
        views.setOnClickPendingIntent(
            R.id.ly_like,
            actionPendingIntent(context, PlayerWidgetActions.ACTION_LIKE),
        )
        // Cached synced lyrics, else title/artist big — never an
        // empty lyric area.
        val lines = snapshot.lyricLines
        views.setTextViewText(R.id.ly_line_current, lines?.getOrNull(0) ?: snapshot.title)
        views.setTextViewText(R.id.ly_line_next1, lines?.getOrNull(1) ?: snapshot.artist)
        views.setTextViewText(R.id.ly_line_next2, lines?.getOrNull(2).orEmpty())
        views.setOnClickPendingIntent(
            R.id.ly_previous,
            actionPendingIntent(context, PlayerWidgetActions.ACTION_PREVIOUS),
        )
        setPlayPause(context, views, R.id.ly_play_pause, snapshot.isPlaying)
        views.setOnClickPendingIntent(
            R.id.ly_next,
            actionPendingIntent(context, PlayerWidgetActions.ACTION_NEXT),
        )
        setProgress(views, R.id.ly_progress, snapshot.progressFraction)
        views.setOnClickPendingIntent(R.id.ly_root, openAppPendingIntent(context))
    }

    private fun buildQueue(
        context: Context,
        views: RemoteViews,
        snapshot: NewWidgetsSnapshot,
        covers: NewWidgetsCovers,
    ) {
        views.setTextViewText(R.id.qu_header, "Up next")
        setHeart(views, R.id.qu_like, snapshot)
        views.setOnClickPendingIntent(
            R.id.qu_like,
            actionPendingIntent(context, PlayerWidgetActions.ACTION_LIKE),
        )
        val rowIds = intArrayOf(R.id.qu_row_0, R.id.qu_row_1, R.id.qu_row_2, R.id.qu_row_3)
        val coverIds = intArrayOf(
            R.id.qu_cover_0, R.id.qu_cover_1, R.id.qu_cover_2, R.id.qu_cover_3,
        )
        val titleIds = intArrayOf(
            R.id.qu_title_0, R.id.qu_title_1, R.id.qu_title_2, R.id.qu_title_3,
        )
        val artistIds = intArrayOf(
            R.id.qu_artist_0, R.id.qu_artist_1, R.id.qu_artist_2, R.id.qu_artist_3,
        )
        val durationIds = intArrayOf(
            R.id.qu_duration_0, R.id.qu_duration_1, R.id.qu_duration_2, R.id.qu_duration_3,
        )
        for (index in rowIds.indices) {
            val row = snapshot.queueRows.getOrNull(index)
            if (row == null) {
                views.setViewVisibility(rowIds[index], View.GONE)
            } else {
                views.setViewVisibility(rowIds[index], View.VISIBLE)
                setCover(views, coverIds[index], covers.queue.getOrNull(index))
                views.setTextViewText(titleIds[index], row.track.title)
                views.setTextViewText(artistIds[index], row.track.artist)
                views.setTextViewText(
                    durationIds[index],
                    formatDuration(row.track.durationSeconds),
                )
                // Current row opens the player; a queued row jumps
                // to it in the live queue.
                views.setOnClickPendingIntent(
                    rowIds[index],
                    if (row.isCurrent || row.queueIndex < 0) {
                        openAppPendingIntent(context)
                    } else {
                        playQueueIndexPendingIntent(context, row.queueIndex)
                    },
                )
            }
        }
        views.setOnClickPendingIntent(R.id.qu_root, openAppPendingIntent(context))
    }

    // -----------------------------------------------------------------
    // Shared view pieces
    // -----------------------------------------------------------------

    /** Cover bitmap, or the logo placeholder until the cover push. */
    private fun setCover(views: RemoteViews, viewId: Int, bitmap: Bitmap?) {
        if (bitmap != null) {
            views.setImageViewBitmap(viewId, bitmap)
        } else {
            views.setImageViewResource(viewId, R.drawable.verieon_logo_note)
        }
    }

    /**
     * Heart: filled + fixed accent when liked, outline + white when
     * not; hidden when nothing is playing (nothing to like).
     */
    private fun setHeart(
        views: RemoteViews,
        viewId: Int,
        snapshot: NewWidgetsSnapshot,
        goneWhenNoTrack: Boolean = true,
    ) {
        views.setImageViewResource(
            viewId,
            if (snapshot.isLiked) R.drawable.ic_widget_heart
            else R.drawable.ic_widget_heart_outline,
        )
        runCatching {
            views.setInt(
                viewId,
                "setColorFilter",
                if (snapshot.isLiked) WidgetTheme.ACCENT else Color.WHITE,
            )
        }
        views.setViewVisibility(
            viewId,
            when {
                snapshot.hasTrack -> View.VISIBLE
                goneWhenNoTrack -> View.GONE
                else -> View.INVISIBLE
            },
        )
    }

    private fun setPlayPause(
        context: Context,
        views: RemoteViews,
        viewId: Int,
        isPlaying: Boolean,
    ) {
        views.setImageViewResource(
            viewId,
            if (isPlaying) android.R.drawable.ic_media_pause
            else android.R.drawable.ic_media_play,
        )
        views.setOnClickPendingIntent(
            viewId,
            actionPendingIntent(context, PlayerWidgetActions.ACTION_TOGGLE),
        )
    }

    /** Progress bar (max 1000), fixed accent tint on API 31+. */
    private fun setProgress(views: RemoteViews, viewId: Int, fraction: Float) {
        views.setProgressBar(viewId, 1000, (fraction.coerceIn(0f, 1f) * 1000).toInt(), false)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching {
                views.setColorStateList(
                    viewId,
                    "setProgressTintList",
                    ColorStateList.valueOf(WidgetTheme.ACCENT),
                )
            }
        }
    }

    /**
     * The round-cover disc, drawn in code like the hero orb:
     * circular cover (logo on dark when no cover yet), a faint full
     * track ring, the accent progress ring (sweep = progress, from
     * the top), and a white play triangle / pause bars on a dark
     * centre disc so the glyph reads over any cover.
     */
    private fun buildDiscBitmap(
        context: Context,
        cover: Bitmap?,
        isPlaying: Boolean,
        progressFraction: Float,
    ): Bitmap {
        val sizePx = DISC_PX
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val center = sizePx / 2f
        val coverRadius = center - 16f
        // Dark disc under everything (also the no-cover state).
        val discPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF2C2C2E.toInt()
            style = Paint.Style.FILL
        }
        canvas.drawCircle(center, center, coverRadius, discPaint)
        val art = cover ?: runCatching {
            BitmapFactory.decodeResource(context.resources, R.drawable.verieon_logo_note)
        }.getOrNull()
        if (art != null && art.width > 0 && art.height > 0) {
            val shader = BitmapShader(art, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
            // Centre-crop the art into the circle.
            val scale = (coverRadius * 2f) / minOf(art.width, art.height).toFloat()
            val matrix = Matrix().apply {
                setScale(scale, scale)
                postTranslate(
                    center - art.width * scale / 2f,
                    center - art.height * scale / 2f,
                )
            }
            shader.setLocalMatrix(matrix)
            val artPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.shader = shader }
            canvas.drawCircle(center, center, coverRadius, artPaint)
        }
        // Progress ring around the cover.
        val ringRect = RectF(8f, 8f, sizePx - 8f, sizePx - 8f)
        val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x44FFFFFF
            style = Paint.Style.STROKE
            strokeWidth = 10f
        }
        canvas.drawArc(ringRect, 0f, 360f, false, trackPaint)
        if (progressFraction > 0f) {
            val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = WidgetTheme.ACCENT
                style = Paint.Style.STROKE
                strokeWidth = 10f
                strokeCap = Paint.Cap.ROUND
            }
            canvas.drawArc(
                ringRect,
                -90f,
                360f * progressFraction.coerceIn(0f, 1f),
                false,
                ringPaint,
            )
        }
        // Centre glyph on its own dark disc.
        val glyphDiscPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x99000000.toInt()
            style = Paint.Style.FILL
        }
        canvas.drawCircle(center, center, sizePx * 0.17f, glyphDiscPaint)
        val glyphPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.FILL
        }
        if (isPlaying) {
            val barWidth = sizePx * 0.055f
            val barHeight = sizePx * 0.17f
            val gap = sizePx * 0.035f
            canvas.drawRect(
                center - gap - barWidth, center - barHeight / 2f,
                center - gap, center + barHeight / 2f, glyphPaint,
            )
            canvas.drawRect(
                center + gap, center - barHeight / 2f,
                center + gap + barWidth, center + barHeight / 2f, glyphPaint,
            )
        } else {
            val path = Path().apply {
                moveTo(center - sizePx * 0.055f, center - sizePx * 0.095f)
                lineTo(center - sizePx * 0.055f, center + sizePx * 0.095f)
                lineTo(center + sizePx * 0.105f, center)
                close()
            }
            canvas.drawPath(path, glyphPaint)
        }
        return bitmap
    }

    // -----------------------------------------------------------------
    // PendingIntents
    // -----------------------------------------------------------------

    private fun actionPendingIntent(context: Context, action: String): PendingIntent {
        val intent = Intent(context, PlayerWidgetActionReceiver::class.java)
            .setAction(action)
        return PendingIntent.getBroadcast(
            context,
            action.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    /**
     * Tap a recent track = play it. The data URI + request code are
     * per-track so each row's extras survive — PendingIntent
     * identity ignores extras, so without them every row would
     * share (and overwrite) one PendingIntent.
     */
    private fun playTrackPendingIntent(context: Context, track: Track): PendingIntent {
        val intent = Intent(context, PlayerWidgetActionReceiver::class.java)
            .setAction(PlayerWidgetActions.ACTION_PLAY_TRACK)
            .setData(Uri.parse("verieon://widget/track/${track.videoId}"))
            .putExtra(PlayerWidgetActions.EXTRA_VIDEO_ID, track.videoId)
            .putExtra(PlayerWidgetActions.EXTRA_TITLE, track.title)
            .putExtra(PlayerWidgetActions.EXTRA_ARTIST, track.artist)
            .putExtra(PlayerWidgetActions.EXTRA_THUMBNAIL_URL, track.thumbnailUrl)
            .putExtra(
                PlayerWidgetActions.EXTRA_DURATION_SECONDS,
                track.durationSeconds ?: -1L,
            )
        return PendingIntent.getBroadcast(
            context,
            PlayerWidgetActions.ACTION_PLAY_TRACK.hashCode() + track.videoId.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    /** Tap a queued row = jump to that queue index (per-index identity). */
    private fun playQueueIndexPendingIntent(context: Context, index: Int): PendingIntent {
        val intent = Intent(context, PlayerWidgetActionReceiver::class.java)
            .setAction(PlayerWidgetActions.ACTION_PLAY_QUEUE_INDEX)
            .setData(Uri.parse("verieon://widget/queue/$index"))
            .putExtra(PlayerWidgetActions.EXTRA_QUEUE_INDEX, index)
        return PendingIntent.getBroadcast(
            context,
            PlayerWidgetActions.ACTION_PLAY_QUEUE_INDEX.hashCode() + index,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    /** Tapping the widget body opens the app (the player). */
    private fun openAppPendingIntent(context: Context): PendingIntent =
        PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
}

/**
 * Shared provider shape: valid placeholder RemoteViews
 * synchronously first (the host must never wait on the async
 * refresh), then the live refresh — same as the existing widgets.
 */
abstract class NewWidgetProvider(private val kind: NewWidgetKind) : AppWidgetProvider() {
    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        runCatching {
            appWidgetManager.updateAppWidget(
                appWidgetIds,
                NewWidgetsUpdater.buildPlaceholderViews(context, kind),
            )
        }
        NewWidgetsUpdater.requestUpdate(context)
    }
}

/** Now Playing bar (4x1): cover, title/artist, progress, heart, controls. */
class NowPlayingWidgetProvider : NewWidgetProvider(NewWidgetKind.NOW_PLAYING)

/** Recently Played (4x2): current song + last 5 history tracks. */
class RecentlyPlayedWidgetProvider : NewWidgetProvider(NewWidgetKind.RECENTLY_PLAYED)

/** Round Cover (2x2): circular cover + progress ring + glyph, heart. */
class RoundCoverWidgetProvider : NewWidgetProvider(NewWidgetKind.ROUND_COVER)

/** Mini Pill (2x1): cover, title/artist, play/pause. */
class MiniPillWidgetProvider : NewWidgetProvider(NewWidgetKind.MINI_PILL)

/** Big Cover Card (2x2): big cover, title/artist, heart, controls. */
class BigCoverWidgetProvider : NewWidgetProvider(NewWidgetKind.BIG_COVER)

/** Lyrics (4x2): current synced line + next two, controls, progress. */
class LyricsWidgetProvider : NewWidgetProvider(NewWidgetKind.LYRICS)

/** Queue / Up Next (4x2): current row + next 3, heart. */
class QueueWidgetProvider : NewWidgetProvider(NewWidgetKind.QUEUE)
