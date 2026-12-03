package com.mozammil.verieon.data.lyrics

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException

/**
 * One synchronous GET shared by the lyrics providers. Returns the
 * HTTP status and body (null body when empty). Transport problems
 * surface as `Result.failure` (an [IOException]); an HTTP error
 * status is *not* an exception — the provider decides whether a
 * 404/422 is a miss and a 401/403/5xx is a failure worth reporting.
 * Runs on Dispatchers.IO like [com.mozammil.verieon.data.lrclib.LrcLibClient].
 */
internal data class HttpResult(val status: Int, val body: String?)

internal suspend fun OkHttpClient.getText(
    url: String,
    headers: Map<String, String> = emptyMap(),
): Result<HttpResult> = withContext(Dispatchers.IO) {
    runCatching {
        val builder = Request.Builder().url(url).get()
        headers.forEach { (name, value) -> builder.header(name, value) }
        newCall(builder.build()).execute().use { response ->
            HttpResult(
                status = response.code,
                body = response.body?.string()?.takeIf { it.isNotBlank() },
            )
        }
    }
}

/** Miss when the service answered but has nothing (404/422/empty 200 body). */
internal fun HttpResult.isMiss(): Boolean =
    status == 404 || status == 422 || (status == 200 && body == null)

/** Normalise for matching: lowercase, strip punctuation/space. */
internal fun String.normalizedForMatch(): String =
    lowercase()
        .replace(Regex("[^a-z0-9\\u00C0-\\u024F\\u1E00-\\u1EFF\\u0400-\\u04FF\\u3040-\\u30FF\\u4E00-\\u9FFF\\uAC00-\\uD7A3\\u0900-\\u097F\\u0A00-\\u0A7F ]"), " ")
        .replace(Regex("\\s+"), " ")
        .trim()
