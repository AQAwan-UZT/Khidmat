package pk.khidmat.gharkarobar.data.repository

import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import pk.khidmat.gharkarobar.data.local.AppDatabase
import pk.khidmat.gharkarobar.data.local.DatabaseFactory
import pk.khidmat.gharkarobar.domain.model.AccountKind
import pk.khidmat.gharkarobar.domain.model.BookType
import pk.khidmat.gharkarobar.domain.model.InsufficientAccountBalanceException
import pk.khidmat.gharkarobar.domain.model.TxnKind
import pk.khidmat.gharkarobar.domain.money.Money

@RunWith(RobolectricTestRunner::class)
class LedgerRepositoryTest {
    private lateinit var db: AppDatabase
    private lateinit var repo: LedgerRepository

    @Before fun setUp() {
        db = DatabaseFactory.createInMemory(ApplicationProvider.getApplicationContext())
        repo = LedgerRepository(db)
    }
    @After fun tearDown() { db.close() }

    @Test fun `cross book transfer is linked and excluded from report totals`() = runTest {
        val ghar = repo.createAccount(BookType.GHAR, "Ghar Cash", AccountKind.CASH, Money(100_000))
        val karobar = repo.createAccount(BookType.KAROBAR, "Karobar Cash", AccountKind.CASH, Money(50_000))
        val at = 1_700_000_000_000L
        repo.recordIncome(BookType.GHAR, ghar, Money(20_000), atMillis = at)
        repo.recordExpense(BookType.GHAR, ghar, Money(5_000), atMillis = at)
        val group = repo.recordCrossBookTransfer(ghar, karobar, Money(20_000), atMillis = at)

        assertEquals(Money(95_000), repo.accountBalances(BookType.GHAR).single().balance)
        assertEquals(Money(70_000), repo.accountBalances(BookType.KAROBAR).single().balance)
        val totals = repo.periodTotals(BookType.GHAR, 0, Long.MAX_VALUE)
        assertEquals(Money(20_000), totals.income)
        assertEquals(Money(5_000), totals.expenses)
        val rows = db.transactionDao().getByTransferGroup(group)
        assertEquals(setOf(TxnKind.CROSS_BOOK_OUT, TxnKind.CROSS_BOOK_IN), rows.map { it.kind }.toSet())
        assertEquals(at, rows.first().occurredAtEpochMillis)
    }

    @Test fun `editing and deleting a transfer updates both sides`() = runTest {
        val ghar = repo.createAccount(BookType.GHAR, "Ghar Cash", AccountKind.CASH, Money(100_000))
        val karobar = repo.createAccount(BookType.KAROBAR, "Karobar Cash", AccountKind.CASH, Money(50_000))
        val group = repo.recordCrossBookTransfer(ghar, karobar, Money(20_000), atMillis = 100L)

        repo.updateTransfer(group, Money(25_000))
        assertEquals(Money(75_000), repo.accountBalances(BookType.GHAR).single().balance)
        assertEquals(Money(75_000), repo.accountBalances(BookType.KAROBAR).single().balance)

        repo.deleteTransfer(group)
        assertEquals(Money(100_000), repo.accountBalances(BookType.GHAR).single().balance)
        assertEquals(Money(50_000), repo.accountBalances(BookType.KAROBAR).single().balance)
        assertTrue(db.transactionDao().getByTransferGroup(group).isEmpty())
    }

    @Test fun `deleting one side of a linked cross-book transfer removes both sides`() = runTest {
        val ghar = repo.createAccount(BookType.GHAR, "Ghar Cash", AccountKind.CASH, Money(100_000))
        val karobar = repo.createAccount(BookType.KAROBAR, "Karobar Cash", AccountKind.CASH, Money(50_000))
        val group = repo.recordCrossBookTransfer(ghar, karobar, Money(20_000), atMillis = 100L)

        val oneSideId = db.transactionDao().getByTransferGroup(group).first().id
        repo.deleteTransaction(oneSideId)

        assertEquals(Money(100_000), repo.accountBalances(BookType.GHAR).single().balance)
        assertEquals(Money(50_000), repo.accountBalances(BookType.KAROBAR).single().balance)
        assertTrue(db.transactionDao().getByTransferGroup(group).isEmpty())
    }

    @Test fun `deleting an ordinary expense restores the account balance`() = runTest {
        val ghar = repo.createAccount(BookType.GHAR, "Cash", AccountKind.CASH, Money(100_000))
        val id = repo.recordExpense(BookType.GHAR, ghar, Money(12_000), atMillis = 100L)
        assertEquals(Money(88_000), repo.accountBalances(BookType.GHAR).single().balance)
        repo.deleteTransaction(id)
        assertEquals(Money(100_000), repo.accountBalances(BookType.GHAR).single().balance)
    }

    @Test fun `updateTransfer rejects amount above source balance plus existing transfer`() = runTest {
        val ghar = repo.createAccount(BookType.GHAR, "Ghar Cash", AccountKind.CASH, Money(100_000))
        val karobar = repo.createAccount(BookType.KAROBAR, "Karobar Cash", AccountKind.CASH, Money(50_000))
        val group = repo.recordCrossBookTransfer(ghar, karobar, Money(20_000), atMillis = 100L)

        try {
            repo.updateTransfer(group, Money(100_001))
            fail("Expected InsufficientAccountBalanceException")
        } catch (_: InsufficientAccountBalanceException) {
            // expected
        }

        assertEquals(Money(80_000), repo.accountBalances(BookType.GHAR).single().balance)
        assertEquals(Money(70_000), repo.accountBalances(BookType.KAROBAR).single().balance)
    }

    @Test fun `recordTransfer rejects amount above source balance`() = runTest {
        val from = repo.createAccount(BookType.GHAR, "Ghar Cash", AccountKind.CASH, Money(100_000))
        val to = repo.createAccount(BookType.GHAR, "Ghar Bank", AccountKind.BANK, Money(0))

        try {
            repo.recordTransfer(BookType.GHAR, from, to, Money(100_001), atMillis = 100L)
            fail("Expected InsufficientAccountBalanceException")
        } catch (_: InsufficientAccountBalanceException) {
            // expected
        }

        assertEquals(Money(100_000), repo.accountBalances(BookType.GHAR).first { it.account.id == from }.balance)
        assertEquals(Money(0), repo.accountBalances(BookType.GHAR).first { it.account.id == to }.balance)
    }

    @Test fun `recordCrossBookTransfer rejects amount above source balance`() = runTest {
        val ghar = repo.createAccount(BookType.GHAR, "Ghar Cash", AccountKind.CASH, Money(100_000))
        val karobar = repo.createAccount(BookType.KAROBAR, "Karobar Cash", AccountKind.CASH, Money(50_000))

        try {
            repo.recordCrossBookTransfer(ghar, karobar, Money(100_001), atMillis = 100L)
            fail("Expected InsufficientAccountBalanceException")
        } catch (_: InsufficientAccountBalanceException) {
            // expected
        }

        assertEquals(Money(100_000), repo.accountBalances(BookType.GHAR).single().balance)
        assertEquals(Money(50_000), repo.accountBalances(BookType.KAROBAR).single().balance)
    }
}
