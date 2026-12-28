package pk.khidmat.gharkarobar.domain.usecase

import pk.khidmat.gharkarobar.data.repository.GharRepository
import pk.khidmat.gharkarobar.data.repository.LedgerRepository
import pk.khidmat.gharkarobar.data.prefs.SettingsRepository
import pk.khidmat.gharkarobar.domain.model.AccountKind
import pk.khidmat.gharkarobar.domain.model.AppLanguage
import pk.khidmat.gharkarobar.domain.model.BookType
import pk.khidmat.gharkarobar.domain.model.UserMode
import pk.khidmat.gharkarobar.domain.money.Money

data class OnboardingDraft(
    val language: AppLanguage,
    val mode: UserMode,
    val gharOpeningCash: Money?,
    val karobarOpeningCash: Money?,
    val firstGoalName: String?,
    val firstGoalTarget: Money?,
)

class CompleteOnboarding(
    private val settings: SettingsRepository,
    private val ledger: LedgerRepository,
    private val ghar: GharRepository,
) {
    suspend operator fun invoke(draft: OnboardingDraft) {
        if (draft.mode == UserMode.GHAR || draft.mode == UserMode.BOTH) {
            ensureDefaultCashAccount(
                book = BookType.GHAR,
                name = GHAR_CASH_NAME,
                openingCash = draft.gharOpeningCash,
            )
            maybeCreateGoal(draft.firstGoalName, draft.firstGoalTarget)
        }
        if (draft.mode == UserMode.KAROBAR || draft.mode == UserMode.BOTH) {
            ensureDefaultCashAccount(
                book = BookType.KAROBAR,
                name = KAROBAR_CASH_NAME,
                openingCash = draft.karobarOpeningCash,
            )
        }
        // For KAROBAR only: no Ghar account and no goal (by construction above).
        settings.completeOnboarding(draft.language, draft.mode)
    }

    private suspend fun ensureDefaultCashAccount(
        book: BookType,
        name: String,
        openingCash: Money?,
    ) {
        val existing = ledger.accountBalances(book).any {
            it.account.kind == AccountKind.CASH && it.account.name == name
        }
        if (existing) return
        val amount = openingCash?.takeIf { it.paisa > 0L } ?: Money(0)
        ledger.createAccount(
            book = book,
            name = name,
            kind = AccountKind.CASH,
            openingBalance = amount,
        )
    }

    private suspend fun maybeCreateGoal(name: String?, target: Money?) {
        val trimmed = name?.trim().orEmpty()
        if (trimmed.isEmpty()) return
        val goalTarget = target ?: return
        if (goalTarget.paisa <= 0L) return
        val alreadyExists = ghar.savingsGoals().any { it.name == trimmed }
        if (alreadyExists) return
        ghar.createSavingsGoal(trimmed, goalTarget)
    }

    companion object {
        const val GHAR_CASH_NAME = "Ghar Cash"
        const val KAROBAR_CASH_NAME = "Karobar Cash"
    }
}
