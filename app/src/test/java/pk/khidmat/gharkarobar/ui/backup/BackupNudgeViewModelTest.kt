package pk.khidmat.gharkarobar.ui.backup

import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import pk.khidmat.gharkarobar.data.local.AppDatabase
import pk.khidmat.gharkarobar.data.local.DatabaseFactory
import pk.khidmat.gharkarobar.data.prefs.SettingsRepository
import pk.khidmat.gharkarobar.data.repository.LedgerRepository
import pk.khidmat.gharkarobar.domain.model.AccountKind
import pk.khidmat.gharkarobar.domain.model.AppLanguage
import pk.khidmat.gharkarobar.domain.model.BookType
import pk.khidmat.gharkarobar.domain.model.UserMode
import pk.khidmat.gharkarobar.domain.money.Money
import pk.khidmat.gharkarobar.testing.MainDispatcherRule
import pk.khidmat.gharkarobar.testing.MutableClock
import pk.khidmat.gharkarobar.testing.testSettingsRepository

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class BackupNudgeViewModelTest {
    @get:Rule val main = MainDispatcherRule()
    @get:Rule val tempFolder = TemporaryFolder()
    private lateinit var db: AppDatabase
    private lateinit var settings: SettingsRepository
    private lateinit var ledger: LedgerRepository
    private lateinit var gharAccountId: String
    private lateinit var karobarAccountId: String
    private val clock = MutableClock(1_800_000_000_000L)

    @Before fun setUp() = runBlocking {
        db = DatabaseFactory.createInMemory(ApplicationProvider.getApplicationContext())
        settings = testSettingsRepository(tempFolder)
        settings.completeOnboarding(AppLanguage.ENGLISH, UserMode.BOTH)
        ledger = LedgerRepository(db, clock = clock)
        gharAccountId = ledger.createAccount(BookType.GHAR, "Cash", AccountKind.CASH, Money(10_000))
        karobarAccountId = ledger.createAccount(BookType.KAROBAR, "Shop Cash", AccountKind.CASH, Money(10_000))
    }

    @After fun tearDown() {
        db.close()
    }

    private suspend fun addEntry(book: BookType) {
        val accountId = if (book == BookType.GHAR) gharAccountId else karobarAccountId
        ledger.recordIncome(book, accountId, Money(100), note = "entry")
    }

    private fun newVm() = BackupNudgeViewModel(settings, ledger, clock).also { it.start() }

    @Test fun `start shows nothing below three entries`() = runTest(main.dispatcher) {
        val vm = newVm()
        advanceUntilIdle()
        assertNull(vm.state.value)
        addEntry(BookType.GHAR)
        addEntry(BookType.KAROBAR)
        vm.refresh()
        advanceUntilIdle()
        assertNull(vm.state.value)
    }

    @Test fun `three entries across both books prompt first backup and dismiss records marker`() = runTest(main.dispatcher) {
        addEntry(BookType.GHAR)
        addEntry(BookType.GHAR)
        addEntry(BookType.KAROBAR)
        val vm = newVm()
        advanceUntilIdle()
        assertEquals(BackupNudgeKind.FIRST_BACKUP, vm.state.value)

        vm.dismiss()
        advanceUntilIdle()
        assertNull(vm.state.value)
        assertEquals(clock.millis(), settings.settings.first().lastBackupReminderAtEpochMillis)

        vm.refresh()
        advanceUntilIdle()
        assertNull(vm.state.value)
    }

    @Test fun `settings change triggers refresh and enabled backup without success reminds`() = runTest(main.dispatcher) {
        val vm = newVm()
        advanceUntilIdle()
        assertNull(vm.state.value)

        runBlocking { settings.enableBackup("ali@example.com") }
        advanceUntilIdle()
        assertEquals(BackupNudgeKind.REMINDER, vm.state.value)
    }

    @Test fun `dismissing reminder records cooldown and allows prompting after 24 hours`() = runTest(main.dispatcher) {
        runBlocking { settings.enableBackup("ali@example.com") }
        val vm = newVm()
        advanceUntilIdle()
        assertEquals(BackupNudgeKind.REMINDER, vm.state.value)

        clock.nowMillis += 60_000L
        vm.dismiss()
        advanceUntilIdle()
        assertNull(vm.state.value)
        assertEquals(clock.millis(), settings.settings.first().lastBackupReminderAtEpochMillis)

        vm.refresh()
        advanceUntilIdle()
        assertNull(vm.state.value)

        clock.nowMillis += 24L * 60L * 60L * 1000L
        vm.refresh()
        advanceUntilIdle()
        assertEquals(BackupNudgeKind.REMINDER, vm.state.value)
    }

    @Test fun `successful backup within seven days clears the reminder`() = runTest(main.dispatcher) {
        runBlocking {
            settings.enableBackup("ali@example.com")
            settings.recordBackupSuccess(clock.millis())
        }
        val vm = newVm()
        advanceUntilIdle()
        assertNull(vm.state.value)

        clock.nowMillis += 8L * 24L * 60L * 60L * 1000L
        vm.refresh()
        advanceUntilIdle()
        assertEquals(BackupNudgeKind.REMINDER, vm.state.value)
    }
}
