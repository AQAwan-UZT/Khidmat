package pk.khidmat.gharkarobar.ui.onboarding

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import pk.khidmat.gharkarobar.LocalAppContainer
import pk.khidmat.gharkarobar.domain.model.AppLanguage
import pk.khidmat.gharkarobar.domain.model.UserMode
import pk.khidmat.gharkarobar.domain.usecase.CompleteOnboarding
import pk.khidmat.gharkarobar.ui.backup.BackupScreen
import pk.khidmat.gharkarobar.ui.backup.rememberBackupViewModel
import pk.khidmat.gharkarobar.ui.components.AmountField
import pk.khidmat.gharkarobar.ui.components.PrimaryButton
import pk.khidmat.gharkarobar.ui.i18n.UiTextKey
import pk.khidmat.gharkarobar.ui.theme.KhidmatTheme
import pk.khidmat.gharkarobar.ui.theme.LocalStrings

@Composable
fun OnboardingScreen(onRestoreFlowChanged: (Boolean) -> Unit = {}) {
    val container = LocalAppContainer.current
    val viewModel = remember { OnboardingViewModel(CompleteOnboarding(container.settings, container.ledger, container.ghar)) }
    val state by viewModel.state.collectAsState()
    var showRestore by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(showRestore) { onRestoreFlowChanged(showRestore) }

    // Preview selected language during onboarding (Task 7 follow-up / ruling).
    KhidmatTheme(language = state.language) {
        if (showRestore) {
            val backupViewModel = rememberBackupViewModel(key = "onboarding-backup")
            BackupScreen(
                viewModel = backupViewModel,
                auth = container.googleDriveAuth,
                onBack = { showRestore = false },
                restoreOnly = true,
                titleKey = UiTextKey.ONBOARDING_RESTORE_TITLE,
            )
        } else {
            OnboardingContent(
                state = state,
                onSelectLanguage = viewModel::selectLanguage,
                onSelectMode = viewModel::selectMode,
                onGharCash = viewModel::updateGharCash,
                onKarobarCash = viewModel::updateKarobarCash,
                onGoalName = viewModel::updateGoalName,
                onGoalTarget = viewModel::updateGoalTarget,
                onBack = viewModel::back,
                onNext = viewModel::next,
                onSkip = viewModel::skip,
                onRestore = { showRestore = true },
            )
        }
    }
}

@Composable
internal fun OnboardingContent(
    state: OnboardingUiState,
    onSelectLanguage: (AppLanguage) -> Unit,
    onSelectMode: (UserMode) -> Unit,
    onGharCash: (String) -> Unit,
    onKarobarCash: (String) -> Unit,
    onGoalName: (String) -> Unit,
    onGoalTarget: (String) -> Unit,
    onBack: () -> Unit,
    onNext: () -> Unit,
    onSkip: () -> Unit,
    onRestore: () -> Unit = {},
) {
    val strings = LocalStrings.current
    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = state.stepOfLabel,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )

            when (state.step) {
                OnboardingStep.LANGUAGE -> {
                    Text(strings[UiTextKey.CHOOSE_LANGUAGE], style = MaterialTheme.typography.headlineSmall)
                    Text(strings[UiTextKey.CHOOSE_LANGUAGE_HELP], style = MaterialTheme.typography.bodyMedium)
                    LanguageCard("English", selected = state.language == AppLanguage.ENGLISH) { onSelectLanguage(AppLanguage.ENGLISH) }
                    LanguageCard(
                        label = "Roman Urdu",
                        selected = state.language == AppLanguage.ROMAN_URDU,
                        onClick = { onSelectLanguage(AppLanguage.ROMAN_URDU) },
                        modifier = Modifier.testTag("onboarding_language_roman"),
                    )
                    LanguageCard("اردو", selected = state.language == AppLanguage.URDU) { onSelectLanguage(AppLanguage.URDU) }
                    TextButton(onClick = onRestore, enabled = !state.isSaving) {
                        Text(strings[UiTextKey.ONBOARDING_RESTORE_BUTTON])
                    }
                }

                OnboardingStep.USAGE -> {
                    Text(strings[UiTextKey.HOW_WILL_YOU_USE], style = MaterialTheme.typography.headlineSmall)
                    ChoiceCard(strings[UiTextKey.USE_GHAR_ONLY], selected = state.mode == UserMode.GHAR) { onSelectMode(UserMode.GHAR) }
                    ChoiceCard(strings[UiTextKey.USE_KAROBAR_ONLY], selected = state.mode == UserMode.KAROBAR) { onSelectMode(UserMode.KAROBAR) }
                    ChoiceCard(
                        label = strings[UiTextKey.USE_BOTH],
                        selected = state.mode == UserMode.BOTH,
                        onClick = { onSelectMode(UserMode.BOTH) },
                        modifier = Modifier.testTag("onboarding_mode_both"),
                    )
                }

                OnboardingStep.OPENING_CASH -> {
                    Text(strings[UiTextKey.OPENING_CASH], style = MaterialTheme.typography.headlineSmall)
                    Text(strings[UiTextKey.OPENING_CASH_HELP], style = MaterialTheme.typography.bodyMedium)
                    if (state.mode == UserMode.GHAR || state.mode == UserMode.BOTH) {
                        AmountField(
                            value = state.gharCashInput,
                            onValueChange = onGharCash,
                            label = strings[UiTextKey.GHAR_OPENING_CASH],
                            error = if (state.errorKey == OnboardingError.INVALID_AMOUNT && !parseAmount(state.gharCashInput).isValid) strings[UiTextKey.INVALID_AMOUNT] else null,
                        )
                    }
                    if (state.mode == UserMode.KAROBAR || state.mode == UserMode.BOTH) {
                        AmountField(
                            value = state.karobarCashInput,
                            onValueChange = onKarobarCash,
                            label = strings[UiTextKey.KAROBAR_OPENING_CASH],
                            error = if (state.errorKey == OnboardingError.INVALID_AMOUNT && !parseAmount(state.karobarCashInput).isValid) strings[UiTextKey.INVALID_AMOUNT] else null,
                        )
                    }
                }

                OnboardingStep.FIRST_GOAL -> {
                    Text(strings[UiTextKey.FIRST_GOAL], style = MaterialTheme.typography.headlineSmall)
                    Text(strings[UiTextKey.FIRST_GOAL_HELP], style = MaterialTheme.typography.bodyMedium)
                    OutlinedTextField(
                        value = state.goalName,
                        onValueChange = onGoalName,
                        label = { Text(strings[UiTextKey.GOAL_NAME]) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    AmountField(
                        value = state.goalTargetInput,
                        onValueChange = onGoalTarget,
                        label = strings[UiTextKey.GOAL_TARGET],
                        error = if (state.errorKey == OnboardingError.INVALID_AMOUNT && !state.canContinue) strings[UiTextKey.INVALID_AMOUNT] else null,
                    )
                }
            }

            if (state.errorKey == OnboardingError.GENERIC) {
                Text(strings[UiTextKey.ERROR_GENERIC], color = MaterialTheme.colorScheme.error)
            } else if (state.errorKey == OnboardingError.REQUIRED_FIELD) {
                Text(strings[UiTextKey.REQUIRED_FIELD], color = MaterialTheme.colorScheme.error)
            }

            Spacer(Modifier.height(8.dp))

            val primaryLabel = when {
                state.step == OnboardingStep.FIRST_GOAL -> strings[UiTextKey.FINISH]
                state.step == OnboardingStep.OPENING_CASH && state.mode == UserMode.KAROBAR -> strings[UiTextKey.FINISH]
                else -> strings[UiTextKey.CONTINUE]
            }
            PrimaryButton(
                text = primaryLabel,
                onClick = onNext,
                enabled = !state.isSaving,
                modifier = if (primaryLabel == strings[UiTextKey.FINISH]) {
                    Modifier.testTag("onboarding_finish")
                } else {
                    Modifier
                },
            )

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                if (state.step != OnboardingStep.LANGUAGE) {
                    TextButton(onClick = onBack, enabled = !state.isSaving) { Text(strings[UiTextKey.BACK]) }
                } else {
                    Spacer(Modifier.height(1.dp))
                }
                if (state.canSkip) {
                    TextButton(
                        onClick = onSkip,
                        enabled = !state.isSaving,
                        modifier = Modifier.testTag("onboarding_skip"),
                    ) { Text(strings[UiTextKey.SKIP]) }
                }
            }
        }
    }
}

@Composable
private fun ChoiceCard(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(
            containerColor = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
        ),
        border = if (selected) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(20.dp),
            color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun LanguageCard(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    ChoiceCard(label = label, selected = selected, modifier = modifier, onClick = onClick)
}
