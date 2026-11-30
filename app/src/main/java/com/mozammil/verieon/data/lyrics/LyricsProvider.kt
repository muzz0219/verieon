package com.mozammil.verieon.data.lyrics

import com.mozammil.verieon.model.LyricsData

/**
 * One lyrics lookup: everything a provider needs. [durationSeconds]
 * is null when the search response carried no duration (common —
 * InnerTube search results usually have none), so providers must
 * treat it as a matching hint, never a requirement. [album] is
 * likewise nullable.
 */
data class LyricsRequest(
    val artist: String,
    val title: String,
    val album: String?,
    val durationSeconds: Long?,
    val videoId: String,
)

/**
 * One lyrics provider (Echo §1.3 / §9.9 items 228–237: a chain of
 * providers with a user-ordered priority list and automatic
 * fallback). A provider is a real HTTP client against that
 * service's public API — never a stub that returns canned lyrics.
 *
 * Contract: `Result.success(null)` = the service answered but has
 * no lyrics for this track (a miss — the chain moves on).
 * `Result.failure` = the network/service itself failed (transport
 * error, 5xx, or a provider-side restriction such as SimpMusic's
 * "only available to SimpMusic clients" 403). The chain also moves
 * on after a failure, but the message is kept so Settings can say
 * *why* a provider is not delivering.
 */
interface LyricsProvider {
    /** Stable id, also the DataStore key suffix (e.g. "kugou"). */
    val id: String
    val displayName: String
    suspend fun fetch(request: LyricsRequest): Result<LyricsData?>
}

/** Static info about one provider, for Settings rows + defaults. */
data class ProviderInfo(
    val id: String,
    val displayName: String,
    /** Default ON/OFF (Echo §9.9: ON for LRCLib/KuGou/BetterLyrics/
     * SimpMusic/YouLyPlus/Paxsenix; Unison + YouTube subtitles
     * unverified in Echo — Verieon defaults both ON, they are
     * fallbacks at the end of the chain). */
    val defaultEnabled: Boolean,
    /** Short honest note shown under the toggle in Settings. */
    val note: String,
)

/**
 * The provider catalogue + priority-order rules (pure — unit
 * tested). Echo's default order (§3.7): LRCLib → KuGou →
 * BetterLyrics → Paxsenix → SimpMusic → Unison → YouLyPlus →
 * YouTube transcript → YouTube subtitles. The two YouTube entries
 * are separate providers over the same `timedtext` endpoint: the
 * transcript reads the auto-generated (asr) tracks, the subtitles
 * read the uploaded manual tracks.
 */
object LyricsProviders {
    const val LRCLIB = "lrclib"
    const val KUGOU = "kugou"
    const val BETTER_LYRICS = "betterlyrics"
    const val PAXSENIX = "paxsenix"
    const val SIMPMUSIC = "simpmusic"
    const val UNISON = "unison"
    const val YOULYPLUS = "youlyplus"
    const val YOUTUBE_TRANSCRIPT = "youtube-transcript"
    const val YOUTUBE_SUBTITLES = "youtube-subtitles"

    val ALL: List<ProviderInfo> = listOf(
        ProviderInfo(
            LRCLIB,
            "LRCLib",
            true,
            "Free public lyrics database, no key. Synced LRC first.",
        ),
        ProviderInfo(
            KUGOU,
            "KuGou",
            true,
            "KuGou's public search + lyrics endpoints, no key. Synced LRC.",
        ),
        ProviderInfo(
            BETTER_LYRICS,
            "BetterLyrics",
            true,
            "Free API, no key for cached lyrics. Word-synced TTML; " +
                "an optional API key (below) covers cache misses.",
        ),
        ProviderInfo(
            PAXSENIX,
            "Paxsenix",
            true,
            "Apple Music lyrics via the Paxsenix proxy, no key. " +
                "Word-synced TTML, found through iTunes Search.",
        ),
        ProviderInfo(
            SIMPMUSIC,
            "SimpMusic",
            true,
            "SimpMusic's community lyrics API — but its server " +
                "answers third-party apps with HTTP 403 (\"only " +
                "available to SimpMusic clients\"), so it currently " +
                "delivers nothing in Verieon. Kept in the chain so " +
                "it starts working if that restriction lifts.",
        ),
        ProviderInfo(
            UNISON,
            "Unison",
            true,
            "Community-synced lyrics by video id, no key. " +
                "Lyrics are credited under the player.",
        ),
        ProviderInfo(
            YOULYPLUS,
            "YouLyPlus",
            true,
            "LyricsPlus backend (Apple/QQ/Spotify/Musixmatch), no key. " +
                "Syllable-synced.",
        ),
        ProviderInfo(
            YOUTUBE_TRANSCRIPT,
            "YouTube transcript",
            true,
            "The video's auto-generated transcript as timed lines. " +
                "A last resort — YouTube sometimes serves nothing " +
                "to anonymous requests, so this can come back empty.",
        ),
        ProviderInfo(
            YOUTUBE_SUBTITLES,
            "YouTube subtitles",
            true,
            "The video's own uploaded captions as timed lines. " +
                "No sync-grade lyrics — a last resort. YouTube " +
                "sometimes serves nothing to anonymous requests, " +
                "so this can come back empty.",
        ),
    )

    /** Echo's order, as above. */
    val DEFAULT_ORDER: List<String> = listOf(
        LRCLIB,
        KUGOU,
        BETTER_LYRICS,
        PAXSENIX,
        SIMPMUSIC,
        UNISON,
        YOULYPLUS,
        YOUTUBE_TRANSCRIPT,
        YOUTUBE_SUBTITLES,
    )

    val IDS: Set<String> = ALL.map { it.id }.toSet()

    fun info(id: String): ProviderInfo? = ALL.firstOrNull { it.id == id }

    fun displayName(id: String): String = info(id)?.displayName ?: id

    /**
     * Parse a stored comma-separated priority order. Unknown ids
     * are dropped, duplicates collapse, and any provider missing
     * from the stored value is appended in default order — so an
     * old stored order never loses a provider added later, and a
     * corrupt value degrades to the default instead of an empty
     * chain.
     */
    fun parseOrder(raw: String?): List<String> {
        val stored = raw
            ?.split(",")
            ?.map { it.trim() }
            ?.filter { it in IDS }
            ?.distinct()
            .orEmpty()
        if (stored.isEmpty()) return DEFAULT_ORDER
        return stored + DEFAULT_ORDER.filter { it !in stored }
    }

    fun encodeOrder(order: List<String>): String =
        parseOrder(order.joinToString(",")).joinToString(",")

    /** Move [id] one step in [order] ([delta] -1 up, +1 down). */
    fun move(order: List<String>, id: String, delta: Int): List<String> {
        val parsed = parseOrder(order.joinToString(","))
        val from = parsed.indexOf(id)
        if (from < 0) return parsed
        val to = (from + delta).coerceIn(0, parsed.lastIndex)
        if (to == from) return parsed
        val mutable = parsed.toMutableList()
        mutable.removeAt(from)
        mutable.add(to, id)
        return mutable
    }
}
