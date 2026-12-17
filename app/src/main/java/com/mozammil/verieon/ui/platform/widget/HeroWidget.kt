package com.mozammil.verieon.ui.platform.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.os.Build
import android.view.View
import android.widget.RemoteViews
import com.mozammil.verieon.R
import com.mozammil.verieon.data.local.PreferencesStore
import com.mozammil.verieon.data.repository.LibraryRepository
import com.mozammil.verieon.data.repository.LyricsRepository
import com.mozammil.verieon.domain.player.PlayerManager
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * "Orb on Hero Cover" home-screen widget
 * (feat/widget-orb-hero-cover, locked design — do not redesign).
 *
 * 4x2. The cover art fills the whole widget; title + artist sit
 * bottom-left; a floating orb (play/pause, progress ring) sits
 * bottom-right; a heart sits top-right; a progress bar runs along
 * the bottom edge.
 *
 * Locked behaviours:
 * - Orb tap = play/pause. The whole orb (dark disc + progress ring
 *   + play/pause glyph) is one bitmap drawn by [buildOrbBitmap] —
 *   RemoteViews cannot draw a ring, so the ring is painted in code.
 * - Prev/next: NO visible buttons and NO swipe detection — Android
 *   widgets only deliver taps. The cover is two invisible tap zones
 *   (left half = previous, right half = next), declared above the
 *   artwork and below the orb/heart, so the orb/heart win where they
 *   overlap and taps on the (non-clickable) title fall through to
 *   the zone beneath.
 * - Like: heart top-right. Tap toggles the persisted like through
 *   the SAME Room liked-tracks store the in-app heart uses
 *   ([LibraryRepository.toggleLike], handled by
 *   [PlayerWidgetActionReceiver]); the widget refreshes right after
 *   so the heart fills immediately.
 * - Colours are FIXED and skin-independent (boss, 12 Dec 23:26):
 *   the orb ring, filled heart and progress bar use
 *   [WidgetTheme.ACCENT] on every skin; the cover art itself
 *   provides the per-song colour.
 * - Updates: [PlayerWidgetUpdater]-style push. [PlaybackService]
 *   calls [HeroWidgetUpdater.requestUpdate] on every track /
 *   play-state change (same collect block as the existing widgets);
 *   the provider pushes a static placeholder synchronously on
 *   placement, then refreshes. The progress bar
 *   shows the position at the last refresh — it does not tick every
 *   second (no ticker, no playback-code change).
 *
 * Classic RemoteViews AppWidgetProvider, like the existing widgets
 * — the app has no Glance dependency and the existing
 * [PlayerWidgetUpdater] pattern (MediaController snapshot +
 * RemoteViews + PendingIntents to the shared action receiver) is
 * the established one. This widget reads its snapshot from the
 * [PlayerManager] StateFlows instead (same source of truth, and it
 * also carries the videoId the like needs, which MediaMetadata
 * does not) via a Hilt entry point — the updater itself stays a
 * plain object like the existing one.
 *
 * Playback code is untouched: taps only send play/pause/next/
 * previous/like through the existing [PlayerManager] /
 * [LibraryRepository] paths, and the service is started first by
 * the shared receiver exactly as for the existing widgets.
 */

/** One snapshot of what the hero widget shows. */
private data class HeroSnapshot(
    val title: String,
    val artist: String,
    val isPlaying: Boolean,
    val artworkBitmap: Bitmap?,
    /** Cover URLs to try in order (fix/widget-cover-errors). */
    val artworkUrls: List<String> = emptyList(),
    val hasTrack: Boolean,
    val isLiked: Boolean,
    /** 0..1, position at the last refresh. */
    val progressFraction: Float,
    /** Fixed widget accent, ARGB int. */
    val accentColor: Int,
)

/**
 * Hilt entry point for the plain-object updater. The updater is not
 * a Hilt class (same as PlayerWidgetUpdater); the entry point is how
 * it reaches the app's singletons without a second copy of them.
 */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface HeroWidgetEntryPoint {
    fun playerManager(): PlayerManager
    fun preferencesStore(): PreferencesStore
    fun libraryRepository(): LibraryRepository

    // Seven-widget family (12 Dec 2026): the lyrics widget reads
    // CACHED lyrics through this (lyricsFlow is a Room read; a
    // widget refresh never triggers a network lyrics fetch).
    fun lyricsRepository(): LyricsRepository
}

object HeroWidgetUpdater {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    /**
     * Cover pixels loaded for the hero artwork. 512px ARGB_8888 is
     * exactly 1 MB — the Binder transaction limit — so a 512px cover
     * makes updateAppWidget throw TransactionTooLargeException
     * whenever a track is playing. 320px (~410 KB) stays sharp on a
     * 4x2 widget and leaves room for the orb bitmap + parcel overhead.
     */
    internal const val ARTWORK_SIZE_PX = 320

    /** Empty-state copy: shown when nothing has ever played. */
    internal const val EMPTY_TITLE = "Verieon"
    internal const val EMPTY_ARTIST = "Play a song in Verieon"

    /** Fire-and-forget refresh for the hero widget. Never throws. */
    fun requestUpdate(context: Context) {
        val appContext = context.applicationContext
        scope.launch {
            runCatching { updateAll(appContext) }
                .onFailure { runCatching { updateFallback(appContext) } }
        }
    }

    /** Refresh the hero provider from the live player state. Never throws. */
    suspend fun updateAll(context: Context) {
        try {
            val manager = AppWidgetManager.getInstance(context)
            val component = ComponentName(context, HeroWidgetProvider::class.java)
            if (manager.getAppWidgetIds(component).isEmpty()) return
            val snapshot = readSnapshot(context)
            // Two-step (fix/widget-cover-errors): title/orb/heart
            // push first — with the cached cover when the track is
            // unchanged, so play/pause never flashes the empty
            // panel — then the cover push once it loads through the
            // candidate URLs (one dead URL, e.g. a maxresdefault
            // 404, no longer means no cover).
            val cached = cachedRoundedArtwork(snapshot.artworkUrls)
            manager.updateAppWidget(
                component,
                buildViews(context, snapshot.copy(artworkBitmap = cached)),
            )
            if (snapshot.artworkUrls.isNotEmpty() && cached == null) {
                val bitmap = loadCover(context, snapshot.artworkUrls)
                if (bitmap != null) {
                    manager.updateAppWidget(
                        component,
                        buildViews(context, snapshot.copy(artworkBitmap = bitmap)),
                    )
                }
            }
        } catch (t: Throwable) {
            // The widget must never end up without valid RemoteViews:
            // any failure (Hilt graph, artwork, binder size) falls
            // back to the static placeholder instead of the launcher's
            // "error loading widget" panel.
            updateFallback(context)
        }
    }

    /** Push the static placeholder to every placed hero widget. Never throws. */
    fun updateFallback(context: Context) {
        runCatching {
            val manager = AppWidgetManager.getInstance(context)
            val component = ComponentName(context, HeroWidgetProvider::class.java)
            if (manager.getAppWidgetIds(component).isEmpty()) return
            manager.updateAppWidget(component, buildPlaceholderViews(context))
        }
    }

    // Last rounded cover, keyed by candidate list — same-track
    // refreshes reuse it instead of reloading + flashing.
    @Volatile
    private var cachedCoverKey: String? = null

    @Volatile
    private var cachedCoverBitmap: Bitmap? = null

    private fun cachedRoundedArtwork(urls: List<String>): Bitmap? =
        if (urls.isNotEmpty() && cachedCoverKey == urls.joinToString("|")) {
            cachedCoverBitmap
        } else {
            null
        }

    private suspend fun loadCover(context: Context, urls: List<String>): Bitmap? {
        val loaded = runCatching {
            PlayerWidgetUpdater.loadArtworkBitmap(context, urls, size = ARTWORK_SIZE_PX)
        }.getOrNull() ?: return null
        val rounded = runCatching {
            roundedBitmap(loaded, 20f * context.resources.displayMetrics.density)
        }.getOrDefault(loaded)
        cachedCoverKey = urls.joinToString("|")
        cachedCoverBitmap = rounded
        return rounded
    }

    /**
     * Fully static RemoteViews: no Hilt, no DataStore, no Room, no
     * network, no snapshot — so it can be delivered synchronously
     * from onUpdate and as a last resort from any failure. Orb is
     * the play glyph on the fixed widget accent; heart hidden
     * (nothing to like); progress 0. Taps are wired so the widget
     * works even before the first live refresh lands.
     */
    fun buildPlaceholderViews(context: Context): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_hero)
        runCatching {
            views.setTextViewText(R.id.widget_hero_title, EMPTY_TITLE)
            views.setTextViewText(R.id.widget_hero_artist, EMPTY_ARTIST)
            views.setViewVisibility(R.id.widget_hero_artwork, View.INVISIBLE)
            views.setViewVisibility(R.id.widget_hero_like, View.INVISIBLE)
            views.setProgressBar(R.id.widget_hero_progress, 1000, 0, false)
            runCatching {
                views.setImageViewBitmap(
                    R.id.widget_hero_orb,
                    buildOrbBitmap(
                        isPlaying = false,
                        progressFraction = 0f,
                        accentColor = WidgetTheme.ACCENT,
                    ),
                )
            }.onFailure {
                views.setImageViewResource(
                    R.id.widget_hero_orb,
                    android.R.drawable.ic_media_play,
                )
            }
            views.setOnClickPendingIntent(
                R.id.widget_hero_orb,
                actionPendingIntent(context, PlayerWidgetActions.ACTION_TOGGLE),
            )
            views.setOnClickPendingIntent(
                R.id.widget_hero_prev_zone,
                actionPendingIntent(context, PlayerWidgetActions.ACTION_PREVIOUS),
            )
            views.setOnClickPendingIntent(
                R.id.widget_hero_next_zone,
                actionPendingIntent(context, PlayerWidgetActions.ACTION_NEXT),
            )
            views.setOnClickPendingIntent(
                R.id.widget_hero_like,
                actionPendingIntent(context, PlayerWidgetActions.ACTION_LIKE),
            )
        }
        return views
    }

    /** Placeholder snapshot: nothing playing, nothing to like. */
    private fun placeholderSnapshot(accent: Int): HeroSnapshot = HeroSnapshot(
        title = EMPTY_TITLE,
        artist = EMPTY_ARTIST,
        isPlaying = false,
        artworkBitmap = null,
        hasTrack = false,
        isLiked = false,
        progressFraction = 0f,
        accentColor = WidgetTheme.ACCENT,
    )

    /**
     * Snapshot from the PlayerManager StateFlows (the same source of
     * truth the app UI reads). A missing track — fresh process,
     * queue not restored yet, or nothing ever played — is the
     * "Play a song in Verieon" placeholder, never a throw: the widget must
     * never crash the home screen. The whole read is guarded: the
     * Hilt graph behind [HeroWidgetEntryPoint] builds the entire
     * player (PlayerManager eagerly builds ExoPlayer in init and
     * rethrows on failure), so a construction failure in the cold
     * widget process must degrade to the placeholder, not kill the
     * update and leave the launcher showing its error panel.
     */
    private suspend fun readSnapshot(context: Context): HeroSnapshot {
        return runCatching { readSnapshotUnsafe(context) }
            .getOrElse { placeholderSnapshot(WidgetTheme.ACCENT) }
    }

    private suspend fun readSnapshotUnsafe(context: Context): HeroSnapshot {
        val entryPoint = runCatching {
            EntryPointAccessors.fromApplication(context, HeroWidgetEntryPoint::class.java)
        }.getOrNull()
        // PlayerManager construction can throw (whole Hilt graph +
        // eager ExoPlayer build) — a failure here is "nothing
        // playing", not a reason to lose the widget.
        val entry = entryPoint ?: return placeholderSnapshot(WidgetTheme.ACCENT)
        val playerManager = runCatching { entry.playerManager() }.getOrNull()
            ?: return placeholderSnapshot(WidgetTheme.ACCENT)
        val track = playerManager.currentTrack.value ?: return placeholderSnapshot(WidgetTheme.ACCENT)
        val liked = runCatching {
            entry.libraryRepository().isLiked(track.videoId).first()
        }.getOrDefault(false)
        val duration = playerManager.durationMs.value
        val position = playerManager.positionMs.value.coerceAtLeast(0L)
        val fraction = if (duration > 0) {
            (position.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }
        // Full-bleed cover wants more pixels than the 256px the
        // small widgets load, but ARTWORK_SIZE_PX is capped for the
        // Binder limit (see above) — 512px threw
        // TransactionTooLargeException on updateAppWidget. The
        // cover itself loads in updateAll's second step through
        // the shared candidate list (sized rewrite -> original ->
        // hqdefault), so a dead hi-res URL still yields a cover.
        return HeroSnapshot(
            title = track.title.ifBlank { EMPTY_TITLE },
            artist = track.artist.ifBlank { "Unknown artist" },
            isPlaying = playerManager.isPlaying.value,
            artworkBitmap = null,
            artworkUrls = PlayerWidgetUpdater.artworkCandidates(
                track.thumbnailUrl,
                track.videoId,
                ARTWORK_SIZE_PX,
            ),
            hasTrack = track.title.isNotBlank(),
            isLiked = liked,
            progressFraction = fraction,
            accentColor = WidgetTheme.ACCENT,
        )
    }

    private fun buildViews(
        context: Context,
        snapshot: HeroSnapshot,
    ): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_hero)
        views.setTextViewText(R.id.widget_hero_title, snapshot.title)
        views.setTextViewText(R.id.widget_hero_artist, snapshot.artist)
        if (snapshot.artworkBitmap != null) {
            views.setViewVisibility(R.id.widget_hero_artwork, View.VISIBLE)
            views.setImageViewBitmap(R.id.widget_hero_artwork, snapshot.artworkBitmap)
        } else {
            // No artwork: hide the cover so the rounded dark panel
            // shows instead of a stretched logo.
            views.setViewVisibility(R.id.widget_hero_artwork, View.INVISIBLE)
        }
        // Orb bitmap: Bitmap.createBitmap can throw (OOM is an Error,
        // not an Exception) — fall back to a stock glyph so the orb
        // still shows and still taps instead of losing the widget.
        runCatching {
            views.setImageViewBitmap(
                R.id.widget_hero_orb,
                buildOrbBitmap(snapshot.isPlaying, snapshot.progressFraction, snapshot.accentColor),
            )
        }.onFailure {
            views.setImageViewResource(
                R.id.widget_hero_orb,
                if (snapshot.isPlaying) android.R.drawable.ic_media_pause
                else android.R.drawable.ic_media_play,
            )
        }
        // Heart: filled + fixed accent when liked, outline + white
        // when not. Hidden when nothing is playing (nothing to like).
        views.setImageViewResource(
            R.id.widget_hero_like,
            if (snapshot.isLiked) R.drawable.ic_widget_heart else R.drawable.ic_widget_heart_outline,
        )
        // setColorFilter(int) exists on ImageView since API 1, but
        // the call is recorded as a reflection action applied later
        // in the launcher process — guard the record so an exotic
        // host can never take the whole RemoteViews down with it.
        runCatching {
            views.setInt(
                R.id.widget_hero_like,
                "setColorFilter",
                if (snapshot.isLiked) snapshot.accentColor else Color.WHITE,
            )
        }
        views.setViewVisibility(
            R.id.widget_hero_like,
            if (snapshot.hasTrack) View.VISIBLE else View.INVISIBLE,
        )
        // Progress bar along the bottom edge (max 1000).
        views.setProgressBar(
            R.id.widget_hero_progress,
            1000,
            (snapshot.progressFraction * 1000).toInt(),
            false,
        )
        // setColorStateList exists on RemoteViews only from API 31;
        // older Android keeps the white tint from the layout XML.
        // Guarded like the heart tint above: a reflection action
        // that fails on an exotic host must not sink the widget.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching {
                views.setColorStateList(
                    R.id.widget_hero_progress,
                    "setProgressTintList",
                    ColorStateList.valueOf(snapshot.accentColor),
                )
            }
        }
        // Taps: orb = play/pause; cover halves = previous / next;
        // heart = like. No "open app" tap on the cover — the whole
        // cover is the two skip zones, as locked.
        views.setOnClickPendingIntent(
            R.id.widget_hero_orb,
            actionPendingIntent(context, PlayerWidgetActions.ACTION_TOGGLE),
        )
        views.setOnClickPendingIntent(
            R.id.widget_hero_prev_zone,
            actionPendingIntent(context, PlayerWidgetActions.ACTION_PREVIOUS),
        )
        views.setOnClickPendingIntent(
            R.id.widget_hero_next_zone,
            actionPendingIntent(context, PlayerWidgetActions.ACTION_NEXT),
        )
        views.setOnClickPendingIntent(
            R.id.widget_hero_like,
            actionPendingIntent(context, PlayerWidgetActions.ACTION_LIKE),
        )
        return views
    }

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
     * Draws the whole orb into one bitmap: a translucent dark disc,
     * a faint full track ring, the accent progress ring (sweep =
     * [progressFraction] of a full circle, from the top), and a
     * white play triangle / pause bars in the centre.
     */
    private fun buildOrbBitmap(
        isPlaying: Boolean,
        progressFraction: Float,
        accentColor: Int,
        sizePx: Int = 168,
    ): Bitmap {
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val center = sizePx / 2f
        val discPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xCC000000.toInt()
            style = Paint.Style.FILL
        }
        canvas.drawCircle(center, center, center - 4f, discPaint)
        val ringRect = RectF(8f, 8f, sizePx - 8f, sizePx - 8f)
        val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x44FFFFFF
            style = Paint.Style.STROKE
            strokeWidth = 10f
        }
        canvas.drawArc(ringRect, 0f, 360f, false, trackPaint)
        if (progressFraction > 0f) {
            val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = accentColor
                style = Paint.Style.STROKE
                strokeWidth = 10f
                strokeCap = Paint.Cap.ROUND
            }
            canvas.drawArc(ringRect, -90f, 360f * progressFraction, false, ringPaint)
        }
        val glyphPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.FILL
        }
        if (isPlaying) {
            val barWidth = sizePx * 0.09f
            val barHeight = sizePx * 0.30f
            val gap = sizePx * 0.06f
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
                moveTo(center - sizePx * 0.10f, center - sizePx * 0.17f)
                lineTo(center - sizePx * 0.10f, center + sizePx * 0.17f)
                lineTo(center + sizePx * 0.19f, center)
                close()
            }
            canvas.drawPath(path, glyphPaint)
        }
        return bitmap
    }

    /**
     * Rounds the artwork's corners (20dp, the same radius as the
     * widget panel) so the full-bleed cover does not poke square
     * corners out of the rounded panel.
     */
    private fun roundedBitmap(source: Bitmap, radiusPx: Float): Bitmap {
        val out = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = BitmapShader(source, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        }
        canvas.drawRoundRect(
            RectF(0f, 0f, source.width.toFloat(), source.height.toFloat()),
            radiusPx,
            radiusPx,
            paint,
        )
        return out
    }
}

/** "Orb on Hero Cover" widget (4x2): cover art + orb + tap zones + heart. */
class HeroWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        // Deliver valid RemoteViews synchronously first: the host
        // must never be left waiting on the async refresh — if the
        // process is killed after onUpdate returns, or the refresh
        // dies anywhere (Hilt graph, artwork, binder size), the
        // widget still shows a working placeholder instead of the
        // launcher's "error loading widget" panel. The live refresh
        // follows immediately after.
        runCatching {
            appWidgetManager.updateAppWidget(
                appWidgetIds,
                HeroWidgetUpdater.buildPlaceholderViews(context),
            )
        }
        HeroWidgetUpdater.requestUpdate(context)
    }
}
