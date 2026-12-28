package pk.khidmat.gharkarobar.data.repository

import androidx.test.core.app.ApplicationProvider
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import pk.khidmat.gharkarobar.data.local.AppDatabase
import pk.khidmat.gharkarobar.data.local.DatabaseFactory
import pk.khidmat.gharkarobar.domain.model.AccountKind
import pk.khidmat.gharkarobar.domain.model.BillRecurrence
import pk.khidmat.gharkarobar.domain.model.BookType
import pk.khidmat.gharkarobar.domain.model.DuplicateBillPaymentException
import pk.khidmat.gharkarobar.domain.money.Money
import org.junit.Assert.fail

@RunWith(RobolectricTestRunner::class)
class GharRepositoryTest {
    private lateinit var db: AppDatabase
    private lateinit var ledger: LedgerRepository
    private lateinit var repo: GharRepository
    private val now = 1_800_000_000_000L

    @Before fun setUp() {
        db = DatabaseFactory.createInMemory(ApplicationProvider.getApplicationContext())
        ledger = LedgerRepository(db)
        repo = GharRepository(db, ledger)
    }
    @After fun tearDown() { db.close() }

    @Test fun `home snapshot uses the reserved formula`() = runTest {
        ledger.createAccount(BookType.GHAR, "Cash", AccountKind.CASH, Money(1_000_000))
        val bill = repo.createBill("Bijli", Money(300_000), LocalDate.of(2026, 12, 30), BillRecurrence.ONE_TIME)
        repo.fundBill(bill, Money(300_000), now)
        val goal = repo.createSavingsGoal("Eid", Money(200_000))
        repo.contributeSavings(goal, Money(200_000), now)
        val env = repo.createEnvelope("Rasoi", Money(100_000))
        repo.fundEnvelope(env, Money(150_000), now)

        val snap = repo.homeSnapshot(now)
        assertEquals(Money(500_000), snap.spendable)
        assertEquals(Money(350_000), snap.unallocatedSpendable)
        assertEquals(Money(300_000), snap.billReserved)
        assertEquals(Money(200_000), snap.savingsReserved)
        assertEquals(Money(150_000), Money(snap.envelopes.single().reserve.balancePaisa))
    }

    @Test fun `recurring bill pays once releases reserve and advances month end`() = runTest {
        val cash = ledger.createAccount(BookType.GHAR, "Cash", AccountKind.CASH, Money(500_000))
        val bill = repo.createBill("Rent", Money(100_000), LocalDate.of(2026, 1, 31), BillRecurrence.MONTHLY)
        repo.fundBill(bill, Money(40_000), now)
        repo.markBillPaid(bill, cash, atMillis = now)

        val updated = db.reserveDao().getById(bill)!!
        assertEquals(LocalDate.of(2026, 2, 28).toEpochDay(), updated.dueDateEpochDay)
        assertEquals(0L, updated.balancePaisa)
        assertEquals(Money(400_000), ledger.accountBalances(BookType.GHAR).single().balance)
        assertEquals(Money(400_000), repo.homeSnapshot(now).spendable)
        try {
            repo.markBillPaid(bill, cash, atMillis = now)
            fail("Expected DuplicateBillPaymentException")
        } catch (_: DuplicateBillPaymentException) {
            // expected
        }
    }

    @Test fun `one time bill double tap throws DuplicateBillPaymentException without charging twice`() = runTest {
        val cash = ledger.createAccount(BookType.GHAR, "Cash", AccountKind.CASH, Money(500_000))
        val bill = repo.createBill("Bijli", Money(100_000), LocalDate.of(2026, 12, 30), BillRecurrence.ONE_TIME)
        repo.fundBill(bill, Money(100_000), now)
        repo.markBillPaid(bill, cash, atMillis = now)
        assertTrue(db.reserveDao().getById(bill)!!.isArchived)
        assertEquals(1, db.transactionDao().getByReserveId(bill).size)
        assertEquals(Money(400_000), ledger.accountBalances(BookType.GHAR).single().balance)

        try {
            repo.markBillPaid(bill, cash, atMillis = now + 10_000L)
            fail("Expected DuplicateBillPaymentException")
        } catch (_: DuplicateBillPaymentException) {
            // expected
        }
        assertEquals(1, db.transactionDao().getByReserveId(bill).size)
        assertEquals(Money(400_000), ledger.accountBalances(BookType.GHAR).single().balance)
    }

    @Test fun `weekly envelope spend uses the Karachi Monday to Sunday week`() = runTest {
        ledger.createAccount(BookType.GHAR, "Cash", AccountKind.CASH, Money(1_000_000))
        val env = repo.createEnvelope("Rasoi", Money(80_000))
        repo.fundEnvelope(env, Money(100_000), now)
        repo.recordExpense(ledger.accountBalances(BookType.GHAR).single().account.id, Money(20_000), envelopeId = env, atMillis = Instant.parse("2026-12-27T18:50:00Z").toEpochMilli())
        repo.recordExpense(ledger.accountBalances(BookType.GHAR).single().account.id, Money(30_000), envelopeId = env, atMillis = Instant.parse("2026-12-27T19:10:00Z").toEpochMilli())

        val snap = repo.homeSnapshot(Instant.parse("2026-12-28T10:00:00Z").toEpochMilli())
        assertEquals(Money(30_000), snap.envelopes.single().spentThisWeek)
        assertEquals(Money(50_000), snap.envelopes.single().targetLeft)
        assertEquals(Money(50_000), Money(snap.envelopes.single().reserve.balancePaisa))
    }
}
