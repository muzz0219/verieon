package com.mozammil.verieon.data.lyrics

import com.mozammil.verieon.model.LyricLine
import com.mozammil.verieon.model.LyricsData
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import org.json.JSONObject

/** Which caption tracks this provider reads. */
enum class YouTubeLyricsMode {
    /** Uploaded manual captions only. */
    SUBTITLES,
    /** Auto-generated transcript (asr) tracks only. */
    TRANSCRIPT,
}

/**
 * YouTube timed-text provider — the video's own captions as timed
 * plain lines, via YouTube's public `timedtext` endpoint (no key).
 * Two instances exist in the chain (Echo lists both):
 * [YouTubeLyricsMode.SUBTITLES] reads the uploaded manual caption
 * tracks; [YouTubeLyricsMode.TRANSCRIPT] reads the auto-generated
 * transcript tracks. Each only reads its own kind — the other
 * kind is the sibling provider's job.
 *
 * 1. `timedtext?v=<videoId>&type=list` lists the caption tracks
 *    (`<track lang_code name kind>`); prefer English, then any
 *    language.
 * 2. `timedtext?v=&lang=<code>[&kind=asr]&fmt=json3` returns
 *    `{"events": [{tStartMs, dDurationMs, segs: [{utf8}]}]}`.
 *    Segments of one event are merged into one line; bracket-only
 *    lines such as `[Music]` are dropped (they are stage
 *    directions, not lyrics).
 *
 * When the list call comes back empty the provider tries the
 * direct json3 call (English, and English auto-captions for the
 * transcript) before giving up. Honest limitation, verified live
 * 1 Dec 2026: YouTube answered the json3 calls with HTTP 200 and
 * an *empty* body for the probed video, so these providers can
 * legitimately come back empty even for captioned videos —
 * YouTube does not always serve captions to anonymous requests.
 * They stay last in the chain, where an empty result costs nothing.
 */
class YouTubeTimedTextProvider(
    private val okHttpClient: OkHttpClient,
    private val mode: YouTubeLyricsMode,
    private val baseUrl: String = "https://www.youtube.com",
) : LyricsProvider {
    override val id: String = when (mode) {
        YouTubeLyricsMode.SUBTITLES -> LyricsProviders.YOUTUBE_SUBTITLES
        YouTubeLyricsMode.TRANSCRIPT -> LyricsProviders.YOUTUBE_TRANSCRIPT
    }
    override val displayName: String = when (mode) {
        YouTubeLyricsMode.SUBTITLES -> "YouTube subtitles"
        YouTubeLyricsMode.TRANSCRIPT -> "YouTube transcript"
    }

    override suspend fun fetch(request: LyricsRequest): Result<LyricsData?> {
        val list = okHttpClient.getText(buildListUrl(request.videoId))
            .getOrElse { return Result.failure(it) }
        val tracks = if (list.status == 200 && list.body != null) {
            parseTrackList(list.body)
        } else {
            emptyList()
        }
        // Only this provider's kind of track; English first.
        val ranked = tracks
            .filter { track ->
                when (mode) {
                    YouTubeLyricsMode.SUBTITLES -> track.kind != "asr"
                    YouTubeLyricsMode.TRANSCRIPT -> track.kind == "asr"
                }
            }
            .sortedWith(
                compareBy(
                    { if (it.lang.startsWith("en")) 0 else 1 },
                    { it.lang },
                ),
            )
        for (track in ranked) {
            fetchJson3(request.videoId, track)?.let { return Result.success(it) }
        }
        // No usable track list — try the direct calls anyway.
        when (mode) {
            YouTubeLyricsMode.SUBTITLES -> {
                fetchJson3(request.videoId, CaptionTrack("en", "", ""))?.let {
                    return Result.success(it)
                }
            }
            YouTubeLyricsMode.TRANSCRIPT -> {
                fetchJson3(request.videoId, CaptionTrack("en", "", "asr"))?.let {
                    return Result.success(it)
                }
            }
        }
        return Result.success(null)
    }

    private suspend fun fetchJson3(videoId: String, track: CaptionTrack): LyricsData? {
        val url = baseUrl.toHttpUrl().newBuilder()
            .addPathSegments("api/timedtext")
            .addQueryParameter("v", videoId)
            .addQueryParameter("lang", track.lang)
            .apply { if (track.kind == "asr") addQueryParameter("kind", "asr") }
            .addQueryParameter("fmt", "json3")
            .build().toString()
        val result = okHttpClient.getText(url).getOrElse { return null }
        if (result.status != 200 || result.body == null) return null
        return parseJson3Response(result.body, id)
    }

    private fun buildListUrl(videoId: String): String =
        baseUrl.toHttpUrl().newBuilder()
            .addPathSegments("api/timedtext")
            .addQueryParameter("v", videoId)
            .addQueryParameter("type", "list")
            .build().toString()

    companion object {
        data class CaptionTrack(val lang: String, val name: String, val kind: String)

        private val TRACK_TAG = Regex(
            """<track\b([^>]*)/?>""",
            RegexOption.IGNORE_CASE,
        )
        private val ATTR = Regex("""(\w+)\s*=\s*"([^"]*)"""")

        /** `<transcript_list>` → caption tracks. Pure — unit tested. */
        fun parseTrackList(body: String): List<CaptionTrack> {
            val tracks = mutableListOf<CaptionTrack>()
            for (match in TRACK_TAG.findAll(body)) {
                val attrs = ATTR.findAll(match.groupValues[1]).associate { it.groupValues[1] to it.groupValues[2] }
                val lang = attrs["lang_code"].orEmpty()
                if (lang.isBlank()) continue
                tracks.add(
                    CaptionTrack(
                        lang = lang,
                        name = attrs["name"].orEmpty(),
                        kind = attrs["kind"].orEmpty(),
                    ),
                )
            }
            return tracks
        }

        /**
         * json3 `{"events": […]}` → timed plain lines. Pure —
         * unit tested.
         */
        fun parseJson3Response(body: String, providerId: String): LyricsData? {
            val json = runCatching { JSONObject(body) }.getOrNull() ?: return null
            val events = json.optJSONArray("events") ?: return null
            val lines = mutableListOf<LyricLine>()
            for (i in 0 until events.length()) {
                val event = events.optJSONObject(i) ?: continue
                val startMs = event.optLong("tStartMs", -1L).takeIf { it >= 0 } ?: continue
                val segs = event.optJSONArray("segs") ?: continue
                val text = buildString {
                    for (j in 0 until segs.length()) {
                        append(segs.optJSONObject(j)?.optString("utf8").orEmpty())
                    }
                }.replace("\n", " ").trim()
                if (text.isEmpty()) continue
                // Stage directions ("[Music]", "[Applause]") are
                // not lyrics.
                if (text.startsWith("[") && text.endsWith("]")) continue
                lines.add(LyricLine(startMs = startMs, text = text))
            }
            if (lines.isEmpty()) return null
            return LyricsData(
                syncedLines = lines.sortedBy { it.startMs },
                plainText = null,
                provider = providerId,
            )
        }
    }
}
