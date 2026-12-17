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
import android.graphics.Color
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
import com.mozammil.verieon.data.innertube.ArtworkUrls
import com.mozammil.verieon.data.local.PreferencesStore
import com.mozammil.verieon.data.repository.LibraryRepository
import com.mozammil.verieon.domain.downloads.DownloadManager
import com.mozammil.verieon.domain.player.PlaybackService
import com.mozammil.verieon.domain.player.PlayerManager
import com.mozammil.verieon.model.Track
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import kotlin.coroutines.resume
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Home-screen widgets (fix/features-platform, 1 Dec 2026 — Echo
 * §1.5 "Home-screen widgets" parity, own code).
 *
 * Two REAL AppWidgets, both wired to the real player — no fake
 * now-playing:
 *
 * - [PlayerWidgetProvider]: artwork + title + artist + heart +
 *   previous / play-pause / next.
 * - [CompactPlayerWidgetProvider]: title + heart + play-pause / next.
 * - The 4x2 Orb-on-Hero-Cover widget lives in HeroWidget.kt and
 *   shares this file's action receiver + artwork loader.
 *
 * fix/widget-cover-errors (12 Dec 2026, boss: "widgets don't work,
 * no cover, errors") — the shipped widgets had the same failure
 * shape the hero widget was fixed for on 8 Dec (79741fe), plus a
 * cover bug of their own:
 *
 * 1. onUpdate was async-only: it fired a coroutine and returned.
 *    If the process died after onUpdate, or the refresh died
 *    anywhere, the host never received valid RemoteViews and the
 *    launcher showed its "error loading widget" panel / the static
 *    initialLayout forever. Both providers now push a fully static
 *    placeholder synchronously first, then refresh.
 * 2. requestUpdate/updateAll were unguarded: any throw (Binder
 *    TransactionTooLargeException from an oversized artwork bitmap,
 *    OOM, a dead session) killed the update with no fallback views.
 *    Every step is now guarded and any failure falls back to the
 *    placeholder; the widget can never end up without valid views.
 * 3. No cover: the snapshot read ONLY MediaController metadata and
 *    loaded ONLY metadata.artworkUri. That URI is the hi-res rewrite
 *    (PlayerManager/PlaybackService set it via
 *    ArtworkUrls.highResArtworkUrl: i.ytimg thumbs become
 *    maxresdefault.jpg, which 404s for many videos) and a failed
 *    load silently left the logo. There was also no timeout on the
 *    controller connection, so with the service down the refresh
 *    could hang forever and never push anything. The snapshot now
 *    reads PlayerManager.currentTrack first (same-process singleton
 *    while anything is playing; carries thumbnailUrl + videoId),
 *    falls back to the MediaController with a hard timeout, and the
 *    cover loads through [artworkCandidates] — sized rewrite, then
 *    the original thumbnail, then the hqdefault fallback — so one
 *    dead URL no longer means no cover. Title/state push first with
 *    the placeholder art, the cover follows in a second push (a
 *    same-track refresh reuses the cached bitmap, so play/pause
 *    never flashes the logo).
 * 4. Artwork bitmaps are hard-capped after load ([capBitmap]):
 *    Coil's requested size is a target, not a guarantee — a
 *    BitmapDrawable was returned at intrinsic size and handed
 *    straight to setImageViewBitmap. 256px here / 320px hero keeps
 *    the RemoteViews parcel well under the ~1 MB Binder limit.
 * 5. Heart: both widgets now carry the like heart (filled in the
 *    fixed widget accent when liked), toggling through the same
 *    [LibraryRepository.toggleLike] path as the in-app heart, and
 *    PlaybackService also pushes widget updates on like changes.
 * 6. Widgets are skin-independent (boss, 12 Dec 23:26): one fixed
 *    neutral design for every skin — no skin accent, no skin-change
 *    update trigger. Colour comes from the cover art itself.
 *
 * Playback code is untouched: taps only send play/pause/next/
 * previous/like through the existing [PlayerManager] /
 * [LibraryRepository] paths.
 */
/**
 * The one fixed widget accent. Widgets never follow the in-app
 * skin (boss, 12 Dec 23:26) — same look on every skin; the cover
 * art provides the per-song colour.
 */
object WidgetTheme {
    const val ACCENT: Int = 0xFFFF5A76.toInt()
}

object PlayerWidgetActions {
    const val ACTION_TOGGLE = "com.mozammil.verieon.widget.TOGGLE"
    const val ACTION_NEXT = "com.mozammil.verieon.widget.NEXT"
    const val ACTION_PREVIOUS = "com.mozammil.verieon.widget.PREVIOUS"
    // feat/widget-orb-hero-cover: the widgets' heart. Handled by
    // the shared receiver below, through the same Room liked-tracks
    // store the in-app heart uses.
    const val ACTION_LIKE = "com.mozammil.verieon.widget.LIKE"

    // Seven-widget family (12 Dec 2026): tap a recently-played
    // track = play it; tap a queue row = jump to that queue index.
    // Handled by the shared receiver below through the existing
    // PlayerManager.playTrack / jumpTo paths.
    const val ACTION_PLAY_TRACK = "com.mozammil.verieon.widget.PLAY_TRACK"
    const val ACTION_PLAY_QUEUE_INDEX = "com.mozammil.verieon.widget.PLAY_QUEUE_INDEX"

    // ACTION_PLAY_TRACK extras (durationSeconds -1 = unknown).
    const val EXTRA_VIDEO_ID = "videoId"
    const val EXTRA_TITLE = "title"
    const val EXTRA_ARTIST = "artist"
    const val EXTRA_THUMBNAIL_URL = "thumbnailUrl"
    const val EXTRA_DURATION_SECONDS = "durationSeconds"

    // ACTION_PLAY_QUEUE_INDEX extra.
    const val EXTRA_QUEUE_INDEX = "index"
}

/** One snapshot of what the widget shows (artwork loads separately). */
private data class WidgetSnapshot(
    val title: String,
    val artist: String,
    val isPlaying: Boolean,
    /** Cover URLs to try in order; empty = no cover available. */
    val artworkUrls: List<String>,
    val hasTrack: Boolean,
    val isLiked: Boolean,
    /** Fixed widget accent, ARGB int (filled-heart tint). */
    val accentColor: Int,
)

object PlayerWidgetUpdater {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    /**
     * Cover pixels for the small widgets. 256px ARGB_8888 is
     * 256 KB — comfortably inside the ~1 MB Binder transaction
     * limit that updateAppWidget parcels RemoteViews through.
     */
    internal const val ARTWORK_SIZE_PX = 256

    /** Hard ceiling for any bitmap handed to RemoteViews. */
    internal const val MAX_BITMAP_BYTES = 700_000

    internal const val EMPTY_TITLE = "Verieon"
    internal const val EMPTY_ARTIST = "Nothing playing"

    // Last successfully loaded cover, keyed by its candidate list +
    // size. A same-track refresh (play/pause, like)
    // reuses it in the first push instead of flashing the logo
    // while Coil reloads the same image.
    @Volatile
    private var cachedArtworkKey: String? = null

    @Volatile
    private var cachedArtworkBitmap: Bitmap? = null

    private fun artworkCacheKey(urls: List<String>, size: Int): String =
        "$size|${urls.joinToString("|")}"

    internal fun cachedArtwork(urls: List<String>, size: Int): Bitmap? =
        if (urls.isNotEmpty() && cachedArtworkKey == artworkCacheKey(urls, size)) {
            cachedArtworkBitmap
        } else {
            null
        }

    /** Fire-and-forget refresh for both widget sizes. Never throws. */
    fun requestUpdate(context: Context) {
        val appContext = context.applicationContext
        scope.launch {
            runCatching { updateAll(appContext) }
                .onFailure { runCatching { updateFallback(appContext) } }
        }
    }

    /**
     * Refresh both providers. Two-step: title/state/heart push
     * first (cached cover when the track is unchanged, logo
     * placeholder otherwise), then the cover push once it loads —
     * a slow or dead artwork URL can never hold the whole widget
     * hostage. Never throws; any failure falls back to the static
     * placeholder so the host always holds valid RemoteViews.
     */
    suspend fun updateAll(context: Context) {
        try {
            if (!anyWidgetPlaced(context)) return
            val snapshot = readSnapshot(context)
            pushAll(context, snapshot, cachedArtwork(snapshot.artworkUrls, ARTWORK_SIZE_PX))
            if (snapshot.artworkUrls.isNotEmpty() &&
                cachedArtwork(snapshot.artworkUrls, ARTWORK_SIZE_PX) == null
            ) {
                val bitmap = loadArtworkBitmap(context, snapshot.artworkUrls, ARTWORK_SIZE_PX)
                if (bitmap != null) pushAll(context, snapshot, bitmap)
            }
        } catch (t: Throwable) {
            updateFallback(context)
        }
    }

    /** Push the static placeholder to every placed widget. Never throws. */
    fun updateFallback(context: Context) {
        pushProvider(context, PlayerWidgetProvider::class.java, compact = false, snapshot = null, bitmap = null)
        pushProvider(context, CompactPlayerWidgetProvider::class.java, compact = true, snapshot = null, bitmap = null)
    }

    private fun anyWidgetPlaced(context: Context): Boolean = runCatching {
        val manager = AppWidgetManager.getInstance(context)
        manager.getAppWidgetIds(ComponentName(context, PlayerWidgetProvider::class.java)).isNotEmpty() ||
            manager.getAppWidgetIds(ComponentName(context, CompactPlayerWidgetProvider::class.java)).isNotEmpty()
    }.getOrDefault(false)

    private fun pushAll(context: Context, snapshot: WidgetSnapshot, bitmap: Bitmap?) {
        pushProvider(context, PlayerWidgetProvider::class.java, compact = false, snapshot = snapshot, bitmap = bitmap)
        pushProvider(context, CompactPlayerWidgetProvider::class.java, compact = true, snapshot = snapshot, bitmap = bitmap)
    }

    /**
     * One provider, fully guarded: if building or parcelling the
     * live views throws (Binder size, exotic host), retry once with
     * the static placeholder instead of leaving the error panel.
     */
    private fun pushProvider(
        context: Context,
        provider: Class<*>,
        compact: Boolean,
        snapshot: WidgetSnapshot?,
        bitmap: Bitmap?,
    ) {
        runCatching {
            val manager = AppWidgetManager.getInstance(context)
            val component = ComponentName(context, provider)
            if (manager.getAppWidgetIds(component).isEmpty()) return
            val views = if (snapshot == null) {
                buildPlaceholderViews(context, compact)
            } else {
                buildViews(context, snapshot, compact, bitmap)
            }
            manager.updateAppWidget(component, views)
        }.onFailure {
            runCatching {
                val manager = AppWidgetManager.getInstance(context)
                val component = ComponentName(context, provider)
                if (manager.getAppWidgetIds(component).isEmpty()) return
                manager.updateAppWidget(component, buildPlaceholderViews(context, compact))
            }
        }
    }

    /**
     * Fully static RemoteViews: no Hilt, no DataStore, no Room, no
     * network — deliverable synchronously from onUpdate and as the
     * last resort from any failure. Taps are wired so the widget
     * works even before the first live refresh lands.
     */
    fun buildPlaceholderViews(context: Context, compact: Boolean): RemoteViews =
        buildViews(context, placeholderSnapshot(), compact, bitmap = null)

    private fun placeholderSnapshot(): WidgetSnapshot = WidgetSnapshot(
        title = EMPTY_TITLE,
        artist = EMPTY_ARTIST,
        isPlaying = false,
        artworkUrls = emptyList(),
        hasTrack = false,
        isLiked = false,
        accentColor = WidgetTheme.ACCENT,
    )

    /**
     * Snapshot source order: PlayerManager first (the same-process
     * singleton while anything is playing — its currentTrack is the
     * source of truth the app UI reads, and it carries the raw
     * thumbnailUrl + videoId the cover candidates and like need),
     * then the MediaSession via MediaController (covers a cold
     * process where the queue is not restored but the service
     * session still holds metadata), then the honest placeholder.
     * Every step is guarded — building PlayerManager constructs the
     * whole Hilt graph and eagerly builds ExoPlayer, so a failure
     * there must degrade, never kill the update.
     */
    private suspend fun readSnapshot(context: Context): WidgetSnapshot {
        runCatching { readFromPlayerManager(context) }.getOrNull()?.let { return it }
        runCatching { readFromMediaController(context) }.getOrNull()?.let { return it }
        return placeholderSnapshot()
    }

    private suspend fun readFromPlayerManager(context: Context): WidgetSnapshot? {
        val entryPoint = runCatching {
            EntryPointAccessors.fromApplication(context, HeroWidgetEntryPoint::class.java)
        }.getOrNull() ?: return null
        val playerManager = runCatching { entryPoint.playerManager() }.getOrNull()
            ?: return null
        val track = playerManager.currentTrack.value ?: return null
        val liked = runCatching {
            entryPoint.libraryRepository().isLiked(track.videoId).first()
        }.getOrDefault(false)
        return WidgetSnapshot(
            title = track.title.ifBlank { EMPTY_TITLE },
            artist = track.artist.ifBlank { "Unknown artist" },
            isPlaying = playerManager.isPlaying.value,
            artworkUrls = artworkCandidates(track.thumbnailUrl, track.videoId, ARTWORK_SIZE_PX),
            hasTrack = track.title.isNotBlank(),
            isLiked = liked,
            accentColor = WidgetTheme.ACCENT,
        )
    }

    private suspend fun readFromMediaController(context: Context): WidgetSnapshot? {
        // Hard timeout: with the service down / session missing the
        // connection future may never complete, and the old code
        // hung on it forever — the widget simply never updated.
        val controller = withTimeoutOrNull(3_000) {
            runCatching { connectController(context) }.getOrNull()
        } ?: return null
        return try {
            val metadata = controller.mediaMetadata
            val title = metadata.title?.toString().orEmpty()
            if (title.isBlank()) return null
            val videoId = controller.currentMediaItem?.mediaId
            val entryPoint = runCatching {
                EntryPointAccessors.fromApplication(context, HeroWidgetEntryPoint::class.java)
            }.getOrNull()
            val liked = if (entryPoint != null && !videoId.isNullOrBlank()) {
                runCatching {
                    entryPoint.libraryRepository().isLiked(videoId).first()
                }.getOrDefault(false)
            } else {
                false
            }
            WidgetSnapshot(
                title = title,
                artist = metadata.artist?.toString().orEmpty().ifBlank { "Unknown artist" },
                isPlaying = controller.isPlaying,
                artworkUrls = artworkCandidates(
                    metadata.artworkUri?.toString(),
                    videoId,
                    ARTWORK_SIZE_PX,
                ),
                hasTrack = true,
                isLiked = liked,
                accentColor = WidgetTheme.ACCENT,
            )
        } catch (_: Throwable) {
            null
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

    /**
     * Cover URLs to try, best first. The sized rewrite keeps the
     * download small (googleusercontent `=w256-h256`); the ORIGINAL
     * thumbnail is next because the rewrite is exactly what breaks
     * covers — an i.ytimg thumb rewrites to maxresdefault.jpg,
     * which 404s for many videos — then the hqdefault fallback
     * (near-universally present), then maxres built from the
     * videoId as a last resort. One dead URL must never mean no
     * cover. Pure function, unit-tested.
     */
    internal fun artworkCandidates(
        thumbnailUrl: String?,
        videoId: String?,
        size: Int,
    ): List<String> {
        val upgraded = ArtworkUrls.upgradeArtworkUrl(thumbnailUrl, size)
        return listOfNotNull(
            upgraded,
            thumbnailUrl?.trim()?.takeIf { it.isNotBlank() },
            ArtworkUrls.fallbackArtworkUrl(upgraded),
            ArtworkUrls.fallbackArtworkUrl(thumbnailUrl),
            videoId?.takeIf { it.isNotBlank() }
                ?.let { ArtworkUrls.videoArtworkFallbackUrl(it) },
            videoId?.takeIf { it.isNotBlank() }
                ?.let { ArtworkUrls.videoArtworkUrl(it) },
        ).distinct()
    }

    /** Single-URL load (kept for existing call sites). */
    internal suspend fun loadArtworkBitmap(
        context: Context,
        url: String,
        size: Int = ARTWORK_SIZE_PX,
    ): Bitmap? = loadArtworkBitmap(context, listOf(url), size)

    /**
     * Load the first candidate that succeeds, hard-capped to
     * [size] px on the long edge and [MAX_BITMAP_BYTES] before it
     * ever reaches RemoteViews. RGB_565 halves the parcel vs
     * ARGB_8888; cover art does not need an alpha channel.
     */
    internal suspend fun loadArtworkBitmap(
        context: Context,
        urls: List<String>,
        size: Int,
    ): Bitmap? {
        cachedArtwork(urls, size)?.let { return it }
        val bitmap = withContext(Dispatchers.IO) {
            for (url in urls) {
                val loaded = runCatching {
                    val request = ImageRequest.Builder(context)
                        .data(url)
                        .size(size)
                        .allowHardware(false)
                        .bitmapConfig(Bitmap.Config.RGB_565)
                        .build()
                    val result = Coil.imageLoader(context).execute(request)
                    (result as? SuccessResult)?.drawable?.toBitmap(size)
                }.getOrNull()
                if (loaded != null) return@withContext capBitmap(loaded, size)
            }
            null
        }
        if (bitmap != null) {
            cachedArtworkKey = artworkCacheKey(urls, size)
            cachedArtworkBitmap = bitmap
        }
        return bitmap
    }

    /**
     * Explicit downscale after load — Coil's requested size is a
     * target, not a guarantee (a cached full-size bitmap or a
     * BitmapDrawable at intrinsic size sails straight past it, and
     * an oversized bitmap makes updateAppWidget throw
     * TransactionTooLargeException). Never upscales. Pure enough
     * to unit-test under Robolectric.
     */
    internal fun capBitmap(bitmap: Bitmap, maxPx: Int): Bitmap {
        val longest = max(bitmap.width, bitmap.height)
        var scale = if (longest > maxPx) maxPx.toFloat() / longest else 1f
        val bytesAtScale = bitmap.allocationByteCount.toFloat() * scale * scale
        if (bytesAtScale > MAX_BITMAP_BYTES) {
            scale *= sqrt(MAX_BITMAP_BYTES / bytesAtScale)
        }
        if (scale >= 1f) return bitmap
        val width = max(1, (bitmap.width * scale).toInt())
        val height = max(1, (bitmap.height * scale).toInt())
        return runCatching {
            Bitmap.createScaledBitmap(bitmap, width, height, true)
        }.getOrDefault(bitmap)
    }

    internal fun Drawable.toBitmap(maxPx: Int = ARTWORK_SIZE_PX): Bitmap? {
        if (this is BitmapDrawable) return bitmap?.let { capBitmap(it, maxPx) }
        val intrinsicW = intrinsicWidth.takeIf { it > 0 } ?: return null
        val intrinsicH = intrinsicHeight.takeIf { it > 0 } ?: return null
        // Cap the raster size too: an intrinsic 1280x720 drawable
        // must not become a 3.7 MB ARGB bitmap on its way to
        // RemoteViews.
        val scale = minOf(1f, maxPx.toFloat() / max(intrinsicW, intrinsicH))
        val width = max(1, (intrinsicW * scale).toInt())
        val height = max(1, (intrinsicH * scale).toInt())
        return runCatching {
            Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { bitmap ->
                setBounds(0, 0, width, height)
                draw(Canvas(bitmap))
            }
        }.getOrNull()
    }

    private fun buildViews(
        context: Context,
        snapshot: WidgetSnapshot,
        compact: Boolean,
        bitmap: Bitmap?,
    ): RemoteViews {
        val layoutId = if (compact) R.layout.widget_player_compact else R.layout.widget_player
        val views = RemoteViews(context.packageName, layoutId)
        views.setTextViewText(R.id.widget_title, snapshot.title)
        if (!compact) {
            views.setTextViewText(R.id.widget_artist, snapshot.artist)
            if (bitmap != null) {
                views.setImageViewBitmap(R.id.widget_artwork, bitmap)
            } else {
                // Placeholder-then-cover: logo until the cover push.
                views.setImageViewResource(R.id.widget_artwork, R.drawable.verieon_logo_note)
            }
            views.setOnClickPendingIntent(
                R.id.widget_previous,
                actionPendingIntent(context, PlayerWidgetActions.ACTION_PREVIOUS),
            )
        }
        // Heart: filled + fixed accent when liked, outline + white
        // when not; gone when nothing is playing (nothing to like).
        views.setImageViewResource(
            R.id.widget_like,
            if (snapshot.isLiked) R.drawable.ic_widget_heart
            else R.drawable.ic_widget_heart_outline,
        )
        runCatching {
            views.setInt(
                R.id.widget_like,
                "setColorFilter",
                if (snapshot.isLiked) snapshot.accentColor else Color.WHITE,
            )
        }
        views.setViewVisibility(
            R.id.widget_like,
            if (snapshot.hasTrack) View.VISIBLE else View.GONE,
        )
        views.setOnClickPendingIntent(
            R.id.widget_like,
            actionPendingIntent(context, PlayerWidgetActions.ACTION_LIKE),
        )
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

/** Full player widget (artwork + title + artist + heart + prev/play/next). */
class PlayerWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        // Valid RemoteViews synchronously first (see file header):
        // the host must never wait on the async refresh.
        runCatching {
            appWidgetManager.updateAppWidget(
                appWidgetIds,
                PlayerWidgetUpdater.buildPlaceholderViews(context, compact = false),
            )
        }
        PlayerWidgetUpdater.requestUpdate(context)
    }
}

/** Compact player widget (title + heart + play/next). */
class CompactPlayerWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        runCatching {
            appWidgetManager.updateAppWidget(
                appWidgetIds,
                PlayerWidgetUpdater.buildPlaceholderViews(context, compact = true),
            )
        }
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

    // The widgets' heart like goes through these, mirroring
    // MainViewModel.toggleLike exactly — same Room liked-tracks
    // store, same auto-download-on-like side effect — so a like
    // from a widget, the mini-player and the full player all share
    // one state.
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
            PlayerWidgetActions.ACTION_PLAY_TRACK -> {
                // Recently-played tap: play that track through the
                // existing single-track path. Guarded — malformed
                // extras must never crash the receiver.
                runCatching {
                    val videoId = intent.getStringExtra(PlayerWidgetActions.EXTRA_VIDEO_ID)
                    val title = intent.getStringExtra(PlayerWidgetActions.EXTRA_TITLE)
                    if (!videoId.isNullOrBlank() && !title.isNullOrBlank()) {
                        val durationSeconds = intent.getLongExtra(
                            PlayerWidgetActions.EXTRA_DURATION_SECONDS,
                            -1L,
                        )
                        playerManager.playTrack(
                            Track(
                                videoId = videoId,
                                title = title,
                                artist = intent.getStringExtra(
                                    PlayerWidgetActions.EXTRA_ARTIST,
                                ).orEmpty(),
                                album = null,
                                durationSeconds = durationSeconds.takeIf { it > 0 },
                                thumbnailUrl = intent.getStringExtra(
                                    PlayerWidgetActions.EXTRA_THUMBNAIL_URL,
                                ),
                            ),
                        )
                    }
                }
            }
            PlayerWidgetActions.ACTION_PLAY_QUEUE_INDEX -> {
                // Queue-row tap: jump within the live queue.
                // jumpTo itself no-ops on a stale/out-of-range index.
                runCatching {
                    val index = intent.getIntExtra(
                        PlayerWidgetActions.EXTRA_QUEUE_INDEX,
                        -1,
                    )
                    if (index >= 0) playerManager.jumpTo(index)
                }
            }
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
                    } catch (_: Throwable) {
                        // A failed like must never crash the receiver;
                        // the heart just stays as it was.
                    } finally {
                        // Refresh EVERY widget, not just the hero:
                        // the heart lives on all of them now.
                        PlayerWidgetUpdater.requestUpdate(context)
                        HeroWidgetUpdater.requestUpdate(context)
                        NewWidgetsUpdater.requestUpdate(context)
                        pendingResult.finish()
                    }
                }
                return
            }
        }
        // After every action refresh ALL widgets (player + hero +
        // the seven-widget family) so no widget shows stale state.
        PlayerWidgetUpdater.requestUpdate(context)
        HeroWidgetUpdater.requestUpdate(context)
        NewWidgetsUpdater.requestUpdate(context)
    }

    companion object {
        private val receiverScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    }
}
