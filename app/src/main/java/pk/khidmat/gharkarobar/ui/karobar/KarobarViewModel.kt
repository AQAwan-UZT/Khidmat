package pk.khidmat.gharkarobar.ui.karobar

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
import pk.khidmat.gharkarobar.data.local.LedgerTransactionEntity
import pk.khidmat.gharkarobar.data.repository.AccountBalance
import pk.khidmat.gharkarobar.data.repository.CustomerBalance
import pk.khidmat.gharkarobar.data.repository.KarobarRepository
import pk.khidmat.gharkarobar.data.repository.KarobarSummary
import pk.khidmat.gharkarobar.data.repository.LedgerRepository
import pk.khidmat.gharkarobar.data.repository.TaxonomyRepository
import pk.khidmat.gharkarobar.domain.model.BookType
import pk.khidmat.gharkarobar.domain.model.CategoryKind
import pk.khidmat.gharkarobar.domain.model.DuplicateBillPaymentException
import pk.khidmat.gharkarobar.domain.model.InsufficientUnallocatedSpendableException
import pk.khidmat.gharkarobar.domain.model.InvalidAmountException
import pk.khidmat.gharkarobar.domain.model.LinkedEntryEditException
import pk.khidmat.gharkarobar.domain.model.TxnKind
import pk.khidmat.gharkarobar.domain.money.Money
import pk.khidmat.gharkarobar.ui.i18n.UiTextKey

data class KarobarUiState(
    val loading: Boolean = true,
    val summary: KarobarSummary? = null,
    val customers: List<CustomerBalance> = emptyList(),
    val accounts: List<AccountBalance> = emptyList(),
    val expenseCategories: List<CategoryEntity> = emptyList(),
    val transactions: List<LedgerTransactionEntity> = emptyList(),
    val search: String = "",
    val selectedCustomer: CustomerBalance? = null,
    val selectedCustomerLedger: List<LedgerTransactionEntity> = emptyList(),
    val error: UiTextKey? = null,
    val info: UiTextKey? = null,
    val busy: Boolean = false,
    val formSaveToken: Long = 0,
    val formSaveErrorToken: Long = 0,
    val formSaveError: UiTextKey? = null,
)

class KarobarViewModel(
    private val ledger: LedgerRepository,
    private val karobar: KarobarRepository,
    private val taxonomy: TaxonomyRepository,
    private val clock: Clock = Clock.system(KARACHI),
) : ViewModel() {

    private val _state = MutableStateFlow(KarobarUiState())
    val state: StateFlow<KarobarUiState> = _state.asStateFlow()
    private val ioDispatcher: CoroutineDispatcher = defaultIoDispatcher()
    private var started = false
    private var inFlight = 0
    private var selectedCustomerId: String? = null

    fun start() {
        if (started) return
        started = true
        refresh()
    }

    fun refresh() {
        val search = _state.value.search
        val selectedId = selectedCustomerId
        viewModelScope.launch {
            val result = runCatching {
                withContext(ioDispatcher) { load(search, selectedId) }
            }
            result.onSuccess { loaded ->
                _state.update { current ->
                    val selectionMatches = selectedId == selectedCustomerId
                    current.copy(
                        loading = false,
                        summary = loaded.summary,
                        customers = loaded.customers,
                        accounts = loaded.accounts,
                        expenseCategories = loaded.expenseCategories,
                        transactions = loaded.transactions,
                        selectedCustomer = if (selectionMatches) loaded.selectedCustomer else current.selectedCustomer,
                        selectedCustomerLedger = if (selectionMatches) {
                            loaded.selectedCustomerLedger
                        } else {
                            current.selectedCustomerLedger
                        },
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

    fun selectCustomer(id: String) {
        selectedCustomerId = id
        val known = _state.value.customers.firstOrNull { it.customer.id == id }
        _state.update {
            it.copy(
                selectedCustomer = known,
                selectedCustomerLedger = emptyList(),
            )
        }
        refresh()
    }

    fun clearCustomer() {
        selectedCustomerId = null
        _state.update {
            it.copy(
                selectedCustomer = null,
                selectedCustomerLedger = emptyList(),
            )
        }
    }

    fun createCustomer(name: String, openingUdhaar: Money, phone: String? = null) = mutate {
        karobar.createCustomer(name, openingUdhaar, phone = phone)
    }

    fun recordCashSale(
        accountId: String,
        amount: Money,
        note: String?,
        atMillis: Long = clock.millis(),
    ) = mutate {
        karobar.recordCashSale(accountId, amount, note = note, atMillis = atMillis)
    }

    fun recordCreditSale(
        customerId: String,
        amount: Money,
        note: String?,
        dueDate: LocalDate? = null,
        atMillis: Long = clock.millis(),
    ) = mutate {
        karobar.recordCreditSale(
            customerId = customerId,
            amount = amount,
            note = note,
            dueDate = dueDate,
            atMillis = atMillis,
        )
    }

    fun recordPayment(
        customerId: String,
        accountId: String,
        amount: Money,
        note: String?,
        atMillis: Long = clock.millis(),
    ) = mutate {
        karobar.recordPayment(
            customerId = customerId,
            accountId = accountId,
            amount = amount,
            note = note,
            atMillis = atMillis,
        )
    }

    fun recordBusinessExpense(
        accountId: String,
        amount: Money,
        categoryId: String?,
        note: String?,
        receiptPhotoPath: String? = null,
        atMillis: Long = clock.millis(),
    ) = mutate {
        karobar.recordBusinessExpense(
            accountId = accountId,
            amount = amount,
            categoryId = categoryId,
            note = note,
            receiptPhotoPath = receiptPhotoPath,
            atMillis = atMillis,
        )
    }

    fun updateBusinessExpense(
        id: String,
        amount: Money,
        categoryId: String?,
        note: String?,
        atMillis: Long = clock.millis(),
    ) = mutate {
        requireBusinessExpense(id)
        ledger.updateOrdinaryTransaction(id, amount, categoryId, null, note, atMillis)
    }

    fun deleteBusinessExpense(id: String) = mutate {
        requireBusinessExpense(id)
        ledger.deleteTransaction(id)
    }

    fun consumeMessage() {
        _state.update { it.copy(error = null, info = null) }
    }

    private suspend fun requireBusinessExpense(id: String) {
        val txn = ledger.transaction(id)
        if (
            txn == null ||
            txn.book != BookType.KAROBAR ||
            txn.kind != TxnKind.EXPENSE ||
            txn.reserveId != null ||
            txn.transferGroupId != null
        ) {
            throw LinkedEntryEditException()
        }
    }

    private fun mutate(block: suspend () -> Any?) {
        viewModelScope.launch {
            inFlight++
            _state.update { it.copy(busy = true, formSaveError = null) }
            val search = _state.value.search
            val selectedId = selectedCustomerId
            val result = runCatching {
                withContext(ioDispatcher) {
                    block()
                    load(search, selectedId)
                }
            }
            result.onSuccess { loaded ->
                _state.update { current ->
                    val selectionMatches = selectedId == selectedCustomerId
                    current.copy(
                        loading = false,
                        summary = loaded.summary,
                        customers = loaded.customers,
                        accounts = loaded.accounts,
                        expenseCategories = loaded.expenseCategories,
                        transactions = loaded.transactions,
                        selectedCustomer = if (selectionMatches) loaded.selectedCustomer else current.selectedCustomer,
                        selectedCustomerLedger = if (selectionMatches) {
                            loaded.selectedCustomerLedger
                        } else {
                            current.selectedCustomerLedger
                        },
                        error = null,
                        info = UiTextKey.SAVED,
                        formSaveToken = current.formSaveToken + 1,
                        formSaveError = null,
                    )
                }
            }.onFailure { error ->
                if (error is CancellationException) throw error
                val message = mapError(error)
                _state.update {
                    it.copy(
                        error = message,
                        info = null,
                        formSaveError = message,
                        formSaveErrorToken = it.formSaveErrorToken + 1,
                    )
                }
            }
            inFlight--
            _state.update { it.copy(busy = inFlight > 0) }
        }
    }

    private suspend fun load(search: String, selectedId: String?): Loaded {
        val summary = karobar.summary(clock.millis())
        val customers = karobar.customers()
        val accounts = ledger.accountBalances(BookType.KAROBAR)
        val expenseCategories = taxonomy.categories(BookType.KAROBAR, CategoryKind.BUSINESS_EXPENSE)
        val transactions = ledger.transactions(BookType.KAROBAR, search = search)
        val selected = selectedId?.let { id -> customers.firstOrNull { it.customer.id == id } }
        val selectedLedger = if (selected != null) karobar.customerLedger(selected.customer.id) else emptyList()
        return Loaded(
            summary = summary,
            customers = customers,
            accounts = accounts,
            expenseCategories = expenseCategories,
            transactions = transactions,
            selectedCustomer = selected,
            selectedCustomerLedger = selectedLedger,
        )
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
        val summary: KarobarSummary,
        val customers: List<CustomerBalance>,
        val accounts: List<AccountBalance>,
        val expenseCategories: List<CategoryEntity>,
        val transactions: List<LedgerTransactionEntity>,
        val selectedCustomer: CustomerBalance?,
        val selectedCustomerLedger: List<LedgerTransactionEntity>,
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
