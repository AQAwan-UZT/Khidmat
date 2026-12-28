package pk.khidmat.gharkarobar.ui.reports

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import java.time.Clock
import java.time.YearMonth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import pk.khidmat.gharkarobar.data.repository.GharReport
import pk.khidmat.gharkarobar.data.repository.KarobarReport
import pk.khidmat.gharkarobar.data.repository.ReportRepository
import pk.khidmat.gharkarobar.domain.model.BookType
import pk.khidmat.gharkarobar.domain.time.DateRanges.KARACHI
import pk.khidmat.gharkarobar.ui.i18n.UiTextKey

data class ReportsUiState(
    val book: BookType = BookType.GHAR,
    val month: YearMonth = YearMonth.now(KARACHI),
    val ghar: GharReport? = null,
    val karobar: KarobarReport? = null,
    val loading: Boolean = true,
    val error: UiTextKey? = null,
)

class ReportsViewModel(
    private val reports: ReportRepository,
    private val clock: Clock = Clock.system(KARACHI),
) : ViewModel() {

    private val _state = MutableStateFlow(ReportsUiState(month = YearMonth.now(clock)))
    val state: StateFlow<ReportsUiState> = _state.asStateFlow()
    private val ioDispatcher: CoroutineDispatcher = defaultIoDispatcher()
    private var loadToken = 0

    fun load(book: BookType, month: YearMonth = YearMonth.now(clock)) {
        val token = ++loadToken
        _state.update {
            it.copy(
                book = book,
                month = month,
                ghar = if (book == BookType.GHAR) null else it.ghar,
                karobar = if (book == BookType.KAROBAR) null else it.karobar,
                loading = true,
                error = null,
            )
        }
        viewModelScope.launch {
            val result = runCatching {
                withContext(ioDispatcher) {
                    when (book) {
                        BookType.GHAR -> LoadedReports(ghar = reports.gharMonth(month), karobar = null)
                        BookType.KAROBAR -> LoadedReports(ghar = null, karobar = reports.karobarMonth(month))
                    }
                }
            }
            result.onSuccess { loaded ->
                if (token != loadToken) return@onSuccess
                _state.update {
                    it.copy(
                        book = book,
                        month = month,
                        ghar = loaded.ghar,
                        karobar = loaded.karobar,
                        loading = false,
                        error = null,
                    )
                }
            }.onFailure { error ->
                if (error is CancellationException) throw error
                if (token != loadToken) return@onFailure
                _state.update {
                    it.copy(
                        loading = false,
                        error = UiTextKey.SOMETHING_WENT_WRONG,
                    )
                }
            }
        }
    }

    fun selectBook(book: BookType) {
        load(book, _state.value.month)
    }

    fun previousMonth() {
        load(_state.value.book, _state.value.month.minusMonths(1))
    }

    fun nextMonth() {
        val currentMonth = YearMonth.now(clock)
        val selected = _state.value.month
        val next = selected.plusMonths(1)
        if (next > currentMonth) return
        load(_state.value.book, next)
    }

    private data class LoadedReports(
        val ghar: GharReport?,
        val karobar: KarobarReport?,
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
