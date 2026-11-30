package com.mozammil.verieon.data.sponsorblock

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import javax.inject.Inject
import javax.inject.Singleton

/**
 * SponsorBlock client (fix/content-settings, 1 Dec 2026 — Echo
 * Content #213, own code, no new dependency: OkHttp is already in
 * the app).
 *
 * Queries the public SponsorBlock API for the playing video's
 * crowd-sourced segments (`sponsor`, `intro`, `outro`). OFF means
 * zero calls to SponsorBlock — the client is only constructed when
 * the toggle is on, and [PlayerManager] only calls it then.
 *
 * Privacy note (shown in the Settings subtitle): only the video ID
 * leaves the phone, to SponsorBlock's public API; nothing else is
 * sent, and segments are cached per videoId in memory so a replay
 * does not re-query.
 */
@Singleton
class SponsorBlockClient @Inject constructor(
    private val okHttp: OkHttpClient,
) {

    /** One skippable segment, in milliseconds. */
    data class Segment(
        val startMs: Long,
        val endMs: Long,
        val category: String,
    )

    /** Categories queried: sponsor spots, intros, outros. */
    val categories: List<String> = listOf("sponsor", "intro", "outro")

    private val cache = mutableMapOf<String, List<Segment>>()

    /**
     * Segments for [videoId], from the in-memory cache when present.
     * Empty on any failure (including 404 = "no segments for this
     * video") — a failed lookup never breaks playback; the song
     * simply plays through.
     */
    suspend fun getSegments(videoId: String): List<Segment> =
        withContext(Dispatchers.IO) {
            cache[videoId]?.let { return@withContext it }
            val segments = runCatching { fetchSegments(videoId) }
                .getOrDefault(emptyList())
            cache[videoId] = segments
            segments
        }

    private fun fetchSegments(videoId: String): List<Segment> {
        val categoriesJson = categories.joinToString(
            prefix = "[\"", separator = "\",\"", postfix = "\"]",
        )
        val url = "https://sponsor.ajay.app/api/skipSegments" +
            "?videoID=$videoId&categories=$categoriesJson"
        val request = Request.Builder().url(url).get().build()
        okHttp.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return emptyList()
            val body = response.body?.string().orEmpty()
            if (body.isBlank()) return emptyList()
            return parseSegments(body)
        }
    }

    /** Pure parse: `[{"segment": [start, end], "category": "…"}]` (seconds). */
    fun parseSegments(json: String): List<Segment> {
        val array = runCatching { JSONArray(json) }.getOrNull() ?: return emptyList()
        val segments = mutableListOf<Segment>()
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val segment = obj.optJSONArray("segment") ?: continue
            if (segment.length() < 2) continue
            val start = segment.optDouble(0, Double.NaN)
            val end = segment.optDouble(1, Double.NaN)
            if (start.isNaN() || end.isNaN() || end <= start) continue
            segments.add(
                Segment(
                    startMs = (start * 1000).toLong(),
                    endMs = (end * 1000).toLong(),
                    category = obj.optString("category", "sponsor"),
                ),
            )
        }
        return segments.sortedBy { it.startMs }
    }
}
