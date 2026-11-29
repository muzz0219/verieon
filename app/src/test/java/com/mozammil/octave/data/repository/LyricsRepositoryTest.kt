package com.mozammil.octave.data.repository

import androidx.test.core.app.ApplicationProvider
import com.mozammil.octave.data.local.LyricsDao
import com.mozammil.octave.data.local.LyricsEntity
import com.mozammil.octave.data.local.PreferencesStore
import com.mozammil.octave.data.lrclib.LrcLibClient
import com.mozammil.octave.domain.lyrics.Romanizer
import com.mozammil.octave.domain.lyrics.Translator
import com.mozammil.octave.model.Track
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.net.InetSocketAddress
import java.util.concurrent.atomic.AtomicInteger

/**
 * Slice 2.4: the lyrics repository (§7.4) — fetch once, cache in
 * Room, derive translation + romanization once. The DAO is a fake
 * (in-memory); the LRCLib client and translator are real, pointed
 * at a local HTTP server; DataStore/ICU run under Robolectric.
 */
@RunWith(RobolectricTestRunner::class)
class LyricsRepositoryTest {

    private class FakeLyricsDao : LyricsDao {
        val rows = mutableMapOf<String, LyricsEntity>()
        override suspend fun get(videoId: String): LyricsEntity? = rows[videoId]
        override fun getFlow(videoId: String): Flow<LyricsEntity?> = flowOf(rows[videoId])
        override suspend fun insert(entity: LyricsEntity) {
            rows[entity.videoId] = entity
        }

        override suspend fun setTranslatedHi(videoId: String, translated: String) {
            rows[videoId]?.let { rows[videoId] = it.copy(translatedHi = translated) }
        }

        override suspend fun setTranslatedEn(videoId: String, translated: String) {
            rows[videoId]?.let { rows[videoId] = it.copy(translatedEn = translated) }
        }

        override suspend fun setRomanized(videoId: String, romanized: String) {
            rows[videoId]?.let { rows[videoId] = it.copy(romanized = romanized) }
        }

        override suspend fun delete(videoId: String) {
            rows.remove(videoId)
        }
    }

    private lateinit var server: HttpServer
    private lateinit var repository: LyricsRepository
    private lateinit var dao: FakeLyricsDao
    private val getRequests = AtomicInteger(0)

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
        dao = FakeLyricsDao()
        val okHttp = OkHttpClient()
        repository = DefaultLyricsRepository(
            lrcLibClient = LrcLibClient(okHttp, baseUrl),
            lyricsDao = dao,
            translator = Translator(
                okHttpClient = okHttp,
                googleBaseUrl = "$baseUrl/google",
                libreTranslateBaseUrl = "$baseUrl/libre",
            ),
            romanizer = Romanizer(),
            preferencesStore = PreferencesStore(
                ApplicationProvider.getApplicationContext(),
            ),
        )
        server.createContext("/api/get") { exchange ->
            getRequests.incrementAndGet()
            val bytes = fixture("lrclib-get-synced.json").toByteArray(Charsets.UTF_8)
            exchange.responseHeaders.set("Content-Type", "application/json")
            exchange.sendResponseHeaders(200, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        // The fake Google endpoint echoes the query back line by
        // line, prefixed with "TR: " — so a 3-line lyric block
        // comes back as 3 translated lines.
        server.createContext("/google/translate_a/single") { exchange ->
            val rawQuery = exchange.requestURI.rawQuery.orEmpty()
            val encoded = rawQuery.split("&")
                .firstOrNull { it.startsWith("q=") }
                ?.removePrefix("q=").orEmpty()
            val query = java.net.URLDecoder.decode(encoded, Charsets.UTF_8)
            val lines = query.lines()
            val segments = lines.mapIndexed { index, line ->
                val raw = "TR: $line" + if (index < lines.lastIndex) "\n" else ""
                val escaped = raw
                    .replace("\\", "\\\\")
                    .replace("\"", "\\\"")
                    .replace("\n", "\\n")
                "[\"$escaped\",\"$line\",null,null,1]"
            }.joinToString(",")
            val body = "[[$segments],null,\"en\"]"
            val bytes = body.toByteArray(Charsets.UTF_8)
            exchange.responseHeaders.set("Content-Type", "application/json")
            exchange.sendResponseHeaders(200, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
    }

    @After
    fun tearDown() {
        server.stop(0)
    }

    private val track = Track("vid1", "Test Song", "Test Artist", null, null, null)

    @Test
    fun lyricsForFetchesOnceThenReadsCache() = runBlocking {
        val first = repository.lyricsFor(track)
        assertTrue(first is LyricsLoadResult.Loaded)
        assertEquals(1, getRequests.get())
        val second = repository.lyricsFor(track)
        assertTrue(second is LyricsLoadResult.Loaded)
        assertEquals("second load must not hit the network again", 1, getRequests.get())
        assertEquals(3, (second as LyricsLoadResult.Loaded).data.syncedLines?.size)
    }

    @Test
    fun lyricsForNotFoundWhenServiceHasNothing() = runBlocking {
        server.removeContext("/api/get")
        server.createContext("/api/get") { exchange ->
            exchange.sendResponseHeaders(404, -1)
            exchange.responseBody.close()
        }
        server.createContext("/api/search") { exchange ->
            val bytes = "[]".toByteArray(Charsets.UTF_8)
            exchange.sendResponseHeaders(200, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        val result = repository.lyricsFor(track)
        assertTrue(result is LyricsLoadResult.NotFound)
        assertNull(dao.get("vid1"))
    }

    @Test
    fun translationIsCachedAfterFirstUse() = runBlocking {
        val first = repository.ensureTranslation(track, "en")
        assertTrue(first.isSuccess)
        assertEquals(
            "TR: First line\nTR: Second line\nTR: Third line",
            first.getOrNull(),
        )
        val cached = dao.get("vid1")?.translatedEn
        assertEquals("TR: First line\nTR: Second line\nTR: Third line", cached)
        val second = repository.ensureTranslation(track, "en")
        assertEquals("TR: First line\nTR: Second line\nTR: Third line", second.getOrNull())
    }

    @Test
    fun romanizationIsCachedAfterFirstUse() = runBlocking {
        val hindi = Track("vid2", "Test Song", "Test Artist", null, null, null)
        // Seed a Devanagari synced lyric row directly.
        dao.insert(
            LyricsEntity(
                videoId = "vid2",
                syncedLrc = "[00:01.00] मेरा दिल\n[00:05.00] तुम्हारा प्यार",
                plainText = null,
                translatedHi = null,
                translatedEn = null,
                romanized = null,
                provider = "lrclib",
                fetchedAt = 0L,
            ),
        )
        val result = repository.ensureRomanized(hindi)
        assertTrue(result.isSuccess)
        assertEquals(
            "[00:01.00] mera dil\n[00:05.00] tumhara pyaar",
            result.getOrNull(),
        )
        assertEquals(
            "[00:01.00] mera dil\n[00:05.00] tumhara pyaar",
            dao.get("vid2")?.romanized,
        )
    }

    @Test
    fun romanizationReturnsNullForLatinLyrics() = runBlocking {
        val result = repository.ensureRomanized(track)
        assertTrue(result.isSuccess)
        assertNull(result.getOrNull())
    }
}
