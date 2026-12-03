package com.mozammil.verieon.data.lyrics

import com.mozammil.verieon.model.LrcParser
import com.mozammil.verieon.model.LyricsData
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import org.json.JSONObject
import java.util.Base64

/**
 * KuGou lyrics provider (own implementation from KuGou's public
 * endpoints, as documented by the ViMusic manual flow and the
 * lyrix/ZonyLrcTools clients — technique only, no code copied).
 *
 * Three steps, all keyless:
 * 1. Song search — `mobilecdn.kugou.com/api/v3/search/song` with
 *    keyword `"<title> <artist>"` — take the best match (title
 *    match first, duration within 10 s when known) and its `hash`.
 * 2. Lyrics-candidate search — `lyrics.kugou.com/search` with
 *    `ver=1&man=yes&client=pc`, the `hash` and keyword
 *    `"<title>-<artist>"` — returns candidate `{id, accesskey}`.
 * 3. Lyrics download — `lyrics.kugou.com/download` with
 *    `fmt=lrc` — returns `{"content": "<base64 LRC>"}`.
 *
 * Any step answering nothing is a miss (the chain moves on); a
 * transport error is a failure. Verified live 1 Dec 2026:
 * the mobilecdn search returns real hashes for a known track.
 */
class KuGouLyricsProvider(
    private val okHttpClient: OkHttpClient,
    private val searchBaseUrl: String = "http://mobilecdn.kugou.com",
    private val lyricsBaseUrl: String = "https://lyrics.kugou.com",
) : LyricsProvider {
    override val id: String = LyricsProviders.KUGOU
    override val displayName: String = "KuGou"

    override suspend fun fetch(request: LyricsRequest): Result<LyricsData?> {
        val search = okHttpClient.getText(buildSearchUrl(request))
            .getOrElse { return Result.failure(it) }
        if (search.isMiss()) return Result.success(null)
        val hash = parseSearchResponse(search.body ?: return Result.success(null), request)
            ?: return Result.success(null)
        val candidates = okHttpClient.getText(buildCandidateUrl(request, hash))
            .getOrElse { return Result.failure(it) }
        if (candidates.isMiss()) return Result.success(null)
        val (lyricId, accessKey) = parseCandidateResponse(candidates.body ?: return Result.success(null))
            ?: return Result.success(null)
        val download = okHttpClient.getText(buildDownloadUrl(lyricId, accessKey))
            .getOrElse { return Result.failure(it) }
        if (download.isMiss()) return Result.success(null)
        val lrc = parseDownloadResponse(download.body ?: return Result.success(null))
            ?: return Result.success(null)
        val synced = LrcParser.parse(lrc).takeIf { it.isNotEmpty() }
        return if (synced != null) {
            Result.success(LyricsData(syncedLines = synced, plainText = null, provider = id))
        } else if (lrc.isNotBlank()) {
            Result.success(LyricsData(syncedLines = null, plainText = lrc, provider = id))
        } else {
            Result.success(null)
        }
    }

    private fun buildSearchUrl(request: LyricsRequest): String =
        searchBaseUrl.toHttpUrl().newBuilder()
            .addPathSegments("api/v3/search/song")
            .addQueryParameter("format", "json")
            .addQueryParameter("keyword", "${request.title} ${request.artist}")
            .addQueryParameter("page", "1")
            .addQueryParameter("pagesize", "10")
            .addQueryParameter("showtype", "1")
            .build().toString()

    private fun buildCandidateUrl(request: LyricsRequest, hash: String): String =
        lyricsBaseUrl.toHttpUrl().newBuilder()
            .addPathSegment("search")
            .addQueryParameter("ver", "1")
            .addQueryParameter("man", "yes")
            .addQueryParameter("client", "pc")
            .addQueryParameter("keyword", "${request.title}-${request.artist}")
            .addQueryParameter("hash", hash)
            .build().toString()

    private fun buildDownloadUrl(lyricId: String, accessKey: String): String =
        lyricsBaseUrl.toHttpUrl().newBuilder()
            .addPathSegment("download")
            .addQueryParameter("ver", "1")
            .addQueryParameter("client", "pc")
            .addQueryParameter("id", lyricId)
            .addQueryParameter("accesskey", accessKey)
            .addQueryParameter("fmt", "lrc")
            .addQueryParameter("charset", "utf8")
            .build().toString()

    companion object {
        /**
         * Pick the best `hash` from a mobilecdn search body. Prefers
         * a title match (and a duration within 10 s when both sides
         * know one); falls back to the first result. Null when the
         * search has no usable result. Pure — unit tested.
         */
        fun parseSearchResponse(body: String, request: LyricsRequest): String? {
            val json = runCatching { JSONObject(body) }.getOrNull() ?: return null
            val info = json.optJSONObject("data")?.optJSONArray("info") ?: return null
            val wantedTitle = request.title.normalizedForMatch()
            val wantedDuration = request.durationSeconds
            var firstHash: String? = null
            var titleMatchHash: String? = null
            for (i in 0 until info.length()) {
                val item = info.optJSONObject(i) ?: continue
                val hash = item.optString("hash").takeIf { it.isNotBlank() } ?: continue
                if (firstHash == null) firstHash = hash
                val songName = item.optString("songname").normalizedForMatch()
                if (songName.isEmpty() || songName != wantedTitle) continue
                val duration = item.optLong("duration", -1L).takeIf { it > 0 }
                if (wantedDuration != null && duration != null) {
                    if (kotlin.math.abs(duration - wantedDuration) <= 10) return hash
                    if (titleMatchHash == null) titleMatchHash = hash
                } else {
                    return hash
                }
            }
            return titleMatchHash ?: firstHash
        }

        /**
         * One `{id, accesskey}` pair from a lyrics-candidate body.
         * Accepts the `candidates` array shape and the flat
         * `{id, accesskey}` shape, and the `accessKey` /
         * `access_key` spellings. Pure — unit tested.
         */
        fun parseCandidateResponse(body: String): Pair<String, String>? {
            val json = runCatching { JSONObject(body) }.getOrNull() ?: return null
            val candidates = json.optJSONArray("candidates")
            if (candidates != null && candidates.length() > 0) {
                for (i in 0 until candidates.length()) {
                    val item = candidates.optJSONObject(i) ?: continue
                    val pair = pairFrom(item) ?: continue
                    return pair
                }
                return null
            }
            return pairFrom(json)
        }

        private fun pairFrom(json: JSONObject): Pair<String, String>? {
            val id = json.optString("id").takeIf { it.isNotBlank() } ?: return null
            val key = json.optString("accesskey")
                .ifBlank { json.optString("accessKey") }
                .ifBlank { json.optString("access_key") }
                .takeIf { it.isNotBlank() } ?: return null
            return id to key
        }

        /** Base64-decode the `{"content": …}` download body. Pure. */
        fun parseDownloadResponse(body: String): String? {
            val json = runCatching { JSONObject(body) }.getOrNull() ?: return null
            val encoded = json.optString("content").takeIf { it.isNotBlank() } ?: return null
            return runCatching {
                String(Base64.getDecoder().decode(encoded), Charsets.UTF_8)
            }.getOrNull()
        }
    }
}
