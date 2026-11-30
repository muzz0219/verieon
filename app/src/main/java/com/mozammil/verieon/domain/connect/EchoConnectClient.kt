package com.mozammil.verieon.domain.connect

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * The client side of Echo Connect: this phone talking to a paired
 * peer (another Verieon phone, or a desktop that implements the same
 * protocol) over plain HTTP on the LAN.
 *
 * Every call is honest about failure — a null return means "the peer
 * did not answer or refused", and the caller logs exactly that
 * instead of pretending the sync happened. Timeouts are short on
 * connect (a peer that is off or on another network fails fast) and
 * generous on read (a big library takes a moment to serialize).
 */
class EchoConnectClient(private val okHttp: OkHttpClient) {

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private fun baseUrl(host: String, port: Int): String {
        val cleanHost = host.trim().removePrefix("http://").removePrefix("https://").substringBefore("/")
        return "http://$cleanHost:$port"
    }

    private fun authed(url: String, token: String): Request.Builder =
        Request.Builder().url(url).addHeader("Authorization", "Bearer $token")

    /** True when the peer answers /api/status at all (paired or not). */
    suspend fun isReachable(host: String, port: Int): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val request = Request.Builder()
                .url("${baseUrl(host, port)}/api/status")
                .build()
            val client = okHttp.newBuilder()
                .connectTimeout(5, TimeUnit.SECONDS)
                .readTimeout(5, TimeUnit.SECONDS)
                .build()
            client.newCall(request).execute().use { it.isSuccessful }
        }.getOrDefault(false)
    }

    /**
     * Pair with a peer: presents the code the peer is showing.
     * Returns the pair response ({ token, deviceName, deviceId }) on
     * success, null when the peer refuses or does not answer.
     */
    suspend fun pair(host: String, port: Int, code: String, deviceName: String, deviceId: String): JSONObject? =
        withContext(Dispatchers.IO) {
            runCatching {
                val body = JSONObject().apply {
                    put(EchoConnectProtocol.F_CODE, code)
                    put(EchoConnectProtocol.F_DEVICE_NAME, deviceName)
                    put(EchoConnectProtocol.F_DEVICE_ID, deviceId)
                }.toString().toRequestBody(jsonMediaType)
                val request = Request.Builder()
                    .url("${baseUrl(host, port)}/api/pair")
                    .post(body)
                    .build()
                okHttp.newBuilder()
                    .connectTimeout(5, TimeUnit.SECONDS)
                    .readTimeout(10, TimeUnit.SECONDS)
                    .build()
                    .newCall(request).execute().use { response ->
                        if (!response.isSuccessful) return@withContext null
                        val json = response.body?.string()?.let { JSONObject(it) } ?: return@withContext null
                        val token = json.optString(EchoConnectProtocol.F_TOKEN, "")
                        if (token.isEmpty()) null else json
                    }
            }.getOrNull()
        }

    /** Pull the peer's full library (liked + playlists). */
    suspend fun pullLibrary(host: String, port: Int, token: String): EchoConnectProtocol.LibrarySnapshot? =
        withContext(Dispatchers.IO) {
            runCatching {
                val request = authed("${baseUrl(host, port)}/api/library", token).build()
                okHttp.newBuilder()
                    .connectTimeout(5, TimeUnit.SECONDS)
                    .readTimeout(60, TimeUnit.SECONDS)
                    .build()
                    .newCall(request).execute().use { response ->
                        if (!response.isSuccessful) return@withContext null
                        val text = response.body?.string() ?: return@withContext null
                        EchoConnectProtocol.decodeLibrary(JSONObject(text))
                    }
            }.getOrNull()
        }

    /** Push our library to the peer; returns its merge counts, or null when the peer refused. */
    suspend fun pushLibrary(
        host: String,
        port: Int,
        token: String,
        snapshot: EchoConnectProtocol.LibrarySnapshot,
    ): JSONObject? = withContext(Dispatchers.IO) {
        runCatching {
            val body = EchoConnectProtocol.encodeLibrary(snapshot).toString().toRequestBody(jsonMediaType)
            val request = authed("${baseUrl(host, port)}/api/library/import", token)
                .post(body)
                .build()
            okHttp.newBuilder()
                .connectTimeout(5, TimeUnit.SECONDS)
                .readTimeout(60, TimeUnit.SECONDS)
                .build()
                .newCall(request).execute().use { response ->
                    if (!response.isSuccessful) return@withContext null
                    response.body?.string()?.let { JSONObject(it) }
                }
        }.getOrNull()
    }

    /** Ask the peer what it is playing right now (public endpoint — no token needed). */
    suspend fun fetchStatus(host: String, port: Int): JSONObject? = withContext(Dispatchers.IO) {
        runCatching {
            val request = Request.Builder().url("${baseUrl(host, port)}/api/status").build()
            okHttp.newBuilder()
                .connectTimeout(5, TimeUnit.SECONDS)
                .readTimeout(5, TimeUnit.SECONDS)
                .build()
                .newCall(request).execute().use { response ->
                    if (!response.isSuccessful) return@withContext null
                    response.body?.string()?.let { JSONObject(it) }
                }
        }.getOrNull()
    }
}
