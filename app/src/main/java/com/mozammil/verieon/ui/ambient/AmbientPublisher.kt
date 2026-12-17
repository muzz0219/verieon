package com.mozammil.verieon.ui.ambient

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.navigation.compose.hiltViewModel
import com.mozammil.verieon.data.innertube.ArtworkUrls
import com.mozammil.verieon.ui.player.PlayerViewModel
import com.mozammil.verieon.ui.player.reduceMotionRequested
import com.mozammil.verieon.ui.player.reduceTransparencyRequested
import com.mozammil.verieon.ui.player.rememberArtworkColor
import com.mozammil.verieon.ui.skin.LocalSkin

/**
 * The always-on ambient publisher (redesign Stage 2b, item 11 —
 * root-cause fix).
 *
 * Before this, the ONLY publisher was NowPlayingScreen, and that
 * screen is composed only while the player sheet is open
 * (MainActivity hosts it inside `if (playerSheetExpanded)`). So a
 * song played from Home or the mini-player — never opening the full
 * player — left [AmbientPaletteStore] on FALLBACK and Home stayed
 * flat dark, exactly as the user's screenshot showed.
 *
 * This composable is mounted once, unconditionally, at the app root
 * (OctaveAppContent), so it publishes the current track's artwork
 * palette on every track change whether or not the player sheet was
 * ever opened. It is the same extraction NowPlayingScreen uses
 * ([rememberArtworkColor] over the hi-res artwork URL) — no second
 * extractor, no playback logic touched. When nothing is playing it
 * publishes null artwork, which resolves to FALLBACK, and Home falls
 * back to the hero card's palette as before. Publishing is
 * de-duplicated inside the store ([paletteDiffers]), so the
 * duplicate publish from NowPlayingScreen while the sheet is open
 * is a no-op.
 *
 * The result must be VISIBLE: Home's aurora crossfades over 600 ms
 * to the song's colours (AuroraBackground), and the non-Aurora glow
 * does the same — a real colour wash, not a subtle tint.
 */
@Composable
fun AmbientPalettePublisher(
    playerViewModel: PlayerViewModel = hiltViewModel(),
) {
    val currentTrack by playerViewModel.currentTrack.collectAsState()
    val skin = LocalSkin.current
    val context = LocalContext.current
    val reduceMotion = reduceMotionRequested(context)
    val reduceTransparency = reduceTransparencyRequested(context)
    val hiresArtworkUrl = remember(currentTrack?.videoId, currentTrack?.thumbnailUrl) {
        ArtworkUrls.heroArtworkUrl(currentTrack?.thumbnailUrl, currentTrack?.videoId)
    }
    // Fallback while the art loads is the skin accent, not a
    // fixed theme colour — Home never flashes theme-purple.
    // YTM accent is white (= grey wash), so its fallback is red.
    val rawArtColor = rememberArtworkColor(
        url = hiresArtworkUrl,
        default = if (skin.key == "youtube_music") {
            Color(0xFFC62828)
        } else {
            Color(skin.accentArgb)
        },
    )
    val ambientStore = LocalAmbientStore.current
    LaunchedEffect(rawArtColor, skin, currentTrack) {
        ambientStore?.publish(
            artworkArgb = if (currentTrack == null) {
                null
            } else {
                rawArtColor.toArgb().toLong() and 0xFFFFFFFFL
            },
            reduceMotion = reduceMotion,
            reduceTransparency = reduceTransparency,
            skinAccentArgb = skin.accentArgb,
        )
    }
}
