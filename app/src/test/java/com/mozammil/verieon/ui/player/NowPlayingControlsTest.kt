package com.mozammil.verieon.ui.player

import androidx.activity.ComponentActivity
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.mozammil.verieon.domain.player.RepeatMode
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Now Playing regression gate (Slice F, ARCHITECTURE.md §12.2 /
 * Rule 0.10 — the test that would have caught the v3 bug where the
 * transport controls were missing from the phone screen).
 *
 * The controls are composed in the same weight-based stack as the
 * real Now Playing screen (flexible artwork on top, controls pinned
 * below) inside a phone-sized window, and every control node must
 * be displayed — i.e. visible without scrolling. A short-screen
 * variant (360x480) proves the artwork shrinks instead of pushing
 * the controls off the bottom.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h640dp")
class NowPlayingControlsTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val artColor = Color(0xFF7C4DFF)
    private val onArtColor = Color.White

    /** The Now Playing control stack, as laid out on the real screen. */
    private fun setControlStack(isPlaying: Boolean = false) {
        composeRule.setContent {
            MaterialTheme {
                var playing by remember { mutableStateOf(isPlaying) }
                val heartScale = remember { Animatable(1f) }
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 24.dp),
                ) {
                    // Artwork flexes; the controls below never move.
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                    )
                    LikeButton(
                        isLiked = false,
                        artColor = artColor,
                        heartScale = heartScale,
                        burstTrigger = 0,
                        onToggleLike = {},
                    )
                    SeekBarSection(
                        positionMs = 45_000,
                        durationMs = 200_000,
                        sliderPosition = null,
                        onSliderChange = {},
                        onSeekFinished = {},
                        artColor = artColor,
                    )
                    TransportControls(
                        isPlaying = playing,
                        shuffleEnabled = false,
                        repeatMode = RepeatMode.OFF,
                        artColor = artColor,
                        onArtColor = onArtColor,
                        onTogglePlayPause = { playing = !playing },
                        onNext = {},
                        onPrevious = {},
                        onToggleShuffle = {},
                        onCycleRepeatMode = {},
                    )
                }
            }
        }
    }

    private fun assertAllControlsDisplayed() {
        composeRule.onNodeWithContentDescription("Play").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Previous").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Next").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Like").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Shuffle off").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Repeat off").assertIsDisplayed()
        // The seek slider is the only node carrying progress-bar range info
        // (hasRole(Role.Slider) does not exist in Compose 1.7.2: Role has no
        // Slider value and ui-test has no hasRole matcher).
        composeRule.onNode(
            SemanticsMatcher.keyIsDefined(SemanticsProperties.ProgressBarRangeInfo),
        ).assertIsDisplayed()
        composeRule.onNodeWithText("0:45").assertIsDisplayed()
        composeRule.onNodeWithText("3:20").assertIsDisplayed()
    }

    @Test
    fun transportControlsAreVisibleWithoutScrolling() {
        setControlStack()
        assertAllControlsDisplayed()
    }

    @Test
    @Config(qualifiers = "w360dp-h480dp")
    fun transportControlsAreVisibleOnShortScreens() {
        setControlStack()
        assertAllControlsDisplayed()
    }

    @Test
    fun playButtonTogglesToPause() {
        setControlStack(isPlaying = false)
        composeRule.onNodeWithContentDescription("Play").performClick()
        composeRule.onNodeWithContentDescription("Pause").assertIsDisplayed()
    }

    @Test
    fun pauseButtonShowsWhenPlaying() {
        setControlStack(isPlaying = true)
        composeRule.onNodeWithContentDescription("Pause").assertIsDisplayed()
    }

    @Test
    fun likedStateShowsUnlike() {
        composeRule.setContent {
            MaterialTheme {
                val heartScale = remember { Animatable(1f) }
                LikeButton(
                    isLiked = true,
                    artColor = artColor,
                    heartScale = heartScale,
                    burstTrigger = 0,
                    onToggleLike = {},
                )
            }
        }
        composeRule.onNodeWithContentDescription("Unlike").assertIsDisplayed()
    }
}
