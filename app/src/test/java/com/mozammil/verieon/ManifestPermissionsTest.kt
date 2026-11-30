package com.mozammil.verieon

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Hotfix 2.5 — regression test for THE play killer (user's Copy
 * report, 30 Nov): every "play requested" was immediately followed
 * by `SecurityException: Neither user nor current process has
 * android.permission.WAKE_LOCK`, because ExoPlayer's
 * WakeLockManager acquires a wake lock when playback starts and
 * the app never declared the permission. The process died on
 * every play, 8 times in one afternoon.
 *
 * Pure JVM: parses the manifest source for its `uses-permission`
 * entries, so this fails the moment the declaration is dropped —
 * no device, no Robolectric, no merged-manifest indirection.
 */
class ManifestPermissionsTest {

    private fun declaredPermissions(): Set<String> {
        val candidates = listOf(
            File("src/main/AndroidManifest.xml"),
            File("app/src/main/AndroidManifest.xml"),
        )
        val manifest = candidates.firstOrNull { it.isFile }
            ?: error(
                "AndroidManifest.xml not found from ${File(".").absolutePath}; " +
                    "tried ${candidates.joinToString()}",
            )
        val doc = DocumentBuilderFactory.newInstance()
            .newDocumentBuilder()
            .parse(manifest)
        val nodes = doc.getElementsByTagName("uses-permission")
        return (0 until nodes.length).map { i ->
            nodes.item(i).attributes
                .getNamedItem("android:name")?.nodeValue.orEmpty()
        }.toSet()
    }

    @Test
    fun `WAKE_LOCK is declared so playback can start`() {
        val permissions = declaredPermissions()
        assertTrue(
            "android.permission.WAKE_LOCK must be declared in " +
                "AndroidManifest.xml — without it ExoPlayer throws " +
                "SecurityException on every play and the process dies",
            permissions.contains("android.permission.WAKE_LOCK"),
        )
    }

    @Test
    fun `foreground-service permissions for the playback service are declared`() {
        val permissions = declaredPermissions()
        assertTrue(
            permissions.contains("android.permission.FOREGROUND_SERVICE"),
        )
        assertTrue(
            permissions.contains(
                "android.permission.FOREGROUND_SERVICE_MEDIA_PLAYBACK",
            ),
        )
    }

    // Discovery (fix/features-discovery): Echo Find needs the mic,
    // local media needs the media permission (READ_MEDIA_AUDIO on
    // 13+, READ_EXTERNAL_STORAGE below it).
    @Test
    fun `discovery permissions are declared`() {
        val permissions = declaredPermissions()
        assertTrue(
            "android.permission.RECORD_AUDIO must be declared for Echo Find",
            permissions.contains("android.permission.RECORD_AUDIO"),
        )
        assertTrue(
            "android.permission.READ_MEDIA_AUDIO must be declared for local media",
            permissions.contains("android.permission.READ_MEDIA_AUDIO"),
        )
        assertTrue(
            "android.permission.READ_EXTERNAL_STORAGE must be declared for local media on API 32 and below",
            permissions.contains("android.permission.READ_EXTERNAL_STORAGE"),
        )
    }

    @Test
    fun `WRITE_SETTINGS is declared so the ringtone trimmer can set the default sound`() {
        val permissions = declaredPermissions()
        assertTrue(
            "android.permission.WRITE_SETTINGS must be declared in " +
                "AndroidManifest.xml — without it RingtoneManager " +
                "throws SecurityException and the trimmer can never " +
                "set a ringtone",
            permissions.contains("android.permission.WRITE_SETTINGS"),
        )
    }
}
