package pk.khidmat.gharkarobar.ui.onboarding

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import pk.khidmat.gharkarobar.domain.model.AppLanguage
import pk.khidmat.gharkarobar.domain.model.UserMode
import pk.khidmat.gharkarobar.domain.usecase.CompleteOnboarding

class OnboardingViewModel(
    private val completeOnboarding: CompleteOnboarding,
) : ViewModel() {
    private val _state = MutableStateFlow(OnboardingUiState())
    val state: StateFlow<OnboardingUiState> = _state.asStateFlow()

    fun selectLanguage(language: AppLanguage) {
        _state.update { it.copy(language = language, errorKey = null) }
    }

    fun selectMode(mode: UserMode) {
        _state.update { it.copy(mode = mode, errorKey = null) }
    }

    fun updateGharCash(value: String) {
        _state.update { it.copy(gharCashInput = value, errorKey = null) }
    }

    fun updateKarobarCash(value: String) {
        _state.update { it.copy(karobarCashInput = value, errorKey = null) }
    }

    fun updateGoalName(value: String) {
        _state.update { it.copy(goalName = value, errorKey = null) }
    }

    fun updateGoalTarget(value: String) {
        _state.update { it.copy(goalTargetInput = value, errorKey = null) }
    }

    fun back() {
        _state.update { current ->
            val prev = when (current.step) {
                OnboardingStep.LANGUAGE -> OnboardingStep.LANGUAGE
                OnboardingStep.USAGE -> OnboardingStep.LANGUAGE
                OnboardingStep.OPENING_CASH -> OnboardingStep.USAGE
                OnboardingStep.FIRST_GOAL -> OnboardingStep.OPENING_CASH
            }
            current.copy(step = prev, errorKey = null)
        }
    }

    fun next() {
        val current = _state.value
        if (!current.canContinue) {
            _state.update { it.copy(errorKey = errorFor(current)) }
            return
        }
        when (current.step) {
            OnboardingStep.LANGUAGE -> _state.update { it.copy(step = OnboardingStep.USAGE, errorKey = null) }
            OnboardingStep.USAGE -> _state.update { it.copy(step = OnboardingStep.OPENING_CASH, errorKey = null) }
            OnboardingStep.OPENING_CASH -> {
                if (current.mode == UserMode.KAROBAR) finish() else _state.update { it.copy(step = OnboardingStep.FIRST_GOAL, errorKey = null) }
            }
            OnboardingStep.FIRST_GOAL -> finish()
        }
    }

    fun skip() {
        val current = _state.value
        if (!current.canSkip) return
        when (current.step) {
            OnboardingStep.OPENING_CASH -> {
                if (current.mode == UserMode.KAROBAR) finish() else _state.update { it.copy(step = OnboardingStep.FIRST_GOAL, errorKey = null) }
            }
            OnboardingStep.FIRST_GOAL -> finish()
            else -> Unit
        }
    }

    fun finish() {
        val current = _state.value
        if (!current.canContinue) {
            _state.update { it.copy(errorKey = errorFor(current)) }
            return
        }
        val draft = current.draft() ?: run {
            _state.update { it.copy(errorKey = OnboardingError.REQUIRED_FIELD) }
            return
        }
        if (current.isSaving) return
        _state.update { it.copy(isSaving = true, errorKey = null) }
        viewModelScope.launch {
            runCatching { completeOnboarding(draft) }
                .onSuccess {
                    _state.update { it.copy(isSaving = false, completed = true, errorKey = null) }
                }
                .onFailure {
                    _state.update { it.copy(isSaving = false, errorKey = OnboardingError.GENERIC) }
                }
        }
    }

    private fun errorFor(state: OnboardingUiState): OnboardingError = when (state.step) {
        OnboardingStep.USAGE -> OnboardingError.REQUIRED_FIELD
        OnboardingStep.OPENING_CASH -> OnboardingError.INVALID_AMOUNT
        OnboardingStep.FIRST_GOAL -> OnboardingError.INVALID_AMOUNT
        OnboardingStep.LANGUAGE -> OnboardingError.REQUIRED_FIELD
    }
}
