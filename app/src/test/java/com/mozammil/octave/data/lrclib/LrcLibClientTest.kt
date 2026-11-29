package com.mozammil.octave.data.lrclib

import com.sun.net.httpserver.HttpServer
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.net.InetSocketAddress

/**
 * Slice 2.4: LRCLib client (§7.4) — synced first, plain fallback,
 * no-result is null (never a fake), malformed responses never crash.
 * The network half runs against a local HTTP server, not the real
 * service; the parse half runs on the fixture files.
 */
class LrcLibClientTest {

    private lateinit var server: HttpServer
    private lateinit var client: LrcLibClient

    private fun fixture(name: String): String =
        javaClass.classLoader
            ?.getResourceAsStream("fixtures/$name")
            ?.bufferedReader()?.readText()
            ?: error("missing fixture $name")

    @Before
    fun setUp() {
        server = HttpServer.create(InetSocketAddress(0), 0)
        server.start()
        val baseUrl = "http://127.0.0.1:${server.address.port}"
        client = LrcLibClient(OkHttpClient(), baseUrl)
    }

    @After
    fun tearDown() {
        server.stop(0)
    }

    private fun respond(path: String, status: Int, body: String) {
        server.createContext(path) { exchange ->
            val bytes = body.toByteArray(Charsets.UTF_8)
            exchange.responseHeaders.set("Content-Type", "application/json")
            exchange.sendResponseHeaders(status, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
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

    private fun runBlockingTest(block: suspend () -> Unit) {
        kotlinx.coroutines.runBlocking { block() }
    }
}
