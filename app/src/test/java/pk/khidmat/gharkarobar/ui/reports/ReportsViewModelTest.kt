package pk.khidmat.gharkarobar.ui.reports

import androidx.test.core.app.ApplicationProvider
import java.time.Clock
import java.time.Instant
import java.time.YearMonth
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import pk.khidmat.gharkarobar.data.local.DatabaseFactory
import pk.khidmat.gharkarobar.data.repository.GharRepository
import pk.khidmat.gharkarobar.data.repository.KarobarRepository
import pk.khidmat.gharkarobar.data.repository.LedgerRepository
import pk.khidmat.gharkarobar.data.repository.ReportRepository
import pk.khidmat.gharkarobar.domain.model.AccountKind
import pk.khidmat.gharkarobar.domain.model.BookType
import pk.khidmat.gharkarobar.domain.money.Money
import pk.khidmat.gharkarobar.domain.time.DateRanges.KARACHI
import pk.khidmat.gharkarobar.testing.MainDispatcherRule

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class ReportsViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    @Test fun `loads the current month and moves to the previous month`() = runTest(main.dispatcher) {
        val db = DatabaseFactory.createInMemory(ApplicationProvider.getApplicationContext())
        val fixed = Clock.fixed(Instant.parse("2026-12-28T10:00:00Z"), KARACHI)
        val ledger = LedgerRepository(db, clock = fixed)
        val ghar = GharRepository(db, ledger, clock = fixed)
        val karobar = KarobarRepository(db, ledger, clock = fixed)
        val cash = ledger.createAccount(BookType.GHAR, "Cash", AccountKind.CASH, Money(0))
        ghar.recordIncome(cash, Money(25_000), atMillis = fixed.millis())
        val vm = ReportsViewModel(ReportRepository(db, karobar), fixed)

        vm.load(BookType.GHAR); advanceUntilIdle()
        assertEquals(YearMonth.of(2026, 12), vm.state.value.month)
        assertEquals(Money(25_000), vm.state.value.ghar?.income)

        vm.previousMonth(); advanceUntilIdle()
        assertEquals(YearMonth.of(2026, 11), vm.state.value.month)
        assertEquals(Money(0), vm.state.value.ghar?.income)
        db.close()
    }

    @Test fun `next month cannot pass the current Karachi month`() = runTest(main.dispatcher) {
        val db = DatabaseFactory.createInMemory(ApplicationProvider.getApplicationContext())
        val fixed = Clock.fixed(Instant.parse("2026-12-28T10:00:00Z"), KARACHI)
        val ledger = LedgerRepository(db, clock = fixed)
        val karobar = KarobarRepository(db, ledger, clock = fixed)
        val vm = ReportsViewModel(ReportRepository(db, karobar), fixed)

        vm.load(BookType.GHAR); advanceUntilIdle()
        vm.nextMonth(); advanceUntilIdle()
        assertEquals(YearMonth.of(2026, 12), vm.state.value.month)

        vm.previousMonth(); advanceUntilIdle()
        assertEquals(YearMonth.of(2026, 11), vm.state.value.month)

        vm.nextMonth(); advanceUntilIdle()
        assertEquals(YearMonth.of(2026, 12), vm.state.value.month)

        vm.nextMonth(); advanceUntilIdle()
        assertEquals(YearMonth.of(2026, 12), vm.state.value.month)
        db.close()
    }

    @Test fun `select book loads karobar monthly report`() = runTest(main.dispatcher) {
        val db = DatabaseFactory.createInMemory(ApplicationProvider.getApplicationContext())
        val fixed = Clock.fixed(Instant.parse("2026-12-28T10:00:00Z"), KARACHI)
        val ledger = LedgerRepository(db, clock = fixed)
        val karobar = KarobarRepository(db, ledger, clock = fixed)
        val cash = ledger.createAccount(BookType.KAROBAR, "Cash", AccountKind.CASH, Money(0))
        val ali = karobar.createCustomer("Ali", Money(30_000), atMillis = fixed.millis())
        karobar.recordCreditSale(ali, Money(40_000), atMillis = fixed.millis())
        karobar.recordCashSale(cash, Money(10_000), atMillis = fixed.millis())
        karobar.recordPayment(ali, cash, Money(25_000), atMillis = fixed.millis())
        karobar.recordBusinessExpense(cash, Money(3_000), atMillis = fixed.millis())
        val vm = ReportsViewModel(ReportRepository(db, karobar), fixed)

        vm.load(BookType.KAROBAR); advanceUntilIdle()
        val report = vm.state.value.karobar!!
        assertEquals(BookType.KAROBAR, vm.state.value.book)
        assertEquals(YearMonth.of(2026, 12), vm.state.value.month)
        assertEquals(Money(50_000), report.sales)
        assertEquals(Money(35_000), report.cashReceived)
        assertEquals(Money(3_000), report.expenses)
        assertEquals(Money(45_000), report.outstandingUdhaar)

        vm.selectBook(BookType.GHAR); advanceUntilIdle()
        assertEquals(BookType.GHAR, vm.state.value.book)
        assertEquals(Money(0), vm.state.value.ghar?.income)
        db.close()
    }

    @Test fun `empty month reports zeros instead of nulls`() = runTest(main.dispatcher) {
        val db = DatabaseFactory.createInMemory(ApplicationProvider.getApplicationContext())
        val fixed = Clock.fixed(Instant.parse("2026-12-28T10:00:00Z"), KARACHI)
        val ledger = LedgerRepository(db, clock = fixed)
        val karobar = KarobarRepository(db, ledger, clock = fixed)
        val vm = ReportsViewModel(ReportRepository(db, karobar), fixed)

        vm.load(BookType.GHAR); advanceUntilIdle()
        val ghar = vm.state.value.ghar!!
        assertEquals(Money(0), ghar.income)
        assertEquals(Money(0), ghar.expenses)
        assertTrue(ghar.expensesByCategory.isEmpty())

        vm.selectBook(BookType.KAROBAR); advanceUntilIdle()
        val report = vm.state.value.karobar!!
        assertEquals(Money(0), report.sales)
        assertEquals(Money(0), report.cashReceived)
        assertEquals(Money(0), report.expenses)
        assertEquals(Money(0), report.outstandingUdhaar)
        db.close()
    }

    @Test fun `cross book transfers do not leak into either monthly report`() = runTest(main.dispatcher) {
        val db = DatabaseFactory.createInMemory(ApplicationProvider.getApplicationContext())
        val fixed = Clock.fixed(Instant.parse("2026-12-28T10:00:00Z"), KARACHI)
        val ledger = LedgerRepository(db, clock = fixed)
        val karobar = KarobarRepository(db, ledger, clock = fixed)
        val gharCash = ledger.createAccount(BookType.GHAR, "Ghar Cash", AccountKind.CASH, Money(100_000))
        val karobarCash = ledger.createAccount(BookType.KAROBAR, "Karobar Cash", AccountKind.CASH, Money(0))
        ledger.recordCrossBookTransfer(gharCash, karobarCash, Money(20_000), atMillis = fixed.millis())
        val vm = ReportsViewModel(ReportRepository(db, karobar), fixed)

        vm.load(BookType.GHAR); advanceUntilIdle()
        assertEquals(Money(0), vm.state.value.ghar?.income)
        assertEquals(Money(0), vm.state.value.ghar?.expenses)

        vm.selectBook(BookType.KAROBAR); advanceUntilIdle()
        assertEquals(Money(0), vm.state.value.karobar?.sales)
        assertEquals(Money(0), vm.state.value.karobar?.cashReceived)
        assertEquals(Money(0), vm.state.value.karobar?.expenses)
        db.close()
    }
}
