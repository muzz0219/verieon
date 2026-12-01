package com.mozammil.verieon.ui.share

import com.mozammil.verieon.model.Track

/**
 * Song-share links (1 Dec 2026, fix/share-as-card).
 *
 * The share card and every share target carry the same link: the
 * song landing page on the website, which the laptop-Muse brief
 * builds (`share-landing-page-brief-for-laptop-muse.md`). The page
 * itself plays no audio — it shows the song card, a "Play on
 * Verieon" deep link (`verieon://song/<id>`), a "Get Verieon"
 * download button and a "Play on YouTube" fallback.
 *
 * The deep link is produced here but NOT yet handled by the app:
 * there is no videoId → Track resolver (the /player response is
 * never parsed for videoDetails), so `verieon://song/<id>` today
 * opens the app to Home. Playing the song from the link is a
 * follow-up (manifest host `song` is declared, deepLinkRoute
 * returns null for it until the resolver lands).
 */
object ShareLinks {
    /** The landing page; `v` is the YouTube videoId. */
    const val LANDING_PAGE_BASE = "https://verieon.pages.dev/song.html"

    fun songUrl(videoId: String): String = "$LANDING_PAGE_BASE?v=$videoId"

    fun songDeepLink(videoId: String): String = "verieon://song/$videoId"

    /** Caption for the system share sheet: title, artist, link. */
    fun shareCaption(track: Track): String =
        "${track.title} — ${track.artist}\nListen on Verieon: ${songUrl(track.videoId)}"

    /**
     * Caption for Snapchat: same content, cut to Snapchat's
     * 250-character caption limit — but the cut falls on the
     * title/artist, never on the link: a caption without the link
     * cannot open the song, so the link always survives.
     */
    fun snapchatCaption(track: Track): String {
        val link = "Listen on Verieon: ${songUrl(track.videoId)}"
        val head = "${track.title} — ${track.artist}"
        val maxHead = 250 - link.length - 1
        val clipped = if (head.length > maxHead) {
            head.take((maxHead - 1).coerceAtLeast(0)) + "…"
        } else {
            head
        }
        return "$clipped\n$link"
    }
}
