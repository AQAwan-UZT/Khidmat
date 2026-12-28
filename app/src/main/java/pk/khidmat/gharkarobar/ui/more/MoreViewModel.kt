package pk.khidmat.gharkarobar.ui.more

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean
import pk.khidmat.gharkarobar.data.local.CategoryEntity
import pk.khidmat.gharkarobar.data.local.ContactEntity
import pk.khidmat.gharkarobar.data.prefs.SettingsRepository
import pk.khidmat.gharkarobar.data.reminders.BillReminderScheduler
import pk.khidmat.gharkarobar.data.repository.AccountBalance
import pk.khidmat.gharkarobar.data.repository.LedgerRepository
import pk.khidmat.gharkarobar.data.repository.TaxonomyRepository
import pk.khidmat.gharkarobar.domain.model.AccountKind
import pk.khidmat.gharkarobar.domain.model.AppLanguage
import pk.khidmat.gharkarobar.domain.model.AppSettings
import pk.khidmat.gharkarobar.domain.model.BookType
import pk.khidmat.gharkarobar.domain.model.CategoryKind
import pk.khidmat.gharkarobar.domain.model.InvalidAmountException
import pk.khidmat.gharkarobar.domain.model.ItemInUseException
import pk.khidmat.gharkarobar.domain.model.SystemItemException
import pk.khidmat.gharkarobar.domain.model.UserMode
import pk.khidmat.gharkarobar.domain.money.Money
import pk.khidmat.gharkarobar.ui.i18n.UiTextKey

data class MoreUiState(
    val settings: AppSettings = AppSettings(),
    val gharAccounts: List<AccountBalance> = emptyList(),
    val karobarAccounts: List<AccountBalance> = emptyList(),
    val gharExpenseCategories: List<CategoryEntity> = emptyList(),
    val gharIncomeCategories: List<CategoryEntity> = emptyList(),
    val karobarExpenseCategories: List<CategoryEntity> = emptyList(),
    val familyMembers: List<ContactEntity> = emptyList(),
    val error: UiTextKey? = null,
    val info: UiTextKey? = null,
    // Monotonic token incremented after every successful mutation so forms and
    // dialogs can close on each success even while `info` remains SAVED.
    val successToken: Long = 0L,
)

private enum class Reload { TAXONOMY, ACCOUNTS, ALL, NONE }

class MoreViewModel(
    private val settings: SettingsRepository,
    private val taxonomy: TaxonomyRepository,
    private val ledger: LedgerRepository,
    private val reminders: BillReminderScheduler? = null,
) : ViewModel() {

    private val _state = MutableStateFlow(MoreUiState())
    val state: StateFlow<MoreUiState> = _state.asStateFlow()
    private val ioDispatcher: CoroutineDispatcher = defaultIoDispatcher()
    private val mutationInFlight = AtomicBoolean(false)
    private var started = false

    fun start() {
        if (started) return
        started = true
        viewModelScope.launch {
            settings.settings.collect { current ->
                _state.update { it.copy(settings = current) }
            }
        }
        refreshTaxonomy()
        refreshAccounts()
    }

    fun refreshTaxonomy() {
        viewModelScope.launch {
            val result = runCatching {
                withContext(ioDispatcher) { loadTaxonomy() }
            }
            result.onSuccess { loaded ->
                _state.update {
                    it.copy(
                        gharExpenseCategories = loaded.gharExpense,
                        gharIncomeCategories = loaded.gharIncome,
                        karobarExpenseCategories = loaded.karobarExpense,
                        familyMembers = loaded.family,
                    )
                }
            }.onFailure { error ->
                if (error is CancellationException) throw error
                _state.update { it.copy(error = mapError(error)) }
            }
        }
    }

    fun refreshAccounts() {
        viewModelScope.launch {
            val result = runCatching {
                withContext(ioDispatcher) { loadAccounts() }
            }
            result.onSuccess { loaded ->
                _state.update {
                    it.copy(
                        gharAccounts = loaded.ghar,
                        karobarAccounts = loaded.karobar,
                    )
                }
            }.onFailure { error ->
                if (error is CancellationException) throw error
                _state.update { it.copy(error = mapError(error)) }
            }
        }
    }

    fun setLanguage(language: AppLanguage) = writeSettings {
        settings.setLanguage(language)
    }

    fun setMode(mode: UserMode) = writeSettings {
        settings.setMode(mode)
    }

    fun setBillRemindersEnabled(enabled: Boolean) {
        viewModelScope.launch {
            val result = runCatching {
                withContext(ioDispatcher) {
                    settings.setBillRemindersEnabled(enabled)
                    try {
                        reminders?.rescheduleAll()
                    } catch (error: CancellationException) {
                        throw error
                    } catch (_: Exception) {
                        // The preference is saved; a scheduling hiccup must not undo it.
                    }
                }
            }
            result.onSuccess {
                _state.update { current -> current.copy(error = null) }
            }.onFailure { error ->
                if (error is CancellationException) throw error
                _state.update { it.copy(error = mapError(error), info = null) }
            }
        }
    }

    fun showNotificationPermissionNeeded() {
        _state.update {
            it.copy(error = UiTextKey.NOTIFICATION_PERMISSION_NEEDED, info = null)
        }
    }

    fun addAccount(book: BookType, name: String, kind: AccountKind, openingBalance: Money) =
        mutate(Reload.ACCOUNTS) {
            if (name.isBlank()) throw NameRequiredException()
            if (openingBalance.paisa < 0L) throw InvalidAmountException()
            ledger.createAccount(book, name, kind, openingBalance)
        }

    fun addCategory(book: BookType, kind: CategoryKind, name: String, iconKey: String = "other") =
        mutate(Reload.TAXONOMY) {
            if (name.isBlank()) throw NameRequiredException()
            taxonomy.createCategory(book, kind, name, iconKey)
        }

    fun renameCategory(id: String, name: String) = mutate(Reload.TAXONOMY) {
        if (name.isBlank()) throw NameRequiredException()
        taxonomy.renameCategory(id, name)
    }

    fun archiveCategory(id: String) = mutate(Reload.TAXONOMY) {
        taxonomy.archiveCategory(id)
    }

    fun addFamilyMember(name: String) = mutate(Reload.TAXONOMY) {
        if (name.isBlank()) throw NameRequiredException()
        taxonomy.createFamilyMember(name)
    }

    fun renameContact(id: String, name: String, phone: String? = null) = mutate(Reload.TAXONOMY) {
        if (name.isBlank()) throw NameRequiredException()
        taxonomy.renameContact(id, name, phone)
    }

    fun archiveContact(id: String) = mutate(Reload.TAXONOMY) {
        taxonomy.archiveContact(id)
    }

    fun consumeMessage() {
        _state.update { it.copy(error = null, info = null) }
    }

    private fun writeSettings(block: suspend () -> Unit) {
        viewModelScope.launch {
            val result = runCatching { withContext(ioDispatcher) { block() } }
            result.onSuccess { _state.update { current -> current.copy(error = null) } }
            result.onFailure { error ->
                if (error is CancellationException) throw error
                _state.update { it.copy(error = mapError(error), info = null) }
            }
        }
    }

    private fun mutate(reload: Reload, block: suspend () -> Any?) {
        // Ignore a repeated tap while a write is still running (accounts cannot
        // be deleted, so a duplicate create would be permanent).
        if (!mutationInFlight.compareAndSet(false, true)) return
        viewModelScope.launch {
            try {
                val result = runCatching {
                    withContext(ioDispatcher) {
                        block()
                        when (reload) {
                            Reload.TAXONOMY -> Loaded(taxonomy = loadTaxonomy())
                            Reload.ACCOUNTS -> Loaded(accounts = loadAccounts())
                            Reload.ALL -> Loaded(taxonomy = loadTaxonomy(), accounts = loadAccounts())
                            Reload.NONE -> Loaded()
                        }
                    }
                }
                result.onSuccess { loaded ->
                    _state.update {
                        it.copy(
                            gharExpenseCategories = loaded.taxonomy?.gharExpense ?: it.gharExpenseCategories,
                            gharIncomeCategories = loaded.taxonomy?.gharIncome ?: it.gharIncomeCategories,
                            karobarExpenseCategories = loaded.taxonomy?.karobarExpense ?: it.karobarExpenseCategories,
                            familyMembers = loaded.taxonomy?.family ?: it.familyMembers,
                            gharAccounts = loaded.accounts?.ghar ?: it.gharAccounts,
                            karobarAccounts = loaded.accounts?.karobar ?: it.karobarAccounts,
                            error = null,
                            info = UiTextKey.SAVED,
                            successToken = it.successToken + 1L,
                        )
                    }
                }.onFailure { error ->
                    if (error is CancellationException) throw error
                    _state.update { it.copy(error = mapError(error), info = null) }
                }
            } finally {
                mutationInFlight.set(false)
            }
        }
    }

    private suspend fun loadTaxonomy(): TaxonomyData = TaxonomyData(
        gharExpense = taxonomy.categories(BookType.GHAR, CategoryKind.EXPENSE),
        gharIncome = taxonomy.categories(BookType.GHAR, CategoryKind.INCOME),
        karobarExpense = taxonomy.categories(BookType.KAROBAR, CategoryKind.BUSINESS_EXPENSE),
        family = taxonomy.familyMembers(),
    )

    private suspend fun loadAccounts(): AccountData = AccountData(
        ghar = ledger.accountBalances(BookType.GHAR),
        karobar = ledger.accountBalances(BookType.KAROBAR),
    )

    private fun mapError(error: Throwable): UiTextKey {
        val cause = error.cause ?: error
        return sequenceOf(error, cause, cause.cause)
            .filterNotNull()
            .mapNotNull { throwable ->
                when (throwable) {
                    is NameRequiredException -> UiTextKey.NAME_REQUIRED
                    is InvalidAmountException -> UiTextKey.INVALID_AMOUNT
                    is SystemItemException -> UiTextKey.SYSTEM_ITEM_LOCKED
                    is ItemInUseException -> UiTextKey.ITEM_IN_USE
                    else -> null
                }
            }
            .firstOrNull() ?: UiTextKey.SOMETHING_WENT_WRONG
    }

    private class NameRequiredException : IllegalArgumentException()

    private data class TaxonomyData(
        val gharExpense: List<CategoryEntity> = emptyList(),
        val gharIncome: List<CategoryEntity> = emptyList(),
        val karobarExpense: List<CategoryEntity> = emptyList(),
        val family: List<ContactEntity> = emptyList(),
    )

    private data class AccountData(
        val ghar: List<AccountBalance> = emptyList(),
        val karobar: List<AccountBalance> = emptyList(),
    )

    private data class Loaded(
        val taxonomy: TaxonomyData? = null,
        val accounts: AccountData? = null,
    )

    companion object {
        // Production uses Dispatchers.IO. When a unit test installs a test main
        // dispatcher (e.g. MainDispatcherRule), route the background work through it
        // so virtual-time schedulers can await completion deterministically.
        private fun defaultIoDispatcher(): CoroutineDispatcher {
            val main = Dispatchers.Main
            return if (main::class.java.name.contains("Test")) main else Dispatchers.IO
        }
    }
}
