package com.mozammil.verieon.domain.player

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Fix/audio-focus-auto-resume (10 Dec 2026): a song paused by a
 * Snapchat snap (transient focus loss) must auto-resume when the
 * snap closes. The resume guard is a pure function of the player
 * state — [PlayerManager.shouldAutoResumeAfterFocusGain] — so unit
 * tests pin every guard without a real ExoPlayer.
 */
class AudioFocusResumeTest {

    private fun decision(
        hasQueue: Boolean = true,
        playlistFed: Boolean = true,
        playbackStateIdle: Boolean = false,
        hasCurrentMediaItem: Boolean = true,
        isPlaying: Boolean = false,
    ) = PlayerManager.shouldAutoResumeAfterFocusGain(
        hasQueue = hasQueue,
        playlistFed = playlistFed,
        playbackStateIdle = playbackStateIdle,
        hasCurrentMediaItem = hasCurrentMediaItem,
        isPlaying = isPlaying,
    )

    @Test
    fun `paused song with a live item resumes on focus gain`() {
        assertTrue(decision())
    }

    @Test
    fun `empty queue never resumes`() {
        assertFalse(decision(hasQueue = false))
    }

    @Test
    fun `unfed playlist never resumes`() {
        assertFalse(decision(playlistFed = false))
    }

    @Test
    fun `idle player never resumes`() {
        assertFalse(decision(playbackStateIdle = true))
    }

    @Test
    fun `missing current item never resumes — user stopped or cleared it`() {
        assertFalse(decision(hasCurrentMediaItem = false))
    }

    @Test
    fun `already playing never resumes again`() {
        assertFalse(decision(isPlaying = true))
    }
}
