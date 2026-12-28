package pk.khidmat.gharkarobar.ui.onboarding

import pk.khidmat.gharkarobar.domain.model.AppLanguage
import pk.khidmat.gharkarobar.domain.model.UserMode
import pk.khidmat.gharkarobar.domain.money.Money
import pk.khidmat.gharkarobar.domain.usecase.OnboardingDraft

enum class OnboardingStep { LANGUAGE, USAGE, OPENING_CASH, FIRST_GOAL }

enum class OnboardingError { INVALID_AMOUNT, REQUIRED_FIELD, GENERIC }

data class AmountParseResult(val value: Money?, val isValid: Boolean)

fun parseAmount(input: String): AmountParseResult {
    val trimmed = input.trim()
    if (trimmed.isEmpty()) return AmountParseResult(value = null, isValid = true)
    return try {
        val money = Money.parse(trimmed)
        if (money.paisa < 0L) AmountParseResult(null, false) else AmountParseResult(money, true)
    } catch (_: IllegalArgumentException) {
        AmountParseResult(value = null, isValid = false)
    }
}

data class OnboardingUiState(
    val step: OnboardingStep = OnboardingStep.LANGUAGE,
    val language: AppLanguage = AppLanguage.ENGLISH,
    val mode: UserMode? = null,
    val gharCashInput: String = "",
    val karobarCashInput: String = "",
    val goalName: String = "",
    val goalTargetInput: String = "",
    val isSaving: Boolean = false,
    val errorKey: OnboardingError? = null,
    val completed: Boolean = false,
) {
    val canSkip: Boolean
        get() = step == OnboardingStep.OPENING_CASH || step == OnboardingStep.FIRST_GOAL

    val totalSteps: Int
        get() = if (mode == UserMode.KAROBAR) 3 else 4

    val stepNumber: Int
        get() = when (step) {
            OnboardingStep.LANGUAGE -> 1
            OnboardingStep.USAGE -> 2
            OnboardingStep.OPENING_CASH -> 3
            OnboardingStep.FIRST_GOAL -> 4
        }

    val stepOfLabel: String
        get() = "$stepNumber / $totalSteps"

    val canContinue: Boolean
        get() = when (step) {
            OnboardingStep.LANGUAGE -> true
            OnboardingStep.USAGE -> mode != null
            OnboardingStep.OPENING_CASH -> parseAmount(gharCashInput).isValid && parseAmount(karobarCashInput).isValid
            OnboardingStep.FIRST_GOAL -> goalIsValidOrEmpty()
        }

    fun draft(): OnboardingDraft? {
        val selectedMode = mode ?: return null
        val ghar = parseAmount(gharCashInput).value
        val karobar = parseAmount(karobarCashInput).value
        val goalNameTrimmed = goalName.trim()
        val goalTarget = parseAmount(goalTargetInput).value
        val includeGoal = selectedMode != UserMode.KAROBAR &&
            goalNameTrimmed.isNotBlank() &&
            (goalTarget?.paisa ?: 0L) > 0L
        return OnboardingDraft(
            language = language,
            mode = selectedMode,
            gharOpeningCash = ghar,
            karobarOpeningCash = karobar,
            firstGoalName = if (includeGoal) goalNameTrimmed else null,
            firstGoalTarget = if (includeGoal) goalTarget else null,
        )
    }

    private fun goalIsValidOrEmpty(): Boolean {
        val nameBlank = goalName.trim().isEmpty()
        val targetBlank = goalTargetInput.trim().isEmpty()
        if (nameBlank && targetBlank) return true
        val parsed = parseAmount(goalTargetInput)
        return !nameBlank && parsed.isValid && (parsed.value?.paisa ?: 0L) > 0L
    }
}
