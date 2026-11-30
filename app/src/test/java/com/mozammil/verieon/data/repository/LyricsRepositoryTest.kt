package com.mozammil.verieon.data.repository

import androidx.test.core.app.ApplicationProvider
import com.mozammil.verieon.data.local.LyricsDao
import com.mozammil.verieon.data.local.LyricsEntity
import com.mozammil.verieon.data.local.PreferencesStore
import com.mozammil.verieon.data.lrclib.LrcLibClient
import com.mozammil.verieon.domain.ai.AiLlmClient
import com.mozammil.verieon.data.lyrics.LrcLibLyricsProvider
import com.mozammil.verieon.data.lyrics.LyricsProviderChain
import com.mozammil.verieon.data.lyrics.LyricsProviders
import com.mozammil.verieon.domain.lyrics.FallbackRomanizer
import com.mozammil.verieon.domain.lyrics.Translator
import com.mozammil.verieon.model.Track
import com.mozammil.verieon.test.StubHttpInterceptor
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Slice 2.4: the lyrics repository (§7.4) — fetch once, cache in
 * Room, derive translation once. The DAO is a fake (in-memory);
 * the LRCLib client and translator are real, pointed at an
 * in-memory OkHttp interceptor stub; DataStore runs under
 * Robolectric.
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

    private lateinit var stub: StubHttpInterceptor
    private lateinit var repository: LyricsRepository
    private lateinit var dao: FakeLyricsDao

    private fun fixture(name: String): String =
        javaClass.classLoader
            ?.getResourceAsStream("fixtures/$name")
            ?.bufferedReader()?.readText()
            ?: error("missing fixture $name")

    @Before
    fun setUp() = runBlocking {
        stub = StubHttpInterceptor()
        dao = FakeLyricsDao()
        // The base URLs never leave the process — the interceptor
        // answers before any socket is opened.
        val okHttp = OkHttpClient.Builder()
            .addInterceptor(stub)
            .build()
        val prefs = PreferencesStore(
            ApplicationProvider.getApplicationContext(),
        )
        // DataStore is shared across every test class in this run
        // (same application, same file): reset the lyrics prefs so
        // a disable left by another test can never starve this
        // repository's chain of its only provider.
        prefs.setLyricsProviderOrder(LyricsProviders.DEFAULT_ORDER)
        LyricsProviders.ALL.forEach { prefs.setLyricsProviderEnabled(it.id, true) }
        prefs.setLyricsFetchFaster(false)
        repository = DefaultLyricsRepository(
            providerChain = LyricsProviderChain(
                providers = listOf(LrcLibLyricsProvider(LrcLibClient(okHttp, "http://localhost"))),
                preferencesStore = prefs,
            ),
            lyricsDao = dao,
            translator = Translator(
                okHttpClient = okHttp,
                googleBaseUrl = "http://localhost/google",
                libreTranslateBaseUrl = "http://localhost/libre",
            ),
            preferencesStore = prefs,
            // No AI route is stubbed in this test, so the backend call
            // fails and the free providers answer (the hi/en fallback).
            aiLlmClient = AiLlmClient(okHttp),
            romanizer = FallbackRomanizer(),
        )
        stub.respond("/api/get") { _ ->
            200 to fixture("lrclib-get-synced.json")
        }
        // The fake Google endpoint echoes the query back line by
        // line, prefixed with "TR: " — so a 3-line lyric block
        // comes back as 3 translated lines.
        stub.respond("/google/translate_a/single") { request ->
            val query = request.url.queryParameter("q").orEmpty()
            val lines = query.lines()
            val segments = lines.mapIndexed { index, line ->
                val raw = "TR: $line" + if (index < lines.lastIndex) "\n" else ""
                val escaped = raw
                    .replace("\\", "\\\\")
                    .replace("\"", "\\\"")
                    .replace("\n", "\\n")
                "[\"$escaped\",\"$line\",null,null,1]"
            }.joinToString(",")
            200 to "[[$segments],null,\"en\"]"
        }
    }

    private val track = Track("vid1", "Test Song", "Test Artist", null, null, null)

    @Test
    fun lyricsForFetchesOnceThenReadsCache() = runBlocking {
        val first = repository.lyricsFor(track)
        assertTrue(first is LyricsLoadResult.Loaded)
        assertEquals(1, stub.callsTo("/api/get"))
        val second = repository.lyricsFor(track)
        assertTrue(second is LyricsLoadResult.Loaded)
        assertEquals("second load must not hit the network again", 1, stub.callsTo("/api/get"))
        assertEquals(3, (second as LyricsLoadResult.Loaded).data.syncedLines?.size)
    }

    @Test
    fun lyricsForNotFoundWhenServiceHasNothing() = runBlocking {
        stub.respond("/api/get", 404, "not found")
        stub.respond("/api/search", 200, "[]")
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
        val first = repository.ensureRomanized(track)
        assertTrue(first.isSuccess)
        // The fixture lyrics are already Latin, so the full
        // romanization is the source lines unchanged — but it must
        // still be computed once and cached in the row.
        assertEquals("First line\nSecond line\nThird line", first.getOrNull())
        assertEquals(
            "First line\nSecond line\nThird line",
            dao.get("vid1")?.romanized,
        )
        val second = repository.ensureRomanized(track)
        assertEquals("First line\nSecond line\nThird line", second.getOrNull())
    }
}
