package pk.khidmat.gharkarobar.data.local

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import pk.khidmat.gharkarobar.domain.model.*

@RunWith(RobolectricTestRunner::class)
class AppDatabaseTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test fun `account and transaction survive a Room round trip`() = runTest {
        val db = DatabaseFactory.createInMemory(context)
        val account = AccountEntity("a1", BookType.GHAR, "Cash", AccountKind.CASH, 100_000)
        db.accountDao().insert(account)
        db.transactionDao().insert(
            LedgerTransactionEntity(
                id = "t1", book = BookType.GHAR, accountId = "a1", kind = TxnKind.EXPENSE,
                amountPaisa = 2_500, occurredAtEpochMillis = 1_700_000_000_000
            )
        )
        assertEquals(account, db.accountDao().getById("a1"))
        assertEquals(listOf("t1"), db.transactionDao().getByBook(BookType.GHAR).map { it.id })
        db.close()
    }

    @Test fun `reserve fields round trip`() = runTest {
        val db = DatabaseFactory.createInMemory(context)
        val bill = ReserveEntity(
            id = "b1", book = BookType.GHAR, kind = ReserveKind.BILL, name = "Bijli",
            balancePaisa = 30_000, dueDateEpochDay = 20_000, recurrence = BillRecurrence.MONTHLY
        )
        db.reserveDao().insert(bill)
        assertEquals(bill, db.reserveDao().getById("b1"))
        db.close()
    }
}
