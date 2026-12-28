package pk.khidmat.gharkarobar.ui.onboarding

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import pk.khidmat.gharkarobar.domain.model.AppLanguage
import pk.khidmat.gharkarobar.domain.model.UserMode
import pk.khidmat.gharkarobar.domain.money.Money

class OnboardingUiStateTest {
    @Test
    fun languageAndUsageRequiredOptionalStepsCanSkip() {
        val start = OnboardingUiState()
        assertTrue(start.canContinue)
        assertFalse(start.canSkip)

        val usage = start.copy(step = OnboardingStep.USAGE, mode = null)
        assertFalse(usage.canContinue)
        assertFalse(usage.canSkip)

        val cash = usage.copy(mode = UserMode.GHAR, step = OnboardingStep.OPENING_CASH)
        assertTrue(cash.canContinue)
        assertTrue(cash.canSkip)

        val goal = cash.copy(step = OnboardingStep.FIRST_GOAL)
        assertTrue(goal.canContinue)
        assertTrue(goal.canSkip)
    }

    @Test
    fun karobarModeDraftIgnoresGoalAndUsesKarobarCash() {
        val state = OnboardingUiState(
            step = OnboardingStep.OPENING_CASH,
            language = AppLanguage.ENGLISH,
            mode = UserMode.KAROBAR,
            karobarCashInput = "500",
            goalName = "Should not be used",
            goalTargetInput = "100",
        )
        val draft = state.draft()!!
        assertEquals(UserMode.KAROBAR, draft.mode)
        assertEquals(Money(50_000), draft.karobarOpeningCash)
        assertEquals(null, draft.firstGoalName)
        assertEquals(null, draft.firstGoalTarget)
    }

    @Test
    fun invalidAmountBlocksContinueAndBlankGoalAllowed() {
        val badCash = OnboardingUiState(step = OnboardingStep.OPENING_CASH, mode = UserMode.GHAR, gharCashInput = "12.345")
        assertFalse(badCash.canContinue)

        val blankGoal = OnboardingUiState(step = OnboardingStep.FIRST_GOAL, mode = UserMode.GHAR, goalName = "", goalTargetInput = "")
        assertTrue(blankGoal.canContinue)

        val partialBadGoal = blankGoal.copy(goalName = "Eid", goalTargetInput = "0")
        assertFalse(partialBadGoal.canContinue)

        val goodGoal = blankGoal.copy(goalName = "Eid", goalTargetInput = "200")
        assertTrue(goodGoal.canContinue)
        val draft = goodGoal.copy(language = AppLanguage.URDU).draft()!!
        assertEquals("Eid", draft.firstGoalName)
        assertEquals(Money(20_000), draft.firstGoalTarget)
    }

    @Test
    fun stepOfLabelShowsComputedStepNumberAndTotalSteps() {
        val language = OnboardingUiState()
        assertEquals("1 / 4", language.stepOfLabel)
        assertTrue(language.stepOfLabel.isNotBlank())

        val karobarCash = OnboardingUiState(step = OnboardingStep.OPENING_CASH, mode = UserMode.KAROBAR)
        assertEquals("3 / 3", karobarCash.stepOfLabel)

        val gharGoal = OnboardingUiState(step = OnboardingStep.FIRST_GOAL, mode = UserMode.GHAR)
        assertEquals("4 / 4", gharGoal.stepOfLabel)

        val usage = OnboardingUiState(step = OnboardingStep.USAGE, mode = UserMode.BOTH)
        assertEquals("2 / 4", usage.stepOfLabel)
    }
}
