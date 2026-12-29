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
import pk.khidmat.gharkarobar.domain.model.CategoryKind
import pk.khidmat.gharkarobar.domain.model.InsufficientAccountBalanceException
import pk.khidmat.gharkarobar.domain.model.InvalidAmountException
import pk.khidmat.gharkarobar.domain.model.LinkedEntryEditException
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

    @Test fun `deleting one side of a linked cross-book transfer is refused`() = runTest {
        val ghar = repo.createAccount(BookType.GHAR, "Ghar Cash", AccountKind.CASH, Money(100_000))
        val karobar = repo.createAccount(BookType.KAROBAR, "Karobar Cash", AccountKind.CASH, Money(50_000))
        val group = repo.recordCrossBookTransfer(ghar, karobar, Money(20_000), atMillis = 100L)

        val oneSideId = db.transactionDao().getByTransferGroup(group).first().id
        try {
            repo.deleteTransaction(oneSideId)
            fail("Expected LinkedEntryEditException")
        } catch (_: LinkedEntryEditException) {
            // expected
        }

        assertEquals(Money(80_000), repo.accountBalances(BookType.GHAR).single().balance)
        assertEquals(Money(70_000), repo.accountBalances(BookType.KAROBAR).single().balance)
        assertEquals(2, db.transactionDao().getByTransferGroup(group).size)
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

    @Test fun `deleteTransaction refuses reserve linked and customer ledger rows`() = runTest {
        val gharRepo = GharRepository(db, repo)
        val gharCash = repo.createAccount(BookType.GHAR, "Cash", AccountKind.CASH, Money(100_000))
        val env = gharRepo.createEnvelope("Rasoi", Money(50_000))
        gharRepo.fundEnvelope(env, Money(20_000), atMillis = 100L)
        val reserveExpenseId = gharRepo.recordExpense(gharCash, Money(5_000), envelopeId = env, atMillis = 200L)
        try {
            repo.deleteTransaction(reserveExpenseId)
            fail("Expected LinkedEntryEditException")
        } catch (_: LinkedEntryEditException) {
        }

        val karobarRepo = KarobarRepository(db, repo)
        val kCash = repo.createAccount(BookType.KAROBAR, "Cash", AccountKind.CASH, Money(0))
        val customer = karobarRepo.createCustomer("Ali", Money(10_000), atMillis = 100L)
        val openingId = db.transactionDao().getByBookAndContact(BookType.KAROBAR, customer).single().id
        val saleId = karobarRepo.recordCreditSale(customer, Money(2_000), atMillis = 200L)
        val paymentId = karobarRepo.recordPayment(customer, kCash, Money(1_000), atMillis = 300L)
        val cashSaleId = karobarRepo.recordCashSale(kCash, Money(500), atMillis = 400L)
        listOf(openingId, saleId, paymentId, cashSaleId).forEach { id ->
            try {
                repo.deleteTransaction(id)
                fail("Expected LinkedEntryEditException for $id")
            } catch (_: LinkedEntryEditException) {
            }
        }
        assertEquals(4, db.transactionDao().getByBook(BookType.KAROBAR).size)
    }

    @Test fun `transaction filters combine and search is case insensitive`() = runTest {
        val taxonomy = TaxonomyRepository(db)
        taxonomy.ensureDefaults()
        val cash = repo.createAccount(BookType.GHAR, "Cash", AccountKind.CASH, Money(100_000))
        val food = "sys-ghar-food"
        val ammi = taxonomy.createFamilyMember("Ammi")
        val abbu = taxonomy.createFamilyMember("Abbu")

        repo.recordExpense(BookType.GHAR, cash, Money(1_000), categoryId = food, contactId = ammi, note = "Milk tea", atMillis = 100L)
        val match = repo.recordExpense(BookType.GHAR, cash, Money(2_000), categoryId = food, contactId = ammi, note = "Bread", atMillis = 200L)
        repo.recordExpense(BookType.GHAR, cash, Money(3_000), categoryId = food, contactId = abbu, note = "Bread", atMillis = 300L)
        repo.recordIncome(BookType.GHAR, cash, Money(4_000), note = "Salary", atMillis = 400L)

        val rows = repo.transactions(
            book = BookType.GHAR,
            fromMillis = 150L,
            toMillis = 250L,
            search = "bread",
            categoryId = food,
            contactId = ammi,
            kind = TxnKind.EXPENSE,
        )
        assertEquals(listOf(match), rows.map { it.id })
        assertEquals(match, repo.transaction(match)?.id)
        assertEquals(4, repo.transactions(BookType.GHAR).size)
        assertEquals(2, repo.transactions(BookType.GHAR, search = "ammi").size)
        assertEquals(1, repo.transactions(BookType.GHAR, search = "SALARY").size)
        assertEquals(0, repo.transactions(BookType.KAROBAR).size)

        val pets = taxonomy.createCategory(BookType.GHAR, CategoryKind.EXPENSE, "Pets")
        val petTxn = repo.recordExpense(BookType.GHAR, cash, Money(1_000), categoryId = pets, atMillis = 500L)
        assertEquals(listOf(petTxn), repo.transactions(BookType.GHAR, search = "PETS").map { it.id })
    }

    @Test fun `record rejects missing mismatched and archived category or contact references`() = runTest {
        val taxonomy = TaxonomyRepository(db)
        taxonomy.ensureDefaults()
        val cash = repo.createAccount(BookType.GHAR, "Cash", AccountKind.CASH, Money(100_000))
        val karobarCash = repo.createAccount(BookType.KAROBAR, "Dukan Cash", AccountKind.CASH, Money(50_000))
        val customCategory = taxonomy.createCategory(BookType.GHAR, CategoryKind.EXPENSE, "Pets")
        val archivedCategory = taxonomy.createCategory(BookType.GHAR, CategoryKind.EXPENSE, "Old")
        taxonomy.archiveCategory(archivedCategory)
        val ammi = taxonomy.createFamilyMember("Ammi")
        val archivedFamily = taxonomy.createFamilyMember("Dada")
        taxonomy.archiveContact(archivedFamily)
        val customer = KarobarRepository(db, repo).createCustomer("Ali", Money(0))


        expectFailure(NoSuchElementException::class) {
            repo.recordExpense(BookType.GHAR, cash, Money(1_000), categoryId = "missing")
        }
        expectFailure(IllegalArgumentException::class) {
            repo.recordExpense(BookType.GHAR, cash, Money(1_000), categoryId = "sys-ghar-income")
        }
        expectFailure(IllegalArgumentException::class) {
            repo.recordIncome(BookType.GHAR, cash, Money(1_000), categoryId = "sys-ghar-food")
        }
        expectFailure(IllegalArgumentException::class) {
            repo.recordExpense(BookType.GHAR, cash, Money(1_000), categoryId = "sys-karobar-stock")
        }
        expectFailure(IllegalStateException::class) {
            repo.recordExpense(BookType.GHAR, cash, Money(1_000), categoryId = archivedCategory)
        }
        expectFailure(NoSuchElementException::class) {
            repo.recordExpense(BookType.GHAR, cash, Money(1_000), categoryId = customCategory, contactId = "missing")
        }
        expectFailure(IllegalArgumentException::class) {
            repo.recordExpense(BookType.GHAR, cash, Money(1_000), categoryId = customCategory, contactId = customer)
        }
        expectFailure(IllegalStateException::class) {
            repo.recordExpense(BookType.GHAR, cash, Money(1_000), categoryId = customCategory, contactId = archivedFamily)
        }

        // Mismatched category for karobar business expenses is refused before insert.
        expectFailure(IllegalArgumentException::class) {
            val karobar = KarobarRepository(db, repo)
            karobar.recordBusinessExpense(karobarCash, Money(1_000), categoryId = "sys-ghar-food")
        }
        expectFailure(NoSuchElementException::class) {
            val karobar = KarobarRepository(db, repo)
            karobar.recordCashSale(karobarCash, Money(1_000), categoryId = "missing")
        }

        assertEquals(0, db.transactionDao().getByBook(BookType.GHAR).size)
        assertEquals(0, db.transactionDao().getByBook(BookType.KAROBAR).size)

        val validId = repo.recordExpense(
            BookType.GHAR, cash, Money(1_000),
            categoryId = customCategory, contactId = ammi,
        )
        assertEquals(customCategory, repo.transaction(validId)!!.categoryId)
        assertEquals(ammi, repo.transaction(validId)!!.contactId)
    }

    @Test fun `update rejects invalid references and keeps history with unchanged archived rows`() = runTest {
        val taxonomy = TaxonomyRepository(db)
        taxonomy.ensureDefaults()
        val cash = repo.createAccount(BookType.GHAR, "Cash", AccountKind.CASH, Money(100_000))
        val customCategory = taxonomy.createCategory(BookType.GHAR, CategoryKind.EXPENSE, "Pets")
        val family = taxonomy.createFamilyMember("Ammi")
        val id = repo.recordExpense(
            BookType.GHAR, cash, Money(5_000),
            categoryId = customCategory, contactId = family, note = "old", atMillis = 100L,
        )


        expectFailure(NoSuchElementException::class) {
            repo.updateOrdinaryTransaction(id, Money(5_000), "missing", family, "old", 200L)
        }
        expectFailure(IllegalArgumentException::class) {
            repo.updateOrdinaryTransaction(id, Money(5_000), "sys-ghar-income", family, "old", 200L)
        }
        expectFailure(IllegalArgumentException::class) {
            repo.updateOrdinaryTransaction(id, Money(5_000), "sys-karobar-stock", family, "old", 200L)
        }
        expectFailure(NoSuchElementException::class) {
            repo.updateOrdinaryTransaction(id, Money(5_000), customCategory, "missing", "old", 200L)
        }
        assertEquals(customCategory, repo.transaction(id)!!.categoryId)
        assertEquals(family, repo.transaction(id)!!.contactId)
        assertEquals("old", repo.transaction(id)!!.note)

        // Simulate an archived row still referenced by history: saving it unchanged is allowed.
        db.categoryDao().update(db.categoryDao().getById(customCategory)!!.copy(isArchived = true))
        db.contactDao().update(db.contactDao().getById(family)!!.copy(isArchived = true))

        repo.updateOrdinaryTransaction(id, Money(6_000), customCategory, family, "kept", 300L)
        val kept = repo.transaction(id)!!
        assertEquals(6_000L, kept.amountPaisa)
        assertEquals("kept", kept.note)
        assertEquals(customCategory, kept.categoryId)
        assertEquals(family, kept.contactId)

        val newCategory = taxonomy.createCategory(BookType.GHAR, CategoryKind.EXPENSE, "Fresh")
        val archivedCategory = taxonomy.createCategory(BookType.GHAR, CategoryKind.EXPENSE, "Old")
        taxonomy.archiveCategory(archivedCategory)
        val archivedFamily = taxonomy.createFamilyMember("Dada")
        taxonomy.archiveContact(archivedFamily)
        expectFailure(IllegalStateException::class) {
            repo.updateOrdinaryTransaction(id, Money(6_000), archivedCategory, family, "kept", 300L)
        }
        expectFailure(IllegalStateException::class) {
            repo.updateOrdinaryTransaction(id, Money(6_000), newCategory, archivedFamily, "kept", 300L)
        }
        assertEquals(customCategory, repo.transaction(id)!!.categoryId)
        assertEquals(family, repo.transaction(id)!!.contactId)

        // Changing one reference is fine while the other archived reference stays unchanged.
        repo.updateOrdinaryTransaction(id, Money(6_500), newCategory, family, "note changed", 400L)
        assertEquals(newCategory, repo.transaction(id)!!.categoryId)
        assertEquals(family, repo.transaction(id)!!.contactId)
    }

    @Test fun `updateOrdinaryTransaction updates fields and preserves untouched columns`() = runTest {
        TaxonomyRepository(db).ensureDefaults()
        val cash = repo.createAccount(BookType.GHAR, "Cash", AccountKind.CASH, Money(100_000))
        val id = repo.recordExpense(BookType.GHAR, cash, Money(5_000), note = "old", atMillis = 100L)
        repo.updateOrdinaryTransaction(
            id = id,
            amount = Money(7_000),
            categoryId = "sys-ghar-food",
            contactId = null,
            note = "new",
            atMillis = 200L,
        )
        val updated = repo.transaction(id)!!
        assertEquals(7_000L, updated.amountPaisa)
        assertEquals("sys-ghar-food", updated.categoryId)
        assertEquals("new", updated.note)
        assertEquals(200L, updated.occurredAtEpochMillis)
        assertEquals(cash, updated.accountId)
        assertEquals(BookType.GHAR, updated.book)
        assertEquals(TxnKind.EXPENSE, updated.kind)
        assertEquals(null, updated.transferGroupId)
        assertEquals(null, updated.reserveId)
        assertEquals(null, updated.receiptPhotoPath)
        assertEquals(null, updated.dueDateEpochDay)
    }

    @Test fun `updateOrdinaryTransaction refuses linked and non positive`() = runTest {
        val ghar = repo.createAccount(BookType.GHAR, "Ghar Cash", AccountKind.CASH, Money(100_000))
        val karobar = repo.createAccount(BookType.KAROBAR, "Karobar Cash", AccountKind.CASH, Money(50_000))
        val group = repo.recordCrossBookTransfer(ghar, karobar, Money(20_000), atMillis = 100L)
        val transferId = db.transactionDao().getByTransferGroup(group).first().id
        try {
            repo.updateOrdinaryTransaction(transferId, Money(1_000), null, null, "x", 200L)
            fail("Expected LinkedEntryEditException")
        } catch (_: LinkedEntryEditException) {
        }

        val expenseId = repo.recordExpense(BookType.GHAR, ghar, Money(1_000), atMillis = 100L)
        try {
            repo.updateOrdinaryTransaction(expenseId, Money(0), null, null, null, 200L)
            fail("Expected InvalidAmountException")
        } catch (_: pk.khidmat.gharkarobar.domain.model.InvalidAmountException) {
        }
    }
}

private suspend fun expectFailure(expected: kotlin.reflect.KClass<out Throwable>, block: suspend () -> Unit) {
    try {
        block()
        fail("Expected ${expected.simpleName}")
    } catch (error: Throwable) {
        if (!expected.java.isInstance(error)) throw error
    }
}
