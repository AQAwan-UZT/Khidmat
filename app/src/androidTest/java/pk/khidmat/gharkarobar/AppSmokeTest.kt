package pk.khidmat.gharkarobar

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlin.math.abs
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import pk.khidmat.gharkarobar.domain.model.AppLanguage
import pk.khidmat.gharkarobar.ui.i18n.UiStrings
import pk.khidmat.gharkarobar.ui.i18n.UiTextKey
import pk.khidmat.gharkarobar.ui.theme.GharColors

@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class AppSmokeTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun freshInstallSmokePath() {
        val romanStrings = UiStrings(AppLanguage.ROMAN_URDU)
        val timeoutMillis = 30_000L

        // 1. Onboarding appears with no phone, email, bank, or permission field.
        waitForTag("onboarding_language_roman", timeoutMillis)
        composeRule.onNodeWithTag("onboarding_language_roman").assertIsDisplayed()
        composeRule.onAllNodes(hasSetTextAction(), useUnmergedTree = true).assertCountEquals(0)
        for (term in listOf("phone", "email", "e-mail", "bank", "permission")) {
            assertNoText(term, "Onboarding should not ask for $term")
        }
        assertNoProfitCopy()

        // 2. Select Roman Urdu, then Both.
        composeRule.onNodeWithTag("onboarding_language_roman").performClick()
        composeRule.onNodeWithText(romanStrings[UiTextKey.CONTINUE]).performClick()
        waitForTag("onboarding_mode_both", timeoutMillis)
        composeRule.onNodeWithTag("onboarding_mode_both").performClick()
        composeRule.onNodeWithText(romanStrings[UiTextKey.CONTINUE]).performClick()

        // 3. Skip opening cash and skip the first goal.
        waitForTag("onboarding_skip", timeoutMillis)
        composeRule.onNodeWithTag("onboarding_skip").performClick()
        waitForTag("onboarding_finish", timeoutMillis)
        composeRule.onNodeWithTag("onboarding_finish").assertIsDisplayed()
        composeRule.onNodeWithTag("onboarding_skip").performClick()

        // 4. Ghar home shows the "Kharch ke liye bacha" card with Rs 0 and the Ghar accent.
        waitForTag("ghar_spendable", timeoutMillis)
        composeRule.onNodeWithTag("ghar_spendable").assertIsDisplayed()
        assertTextInsideTag("ghar_spendable", romanStrings[UiTextKey.KHARCH_KE_LIYE_BACHA])
        assertTextInsideTag("ghar_spendable", "Rs 0")
        assertColorPresent("ghar_spendable", GharColors.container)
        assertNoProfitCopy()

        // 5. Switch to Karobar; the top switch and Karobar home with Rs 0 appear.
        composeRule.onNodeWithTag("mode_switch_karobar").assertIsDisplayed().performClick()
        waitForTag("karobar_udhaar", timeoutMillis)
        composeRule.onNodeWithTag("mode_switch_karobar").assertIsDisplayed()
        composeRule.onNodeWithTag("karobar_udhaar").assertIsDisplayed()
        assertTextInsideTag("karobar_udhaar", romanStrings[UiTextKey.UDHAAR_REMAINING])
        assertTextInsideTag("karobar_udhaar", "Rs 0")
        composeRule.onNodeWithTag("more_button").assertIsDisplayed()

        // 6. No screen text contains "profit" or "munafa".
        assertNoProfitCopy()
    }

    private fun waitForTag(tag: String, timeoutMillis: Long) {
        composeRule.waitUntil(timeoutMillis = timeoutMillis) {
            composeRule.onAllNodesWithTag(tag, useUnmergedTree = true)
                .fetchSemanticsNodes()
                .isNotEmpty()
        }
    }

    private fun assertTextInsideTag(tag: String, text: String) {
        val matches = composeRule.onAllNodes(
            hasText(text) and hasAnyAncestor(hasTestTag(tag)),
            useUnmergedTree = true,
        ).fetchSemanticsNodes()
        assertTrue("Expected text '$text' inside tag '$tag'", matches.isNotEmpty())
    }

    private fun assertNoText(term: String, message: String) {
        val matches = composeRule.onAllNodes(
            hasText(term, substring = true, ignoreCase = true),
            useUnmergedTree = true,
        ).fetchSemanticsNodes()
        assertTrue("$message (found '$term')", matches.isEmpty())
    }

    private fun assertNoProfitCopy() {
        for (term in listOf("profit", "munafa")) {
            val matches = composeRule.onAllNodes(
                hasText(term, substring = true, ignoreCase = true),
                useUnmergedTree = true,
            ).fetchSemanticsNodes()
            assertTrue("Screen text must not contain '$term'", matches.isEmpty())
        }
    }

    private fun assertColorPresent(tag: String, expected: Color) {
        val pixels = composeRule.onNodeWithTag(tag).captureToImage().toPixelMap()
        var found = false
        var y = 0
        while (y < pixels.height && !found) {
            var x = 0
            while (x < pixels.width && !found) {
                val color = pixels[x, y]
                found = abs(color.red - expected.red) <= 0.02f &&
                    abs(color.green - expected.green) <= 0.02f &&
                    abs(color.blue - expected.blue) <= 0.02f
                x += 2
            }
            y += 2
        }
        assertTrue("Expected color $expected inside tag '$tag'", found)
    }
}
