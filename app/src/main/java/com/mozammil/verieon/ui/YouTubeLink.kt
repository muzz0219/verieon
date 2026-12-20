package com.mozammil.verieon.ui

import android.content.Intent
import android.net.Uri

/**
 * YouTube link handling (20 Dec 2026, boss bug report): tapping a
 * YouTube link anywhere on the phone opened the YouTube app with no
 * Verieon option, because the manifest declared no intent filter for
 * YouTube hosts. The manifest now claims watch/shorts/live/embed
 * paths on the YouTube hosts plus youtu.be short links; this parser
 * pulls the video ID out of the incoming VIEW intent so the song
 * opens in Verieon's player.
 *
 * Pure string logic on purpose (no android.net.Uri in the core) so
 * unit tests cover every link shape without Robolectric.
 */
object YouTubeLink {

    private val VIDEO_ID = Regex("[A-Za-z0-9_-]{11}")

    private val HOSTS = setOf(
        "youtube.com",
        "www.youtube.com",
        "m.youtube.com",
        "music.youtube.com",
        "youtube-nocookie.com",
        "www.youtube-nocookie.com",
    )

    /** Video ID from a VIEW intent, or null when it is not a YouTube song link. */
    fun videoIdFrom(intent: Intent?): String? {
        val uri = intent?.data ?: return null
        return videoIdFrom(uri)
    }

    fun videoIdFrom(uri: Uri): String? =
        videoIdFrom(uri.scheme, uri.host, uri.path, uri.getQueryParameter("v"))

    /**
     * Core parser. [queryVideoId] is the already-decoded `v` query
     * parameter (null when absent).
     */
    fun videoIdFrom(
        scheme: String?,
        host: String?,
        path: String?,
        queryVideoId: String?,
    ): String? {
        if (scheme != "http" && scheme != "https") return null
        val h = host?.lowercase() ?: return null
        val segments = path.orEmpty().split('/').filter { it.isNotBlank() }
        val candidate = when {
            h == "youtu.be" -> segments.firstOrNull()
            h in HOSTS -> when (segments.firstOrNull()) {
                "watch" -> queryVideoId
                "shorts", "live", "embed", "v" -> segments.getOrNull(1)
                else -> null
            }
            else -> null
        }
        return candidate?.takeIf { VIDEO_ID.matches(it) }
    }
}
