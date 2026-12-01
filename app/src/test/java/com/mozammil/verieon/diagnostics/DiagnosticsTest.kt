package com.mozammil.verieon.diagnostics

import com.mozammil.verieon.data.innertube.ClientConfigProvider
import com.mozammil.verieon.data.innertube.ClientConfigSource
import com.mozammil.verieon.data.innertube.ClientIdentity
import com.mozammil.verieon.data.innertube.ResolutionRecord
import com.mozammil.verieon.data.innertube.StreamFormat
import com.mozammil.verieon.data.innertube.UpdateInfo
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Diagnostics-layer tests (Slice F, R-STATUS + R-BUILD).
 * All pure/JVM-testable: the service summary, the update comparison,
 * crash-log formatting, the signing fingerprint and cache sizes.
 * Android-only paths (DownloadManager, FileProvider, A2DP proxy)
 * are exercised on the phone, not here.
 */
class DiagnosticsTest {

    // -- Service status (R-STATUS) --------------------------------------

    @Test
    fun summarizeAllUp() {
        assertEquals(
            "All services up",
            ServiceStatusChecker.summarize(
                listOf(
                    ServiceCheck("InnerTube (YouTube Music)", ServiceState.UP, "ok"),
                    ServiceCheck("LRCLib (lyrics)", ServiceState.UP, "ok"),
                ),
            ),
        )
    }

    @Test
    fun summarizeOneDown() {
        assertEquals(
            "LRCLib (lyrics) is down",
            ServiceStatusChecker.summarize(
                listOf(
                    ServiceCheck("InnerTube (YouTube Music)", ServiceState.UP, "ok"),
                    ServiceCheck("LRCLib (lyrics)", ServiceState.DOWN, "unreachable"),
                ),
            ),
        )
    }

    @Test
    fun summarizeSeveralDown() {
        assertEquals(
            "InnerTube (YouTube Music), LRCLib (lyrics) are down",
            ServiceStatusChecker.summarize(
                listOf(
                    ServiceCheck("InnerTube (YouTube Music)", ServiceState.DOWN, "x"),
                    ServiceCheck("LRCLib (lyrics)", ServiceState.DOWN, "x"),
                ),
            ),
        )
    }

    @Test
    fun summarizeIgnoresUnknown() {
        assertEquals(
            "All services up",
            ServiceStatusChecker.summarize(
                listOf(ServiceCheck("Remote client config", ServiceState.UNKNOWN, "bundled")),
            ),
        )
    }

    private val fakeProvider = object : ClientConfigProvider {
        override fun currentClients(): List<ClientIdentity> = listOf(
            ClientIdentity("VISIONOS", "1.02", "101", "ua", "music.youtube.com"),
            ClientIdentity("ANDROID_VR", "1.65.10", "28", "ua", "music.youtube.com"),
        )

        override fun currentSource(): ClientConfigSource = ClientConfigSource.BUNDLED
        override fun currentUpdate(): UpdateInfo? = null
    }

    @Test
    fun checkAllReportsDownServicesAndPerClientResolveState() = runBlocking {
        val history = listOf(
            ResolutionRecord(
                videoId = "abc123def45",
                recordedAtMs = 1_763_000_000_000L,
                attempts = emptyList(),
                winnerClient = "VISIONOS",
                winnerFormat = StreamFormat(251, "audio/webm; codecs=\"opus\"", 160_000L, "https://example.com/251"),
                winnerPass = "pass-1",
            ),
        )
        val status = ServiceStatusChecker.checkAll(
            probe = { url -> if (url.contains("music.youtube.com")) 200 else null },
            remoteConfig = fakeProvider,
            resolutionHistory = { history },
        )
        assertEquals("LRCLib (lyrics) is down", status.summary)
        val byName = status.checks.associateBy { it.name }
        assertEquals(ServiceState.UP, byName["InnerTube (YouTube Music)"]?.state)
        assertEquals(ServiceState.DOWN, byName["LRCLib (lyrics)"]?.state)
        assertEquals(ServiceState.UNKNOWN, byName["Remote client config"]?.state)
        assertEquals(ServiceState.UP, byName["Resolve via VISIONOS"]?.state)
        assertEquals(ServiceState.UNKNOWN, byName["Resolve via ANDROID_VR"]?.state)
        assertTrue(byName["Resolve via VISIONOS"]?.detail?.contains("251") == true)
    }

    // -- Updater comparison (R-BUILD / in-app updater) -------------------

    @Test
    fun updateAvailableOnlyWhenVersionCodeIsHigher() {
        val latest = UpdateInfo(2, "1.1", "https://example.com/octave-1.1.apk", "")
        assertTrue(AppUpdater.isUpdateAvailable(1, latest))
        assertFalse(AppUpdater.isUpdateAvailable(2, latest))
        assertFalse(AppUpdater.isUpdateAvailable(3, latest))
    }

    @Test
    fun parseChangelogSplitsLinesAndDropsBlanks() {
        assertEquals(
            listOf("YouTube sign-in fixed", "Standard font everywhere"),
            AppUpdater.parseChangelog(
                "YouTube sign-in fixed\n\n  Standard font everywhere  \n",
            ),
        )
        assertEquals(emptyList<String>(), AppUpdater.parseChangelog(""))
        assertEquals(emptyList<String>(), AppUpdater.parseChangelog("\n  \n"))
    }

    // -- Crash log --------------------------------------------------------

    @Test
    fun crashReportContainsVersionThreadAndStackTrace() {
        val report = CrashLog.formatCrashReport(
            threadName = "main",
            throwable = IllegalStateException("boom"),
            appVersion = "1.0 (1)",
            timestampMs = 1_763_000_000_000L,
        )
        assertTrue(report.contains("Verieon crash"))
        assertTrue(report.contains("App version: 1.0 (1)"))
        assertTrue(report.contains("Thread: main"))
        assertTrue(report.contains("IllegalStateException: boom"))
    }

    @Test
    fun crashLogWriteAndCapRoundTrip() {
        val dir = createTempDir("octave-crash-test")
        val file = File(dir, "crash-log.txt")
        CrashLog.writeCrashReport(file, "first crash\n")
        CrashLog.writeCrashReport(file, "second crash\n")
        val text = file.readText()
        assertTrue(text.contains("first crash"))
        assertTrue(text.contains("second crash"))
        dir.deleteRecursively()
    }

    // -- Signing fingerprint ----------------------------------------------

    @Test
    fun sha256HexMatchesKnownVector() {
        assertEquals(
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            SigningInfo.sha256Hex("abc".toByteArray()),
        )
        assertEquals(64, SigningInfo.sha256Hex(ByteArray(0)).length)
    }

    // -- Cache stats ------------------------------------------------------

    @Test
    fun formatBytesUsesHumanUnits() {
        assertEquals("89 B", CacheStats.formatBytes(89))
        assertEquals("2 KB", CacheStats.formatBytes(2_000))
        assertEquals("12.3 MB", CacheStats.formatBytes(12_345_678))
    }

    @Test
    fun dirSizeBytesSumsRecursivelyAndToleratesMissingDirs() {
        val dir = createTempDir("octave-cache-test")
        File(dir, "a.bin").writeBytes(ByteArray(100))
        val sub = File(dir, "sub").apply { mkdirs() }
        File(sub, "b.bin").writeBytes(ByteArray(50))
        assertEquals(150, CacheStats.dirSizeBytes(dir))
        assertEquals(0, CacheStats.dirSizeBytes(File(dir, "nope")))
        assertEquals(0, CacheStats.dirSizeBytes(null))
        dir.deleteRecursively()
    }
}
