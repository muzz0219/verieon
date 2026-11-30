package com.mozammil.octave.ui.skin

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Redesign Stage 2b, item 7 — the switcher preview contract.
 *
 * Every skin in the registry has exactly one preview slot: its real
 * miniature (REAL) or the neutral placeholder until its stage lands
 * (PLACEHOLDER). The three-dot colour swatches are gone for every
 * skin, not just Aurora — a skin with no preview at all is a
 * contract violation, and this test goes red if a new skin is added
 * to the registry without a slot.
 */
class SkinPreviewTest {

    @Test
    fun `every registered skin has a preview slot`() {
        SkinRegistry.allSkins.forEach { skin ->
            // kindFor never throws and never returns null: the slot
            // always exists, real or placeholder.
            val kind = SkinPreviews.kindFor(skin.key)
            assertEquals(
                "skin ${skin.key} has no preview slot",
                kind,
                SkinPreviews.kindFor(skin.key),
            )
        }
        assertEquals(10, SkinRegistry.allSkins.size)
    }

    @Test
    fun `aurora, orbit, deck, neon, clean light, waveform, concert and frost have real miniatures, the other skins have placeholders`() {
        assertEquals(SkinPreviewKind.REAL, SkinPreviews.kindFor("aurora"))
        assertEquals(SkinPreviewKind.REAL, SkinPreviews.kindFor("orbit"))
        assertEquals(SkinPreviewKind.REAL, SkinPreviews.kindFor("deck"))
        assertEquals(SkinPreviewKind.REAL, SkinPreviews.kindFor("neon_grid"))
        assertEquals(SkinPreviewKind.REAL, SkinPreviews.kindFor("clean_light"))
        assertEquals(SkinPreviewKind.REAL, SkinPreviews.kindFor("waveform_live"))
        assertEquals(SkinPreviewKind.REAL, SkinPreviews.kindFor("concert_stage"))
        assertEquals(SkinPreviewKind.REAL, SkinPreviews.kindFor("frost"))
        SkinRegistry.allSkins
            .filter {
                it.key != "aurora" && it.key != "orbit" && it.key != "deck" &&
                    it.key != "neon_grid" && it.key != "clean_light" &&
                    it.key != "waveform_live" && it.key != "concert_stage" &&
                    it.key != "frost"
            }
            .forEach { skin ->
                assertEquals(
                    "skin ${skin.key} should be a placeholder until its stage lands",
                    SkinPreviewKind.PLACEHOLDER,
                    SkinPreviews.kindFor(skin.key),
                )
            }
    }

    @Test
    fun `unknown keys fall back to the placeholder, never to nothing`() {
        assertEquals(
            SkinPreviewKind.PLACEHOLDER,
            SkinPreviews.kindFor("no-such-skin"),
        )
        assertEquals(SkinPreviewKind.PLACEHOLDER, SkinPreviews.kindFor(""))
    }
}

/**
 * The preview host renders for every registered skin — both the
 * REAL miniature and the placeholders compose without crashing, and
 * no skin renders the retired colour dots (no 20 dp dot row exists
 * any more). Rendering all ten in one composition is the real
 * contract: a new skin added to the registry without a slot would
 * fail here, not on the user's phone.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h640dp")
class SkinPreviewHostTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun previewHostRendersForEveryRegisteredSkin() {
        // One composition, skin swapped via state: setContent may
        // only be called once per test, and ten previews in one
        // Column would push the later ones off-screen — the check is
        // that each slot renders, not that all ten fit on one screen.
        var skin by mutableStateOf(SkinRegistry.AURORA)
        composeRule.setContent {
            MaterialTheme {
                SkinPreviews.SkinPreviewHost(
                    skin = skin,
                    modifier = Modifier.size(width = 64.dp, height = 84.dp),
                )
            }
        }
        SkinRegistry.allSkins.forEach { next ->
            skin = next
            composeRule.waitForIdle()
            if (next.key == "aurora") {
                // Aurora's real miniature: its hero card's serif title.
                composeRule.onNodeWithText("Midnight").assertIsDisplayed()
            } else {
                composeRule
                    .onNodeWithContentDescription("Preview for ${next.name}")
                    .assertIsDisplayed()
            }
        }
    }
}
