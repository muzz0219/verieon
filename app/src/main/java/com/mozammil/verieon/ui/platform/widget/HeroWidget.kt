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
import com.mozammil.verieon.domain.player.PlayerManager
import com.mozammil.verieon.ui.skin.SkinRegistry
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
 * - Colours follow the ACTIVE skin: the orb ring, the filled heart
 *   and the progress bar use [Skin.accentArgb] of the skin stored
 *   in [PreferencesStore], read fresh on every update. Nothing
 *   here is locked to one skin.
 * - Updates: [PlayerWidgetUpdater]-style push. [PlaybackService]
 *   calls [HeroWidgetUpdater.requestUpdate] on every track /
 *   play-state change (same collect block as the existing widgets);
 *   the provider also refreshes on placement. The progress bar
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
    val hasTrack: Boolean,
    val isLiked: Boolean,
    /** 0..1, position at the last refresh. */
    val progressFraction: Float,
    /** Active skin accent, ARGB int. */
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
}

object HeroWidgetUpdater {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    /** Fire-and-forget refresh for the hero widget. */
    fun requestUpdate(context: Context) {
        val appContext = context.applicationContext
        scope.launch { updateAll(appContext) }
    }

    /** Refresh the hero provider from the live player state. */
    suspend fun updateAll(context: Context) {
        val snapshot = readSnapshot(context)
        val manager = AppWidgetManager.getInstance(context)
        val component = ComponentName(context, HeroWidgetProvider::class.java)
        if (manager.getAppWidgetIds(component).isEmpty()) return
        manager.updateAppWidget(component, buildViews(context, snapshot))
    }

    /**
     * Snapshot from the PlayerManager StateFlows (the same source of
     * truth the app UI reads). A missing track — fresh process,
     * queue not restored yet, or nothing ever played — is the
     * "Nothing playing" placeholder, never a throw: the widget must
     * never crash the home screen.
     */
    private suspend fun readSnapshot(context: Context): HeroSnapshot {
        val entryPoint = runCatching {
            EntryPointAccessors.fromApplication(context, HeroWidgetEntryPoint::class.java)
        }.getOrNull()
        val accent = runCatching {
            val skinKey = entryPoint?.preferencesStore()?.skinKey?.first()
            SkinRegistry.forKey(skinKey).accentArgb.toInt()
        }.getOrDefault(SkinRegistry.DEFAULT.accentArgb.toInt())
        val playerManager = entryPoint?.playerManager() ?: return HeroSnapshot(
            title = "Verieon",
            artist = "Nothing playing",
            isPlaying = false,
            artworkBitmap = null,
            hasTrack = false,
            isLiked = false,
            progressFraction = 0f,
            accentColor = accent,
        )
        val track = playerManager.currentTrack.value ?: return HeroSnapshot(
            title = "Verieon",
            artist = "Nothing playing",
            isPlaying = false,
            artworkBitmap = null,
            hasTrack = false,
            isLiked = false,
            progressFraction = 0f,
            accentColor = accent,
        )
        val liked = runCatching {
            entryPoint.libraryRepository().isLiked(track.videoId).first()
        }.getOrDefault(false)
        val duration = playerManager.durationMs.value
        val position = playerManager.positionMs.value.coerceAtLeast(0L)
        val fraction = if (duration > 0) {
            (position.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }
        // Full-bleed cover wants more pixels than the 256px the
        // small widgets load; 512px stays sharp on a 4x2 widget.
        val artwork = track.thumbnailUrl
            ?.let { runCatching { PlayerWidgetUpdater.loadArtworkBitmap(context, it, size = 512) }.getOrNull() }
            ?.let { roundedBitmap(it, 20f * context.resources.displayMetrics.density) }
        return HeroSnapshot(
            title = track.title.ifBlank { "Verieon" },
            artist = track.artist.ifBlank { "Nothing playing" },
            isPlaying = playerManager.isPlaying.value,
            artworkBitmap = artwork,
            hasTrack = track.title.isNotBlank(),
            isLiked = liked,
            progressFraction = fraction,
            accentColor = accent,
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
        views.setImageViewBitmap(
            R.id.widget_hero_orb,
            buildOrbBitmap(snapshot.isPlaying, snapshot.progressFraction, snapshot.accentColor),
        )
        // Heart: filled + skin accent when liked, outline + white
        // when not. Hidden when nothing is playing (nothing to like).
        views.setImageViewResource(
            R.id.widget_hero_like,
            if (snapshot.isLiked) R.drawable.ic_widget_heart else R.drawable.ic_widget_heart_outline,
        )
        views.setInt(
            R.id.widget_hero_like,
            "setColorFilter",
            if (snapshot.isLiked) snapshot.accentColor else Color.WHITE,
        )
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
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            views.setColorStateList(
                R.id.widget_hero_progress,
                "setProgressTintList",
                ColorStateList.valueOf(snapshot.accentColor),
            )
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
        HeroWidgetUpdater.requestUpdate(context)
    }
}
