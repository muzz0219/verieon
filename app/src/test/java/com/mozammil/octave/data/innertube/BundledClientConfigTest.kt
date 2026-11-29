package com.mozammil.octave.data.innertube

import android.app.Application
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * The bundled `assets/clients.json` (the fallback of last resort)
 * must parse to the verified chain. This reads the REAL asset, not
 * the test-resources copy — if the asset is ever damaged or edited
 * wrong, this test goes red before the app ships.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BundledClientConfigTest {

    @Test
    fun bundledAssetParsesToTheVerifiedChain() {
        val app = RuntimeEnvironment.getApplication<Application>()
        val text = app.assets.open("clients.json").bufferedReader().readText()
        val doc = ClientConfigParser.parseDocument(text).getOrThrow()
        assertEquals(
            listOf(
                "VISIONOS", "ANDROID_VR", "IOS_PRODUCER", "TVHTML5",
                "ANDROID", "TVHTML5_SIMPLY_EMBEDDED_PLAYER", "WEB_REMIX",
            ),
            doc.clients.map { it.name },
        )
        assertEquals(
            BuiltInClients.DEFAULT.map { it.version },
            doc.clients.map { it.version },
        )
        assertEquals(
            BuiltInClients.DEFAULT.map { it.numericId },
            doc.clients.map { it.numericId },
        )
    }
}
