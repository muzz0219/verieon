package com.mozammil.verieon.domain.discovery

import com.mozammil.verieon.model.ShelfItem
import org.json.JSONArray
import org.json.JSONObject

/**
 * Pinned quick picks (fix/content-settings, 1 Dec 2026 — Echo
 * Content #203, own code; same codec style as [HomeShortcuts]).
 *
 * Up to 6 tracks the user pinned as their quick picks, stored in
 * DataStore as one JSON array string. A pinned list overrides the
 * automatic quick picks; clearing it restores the automatic list.
 * The stored rows carry the display fields (title / artist /
 * thumbnail) so the picks render even for a track with no history
 * row left.
 */
object PinnedQuickPicks {

    const val MAX_PINNED = 6

    fun encode(picks: List<ShelfItem>): String {
        val array = JSONArray()
        for (pick in picks.take(MAX_PINNED)) {
            val videoId = pick.videoId ?: continue
            array.put(
                JSONObject()
                    .put("videoId", videoId)
                    .put("title", pick.title)
                    .put("artist", pick.subtitle)
                    .put("thumbnailUrl", pick.thumbnailUrl ?: ""),
            )
        }
        return array.toString()
    }

    /** Lenient decode: a malformed entry is skipped, never a crash. */
    fun decode(raw: String?): List<ShelfItem> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { i ->
                runCatching {
                    val obj = array.getJSONObject(i)
                    val videoId = obj.optString("videoId", "").trim()
                    val title = obj.optString("title", "").trim()
                    if (videoId.isEmpty() || title.isEmpty()) return@runCatching null
                    ShelfItem(
                        title = title,
                        subtitle = obj.optString("artist", ""),
                        thumbnailUrl = obj.optString("thumbnailUrl", "")
                            .takeIf { it.isNotBlank() },
                        videoId = videoId,
                    )
                }.getOrNull()
            }.take(MAX_PINNED)
        }.getOrDefault(emptyList())
    }
}
