package pk.khidmat.gharkarobar.ui.transfer

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import java.time.Clock
import java.time.ZoneId
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import pk.khidmat.gharkarobar.data.repository.AccountBalance
import pk.khidmat.gharkarobar.data.repository.LedgerRepository
import pk.khidmat.gharkarobar.domain.model.BookType
import pk.khidmat.gharkarobar.domain.model.InsufficientAccountBalanceException
import pk.khidmat.gharkarobar.domain.model.InvalidAmountException
import pk.khidmat.gharkarobar.domain.money.Money
import pk.khidmat.gharkarobar.ui.i18n.UiTextKey

enum class TransferDirection { KAROBAR_TO_GHAR, GHAR_TO_KAROBAR }

internal fun TransferDirection.sourceBook(): BookType = when (this) {
    TransferDirection.KAROBAR_TO_GHAR -> BookType.KAROBAR
    TransferDirection.GHAR_TO_KAROBAR -> BookType.GHAR
}

internal fun TransferDirection.destinationBook(): BookType = when (this) {
    TransferDirection.KAROBAR_TO_GHAR -> BookType.GHAR
    TransferDirection.GHAR_TO_KAROBAR -> BookType.KAROBAR
}

data class TransferEditor(
    val groupId: String,
    val direction: TransferDirection,
    val amount: Money,
    val note: String?,
)

data class CrossBookTransferUiState(
    val loading: Boolean = true,
    val gharAccounts: List<AccountBalance> = emptyList(),
    val karobarAccounts: List<AccountBalance> = emptyList(),
    val editing: TransferEditor? = null,
    val error: UiTextKey? = null,
    val info: UiTextKey? = null,
    val saving: Boolean = false,
)

class CrossBookTransferViewModel(
    private val ledger: LedgerRepository,
    private val clock: Clock = Clock.system(KARACHI),
) : ViewModel() {

    private val _state = MutableStateFlow(CrossBookTransferUiState())
    val state: StateFlow<CrossBookTransferUiState> = _state.asStateFlow()
    private val ioDispatcher: CoroutineDispatcher = defaultIoDispatcher()
    private val writeInFlight = AtomicBoolean(false)

    fun load() {
        _state.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            val result = runCatching {
                withContext(ioDispatcher) { loadAccounts() }
            }
            result.onSuccess { loaded ->
                _state.update {
                    it.copy(
                        loading = false,
                        gharAccounts = loaded.ghar,
                        karobarAccounts = loaded.karobar,
                        error = null,
                    )
                }
            }.onFailure { error ->
                if (error is CancellationException) throw error
                _state.update { it.copy(loading = false, error = mapError(error)) }
            }
        }
    }

    fun transfer(
        direction: TransferDirection,
        fromAccountId: String,
        toAccountId: String,
        amount: Money,
        note: String?,
        atMillis: Long = clock.millis(),
    ) {
        if (!beginWrite()) return
        viewModelScope.launch {
            val result = runCatching {
                withContext(ioDispatcher) {
                    val accounts = allAccounts()
                    val from = accounts.firstOrNull { it.account.id == fromAccountId }
                    val to = accounts.firstOrNull { it.account.id == toAccountId }
                    if (
                        from == null ||
                        to == null ||
                        fromAccountId == toAccountId ||
                        from.account.book != direction.sourceBook() ||
                        to.account.book != direction.destinationBook()
                    ) {
                        throw IllegalArgumentException("Transfer accounts do not match direction")
                    }
                    ledger.recordCrossBookTransfer(fromAccountId, toAccountId, amount, note, atMillis)
                    loadAccounts()
                }
            }
            result.onSuccess { loaded ->
                _state.update {
                    it.copy(
                        loading = false,
                        gharAccounts = loaded.ghar,
                        karobarAccounts = loaded.karobar,
                        editing = null,
                        error = null,
                        info = UiTextKey.TRANSFER_SAVED,
                        saving = false,
                    )
                }
                writeInFlight.set(false)
            }.onFailure { error ->
                _state.update { it.copy(error = mapError(error), info = null, saving = false) }
                writeInFlight.set(false)
                if (error is CancellationException) throw error
            }
        }
    }

    fun beginEdit(editor: TransferEditor) {
        _state.update { it.copy(editing = editor, error = null, info = null) }
    }

    fun updateEditing(amount: Money, note: String?) {
        val editor = _state.value.editing ?: return
        if (!beginWrite()) return
        viewModelScope.launch {
            val result = runCatching {
                withContext(ioDispatcher) {
                    ledger.updateTransfer(editor.groupId, amount, note)
                    loadAccounts()
                }
            }
            result.onSuccess { loaded ->
                _state.update {
                    it.copy(
                        loading = false,
                        gharAccounts = loaded.ghar,
                        karobarAccounts = loaded.karobar,
                        editing = null,
                        error = null,
                        info = UiTextKey.TRANSFER_SAVED,
                        saving = false,
                    )
                }
                writeInFlight.set(false)
            }.onFailure { error ->
                _state.update { it.copy(error = mapError(error), info = null, saving = false) }
                writeInFlight.set(false)
                if (error is CancellationException) throw error
            }
        }
    }

    fun deleteEditing() {
        val editor = _state.value.editing ?: return
        if (!beginWrite()) return
        viewModelScope.launch {
            val result = runCatching {
                withContext(ioDispatcher) {
                    ledger.deleteTransfer(editor.groupId)
                    loadAccounts()
                }
            }
            result.onSuccess { loaded ->
                _state.update {
                    it.copy(
                        loading = false,
                        gharAccounts = loaded.ghar,
                        karobarAccounts = loaded.karobar,
                        editing = null,
                        error = null,
                        info = UiTextKey.TRANSFER_DELETED,
                        saving = false,
                    )
                }
                writeInFlight.set(false)
            }.onFailure { error ->
                _state.update { it.copy(error = mapError(error), info = null, saving = false) }
                writeInFlight.set(false)
                if (error is CancellationException) throw error
            }
        }
    }

    fun cancelEdit() {
        _state.update { it.copy(editing = null, error = null) }
    }

    fun consumeMessage() {
        _state.update { it.copy(error = null, info = null) }
    }

    private fun beginWrite(): Boolean {
        if (!writeInFlight.compareAndSet(false, true)) return false
        _state.update { it.copy(saving = true, error = null, info = null) }
        return true
    }

    private suspend fun loadAccounts(): LoadedAccounts {
        val ghar = ledger.accountBalances(BookType.GHAR)
        val karobar = ledger.accountBalances(BookType.KAROBAR)
        return LoadedAccounts(ghar = ghar, karobar = karobar)
    }

    private suspend fun allAccounts(): List<AccountBalance> =
        ledger.accountBalances(BookType.GHAR) + ledger.accountBalances(BookType.KAROBAR)

    private fun mapError(error: Throwable): UiTextKey {
        val cause = error.cause ?: error
        return when (error) {
            is InvalidAmountException -> UiTextKey.INVALID_AMOUNT
            is InsufficientAccountBalanceException -> UiTextKey.NOT_ENOUGH_IN_ACCOUNT
            else -> when (cause) {
                is InvalidAmountException -> UiTextKey.INVALID_AMOUNT
                is InsufficientAccountBalanceException -> UiTextKey.NOT_ENOUGH_IN_ACCOUNT
                else -> UiTextKey.SOMETHING_WENT_WRONG
            }
        }
    }

    private data class LoadedAccounts(
        val ghar: List<AccountBalance>,
        val karobar: List<AccountBalance>,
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
