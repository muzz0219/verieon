package com.mozammil.verieon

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
import com.mozammil.verieon.ui.navigation.Screen
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Pill-nav + Settings-placement regression gate (Slice 2.3e, reworked
 * per the REA interface study — `echo-interface-rea.md` §1 /
 * ARCHITECTURE.md §5 / Rule 0.10).
 *
 * The user's top complaint (30 Nov ~00:54): the Settings popup from
 * the pill nav's ⋮ overflow floated over the mini-player on his phone.
 * The first 2.3e fix (f572571) deleted the overflow and put Settings
 * in a Library row. The REA study then proved Echo does NOT put
 * Settings in a pill overflow at all — the real flow is top-bar gear
 * → bottom sheet → full Settings page, with the mini-player as a
 * separate floating pill above the nav. This slice reworks 2.3e to
 * that flow:
 *
 * - pill: Home / Search / Library + Profile action tab, no
 *   overflow, no popup;
 * - top bar (Home / Library): title + History + Stats + circular
 *   gear at the far right;
 * - gear → full-width bottom sheet (App group: Settings + About +
 *   Updates) → full Settings route (pill + mini-player hidden there,
 *   so no overlay is geometrically possible);
 * - mini-player as a SEPARATE floating frosted pill above the nav
 *   (Library rebuild, 30 Nov 2026 — the docked single-chrome
 *   element was rejected: Echo's pill floats above the nav with a
 *   clear gap). The nav itself is tabs only.
 *
 * These tests go red the moment anyone re-adds an overflow/"More"
 * button or popup to the pill, removes the top-bar gear or the sheet
 * rows, or docks the mini-player back into the pill. The sheet is
 * tested as
 * [SettingsSheetContent] (the rows, without the dialog window) —
 * the ModalBottomSheet wrapper itself is one line in MainActivity.
 * The phone screenshot check is the user's, on the Stage 2 APK.
 *
 * Redesign Stage 2b, item 5: the pill has FOUR tabs — the mockup's
 * Profile tab opens the App sheet (Settings + About + Updates), the
 * closest existing destination, since Verieon has no sign-in and no
 * profile screen. It is an action tab, never a selected destination.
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
    fun pillNavShowsTheFourTabs() {
        composeRule.setContent {
            MaterialTheme {
                FloatingPillNav(
                    currentRoute = Screen.Home.route,
                    onTabClick = {},
                    onProfileClick = {},
                )
            }
        }
        composeRule.onNodeWithContentDescription("Home").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Search").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Library").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Profile").assertIsDisplayed()
    }

    @Test
    fun pillProfileTabCallsOnProfileClickInsteadOfNavigating() {
        var profileClicks by mutableStateOf(0)
        var tapped: Screen? by mutableStateOf(null)
        composeRule.setContent {
            MaterialTheme {
                FloatingPillNav(
                    currentRoute = Screen.Home.route,
                    onTabClick = { tapped = it },
                    onProfileClick = { profileClicks++ },
                )
            }
        }
        composeRule.onNodeWithContentDescription("Profile").performClick()
        assertEquals(1, profileClicks)
        // Profile is an action, not a destination: no nav happened.
        assertEquals(null, tapped)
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
    fun pillNavIsTabsOnlyWithNoMiniPlayerDocked() {
        // Library rebuild (30 Nov 2026): the mini-player is a
        // separate floating pill above the nav, NOT docked into it.
        // The nav renders the four tabs and nothing else — no player
        // row inside the pill.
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
        composeRule.onNodeWithContentDescription("Profile").assertIsDisplayed()
        composeRule.onNodeWithText("Now playing").assertDoesNotExist()
    }

    @Test
    fun topBarShowsTitleAndHistoryStatsAndGear() {
        composeRule.setContent {
            MaterialTheme {
                OctaveTopBar(
                    title = "Verieon",
                    onHistoryClick = {},
                    onStatsClick = {},
                    onSettingsClick = {},
                )
            }
        }
        composeRule.onNodeWithText("Verieon").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("History").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Stats").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Settings").assertIsDisplayed()
    }

    @Test
    fun topBarGearInvokesItsCallback() {
        var gearTapped = false
        composeRule.setContent {
            MaterialTheme {
                OctaveTopBar(
                    title = "Library",
                    onHistoryClick = {},
                    onStatsClick = {},
                    onSettingsClick = { gearTapped = true },
                )
            }
        }
        composeRule.onNodeWithText("Library").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Settings").performClick()
        assertEquals(true, gearTapped)
    }

    @Test
    fun topBarHistoryAndStatsInvokeTheirCallbacks() {
        var historyTapped = false
        var statsTapped = false
        composeRule.setContent {
            MaterialTheme {
                OctaveTopBar(
                    title = "Verieon",
                    onHistoryClick = { historyTapped = true },
                    onStatsClick = { statsTapped = true },
                    onSettingsClick = {},
                )
            }
        }
        composeRule.onNodeWithContentDescription("History").performClick()
        assertEquals(true, historyTapped)
        composeRule.onNodeWithContentDescription("Stats").performClick()
        assertEquals(true, statsTapped)
    }

    @Test
    fun settingsSheetHasSettingsAboutAndUpdatesRows() {
        composeRule.setContent {
            MaterialTheme {
                SettingsSheetContent(
                    onSettingsClick = {},
                    onAboutClick = {},
                    onUpdatesClick = {},
                )
            }
        }
        composeRule.onNodeWithText("Settings").assertIsDisplayed()
        composeRule.onNodeWithText("About").assertIsDisplayed()
        composeRule.onNodeWithText("Updates").assertIsDisplayed()
        // About carries the version name as trailing text (Echo §1.1).
        composeRule.onNodeWithText("v${BuildConfig.VERSION_NAME}")
            .assertIsDisplayed()
    }

    @Test
    fun settingsSheetRowsInvokeTheirCallbacks() {
        var settingsTapped = false
        var aboutTapped = false
        var updatesTapped = false
        composeRule.setContent {
            MaterialTheme {
                SettingsSheetContent(
                    onSettingsClick = { settingsTapped = true },
                    onAboutClick = { aboutTapped = true },
                    onUpdatesClick = { updatesTapped = true },
                )
            }
        }
        composeRule.onNodeWithText("Settings").performClick()
        assertEquals(true, settingsTapped)
        composeRule.onNodeWithText("About").performClick()
        assertEquals(true, aboutTapped)
        composeRule.onNodeWithText("Updates").performClick()
        assertEquals(true, updatesTapped)
    }

    // Echo parity (§6, 30 Nov 2026): Listen Together is the people
    // icon in the Home top bar, immediately left of the Settings
    // gear — the same placement Echo uses. The icon shows only
    // when the Home top bar passes the callback (Library passes
    // null), and tapping it fires the callback that navigates to
    // the Listen Together lobby.
    @Test
    fun topBarListenTogetherIconShowsAndInvokesCallback() {
        var listenTapped = false
        composeRule.setContent {
            MaterialTheme {
                OctaveTopBar(
                    title = "Verieon",
                    onHistoryClick = {},
                    onStatsClick = {},
                    onSettingsClick = {},
                    onListenTogetherClick = { listenTapped = true },
                )
            }
        }
        composeRule.onNodeWithContentDescription("Listen Together")
            .assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Listen Together")
            .performClick()
        assertEquals(true, listenTapped)
    }

    @Test
    fun topBarListenTogetherIconHiddenWhenCallbackNull() {
        composeRule.setContent {
            MaterialTheme {
                OctaveTopBar(
                    title = "Library",
                    onHistoryClick = {},
                    onStatsClick = {},
                    onSettingsClick = {},
                )
            }
        }
        composeRule.onNodeWithContentDescription("Listen Together")
            .assertDoesNotExist()
    }
}
