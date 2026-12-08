package com.mozammil.verieon.ui.platform.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.view.View
import android.widget.RemoteViews
import androidx.core.content.ContextCompat
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import coil.Coil
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.mozammil.verieon.MainActivity
import com.mozammil.verieon.R
import com.mozammil.verieon.data.local.PreferencesStore
import com.mozammil.verieon.data.repository.LibraryRepository
import com.mozammil.verieon.domain.downloads.DownloadManager
import com.mozammil.verieon.domain.player.PlaybackService
import com.mozammil.verieon.domain.player.PlayerManager
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import javax.inject.Inject
import kotlin.coroutines.resume

/**
 * Home-screen widgets (fix/features-platform, 1 Dec 2026 — Echo
 * §1.5 "Home-screen widgets" parity, own code).
 *
 * Two REAL AppWidgets, both wired to the real player through the
 * [PlaybackService] MediaSession — no fake now-playing:
 *
 * - [PlayerWidgetProvider]: artwork + title + artist + previous /
 *   play-pause / next.
 * - [CompactPlayerWidgetProvider]: title + play-pause / next.
 *
 * How it works: [PlayerWidgetUpdater] connects a MediaController
 * to the session and reads the live metadata + play state, then
 * pushes RemoteViews. [PlaybackService] calls it on every track /
 * play-state change (its flow collection), so the widget follows
 * playback while the service is alive; the providers also refresh
 * on placement ([AppWidgetProvider.onUpdate]). Button taps go to
 * [PlayerWidgetActionReceiver], which drives the same
 * [PlayerManager] the app uses (starting the service first so the
 * session + notification exist). When nothing is playing / the
 * session is unreachable, the widget honestly shows "Nothing
 * playing" instead of stale song data.
 */
object PlayerWidgetActions {
    const val ACTION_TOGGLE = "com.mozammil.verieon.widget.TOGGLE"
    const val ACTION_NEXT = "com.mozammil.verieon.widget.NEXT"
    const val ACTION_PREVIOUS = "com.mozammil.verieon.widget.PREVIOUS"
    // feat/widget-orb-hero-cover: the hero widget's heart. Handled
    // by the same receiver below, through the same Room liked-tracks
    // store the in-app heart uses.
    const val ACTION_LIKE = "com.mozammil.verieon.widget.LIKE"
}

/** One snapshot of what the widget shows. */
private data class WidgetSnapshot(
    val title: String,
    val artist: String,
    val isPlaying: Boolean,
    val artworkBitmap: Bitmap?,
    val hasTrack: Boolean,
)

object PlayerWidgetUpdater {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    /** Fire-and-forget refresh for both widget sizes. */
    fun requestUpdate(context: Context) {
        val appContext = context.applicationContext
        scope.launch { updateAll(appContext) }
    }

    /** Refresh both providers from the live MediaSession. */
    suspend fun updateAll(context: Context) {
        val snapshot = readSnapshot(context)
        val manager = AppWidgetManager.getInstance(context)
        updateProvider(
            context, manager,
            ComponentName(context, PlayerWidgetProvider::class.java),
            snapshot, compact = false,
        )
        updateProvider(
            context, manager,
            ComponentName(context, CompactPlayerWidgetProvider::class.java),
            snapshot, compact = true,
        )
    }

    private fun updateProvider(
        context: Context,
        manager: AppWidgetManager,
        component: ComponentName,
        snapshot: WidgetSnapshot,
        compact: Boolean,
    ) {
        val ids = manager.getAppWidgetIds(component)
        if (ids.isEmpty()) return
        val views = buildViews(context, snapshot, compact)
        manager.updateAppWidget(component, views)
    }

    /**
     * Read the live session state. A failed controller connection
     * (service not running, no session yet) is a placeholder
     * snapshot, never a throw — the widget must never crash the
     * home screen.
     */
    private suspend fun readSnapshot(context: Context): WidgetSnapshot {
        val controller = try {
            connectController(context)
        } catch (_: Exception) {
            null
        } ?: return WidgetSnapshot(
            title = "Verieon",
            artist = "Nothing playing",
            isPlaying = false,
            artworkBitmap = null,
            hasTrack = false,
        )
        return try {
            val metadata = controller.mediaMetadata
            val title = metadata.title?.toString().orEmpty()
            val artist = metadata.artist?.toString().orEmpty()
            val artworkBitmap = metadata.artworkUri?.toString()
                ?.let { loadArtworkBitmap(context, it) }
            WidgetSnapshot(
                title = title.ifBlank { "Verieon" },
                artist = artist.ifBlank { "Nothing playing" },
                isPlaying = controller.isPlaying,
                artworkBitmap = artworkBitmap,
                hasTrack = title.isNotBlank(),
            )
        } catch (_: Exception) {
            WidgetSnapshot(
                title = "Verieon",
                artist = "Nothing playing",
                isPlaying = false,
                artworkBitmap = null,
                hasTrack = false,
            )
        } finally {
            runCatching { controller.release() }
        }
    }

    private suspend fun connectController(context: Context): MediaController =
        suspendCancellableCoroutine { continuation ->
            val token = SessionToken(
                context,
                ComponentName(context, PlaybackService::class.java),
            )
            val future = MediaController.Builder(context, token).buildAsync()
            future.addListener(
                {
                    try {
                        if (continuation.isActive) continuation.resume(future.get())
                    } catch (e: Exception) {
                        if (continuation.isActive) continuation.resumeWith(Result.failure(e))
                    }
                },
                ContextCompat.getMainExecutor(context),
            )
            continuation.invokeOnCancellation {
                runCatching { future.cancel(true) }
            }
        }

    // Shared with HeroWidgetUpdater (feat/widget-orb-hero-cover):
    // the hero cover wants more pixels than the 256px the small
    // widgets load. Default keeps the existing call sites unchanged.
    internal suspend fun loadArtworkBitmap(context: Context, url: String, size: Int = 256): Bitmap? =
        withContext(Dispatchers.IO) {
            try {
                val loader = Coil.imageLoader(context)
                val request = ImageRequest.Builder(context)
                    .data(url)
                    .size(size)
                    .allowHardware(false)
                    .build()
                val result = loader.execute(request)
                (result as? SuccessResult)?.drawable?.toBitmap()
            } catch (_: Exception) {
                null
            }
        }

    internal fun Drawable.toBitmap(): Bitmap? {
        if (this is BitmapDrawable) return bitmap
        val width = intrinsicWidth.takeIf { it > 0 } ?: return null
        val height = intrinsicHeight.takeIf { it > 0 } ?: return null
        return try {
            Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { bitmap ->
                setBounds(0, 0, width, height)
                draw(Canvas(bitmap))
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun buildViews(
        context: Context,
        snapshot: WidgetSnapshot,
        compact: Boolean,
    ): RemoteViews {
        val layoutId = if (compact) R.layout.widget_player_compact else R.layout.widget_player
        val views = RemoteViews(context.packageName, layoutId)
        views.setTextViewText(R.id.widget_title, snapshot.title)
        if (!compact) {
            views.setTextViewText(R.id.widget_artist, snapshot.artist)
            views.setViewVisibility(R.id.widget_previous, View.VISIBLE)
            if (snapshot.artworkBitmap != null) {
                views.setImageViewBitmap(R.id.widget_artwork, snapshot.artworkBitmap)
            }
            views.setOnClickPendingIntent(
                R.id.widget_previous,
                actionPendingIntent(context, PlayerWidgetActions.ACTION_PREVIOUS),
            )
        }
        views.setImageViewResource(
            R.id.widget_play_pause,
            if (snapshot.isPlaying) android.R.drawable.ic_media_pause
            else android.R.drawable.ic_media_play,
        )
        views.setOnClickPendingIntent(
            R.id.widget_play_pause,
            actionPendingIntent(context, PlayerWidgetActions.ACTION_TOGGLE),
        )
        views.setOnClickPendingIntent(
            R.id.widget_next,
            actionPendingIntent(context, PlayerWidgetActions.ACTION_NEXT),
        )
        // Tapping the widget body opens the app (the player).
        views.setOnClickPendingIntent(
            R.id.widget_root,
            PendingIntent.getActivity(
                context,
                0,
                Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            ),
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
}

/** Full player widget (artwork + title + artist + prev/play/next). */
class PlayerWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        PlayerWidgetUpdater.requestUpdate(context)
    }
}

/** Compact player widget (title + play/next). */
class CompactPlayerWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        PlayerWidgetUpdater.requestUpdate(context)
    }
}

/**
 * Widget button taps → the real [PlayerManager]. The playback
 * service is started first so the session (and its notification)
 * exists for the playback the tap starts; if that start is refused
 * (background restriction) the tap still drives the shared player
 * and the service starts when the app next opens.
 */
@AndroidEntryPoint
class PlayerWidgetActionReceiver : BroadcastReceiver() {

    @Inject
    lateinit var playerManager: PlayerManager

    // feat/widget-orb-hero-cover: the hero heart's like goes through
    // these, mirroring MainViewModel.toggleLike exactly — same Room
    // liked-tracks store, same auto-download-on-like side effect —
    // so a like from the widget, the mini-player and the full
    // player all share one state.
    @Inject
    lateinit var libraryRepository: LibraryRepository

    @Inject
    lateinit var preferencesStore: PreferencesStore

    @Inject
    lateinit var downloadManager: DownloadManager

    override fun onReceive(context: Context, intent: Intent) {
        runCatching {
            ContextCompat.startForegroundService(
                context,
                Intent(context, PlaybackService::class.java),
            )
        }
        when (intent.action) {
            PlayerWidgetActions.ACTION_TOGGLE -> playerManager.togglePlayPause()
            PlayerWidgetActions.ACTION_NEXT -> playerManager.next()
            PlayerWidgetActions.ACTION_PREVIOUS -> playerManager.previous()
            PlayerWidgetActions.ACTION_LIKE -> {
                // toggleLike is suspend (Room) — goAsync keeps the
                // receiver alive until the toggle + refresh finish.
                val pendingResult = goAsync()
                receiverScope.launch {
                    try {
                        val track = playerManager.currentTrack.value
                        if (track != null) {
                            val liked = libraryRepository.toggleLike(track)
                            if (liked && preferencesStore.autoDownloadOnLike.first()) {
                                downloadManager.enqueue(track)
                            }
                        }
                    } catch (_: Exception) {
                        // A failed like must never crash the receiver;
                        // the heart just stays as it was.
                    } finally {
                        HeroWidgetUpdater.requestUpdate(context)
                        pendingResult.finish()
                    }
                }
                return
            }
        }
        PlayerWidgetUpdater.requestUpdate(context)
    }

    companion object {
        private val receiverScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    }
}
