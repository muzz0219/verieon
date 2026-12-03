package com.mozammil.verieon.data.innertube

/**
 * Hi-res artwork URLs (Slice 2.3d).
 *
 * Problem (phone-verified): [InnerTubeParsers.largestThumbnail] picks
 * the largest thumbnail YouTube Music returns in search results — for
 * songs that is usually only 60x60, sometimes 120x120. Stretching that
 * to a near-full-width Now Playing card goes visibly blurry, while the
 * same song's art is sharp in Echo — the source serves much larger
 * sizes of the same image, the URL just has to ask for them.
 *
 * URL shapes, observed live from this VM on 30 Nov 2026 against the
 * real WEB_REMIX /search response for "Binte Dil Padmaavat":
 * - Song thumbs: `https://lh3.googleusercontent.com/<id>=w60-h60-p-l90-rj`
 *   (also `=w120-h120-p-l90-rj`) — square, `p` flag.
 * - Artist thumbs: `https://yt3.googleusercontent.com/<id>=w60-h60-l90-rj`
 *   (up to `=w544-h544-l90-rj` in the same response).
 * - Channel art: `https://yt3.ggpht.com/<id>=s192` (also `=s576`, `=s1200`).
 * - Video thumbs: `https://i.ytimg.com/vi/<id>/hqdefault.jpg?sqp=…&rs=…`
 *   (also `default.jpg`, `mqdefault.jpg`, `hq720.jpg`).
 *
 * Verified with curl + PIL on 30 Nov 2026: rewriting `=w120-h120` to
 * `=w540-h540` returns HTTP 200, a 540x540 JPEG (was 120x120);
 * `=w544-h544` also works (544x544). `maxresdefault.jpg` for a real
 * videoId returns HTTP 200, 1280x720; `hqdefault.jpg` returns 480x360.
 *
 * Pure Kotlin, no Android framework — unit-tested in
 * [ArtworkUrlsTest] with fixtures of the real URL shapes above.
 * Reusable: the Now Playing card, artist/album headers, the
 * MediaSession metadata (QS tile / lock screen) and the upcoming
 * Full-art player style all go through [highResArtworkUrl].
 */
object ArtworkUrls {

    /** Default hi-res size: 540 px — the largest YT Music serves for these thumbs. */
    const val HIRES_SIZE = 540

    /**
     * Hero / large-surface size (redesign Stage 1, fix #2): 1080 px
     * for the Now Playing card, hero cards and artist/album headers.
     * The source serves 540 px for most googleusercontent thumbs
     * (verified live 30 Nov 2026); asking for 1080 requests the
     * largest the server will give and never upscales on-device.
     */
    const val HERO_SIZE = 1080

    /** Minimum size for 56-64 dp rows (fix #2): 540 px. */
    const val ROW_SIZE = 540

    private val SIZE_PARAM_REGEX = Regex("w\\d+-h\\d+")
    private val SQUARE_PARAM_REGEX = Regex("=s\\d+")
    private val YTIMG_REGEX =
        Regex("^(https://i\\.ytimg\\.com/vi/[^/]+/)[^/?]+\\.jpg.*$")

    /**
     * Rewrite [url] to request a large image, or return it unchanged
     * when it carries no rewritable size parameter. Null/blank in →
     * null out. Never throws.
     *
     * - `lh3`/`yt3` googleusercontent: `=w60-h60…` → `=w540-h540…`,
     *   preserving the rest of the suffix (`-p-l90-rj`, `-l90-rj`).
     * - `yt3.ggpht.com`: `=s192` → `=s540`.
     * - `i.ytimg.com`: `<name>.jpg` (default/mq/hq/hq720, query
     *   stripped — the `sqp` crop params belong to the old size) →
     *   `maxresdefault.jpg` (1280x720). Some videos have no maxres
     *   image; see [fallbackArtworkUrl] for the `hqdefault` fallback.
     */
    fun upgradeArtworkUrl(url: String?, size: Int = HIRES_SIZE): String? {
        if (url.isNullOrBlank()) return null
        val trimmed = url.trim()
        if (trimmed.contains("googleusercontent.com") || trimmed.contains("ggpht.com")) {
            val sized = SIZE_PARAM_REGEX.replace(trimmed) { "w$size-h$size" }
            if (sized != trimmed) return sized
            val squared = SQUARE_PARAM_REGEX.replace(trimmed) { "=s$size" }
            if (squared != trimmed) return squared
            return trimmed
        }
        if (trimmed.contains("i.ytimg.com/vi/")) {
            val match = YTIMG_REGEX.matchEntire(trimmed) ?: return trimmed
            return match.groupValues[1] + "maxresdefault.jpg"
        }
        return trimmed
    }

    /**
     * One-step fallback for a hi-res URL that failed to load (HTTP
     * 404 — e.g. a video with no maxres image): `maxresdefault.jpg`
     * → `hqdefault.jpg` (480x360, near-universally present). Null
     * when the URL has no fallback (already hq or not an i.ytimg URL).
     */
    fun fallbackArtworkUrl(url: String?): String? {
        if (url.isNullOrBlank()) return null
        val trimmed = url.trim()
        return if (trimmed.contains("i.ytimg.com/vi/") &&
            trimmed.contains("/maxresdefault.jpg")
        ) {
            trimmed.replace("/maxresdefault.jpg", "/hqdefault.jpg")
        } else {
            null
        }
    }

    /** `https://i.ytimg.com/vi/<videoId>/maxresdefault.jpg` (1280x720). */
    fun videoArtworkUrl(videoId: String): String =
        "https://i.ytimg.com/vi/$videoId/maxresdefault.jpg"

    /** `https://i.ytimg.com/vi/<videoId>/hqdefault.jpg` (480x360). */
    fun videoArtworkFallbackUrl(videoId: String): String =
        "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"

    /**
     * The single entry point for hi-res art: upgrade [thumbnailUrl];
     * when there is no thumbnail at all, build the maxres URL from
     * [videoId]. Null only when both are missing/blank.
     */
    fun highResArtworkUrl(thumbnailUrl: String?, videoId: String?): String? {
        upgradeArtworkUrl(thumbnailUrl)?.let { return it }
        val id = videoId?.takeIf { it.isNotBlank() } ?: return null
        return videoArtworkUrl(id)
    }

    /**
     * Hero / large-surface URL (redesign Stage 1, fix #2): request
     * 1080 px (`=w1080-h1080` / `=s1080`). Falls back to the
     * video's maxres image (1280x720) when there is no thumbnail.
     */
    fun heroArtworkUrl(thumbnailUrl: String?, videoId: String?): String? {
        upgradeArtworkUrl(thumbnailUrl, HERO_SIZE)?.let { return it }
        val id = videoId?.takeIf { it.isNotBlank() } ?: return null
        return videoArtworkUrl(id)
    }

    /**
     * Row URL (redesign Stage 1, fix #2): 540 px minimum for 56-64
     * dp rows. Falls back to the video's maxres image (1280x720)
     * when there is no thumbnail.
     */
    fun rowArtworkUrl(thumbnailUrl: String?, videoId: String?): String? {
        upgradeArtworkUrl(thumbnailUrl, ROW_SIZE)?.let { return it }
        val id = videoId?.takeIf { it.isNotBlank() } ?: return null
        return videoArtworkUrl(id)
    }
}
