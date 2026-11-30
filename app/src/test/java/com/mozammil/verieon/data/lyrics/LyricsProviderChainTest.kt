package com.mozammil.verieon.data.lyrics

import androidx.test.core.app.ApplicationProvider
import com.mozammil.verieon.data.local.PreferencesStore
import com.mozammil.verieon.model.LyricsData
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * The fetch chain (Echo §3.7 / §9.9 #236–237): priority order is
 * honoured, disabled providers are skipped, fetch-faster takes
 * the first answer, and the miss/failure distinction holds.
 * Fake providers use real provider ids so the stored order
 * survives [LyricsProviders.parseOrder].
 */
@RunWith(RobolectricTestRunner::class)
class LyricsProviderChainTest {

    private class FakeProvider(
        override val id: String,
        private val result: Result<LyricsData?>,
        private val delayMs: Long = 0,
    ) : LyricsProvider {
        override val displayName: String get() = id
        val calls = mutableListOf<String>()
        override suspend fun fetch(request: LyricsRequest): Result<LyricsData?> {
            calls.add(request.videoId)
            if (delayMs > 0) delay(delayMs)
            return result
        }
    }

    private fun data(provider: String) =
        LyricsData(syncedLines = null, plainText = "lyrics from $provider", provider = provider)

    private lateinit var prefs: PreferencesStore
    private val request = LyricsRequest("Artist", "Title", null, 200, "vid1")

    @Before
    fun setUp() = runBlocking {
        prefs = PreferencesStore(ApplicationProvider.getApplicationContext())
        // DataStore is shared across every test class in this run
        // (same application, same file), so reset the lyrics prefs
        // here — a disable or reorder left by another test must
        // never leak into this one.
        prefs.setLyricsProviderOrder(LyricsProviders.DEFAULT_ORDER)
        LyricsProviders.ALL.forEach { prefs.setLyricsProviderEnabled(it.id, true) }
        prefs.setLyricsFetchFaster(false)
    }

    private fun chain(vararg providers: LyricsProvider) =
        LyricsProviderChain(providers.toList(), prefs)

    @Test
    fun sequentialHonoursPriorityAndStopsAtFirstHit() = runBlocking {
        prefs.setLyricsProviderOrder(listOf("lrclib", "kugou", "betterlyrics"))
        prefs.setLyricsFetchFaster(false)
        val lrclib = FakeProvider("lrclib", Result.success(data("lrclib")))
        val kugou = FakeProvider("kugou", Result.success(data("kugou")))
        val better = FakeProvider("betterlyrics", Result.success(data("betterlyrics")))
        val result = chain(lrclib, kugou, better).fetch(request)
        assertEquals("lrclib", result.getOrNull()?.provider)
        assertEquals(1, lrclib.calls.size)
        assertTrue("lower-priority providers must not be asked", kugou.calls.isEmpty())
        assertTrue(better.calls.isEmpty())
    }

    @Test
    fun sequentialSkipsMissesAndDisabledProviders() = runBlocking {
        prefs.setLyricsProviderOrder(listOf("lrclib", "kugou", "betterlyrics"))
        prefs.setLyricsProviderEnabled("kugou", false)
        prefs.setLyricsFetchFaster(false)
        val lrclib = FakeProvider("lrclib", Result.success(null))
        val kugou = FakeProvider("kugou", Result.success(data("kugou")))
        val better = FakeProvider("betterlyrics", Result.success(data("betterlyrics")))
        val result = chain(lrclib, kugou, better).fetch(request)
        assertEquals("betterlyrics", result.getOrNull()?.provider)
        assertEquals(1, lrclib.calls.size)
        assertTrue("disabled provider must not be asked", kugou.calls.isEmpty())
        assertEquals(1, better.calls.size)
    }

    @Test
    fun sequentialAllMissIsNotFoundNotError() = runBlocking {
        prefs.setLyricsProviderOrder(listOf("lrclib", "kugou"))
        prefs.setLyricsFetchFaster(false)
        val result = chain(
            FakeProvider("lrclib", Result.success(null)),
            FakeProvider("kugou", Result.success(null)),
        ).fetch(request)
        assertTrue(result.isSuccess)
        assertNull(result.getOrNull())
    }

    @Test
    fun sequentialAllFailIsError() = runBlocking {
        prefs.setLyricsProviderOrder(listOf("lrclib", "kugou"))
        prefs.setLyricsFetchFaster(false)
        val result = chain(
            FakeProvider("lrclib", Result.failure(IllegalStateException("lrclib down"))),
            FakeProvider("kugou", Result.failure(IllegalStateException("kugou down"))),
        ).fetch(request)
        assertTrue(result.isFailure)
    }

    @Test
    fun fetchFasterTakesFirstAnswerIgnoringPriority() = runBlocking {
        prefs.setLyricsProviderOrder(listOf("lrclib", "kugou"))
        prefs.setLyricsFetchFaster(true)
        val slow = FakeProvider("lrclib", Result.success(data("lrclib")), delayMs = 500)
        val fast = FakeProvider("kugou", Result.success(data("kugou")), delayMs = 0)
        val result = chain(slow, fast).fetch(request)
        assertEquals("fast provider must win the race", "kugou", result.getOrNull()?.provider)
    }

    @Test
    fun noProvidersEnabledTouchesNoNetwork() = runBlocking {
        prefs.setLyricsProviderOrder(listOf("lrclib"))
        prefs.setLyricsProviderEnabled("lrclib", false)
        prefs.setLyricsFetchFaster(false)
        val lrclib = FakeProvider("lrclib", Result.success(data("lrclib")))
        val result = chain(lrclib).fetch(request)
        assertTrue(result.isSuccess)
        assertNull(result.getOrNull())
        assertTrue(lrclib.calls.isEmpty())
    }
}
