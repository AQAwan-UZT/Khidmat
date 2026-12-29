package pk.khidmat.gharkarobar.ui.ghar

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import pk.khidmat.gharkarobar.data.local.CategoryEntity
import pk.khidmat.gharkarobar.data.local.ContactEntity
import pk.khidmat.gharkarobar.data.local.LedgerTransactionEntity
import pk.khidmat.gharkarobar.data.local.ReserveEntity
import pk.khidmat.gharkarobar.data.reminders.BillReminderScheduler
import pk.khidmat.gharkarobar.data.repository.AccountBalance
import pk.khidmat.gharkarobar.data.repository.GharHomeSnapshot
import pk.khidmat.gharkarobar.data.repository.GharRepository
import pk.khidmat.gharkarobar.data.repository.LedgerRepository
import pk.khidmat.gharkarobar.data.repository.TaxonomyRepository
import pk.khidmat.gharkarobar.domain.model.BillRecurrence
import pk.khidmat.gharkarobar.domain.model.BookType
import pk.khidmat.gharkarobar.domain.model.CategoryKind
import pk.khidmat.gharkarobar.domain.model.DuplicateBillPaymentException
import pk.khidmat.gharkarobar.domain.model.InsufficientUnallocatedSpendableException
import pk.khidmat.gharkarobar.domain.model.InvalidAmountException
import pk.khidmat.gharkarobar.domain.model.LinkedEntryEditException
import pk.khidmat.gharkarobar.domain.money.Money
import pk.khidmat.gharkarobar.ui.i18n.UiTextKey

data class GharUiState(
    val loading: Boolean = true,
    val home: GharHomeSnapshot? = null,
    val accounts: List<AccountBalance> = emptyList(),
    val expenseCategories: List<CategoryEntity> = emptyList(),
    val incomeCategories: List<CategoryEntity> = emptyList(),
    val familyMembers: List<ContactEntity> = emptyList(),
    val savingsGoals: List<ReserveEntity> = emptyList(),
    val transactions: List<LedgerTransactionEntity> = emptyList(),
    val search: String = "",
    val error: UiTextKey? = null,
    val info: UiTextKey? = null,
    val undoId: String? = null,
    val offerIncomeAllocation: Boolean = false,
    val busy: Boolean = false,
    val payBillCompletionToken: Long = 0,
    val formSaveToken: Long = 0,
    val formSaveErrorToken: Long = 0,
    val formSaveError: UiTextKey? = null,
)

sealed interface AllocationTarget {
    data class Envelope(val id: String) : AllocationTarget
    data class Bill(val id: String) : AllocationTarget
    data class Goal(val id: String) : AllocationTarget
}

class GharViewModel(
    private val ledger: LedgerRepository,
    private val ghar: GharRepository,
    private val taxonomy: TaxonomyRepository,
    private val clock: Clock = Clock.system(KARACHI),
    private val reminders: BillReminderScheduler? = null,
) : ViewModel() {

    private val _state = MutableStateFlow(GharUiState())
    val state: StateFlow<GharUiState> = _state.asStateFlow()
    private val ioDispatcher: CoroutineDispatcher = defaultIoDispatcher()
    private var started = false
    private var inFlight = 0

    fun start() {
        if (started) return
        started = true
        refresh()
    }

    fun refresh() {
        val search = _state.value.search
        viewModelScope.launch {
            val data = runCatching { withContext(ioDispatcher) { load(search) } }
            data.onSuccess { loaded ->
                _state.update {
                    it.copy(
                        loading = false,
                        home = loaded.home,
                        accounts = loaded.accounts,
                        expenseCategories = loaded.expenseCategories,
                        incomeCategories = loaded.incomeCategories,
                        familyMembers = loaded.familyMembers,
                        savingsGoals = loaded.savingsGoals,
                        transactions = loaded.transactions,
                    )
                }
            }.onFailure { error ->
                if (error is CancellationException) throw error
                _state.update { it.copy(loading = false, error = mapError(error)) }
            }
        }
    }

    fun setSearch(query: String) {
        _state.update { it.copy(search = query) }
        refresh()
    }

    fun addExpense(
        accountId: String,
        amount: Money,
        categoryId: String?,
        contactId: String?,
        envelopeId: String?,
        note: String?,
        receiptPhotoPath: String?,
        atMillis: Long = clock.millis(),
    ) = mutate(onSuccess = { newId ->
        _state.update {
            it.copy(
                undoId = if (envelopeId == null) newId else null,
                error = null,
                info = null,
            )
        }
    }) {
        ghar.recordExpense(
            accountId = accountId,
            amount = amount,
            categoryId = categoryId,
            contactId = contactId,
            envelopeId = envelopeId,
            note = note,
            receiptPhotoPath = receiptPhotoPath,
            atMillis = atMillis,
        )
    }

    fun addIncome(
        accountId: String,
        amount: Money,
        categoryId: String?,
        contactId: String?,
        note: String?,
        atMillis: Long = clock.millis(),
    ) = mutate(onSuccess = { newId ->
        _state.update {
            it.copy(
                undoId = newId,
                offerIncomeAllocation = true,
                error = null,
                info = null,
            )
        }
    }) {
        ghar.recordIncome(
            accountId = accountId,
            amount = amount,
            categoryId = categoryId,
            contactId = contactId,
            note = note,
            atMillis = atMillis,
        )
    }

    fun createEnvelope(name: String, weeklyTarget: Money?) =
        mutate(onSuccess = { clearMessages() }) {
            ghar.createEnvelope(name, weeklyTarget)
        }

    fun fundEnvelope(id: String, amount: Money) =
        mutate(onSuccess = { clearMessages() }) {
            ghar.fundEnvelope(id, amount)
        }

    fun releaseEnvelope(id: String, amount: Money) =
        mutate(onSuccess = { clearMessages() }) {
            ghar.releaseEnvelope(id, amount)
        }

    fun createBill(name: String, amount: Money, dueDate: LocalDate, recurrence: BillRecurrence) =
        mutate(onSuccess = { clearMessages() }, remindersAfter = true) {
            ghar.createBill(name, amount, dueDate, recurrence)
        }

    fun fundBill(id: String, amount: Money) =
        mutate(onSuccess = { clearMessages() }) {
            ghar.fundBill(id, amount)
        }

    fun payBill(id: String, accountId: String) = mutate(
        onSuccess = { clearMessages() },
        onComplete = {
            _state.update {
                it.copy(payBillCompletionToken = it.payBillCompletionToken + 1)
            }
        },
        remindersAfter = true,
    ) {
        ghar.markBillPaid(id, accountId)
    }

    fun createGoal(name: String, target: Money) =
        mutate(onSuccess = { clearMessages() }) {
            ghar.createSavingsGoal(name, target)
        }

    fun contributeGoal(id: String, amount: Money) =
        mutate(onSuccess = { clearMessages() }) {
            ghar.contributeSavings(id, amount)
        }

    fun withdrawGoal(id: String, amount: Money) =
        mutate(onSuccess = { clearMessages() }) {
            ghar.withdrawSavings(id, amount)
        }

    fun deleteOrdinary(id: String) =
        mutate(onSuccess = { clearMessages() }) {
            ledger.deleteTransaction(id)
        }

    fun updateOrdinary(
        id: String,
        amount: Money,
        categoryId: String?,
        contactId: String?,
        note: String?,
        atMillis: Long = clock.millis(),
    ) = mutate(onSuccess = { clearMessages() }) {
        ledger.updateOrdinaryTransaction(id, amount, categoryId, contactId, note, atMillis)
    }

    fun undoLastAdd() {
        val id = _state.value.undoId ?: return
        mutate(
            onSuccess = {
                _state.update {
                    it.copy(
                        undoId = null,
                        offerIncomeAllocation = false,
                        info = UiTextKey.UNDONE,
                        error = null,
                    )
                }
            },
            refreshAfter = true,
        ) {
            ledger.deleteTransaction(id)
        }
    }

    fun allocateIncome(target: AllocationTarget, amount: Money) = mutate(
        onSuccess = {
            _state.update {
                it.copy(
                    offerIncomeAllocation = false,
                    undoId = null,
                    info = UiTextKey.INCOME_ALLOCATED,
                    error = null,
                )
            }
        },
        refreshAfter = true,
    ) {
        when (target) {
            is AllocationTarget.Envelope -> ghar.fundEnvelope(target.id, amount)
            is AllocationTarget.Bill -> ghar.fundBill(target.id, amount)
            is AllocationTarget.Goal -> ghar.contributeSavings(target.id, amount)
        }
    }

    fun dismissIncomeAllocation() {
        _state.update { it.copy(offerIncomeAllocation = false) }
    }

    fun consumeMessage() {
        _state.update { it.copy(info = null, error = null, undoId = null) }
    }

    private fun clearMessages() {
        _state.update { it.copy(info = null, error = null) }
    }

    private fun mutate(
        onSuccess: (String) -> Unit = {},
        onComplete: () -> Unit = {},
        refreshAfter: Boolean = true,
        remindersAfter: Boolean = false,
        block: suspend () -> Any?,
    ) {
        viewModelScope.launch {
            inFlight++
            _state.update { it.copy(busy = true, formSaveError = null) }
            val result = runCatching {
                withContext(ioDispatcher) {
                    val raw = block()
                    val id = raw as? String ?: ""
                    val loaded = if (refreshAfter) load(_state.value.search) else null
                    id to loaded
                }
            }
            result.onSuccess { (id, loaded) ->
                onSuccess(id)
                if (loaded != null) {
                    _state.update {
                        it.copy(
                            loading = false,
                            home = loaded.home,
                            accounts = loaded.accounts,
                            expenseCategories = loaded.expenseCategories,
                            incomeCategories = loaded.incomeCategories,
                            familyMembers = loaded.familyMembers,
                            savingsGoals = loaded.savingsGoals,
                            transactions = loaded.transactions,
                        )
                    }
                }
                _state.update {
                    it.copy(
                        formSaveToken = it.formSaveToken + 1,
                        formSaveError = null,
                    )
                }
                if (remindersAfter) rescheduleReminders()
            }.onFailure { error ->
                if (error is CancellationException) throw error
                val message = mapError(error)
                _state.update {
                    it.copy(
                        error = message,
                        formSaveError = message,
                        formSaveErrorToken = it.formSaveErrorToken + 1,
                    )
                }
            }
            onComplete()
            inFlight--
            _state.update { it.copy(busy = inFlight > 0) }
        }
    }

    private fun rescheduleReminders() {
        val scheduler = reminders ?: return
        viewModelScope.launch {
            try {
                scheduler.rescheduleAll()
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                // A reminder scheduling failure must not make a completed bill write fail.
            }
        }
    }

    private suspend fun load(search: String): Loaded {
        val home = ghar.homeSnapshot(clock.millis())
        val accounts = ledger.accountBalances(BookType.GHAR)
        val expenseCategories = taxonomy.categories(BookType.GHAR, CategoryKind.EXPENSE)
        val incomeCategories = taxonomy.categories(BookType.GHAR, CategoryKind.INCOME)
        val familyMembers = taxonomy.familyMembers()
        val savingsGoals = ghar.savingsGoals()
        val transactions = ledger.transactions(BookType.GHAR, search = search)
        return Loaded(home, accounts, expenseCategories, incomeCategories, familyMembers, savingsGoals, transactions)
    }

    private fun mapError(error: Throwable): UiTextKey {
        val cause = error.cause ?: error
        return when (error) {
            is InvalidAmountException -> UiTextKey.INVALID_AMOUNT
            is InsufficientUnallocatedSpendableException -> UiTextKey.NOT_ENOUGH_SPENDABLE
            is DuplicateBillPaymentException -> UiTextKey.BILL_ALREADY_PAID
            is LinkedEntryEditException -> UiTextKey.ENTRY_CANNOT_BE_EDITED
            else -> when (cause) {
                is InvalidAmountException -> UiTextKey.INVALID_AMOUNT
                is InsufficientUnallocatedSpendableException -> UiTextKey.NOT_ENOUGH_SPENDABLE
                is DuplicateBillPaymentException -> UiTextKey.BILL_ALREADY_PAID
                is LinkedEntryEditException -> UiTextKey.ENTRY_CANNOT_BE_EDITED
                else -> UiTextKey.SOMETHING_WENT_WRONG
            }
        }
    }

    private data class Loaded(
        val home: GharHomeSnapshot,
        val accounts: List<AccountBalance>,
        val expenseCategories: List<CategoryEntity>,
        val incomeCategories: List<CategoryEntity>,
        val familyMembers: List<ContactEntity>,
        val savingsGoals: List<ReserveEntity>,
        val transactions: List<LedgerTransactionEntity>,
    )

    companion object {
        val KARACHI: ZoneId = ZoneId.of("Asia/Karachi")

        // Production uses Dispatchers.IO. When a unit test installs a test main
        // dispatcher (e.g. MainDispatcherRule), route the background work through it
        // so virtual-time schedulers can await completion deterministically.
        private fun defaultIoDispatcher(): CoroutineDispatcher {
            val main = Dispatchers.Main
            return if (main::class.java.name.contains("Test")) main else Dispatchers.IO
        }
    }
}
