package com.mozammil.verieon.model

import com.mozammil.verieon.domain.library.AutoPlaylist
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Appearance secondary settings (Echo §9.5.5–§9.5.7, §9.5.9):
 * pure-model tests — visibility filtering, haptic amplitudes,
 * enum key round-trips, lyric line heights. No Android runtime.
 */
class AppearanceSettingsTest {

    private fun playlist(id: String) = AutoPlaylist(
        id = id,
        title = id,
        reason = "test",
        tracks = emptyList(),
    )

    @Test
    fun `visibility defaults show everything`() {
        val visibility = AutoPlaylistVisibility()
        assertTrue(visibility.showLiked)
        assertTrue(visibility.showDownloaded)
        assertTrue(visibility.showExported)
        assertTrue(visibility.showTop)
        assertTrue(visibility.showBottom)
        assertTrue(visibility.showCached)
        assertTrue(visibility.showUploaded)
    }

    @Test
    fun `filter drops hidden auto-playlists and keeps visible ones`() {
        val built = listOf(
            playlist("top"),
            playlist("bottom"),
            playlist("cached"),
        )
        val visibility = AutoPlaylistVisibility(showBottom = false)
        val kept = filterAutoPlaylists(built, visibility)
        assertEquals(listOf("top", "cached"), kept.map { it.id })
    }

    @Test
    fun `filter with everything hidden returns empty`() {
        val built = listOf(playlist("top"), playlist("cached"))
        val visibility = AutoPlaylistVisibility(
            showTop = false,
            showCached = false,
        )
        assertTrue(filterAutoPlaylists(built, visibility).isEmpty())
    }

    @Test
    fun `unknown shelf id stays visible`() {
        val visibility = AutoPlaylistVisibility(showTop = false)
        assertTrue(visibility.isVisible("something-new"))
        assertFalse(visibility.isVisible("top"))
    }

    @Test
    fun `haptic amplitudes match the Echo intensity factors`() {
        assertEquals(102, hapticAmplitude(HapticIntensity.LIGHT))
        assertEquals(191, hapticAmplitude(HapticIntensity.MEDIUM))
        assertEquals(255, hapticAmplitude(HapticIntensity.STRONG))
    }

    @Test
    fun `haptic intensity defaults to medium`() {
        assertEquals(HapticIntensity.MEDIUM, HapticIntensity.fromKey(null))
        assertEquals(HapticIntensity.MEDIUM, HapticIntensity.fromKey("bogus"))
        assertEquals(HapticIntensity.LIGHT, HapticIntensity.fromKey("light"))
        assertEquals(HapticIntensity.STRONG, HapticIntensity.fromKey("strong"))
    }

    @Test
    fun `lyrics animation defaults to none and round-trips keys`() {
        assertEquals(LyricsAnimationStyle.NONE, LyricsAnimationStyle.fromKey(null))
        assertEquals(LyricsAnimationStyle.NONE, LyricsAnimationStyle.fromKey("bogus"))
        for (style in LyricsAnimationStyle.entries) {
            assertEquals(style, LyricsAnimationStyle.fromKey(style.key))
        }
    }

    @Test
    fun `lyrics position defaults to left and round-trips keys`() {
        assertEquals(LyricsPosition.LEFT, LyricsPosition.fromKey(null))
        for (position in LyricsPosition.entries) {
            assertEquals(position, LyricsPosition.fromKey(position.key))
        }
    }

    @Test
    fun `lyrics line height is size times spacing, clamped to 1-4x`() {
        assertEquals(31.2f, lyricsLineHeightSp(24, 1.3f), 0.001f)
        assertEquals(24f, lyricsLineHeightSp(24, 0.5f), 0.001f)
        assertEquals(96f, lyricsLineHeightSp(24, 9.0f), 0.001f)
    }

    @Test
    fun `ambient defaults match the Echo inventory`() {
        val ambient = AmbientSettings()
        assertEquals(1.0f, ambient.artSize, 0.001f)
        assertTrue(ambient.showSongName)
        assertTrue(ambient.showArtistName)
        assertTrue(ambient.showLyrics)
        assertTrue(ambient.showArt)
        assertFalse(ambient.fullScreenArt)
        assertEquals(16, ambient.artLyricsSpacingDp)
        assertEquals(24, ambient.lyricsFontSizeSp)
        assertEquals(1.3f, ambient.lyricsLineSpacing, 0.001f)
        assertEquals(LyricsAnimationStyle.FADE, ambient.lyricsAnimation)
    }

    @Test
    fun `lyrics display defaults match the Echo inventory`() {
        val display = LyricsDisplaySettings()
        assertTrue(display.showLyrics)
        assertTrue(display.showOnPlayer)
        assertEquals(LyricsAnimationStyle.NONE, display.animation)
        assertEquals(LyricsPosition.LEFT, display.position)
        assertEquals(1.3f, display.lineSpacing, 0.001f)
        assertFalse(display.glow)
        assertTrue(display.blurApple)
        assertFalse(display.blurStandard)
        assertFalse(display.swipeToChange)
        assertFalse(display.thumbnailPlayPause)
        assertFalse(display.hideStatusBar)
    }
}
