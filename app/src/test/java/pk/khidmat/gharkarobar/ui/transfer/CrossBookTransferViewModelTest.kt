package pk.khidmat.gharkarobar.ui.transfer

import androidx.test.core.app.ApplicationProvider
import java.time.Clock
import java.time.Instant
import java.time.YearMonth
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import pk.khidmat.gharkarobar.data.local.AppDatabase
import pk.khidmat.gharkarobar.data.local.DatabaseFactory
import pk.khidmat.gharkarobar.data.repository.KarobarRepository
import pk.khidmat.gharkarobar.data.repository.LedgerRepository
import pk.khidmat.gharkarobar.data.repository.ReportRepository
import pk.khidmat.gharkarobar.domain.model.AccountKind
import pk.khidmat.gharkarobar.domain.model.BookType
import pk.khidmat.gharkarobar.domain.money.Money
import pk.khidmat.gharkarobar.domain.time.DateRanges.KARACHI
import pk.khidmat.gharkarobar.testing.MainDispatcherRule
import pk.khidmat.gharkarobar.ui.i18n.UiTextKey

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class CrossBookTransferViewModelTest {
    @get:Rule val main = MainDispatcherRule()
    private lateinit var db: AppDatabase
    private lateinit var ledger: LedgerRepository
    private lateinit var reports: ReportRepository
    private lateinit var vm: CrossBookTransferViewModel
    private lateinit var gharAccount: String
    private lateinit var karobarAccount: String
    private val fixedClock = Clock.fixed(Instant.parse("2026-12-28T10:00:00Z"), KARACHI)

    @Before fun setUp() {
        db = DatabaseFactory.createInMemory(ApplicationProvider.getApplicationContext())
        ledger = LedgerRepository(db, clock = fixedClock)
        reports = ReportRepository(db, KarobarRepository(db, ledger, clock = fixedClock))
        runBlocking {
            gharAccount = ledger.createAccount(BookType.GHAR, "Ghar Cash", AccountKind.CASH, Money(100_000))
            karobarAccount = ledger.createAccount(BookType.KAROBAR, "Karobar Cash", AccountKind.CASH, Money(50_000))
        }
        vm = CrossBookTransferViewModel(ledger, fixedClock)
    }

    @After fun tearDown() { db.close() }

    @Test fun `karobar to ghar changes both balances but creates no income or expense`() = runTest(main.dispatcher) {
        vm.load(); advanceUntilIdle()
        vm.transfer(TransferDirection.KAROBAR_TO_GHAR, karobarAccount, gharAccount, Money(20_000), "Ghar ke liye")
        advanceUntilIdle()

        assertEquals(Money(120_000), ledger.accountBalances(BookType.GHAR).single().balance)
        assertEquals(Money(30_000), ledger.accountBalances(BookType.KAROBAR).single().balance)
        assertEquals(Money(0), reports.gharMonth(YearMonth.of(2026, 12)).income)
        assertEquals(Money(0), reports.gharMonth(YearMonth.of(2026, 12)).expenses)
        val rows = ledger.transactions(BookType.GHAR) + ledger.transactions(BookType.KAROBAR)
        assertEquals(2, rows.size)
        assertEquals(1, rows.mapNotNull { it.transferGroupId }.distinct().size)
        assertNull(vm.state.value.error)
    }

    @Test fun `transfer above source balance is rejected without partial writes`() = runTest(main.dispatcher) {
        vm.load(); advanceUntilIdle()
        vm.transfer(TransferDirection.GHAR_TO_KAROBAR, gharAccount, karobarAccount, Money(100_001), null)
        advanceUntilIdle()

        assertEquals(UiTextKey.NOT_ENOUGH_IN_ACCOUNT, vm.state.value.error)
        assertEquals(Money(100_000), ledger.accountBalances(BookType.GHAR).single().balance)
        assertEquals(Money(50_000), ledger.accountBalances(BookType.KAROBAR).single().balance)
        assertTrue(ledger.transactions(BookType.GHAR).isEmpty())
        assertTrue(ledger.transactions(BookType.KAROBAR).isEmpty())
    }

    @Test fun `editing and deleting a transfer changes both linked rows`() = runTest(main.dispatcher) {
        vm.load(); advanceUntilIdle()
        vm.transfer(TransferDirection.KAROBAR_TO_GHAR, karobarAccount, gharAccount, Money(20_000), "Ghar ke liye")
        advanceUntilIdle()
        val groupId = ledger.transactions(BookType.GHAR).single().transferGroupId!!
        vm.beginEdit(TransferEditor(groupId, TransferDirection.KAROBAR_TO_GHAR, Money(20_000), "Ghar ke liye"))
        vm.updateEditing(Money(25_000), "Updated")
        advanceUntilIdle()
        assertEquals(Money(125_000), ledger.accountBalances(BookType.GHAR).single().balance)
        assertEquals(Money(25_000), ledger.accountBalances(BookType.KAROBAR).single().balance)
        assertEquals(setOf(25_000L), (ledger.transactions(BookType.GHAR) + ledger.transactions(BookType.KAROBAR)).map { it.amountPaisa }.toSet())

        vm.beginEdit(TransferEditor(groupId, TransferDirection.KAROBAR_TO_GHAR, Money(25_000), "Updated"))
        vm.deleteEditing()
        advanceUntilIdle()
        assertEquals(Money(100_000), ledger.accountBalances(BookType.GHAR).single().balance)
        assertEquals(Money(50_000), ledger.accountBalances(BookType.KAROBAR).single().balance)
        assertTrue(ledger.transactions(BookType.GHAR).isEmpty())
        assertTrue(ledger.transactions(BookType.KAROBAR).isEmpty())
        assertNull(vm.state.value.error)
    }

    @Test fun `edit above available source balance is rejected without partial writes`() = runTest(main.dispatcher) {
        vm.load(); advanceUntilIdle()
        vm.transfer(TransferDirection.KAROBAR_TO_GHAR, karobarAccount, gharAccount, Money(20_000), "Ghar ke liye")
        advanceUntilIdle()
        val groupId = ledger.transactions(BookType.GHAR).single().transferGroupId!!
        vm.beginEdit(TransferEditor(groupId, TransferDirection.KAROBAR_TO_GHAR, Money(20_000), "Ghar ke liye"))
        vm.updateEditing(Money(50_001), "Too much")
        advanceUntilIdle()

        assertEquals(UiTextKey.NOT_ENOUGH_IN_ACCOUNT, vm.state.value.error)
        assertEquals(Money(120_000), ledger.accountBalances(BookType.GHAR).single().balance)
        assertEquals(Money(30_000), ledger.accountBalances(BookType.KAROBAR).single().balance)
        val rows = ledger.transactions(BookType.GHAR) + ledger.transactions(BookType.KAROBAR)
        assertEquals(setOf(20_000L), rows.map { it.amountPaisa }.toSet())
        assertEquals(setOf("Ghar ke liye"), rows.map { it.note }.toSet())
        assertNotNull(vm.state.value.editing)
    }

    @Test fun `transfer rejects accounts that do not match the chosen direction`() = runTest(main.dispatcher) {
        vm.load(); advanceUntilIdle()
        vm.transfer(TransferDirection.KAROBAR_TO_GHAR, gharAccount, karobarAccount, Money(10_000), null)
        advanceUntilIdle()

        assertEquals(UiTextKey.SOMETHING_WENT_WRONG, vm.state.value.error)
        assertEquals(Money(100_000), ledger.accountBalances(BookType.GHAR).single().balance)
        assertEquals(Money(50_000), ledger.accountBalances(BookType.KAROBAR).single().balance)
        assertTrue(ledger.transactions(BookType.GHAR).isEmpty())
        assertTrue(ledger.transactions(BookType.KAROBAR).isEmpty())
    }

    @Test fun `zero transfer amount maps to invalid amount and writes nothing`() = runTest(main.dispatcher) {
        vm.load(); advanceUntilIdle()
        vm.transfer(TransferDirection.GHAR_TO_KAROBAR, gharAccount, karobarAccount, Money(0), null)
        advanceUntilIdle()

        assertEquals(UiTextKey.INVALID_AMOUNT, vm.state.value.error)
        assertTrue(ledger.transactions(BookType.GHAR).isEmpty())
        assertTrue(ledger.transactions(BookType.KAROBAR).isEmpty())
    }

    @Test fun `successful transfer reloads state balances and stays out of karobar report totals`() = runTest(main.dispatcher) {
        vm.load(); advanceUntilIdle()
        vm.transfer(TransferDirection.KAROBAR_TO_GHAR, karobarAccount, gharAccount, Money(20_000), null)
        advanceUntilIdle()

        assertEquals(Money(120_000), vm.state.value.gharAccounts.single().balance)
        assertEquals(Money(30_000), vm.state.value.karobarAccounts.single().balance)
        assertEquals(UiTextKey.TRANSFER_SAVED, vm.state.value.info)
        assertNull(vm.state.value.error)

        val report = reports.karobarMonth(YearMonth.of(2026, 12))
        assertEquals(Money(0), report.sales)
        assertEquals(Money(0), report.cashReceived)
        assertEquals(Money(0), report.expenses)
        assertEquals(Money(0), report.outstandingUdhaar)
    }

    @Test fun `double tap transfer while saving writes only one linked pair`() = runTest(main.dispatcher) {
        vm.load(); advanceUntilIdle()

        vm.transfer(TransferDirection.KAROBAR_TO_GHAR, karobarAccount, gharAccount, Money(20_000), "First tap")
        assertTrue(vm.state.value.saving)
        vm.transfer(TransferDirection.KAROBAR_TO_GHAR, karobarAccount, gharAccount, Money(20_000), "Second tap")
        assertTrue(vm.state.value.saving)
        advanceUntilIdle()

        val rows = ledger.transactions(BookType.GHAR) + ledger.transactions(BookType.KAROBAR)
        assertEquals(2, rows.size)
        assertEquals(1, rows.mapNotNull { it.transferGroupId }.distinct().size)
        assertEquals(setOf(20_000L), rows.map { it.amountPaisa }.toSet())
        assertEquals(setOf("First tap"), rows.map { it.note }.toSet())
        assertEquals(Money(120_000), ledger.accountBalances(BookType.GHAR).single().balance)
        assertEquals(Money(30_000), ledger.accountBalances(BookType.KAROBAR).single().balance)
        assertFalse(vm.state.value.saving)
        assertNull(vm.state.value.error)
    }

    @Test fun `double tap edit while saving updates only once and ignores stale second call`() = runTest(main.dispatcher) {
        vm.load(); advanceUntilIdle()
        vm.transfer(TransferDirection.KAROBAR_TO_GHAR, karobarAccount, gharAccount, Money(20_000), "Ghar ke liye")
        advanceUntilIdle()
        val groupId = ledger.transactions(BookType.GHAR).single().transferGroupId!!
        vm.beginEdit(TransferEditor(groupId, TransferDirection.KAROBAR_TO_GHAR, Money(20_000), "Ghar ke liye"))

        vm.updateEditing(Money(25_000), "First edit")
        assertTrue(vm.state.value.saving)
        vm.updateEditing(Money(50_001), "Ignored edit")
        assertTrue(vm.state.value.saving)
        advanceUntilIdle()

        val rows = ledger.transactions(BookType.GHAR) + ledger.transactions(BookType.KAROBAR)
        assertEquals(2, rows.size)
        assertEquals(setOf(25_000L), rows.map { it.amountPaisa }.toSet())
        assertEquals(setOf("First edit"), rows.map { it.note }.toSet())
        assertEquals(Money(125_000), ledger.accountBalances(BookType.GHAR).single().balance)
        assertEquals(Money(25_000), ledger.accountBalances(BookType.KAROBAR).single().balance)
        assertFalse(vm.state.value.saving)
        assertNull(vm.state.value.error)
    }

    @Test fun `double tap delete while saving removes linked pair once without second error`() = runTest(main.dispatcher) {
        vm.load(); advanceUntilIdle()
        vm.transfer(TransferDirection.KAROBAR_TO_GHAR, karobarAccount, gharAccount, Money(20_000), "Ghar ke liye")
        advanceUntilIdle()
        val groupId = ledger.transactions(BookType.GHAR).single().transferGroupId!!
        vm.beginEdit(TransferEditor(groupId, TransferDirection.KAROBAR_TO_GHAR, Money(20_000), "Ghar ke liye"))

        vm.deleteEditing()
        assertTrue(vm.state.value.saving)
        vm.deleteEditing()
        assertTrue(vm.state.value.saving)
        advanceUntilIdle()

        assertTrue(ledger.transactions(BookType.GHAR).isEmpty())
        assertTrue(ledger.transactions(BookType.KAROBAR).isEmpty())
        assertEquals(Money(100_000), ledger.accountBalances(BookType.GHAR).single().balance)
        assertEquals(Money(50_000), ledger.accountBalances(BookType.KAROBAR).single().balance)
        assertFalse(vm.state.value.saving)
        assertNull(vm.state.value.error)
        assertEquals(UiTextKey.TRANSFER_DELETED, vm.state.value.info)
    }
}
