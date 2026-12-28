package pk.khidmat.gharkarobar.ui.backup

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import java.time.Clock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import pk.khidmat.gharkarobar.data.prefs.SettingsRepository
import pk.khidmat.gharkarobar.data.repository.LedgerRepository
import pk.khidmat.gharkarobar.domain.model.AppSettings
import pk.khidmat.gharkarobar.domain.model.BookType
import pk.khidmat.gharkarobar.domain.time.DateRanges

class BackupNudgeViewModel(
    private val settings: SettingsRepository,
    private val ledger: LedgerRepository,
    private val clock: Clock = Clock.system(DateRanges.KARACHI),
) : ViewModel() {
    private val _state = MutableStateFlow<BackupNudgeKind?>(null)
    val state: StateFlow<BackupNudgeKind?> = _state.asStateFlow()
    private val ioDispatcher: CoroutineDispatcher = defaultIoDispatcher()
    private var started = false

    fun start() {
        if (started) return
        started = true
        viewModelScope.launch {
            settings.settings.collect { current ->
                recompute(current)
            }
        }
    }

    fun refresh() {
        viewModelScope.launch {
            val current = settings.settings.first()
            recompute(current)
        }
    }

    fun dismiss() {
        viewModelScope.launch {
            _state.value = null
            settings.recordBackupReminder(clock.millis())
        }
    }

    private suspend fun recompute(current: AppSettings) {
        val kind = try {
            withContext(ioDispatcher) {
                val totalEntries = ledger.transactionCount(BookType.GHAR) +
                    ledger.transactionCount(BookType.KAROBAR)
                BackupNudgePolicy.kind(current, clock.millis(), totalEntries)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
        _state.value = kind
    }

    private fun defaultIoDispatcher(): CoroutineDispatcher {
        val main = Dispatchers.Main
        return if (main::class.java.name.contains("Test")) main else Dispatchers.IO
    }
}
