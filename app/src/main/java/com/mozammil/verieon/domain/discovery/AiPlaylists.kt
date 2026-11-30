package com.mozammil.verieon.domain.discovery

import com.mozammil.verieon.model.Track

/**
 * AI playlist tools (Echo REA §1.2: "generate a playlist with AI,
 * and modify an existing playlist with AI (both need the user's own
 * API key)").
 *
 * Two honest modes, and the UI always names which one ran:
 * 1. **Brain-only** (no AI key configured): the prompt is matched
 *    against the user's own library + listening history with
 *    [scorePromptMatch] — the on-device Brain taste pool, no cloud,
 *    no invented songs. The playlist is labelled "Built by Brain".
 * 2. **AI** (key configured in the AI Hub): the prompt + a taste
 *    summary (top artists from real history) go to the user's
 *    chosen provider, which returns artist — title pairs; each pair
 *    is resolved through Verieon's own search into a real catalogue
 *    track, and pairs that do not resolve are dropped and counted
 *    (never invented, never shown as if they played). Labelled
 *    "Generated with <provider>".
 *
 * "Modify a playlist with AI" is the same call with the playlist's
 * current tracks as context: Brain mode extends it with Brain
 * picks from the same taste pool; AI mode asks the model for
 * additions in the same style.
 */
data class PromptKeywords(
    /** Lowercase content words from the prompt (stop-words removed). */
    val words: List<String>,
    /** "morning" / "afternoon" / "evening" / "night" when the prompt names one. */
    val timeOfDay: String?,
    /** True when the prompt asks for energy/workout/party. */
    val highEnergy: Boolean,
    /** True when the prompt asks for calm/focus/sleep/rain. */
    val calm: Boolean,
)

private val STOP_WORDS = setOf(
    "a", "an", "the", "for", "of", "and", "or", "to", "with", "me", "my",
    "make", "create", "generate", "build", "playlist", "songs", "song",
    "music", "some", "please", "i", "want", "need", "like", "that",
    "good", "best", "top", "play", "list",
)

private val TIME_WORDS = mapOf(
    "morning" to "morning",
    "afternoon" to "afternoon",
    "evening" to "evening",
    "night" to "night",
    "tonight" to "night",
    "midnight" to "night",
)

/** Pure prompt parsing (unit-tested). */
fun parsePrompt(prompt: String): PromptKeywords {
    val lower = prompt.lowercase()
    val words = lower.split(Regex("[^a-z0-9]+"))
        .map { it.trim() }
        .filter { it.length > 1 && it !in STOP_WORDS }
    val timeOfDay = TIME_WORDS.entries.firstOrNull { (word, _) ->
        lower.contains(word)
    }?.value
    val highEnergy = listOf("workout", "gym", "energy", "party", "dance", "pump", "run", "running")
        .any { lower.contains(it) }
    val calm = listOf("calm", "chill", "relax", "focus", "sleep", "rain", "rainy", "lofi", "soft", "slow")
        .any { lower.contains(it) }
    return PromptKeywords(words, timeOfDay, highEnergy, calm)
}

/**
 * Pure Brain-mode match score: how well a library track fits the
 * prompt. Artist/title word hits count most; a liked track and a
 * frequently played track count as taste, not as prompt fit, so
 * they only break ties. 0.0 = no prompt word matches at all.
 */
fun scorePromptMatch(
    track: Track,
    keywords: PromptKeywords,
    playCount: Int,
    liked: Boolean,
): Float {
    if (keywords.words.isEmpty()) {
        // No content words (e.g. "make me a playlist"): fall back to
        // pure taste — most-played first. The score is taste only.
        return (if (liked) 0.35f else 0f) + (playCount.coerceAtMost(4) * 0.05f)
    }
    val haystack = "${track.title} ${track.artist} ${track.album.orEmpty()}".lowercase()
    val hits = keywords.words.count { haystack.contains(it) }
    if (hits == 0) return 0f
    val coverage = hits.toFloat() / keywords.words.size.toFloat()
    val taste = (if (liked) 0.35f else 0f) + (playCount.coerceAtMost(4) * 0.05f)
    return coverage + taste
}

/**
 * Pure LLM reply parser (unit-tested): the model is asked for a
 * JSON array of {"artist": …, "title": …} objects; the parser also
 * accepts the same list wrapped in {"tracks": […]} and tolerates
 * prose around the JSON (takes the first '[' … last ']'). A pair
 * with a blank artist or title is dropped. The parser never
 * invents a track — resolving each pair to a playable catalogue
 * track is the caller's job, and unresolvable pairs are dropped
 * there and counted.
 */
fun parseLlmTrackList(reply: String): List<Pair<String, String>> {
    val start = reply.indexOf('[')
    val end = reply.lastIndexOf(']')
    if (start < 0 || end <= start) return emptyList()
    return runCatching {
        val array = org.json.JSONArray(reply.substring(start, end + 1))
        val out = mutableListOf<Pair<String, String>>()
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val artist = obj.optString("artist").trim()
            val title = obj.optString("title").trim()
            if (artist.isNotEmpty() && title.isNotEmpty()) out += artist to title
        }
        out
    }.getOrDefault(emptyList())
}

/** The system prompt for AI playlist generation — taste summary is appended by the caller. */
fun aiPlaylistSystemPrompt(): String =
    "You are a music playlist assistant. Reply with ONLY a JSON array of " +
        "objects like {\"artist\": \"…\", \"title\": \"…\"} — 15 songs, no prose, " +
        "no markdown, no extra keys. Every song must be a real, well-known " +
        "released song by that artist. Never invent a song."
