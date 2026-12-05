package com.mozammil.verieon.data.lrclib

import com.mozammil.verieon.test.StubHttpInterceptor
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Slice 2.4: LRCLib client (§7.4) — synced first, plain fallback,
 * no-result is null (never a fake), malformed responses never crash.
 * The network half runs against an in-memory OkHttp interceptor
 * stub, not the real service; the parse half runs on the fixture
 * files.
 */
class LrcLibClientTest {

    private lateinit var stub: StubHttpInterceptor
    private lateinit var client: LrcLibClient

    private fun fixture(name: String): String =
        javaClass.classLoader
            ?.getResourceAsStream("fixtures/$name")
            ?.bufferedReader()?.readText()
            ?: error("missing fixture $name")

    @Before
    fun setUp() {
        stub = StubHttpInterceptor()
        val okHttp = OkHttpClient.Builder()
            .addInterceptor(stub)
            .build()
        // The base URL never leaves the process — the interceptor
        // answers before any socket is opened.
        client = LrcLibClient(okHttp, "http://localhost")
    }

    private fun respond(path: String, status: Int, body: String) {
        stub.respond(path, status, body)
    }

    @Test
    fun parseGetPrefersSyncedLyrics() {
        val data = LrcLibClient.parseGetResponse(fixture("lrclib-get-synced.json"))
        assertTrue(data?.hasSynced == true)
        assertEquals(3, data?.syncedLines?.size)
        assertEquals("First line", data?.syncedLines?.get(0)?.text)
        assertEquals("lrclib", data?.provider)
    }

    @Test
    fun parseGetFallsBackToPlainLyrics() {
        val data = LrcLibClient.parseGetResponse(fixture("lrclib-get-plain.json"))
        assertFalse(data?.hasSynced == true)
        assertEquals("Only plain lyrics here\nNo sync at all", data?.plainText)
    }

    @Test
    fun parseGetRejectsMalformedJson() {
        assertNull(LrcLibClient.parseGetResponse("this is not json"))
        assertNull(LrcLibClient.parseGetResponse("{}"))
        assertNull(LrcLibClient.parseGetResponse("{\"syncedLyrics\":null,\"plainLyrics\":null}"))
    }

    @Test
    fun parseSearchTakesFirstResultWithLyrics() {
        val data = LrcLibClient.parseSearchResponse(fixture("lrclib-search-plain.json"))
        assertEquals("Found by search\nPlain only", data?.plainText)
    }

    @Test
    fun parseSearchEmptyYieldsNull() {
        assertNull(LrcLibClient.parseSearchResponse(fixture("lrclib-search-empty.json")))
        assertNull(LrcLibClient.parseSearchResponse("not json"))
    }

    @Test
    fun fetchLyricsReturnsSyncedFromGet() = runBlockingTest {
        respond("/api/get", 200, fixture("lrclib-get-synced.json"))
        val result = client.fetchLyrics("Test Artist", "Test Song")
        assertTrue(result.isSuccess)
        assertEquals(3, result.getOrNull()?.syncedLines?.size)
    }

    @Test
    fun fetchLyricsFallsBackToSearchOn404() = runBlockingTest {
        respond("/api/get", 404, "not found")
        respond("/api/search", 200, fixture("lrclib-search-plain.json"))
        val result = client.fetchLyrics("Test Artist", "Search Song")
        assertTrue(result.isSuccess)
        assertEquals("Found by search\nPlain only", result.getOrNull()?.plainText)
    }

    @Test
    fun fetchLyricsReturnsNullWhenNothingFound() = runBlockingTest {
        respond("/api/get", 404, "not found")
        respond("/api/search", 200, fixture("lrclib-search-empty.json"))
        val result = client.fetchLyrics("Nobody", "No Such Song")
        assertTrue(result.isSuccess)
        assertNull(result.getOrNull())
    }

    @Test
    fun fetchLyricsSkipsMalformedGetResponse() = runBlockingTest {
        respond("/api/get", 200, "{broken json")
        respond("/api/search", 200, fixture("lrclib-search-plain.json"))
        val result = client.fetchLyrics("Test Artist", "Search Song")
        assertTrue(result.isSuccess)
        assertEquals("Found by search\nPlain only", result.getOrNull()?.plainText)
    }

    @Test
    fun fetchLyricsSurvivesServerErrors() = runBlockingTest {
        respond("/api/get", 500, "boom")
        respond("/api/search", 500, "boom")
        val result = client.fetchLyrics("Test Artist", "Test Song")
        assertTrue(result.isSuccess)
        assertNull(result.getOrNull())
    }

    @Test
    fun fetchLyricsSendsClientUserAgent() = runBlockingTest {
        var seenUserAgent: String? = null
        stub.respond("/api/get") { request ->
            seenUserAgent = request.header("User-Agent")
            200 to fixture("lrclib-get-synced.json")
        }
        val result = client.fetchLyrics("Test Artist", "Test Song")
        assertTrue(result.isSuccess)
        assertEquals(LrcLibClient.USER_AGENT, seenUserAgent)
    }

    @Test
    fun fetchLyricsSendsDurationToGet() = runBlockingTest {
        var seenDuration: String? = "unset"
        stub.respond("/api/get") { request ->
            seenDuration = request.url.queryParameter("duration")
            200 to fixture("lrclib-get-synced.json")
        }
        val withDuration = client.fetchLyrics("Test Artist", "Test Song", 221L)
        assertTrue(withDuration.isSuccess)
        assertEquals("221", seenDuration)
        // No duration: no param — the old call shape is unchanged.
        val withoutDuration = client.fetchLyrics("Test Artist", "Test Song")
        assertTrue(withoutDuration.isSuccess)
        assertNull(seenDuration)
    }

    private fun runBlockingTest(block: suspend () -> Unit) {
        kotlinx.coroutines.runBlocking { block() }
    }
}
