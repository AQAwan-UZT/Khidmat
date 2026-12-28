package pk.khidmat.gharkarobar.data.repository

import androidx.test.core.app.ApplicationProvider
import java.time.Instant
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import pk.khidmat.gharkarobar.data.local.AppDatabase
import pk.khidmat.gharkarobar.data.local.DatabaseFactory
import pk.khidmat.gharkarobar.domain.model.AccountKind
import pk.khidmat.gharkarobar.domain.model.BookType
import pk.khidmat.gharkarobar.domain.money.Money

@RunWith(RobolectricTestRunner::class)
class KarobarRepositoryTest {
    private lateinit var db: AppDatabase
    private lateinit var ledger: LedgerRepository
    private lateinit var repo: KarobarRepository
    private val at = 1_800_000_000_000L

    @Before fun setUp() {
        db = DatabaseFactory.createInMemory(ApplicationProvider.getApplicationContext())
        ledger = LedgerRepository(db)
        repo = KarobarRepository(db, ledger)
    }
    @After fun tearDown() { db.close() }

    @Test fun `opening udhaar is not a sale and payments are not sales`() = runTest {
        val cash = ledger.createAccount(BookType.KAROBAR, "Cash", AccountKind.CASH, Money(0))
        val ali = repo.createCustomer("Ali", Money(500_000), atMillis = at)
        repo.recordCreditSale(ali, Money(300_000), atMillis = at)
        var summary = repo.summary(at)
        assertEquals(Money(300_000), summary.todaySales)
        assertEquals(Money(0), summary.cashReceived)
        assertEquals(Money(800_000), summary.outstandingUdhaar)

        repo.recordPayment(ali, cash, Money(200_000), atMillis = at)
        summary = repo.summary(at)
        assertEquals(Money(300_000), summary.todaySales)
        assertEquals(Money(200_000), summary.cashReceived)
        assertEquals(Money(600_000), summary.outstandingUdhaar)
        assertEquals(Money(200_000), ledger.accountBalances(BookType.KAROBAR).single().balance)
    }

    @Test fun `overpayment becomes an advance and cash sale counts once`() = runTest {
        val cash = ledger.createAccount(BookType.KAROBAR, "Cash", AccountKind.CASH, Money(0))
        val ali = repo.createCustomer("Ali", Money(100_000), atMillis = at)
        repo.recordPayment(ali, cash, Money(150_000), atMillis = at)
        repo.recordCashSale(cash, Money(400_000), atMillis = at)
        repo.recordBusinessExpense(cash, Money(50_000), atMillis = at)

        val summary = repo.summary(at)
        assertEquals(Money(400_000), summary.todaySales)
        assertEquals(Money(550_000), summary.cashReceived) // cash sale 400k + payment 150k; expenses are separate
        assertEquals(Money(0), summary.outstandingUdhaar)
        assertEquals(Money(50_000), summary.advances)
        assertEquals(Money(500_000), ledger.accountBalances(BookType.KAROBAR).single().balance)
    }

    @Test fun `daily summary uses Karachi day boundaries`() = runTest {
        val cash = ledger.createAccount(BookType.KAROBAR, "Cash", AccountKind.CASH, Money(0))
        val ali = repo.createCustomer("Ali", Money(0), atMillis = 1L)
        val before = Instant.parse("2026-12-27T18:50:00Z").toEpochMilli() // 23:50 PKT Dec 27
        val after = Instant.parse("2026-12-27T19:10:00Z").toEpochMilli()  // 00:10 PKT Dec 28
        repo.recordCreditSale(ali, Money(70_000), atMillis = before)
        repo.recordCreditSale(ali, Money(30_000), atMillis = after)
        repo.recordCashSale(cash, Money(10_000), atMillis = after)

        val summary = repo.summary(Instant.parse("2026-12-28T10:00:00Z").toEpochMilli())
        assertEquals(Money(40_000), summary.todaySales)
        assertEquals(Money(10_000), summary.cashReceived)
    }
}
