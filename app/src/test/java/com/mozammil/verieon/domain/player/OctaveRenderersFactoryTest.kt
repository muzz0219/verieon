package com.mozammil.verieon.domain.player

import android.content.Context
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.audio.AudioSink
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * Hotfix 2.1 — [OctaveRenderersFactory.buildAudioSink] never throws.
 *
 * The sink is built in three steps (custom DSP sink → plain sink →
 * stock factory sink). These tests force the custom build to fail
 * and assert playback's safety net holds: a sink still comes back.
 * The `protected open` seams ([OctaveRenderersFactory.buildCustomSink]
 * / `buildPlainSink`) exist for exactly this.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@OptIn(UnstableApi::class)
class OctaveRenderersFactoryTest {

    private fun appContext(): Context = RuntimeEnvironment.getApplication()

    @Test
    fun `buildAudioSink returns a sink with healthy processors`() {
        val factory = OctaveRenderersFactory(
            appContext(),
            arrayOf(
                SilenceSkipAudioProcessor(),
                StereoWidenerAudioProcessor(),
                NightModeAudioProcessor(),
            ),
        )
        assertNotNull(factory.buildAudioSink(appContext(), true, true))
    }

    @Test
    fun `buildAudioSink falls back to a plain sink when the custom sink build throws`() {
        val factory = object : OctaveRenderersFactory(appContext(), emptyArray<AudioProcessor>()) {
            override fun buildCustomSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioOutputPlaybackParameters: Boolean,
            ): AudioSink = throw RuntimeException("simulated sink failure")
        }
        assertNotNull(factory.buildAudioSink(appContext(), true, true))
    }

    @Test
    fun `buildAudioSink never throws even when the custom and plain sink builds throw`() {
        val factory = object : OctaveRenderersFactory(appContext(), emptyArray<AudioProcessor>()) {
            override fun buildCustomSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioOutputPlaybackParameters: Boolean,
            ): AudioSink = throw RuntimeException("custom boom")

            override fun buildPlainSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioOutputPlaybackParameters: Boolean,
            ): AudioSink = throw RuntimeException("plain boom")
        }
        // The stock factory sink is the last resort; whatever it
        // returns, buildAudioSink itself must not throw.
        assertNotNull(factory.buildAudioSink(appContext(), true, true))
    }
}
