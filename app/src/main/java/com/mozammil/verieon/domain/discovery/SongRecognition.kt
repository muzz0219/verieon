package com.mozammil.verieon.domain.discovery

import org.json.JSONObject

/**
 * Echo Find — song recognition (Echo REA §1.2/§3.8: "microphone →
 * audio fingerprint → matched track", own code only).
 *
 * Echo builds its own Shazam-style fingerprint and matches it
 * through ShazamKit. Verieon cannot do that: ShazamKit is Apple-only
 * and there is no on-device fingerprint database on Android, so a
 * from-scratch fingerprint would match nothing. The real approach
 * available here is a recognition SERVICE: the phone records a short
 * clip and the service fingerprints it server-side.
 *
 * Service chosen: AudD (https://audd.io) — a music-recognition API
 * with a free tier, no SDK needed, plain HTTPS multipart upload.
 * The audio clip leaves the phone ONLY for this match (stated on
 * the screen before the mic starts), and only when the user taps
 * Listen. No key is baked in: the user pastes their own free AudD
 * key in the Discover screen, stored locally in DataStore.
 *
 * Honesty rules: no key → the screen says recognition is
 * unconfigured and never pretends to listen; no match → "No match"
 * (AudD returns `result: null`); a match is only a match when AudD
 * names a real title + artist — the result card then offers Play
 * (resolved through Verieon's own search, so the played track is a
 * real catalogue track) and Save to history. Nothing here invents
 * a song.
 */
data class RecognitionMatch(
    val title: String,
    val artist: String,
    val album: String?,
    /** AudD's own match (0–100 when the service reports it, null otherwise). */
    val score: Int?,
    /** AudD's links (spotify/applemusic) when present — informational only. */
    val links: Map<String, String> = emptyMap(),
)

/** Why a recognition attempt produced no match card. */
sealed class RecognitionFailure(val message: String) {
    /** No AudD key saved yet — the screen shows the setup state, not an error. */
    object NoApiKey : RecognitionFailure(
        "Add your free AudD API key to turn on recognition.",
    )

    /** The service heard audio but could not identify it. */
    object NoMatch : RecognitionFailure(
        "No match — try again closer to the speaker, or with the music louder.",
    )

    /** No network, or the service did not answer. */
    class ServiceError(details: String) : RecognitionFailure(
        "Recognition is unavailable right now ($details). Your clip was not saved.",
    )

    /** The clip was too short / silent to send. */
    object TooShort : RecognitionFailure(
        "That clip was too short — hold Listen for a few seconds of music.",
    )
}

/**
 * Pure AudD response parser (unit-tested): `{"status":"success",
 * "result": {"title":…, "artist":…, "album":…, "score":…,
 * "spotify": {"external_urls": {"spotify": …}}, …} | null}`.
 * A `result: null` is a real no-match, not an error. Any other
 * shape (error status, missing fields) is a [RecognitionFailure.ServiceError].
 */
fun parseAudDResponse(body: String): Result<RecognitionMatch?> {
    return runCatching {
        val json = JSONObject(body)
        if (json.optString("status") != "success") {
            val error = json.optJSONObject("error")
            val message = error?.optString("error_message")
                ?: json.optString("error", "unknown error")
            throw IllegalStateException(message)
        }
        val result = json.optJSONObject("result") ?: return@runCatching null
        val title = result.optString("title").trim()
        val artist = result.optString("artist").trim()
        if (title.isEmpty() || artist.isEmpty()) return@runCatching null
        val links = mutableMapOf<String, String>()
        result.optJSONObject("spotify")
            ?.optJSONObject("external_urls")
            ?.optString("spotify")?.takeIf { it.isNotBlank() }
            ?.let { links["spotify"] = it }
        result.optJSONObject("apple_music")?.optString("url")
            ?.takeIf { it.isNotBlank() }?.let { links["apple_music"] = it }
        RecognitionMatch(
            title = title,
            artist = artist,
            album = result.optString("album").trim().ifBlank { null },
            score = if (result.has("score")) result.optInt("score") else null,
            links = links,
        )
    }.recoverCatching { cause ->
        if (cause is IllegalStateException) throw cause
        throw IllegalStateException("Could not read the recognition reply.")
    }
}
