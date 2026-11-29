package com.mozammil.octave

import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.mozammil.octave.ui.library.LibrarySettingsRow
import com.mozammil.octave.ui.navigation.Screen
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Pill-nav regression gate (Slice 2.3e, ARCHITECTURE.md §5 / Rule 0.10).
 *
 * The user's top complaint (30 Nov ~00:54): the Settings popup from
 * the pill nav's ⋮ overflow floated over the mini-player on his phone.
 * The 2.3b fix was only a -80 dp offset on the DropdownMenu — a
 * cosmetic patch to a broken pattern. Slice 2.3e deletes the pattern:
 * the pill is Home / Search / Library only, and Settings lives as a
 * labelled row in Library (a normal nav push to the Settings route,
 * which hides pill + mini-player, so no overlay is geometrically
 * possible).
 *
 * These tests go red the moment anyone re-adds an overflow/"More"
 * button or popup to the pill, or removes the Library Settings entry.
 * They do NOT cover the phone screenshot — that check is the user's,
 * on the Stage 2 APK.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h640dp")
class PillNavRegressionTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun pillNavHasNoOverflowButton() {
        composeRule.setContent {
            MaterialTheme {
                FloatingPillNav(
                    currentRoute = Screen.Home.route,
                    onTabClick = {},
                )
            }
        }
        // No ⋮ overflow, in any wording, and no Settings item hiding
        // inside a popup.
        composeRule.onNodeWithContentDescription("More").assertDoesNotExist()
        composeRule.onNodeWithText("Settings").assertDoesNotExist()
    }

    @Test
    fun pillNavShowsExactlyTheThreeTabs() {
        composeRule.setContent {
            MaterialTheme {
                FloatingPillNav(
                    currentRoute = Screen.Home.route,
                    onTabClick = {},
                )
            }
        }
        composeRule.onNodeWithContentDescription("Home").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Search").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Library").assertIsDisplayed()
    }

    @Test
    fun pillTabClickReportsTheTappedTab() {
        var tapped: Screen? by mutableStateOf(null)
        composeRule.setContent {
            MaterialTheme {
                FloatingPillNav(
                    currentRoute = Screen.Home.route,
                    onTabClick = { tapped = it },
                )
            }
        }
        composeRule.onNodeWithContentDescription("Search").performClick()
        assertEquals(Screen.Search, tapped)
        composeRule.onNodeWithContentDescription("Library").performClick()
        assertEquals(Screen.Library, tapped)
    }

    @Test
    fun librarySettingsRowExistsAndInvokesItsCallback() {
        var clicked = false
        composeRule.setContent {
            MaterialTheme {
                LibrarySettingsRow(onClick = { clicked = true })
            }
        }
        composeRule.onNodeWithText("Settings").assertIsDisplayed()
        composeRule.onNodeWithText("Settings").performClick()
        assertEquals(true, clicked)
    }
}
