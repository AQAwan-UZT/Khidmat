package pk.khidmat.gharkarobar.ui.karobar

import androidx.test.core.app.ApplicationProvider
import java.time.Clock
import java.time.Instant
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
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
import pk.khidmat.gharkarobar.data.repository.TaxonomyRepository
import pk.khidmat.gharkarobar.domain.model.AccountKind
import pk.khidmat.gharkarobar.domain.model.BookType
import pk.khidmat.gharkarobar.domain.model.TxnKind
import pk.khidmat.gharkarobar.domain.money.Money
import pk.khidmat.gharkarobar.domain.time.DateRanges.KARACHI
import pk.khidmat.gharkarobar.testing.MainDispatcherRule
import pk.khidmat.gharkarobar.ui.i18n.UiTextKey

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class KarobarViewModelTest {
    @get:Rule val main = MainDispatcherRule()
    private lateinit var db: AppDatabase
    private lateinit var ledger: LedgerRepository
    private lateinit var karobar: KarobarRepository
    private lateinit var taxonomy: TaxonomyRepository
    private lateinit var vm: KarobarViewModel
    private lateinit var cashId: String
    private val fixedClock = Clock.fixed(Instant.parse("2026-12-28T10:00:00Z"), KARACHI)

    @Before fun setUp() {
        db = DatabaseFactory.createInMemory(ApplicationProvider.getApplicationContext())
        ledger = LedgerRepository(db, clock = fixedClock)
        karobar = KarobarRepository(db, ledger, clock = fixedClock)
        taxonomy = TaxonomyRepository(db)
        runBlocking {
            taxonomy.ensureDefaults()
            cashId = ledger.createAccount(BookType.KAROBAR, "Karobar Cash", AccountKind.CASH, Money(0))
        }
        vm = KarobarViewModel(ledger, karobar, taxonomy, fixedClock)
    }
    @After fun tearDown() { db.close() }

    @Test fun `credit sale counts once and payment is cash not another sale`() = runTest(main.dispatcher) {
        vm.start(); advanceUntilIdle()
        vm.createCustomer("Ali", Money(50_000)); advanceUntilIdle()
        val ali = vm.state.value.customers.single().customer.id
        vm.recordCreditSale(ali, Money(20_000), note = "Kapre"); advanceUntilIdle()
        assertEquals(Money(20_000), vm.state.value.summary?.todaySales)
        assertEquals(Money(70_000), vm.state.value.summary?.outstandingUdhaar)

        vm.recordPayment(ali, cashId, Money(10_000), note = "Jama"); advanceUntilIdle()
        assertEquals(Money(20_000), vm.state.value.summary?.todaySales)
        assertEquals(Money(10_000), vm.state.value.summary?.cashReceived)
        assertEquals(Money(60_000), vm.state.value.summary?.outstandingUdhaar)
        assertEquals(Money(10_000), ledger.accountBalances(BookType.KAROBAR).single().balance)
    }

    @Test fun `overpayment becomes an advance and cash sale plus expense are summarised`() = runTest(main.dispatcher) {
        vm.start(); advanceUntilIdle()
        vm.createCustomer("Sara", Money(5_000)); advanceUntilIdle()
        val sara = vm.state.value.customers.single().customer.id
        vm.recordPayment(sara, cashId, Money(10_000), note = null); advanceUntilIdle()
        vm.recordCashSale(cashId, Money(30_000), note = "Cash sale"); advanceUntilIdle()
        vm.recordBusinessExpense(cashId, Money(4_000), categoryId = "sys-karobar-stock", note = "Stock"); advanceUntilIdle()

        val summary = vm.state.value.summary!!
        assertEquals(Money(30_000), summary.todaySales)
        assertEquals(Money(40_000), summary.cashReceived)
        assertEquals(Money(4_000), summary.todayExpenses)
        assertEquals(Money(5_000), summary.advances)
        assertEquals(Money(0), summary.outstandingUdhaar)
        assertEquals(Money(36_000), ledger.accountBalances(BookType.KAROBAR).single().balance)
    }

    @Test fun `opening udhaar is not a sale and zero payment is rejected`() = runTest(main.dispatcher) {
        vm.start(); advanceUntilIdle()
        vm.createCustomer("Bilal", Money(15_000)); advanceUntilIdle()
        assertEquals(Money(0), vm.state.value.summary?.todaySales)
        assertEquals(Money(15_000), vm.state.value.summary?.outstandingUdhaar)
        val bilal = vm.state.value.customers.single().customer.id
        vm.recordPayment(bilal, cashId, Money(0), note = null); advanceUntilIdle()
        assertEquals(UiTextKey.INVALID_AMOUNT, vm.state.value.error)
    }

    @Test fun `business expense can be edited and deleted but customer ledger rows stay locked`() = runTest(main.dispatcher) {
        vm.start(); advanceUntilIdle()
        vm.recordBusinessExpense(cashId, Money(4_000), categoryId = "sys-karobar-stock", note = "Stock"); advanceUntilIdle()
        val expenseId = vm.state.value.transactions.single().id
        vm.updateBusinessExpense(expenseId, Money(4_500), "sys-karobar-stock", "Stock updated"); advanceUntilIdle()
        assertEquals(Money(4_500), vm.state.value.summary?.todayExpenses)

        vm.deleteBusinessExpense(expenseId); advanceUntilIdle()
        assertEquals(Money(0), vm.state.value.summary?.todayExpenses)

        vm.createCustomer("Ali", Money(0)); advanceUntilIdle()
        val ali = vm.state.value.customers.single().customer.id
        vm.recordCreditSale(ali, Money(2_000), note = "Kapre"); advanceUntilIdle()
        val saleId = vm.state.value.transactions.first { it.kind == TxnKind.SALE_CREDIT }.id
        vm.deleteBusinessExpense(saleId); advanceUntilIdle()
        assertEquals(UiTextKey.ENTRY_CANNOT_BE_EDITED, vm.state.value.error)
        assertTrue(vm.state.value.transactions.any { it.id == saleId })
    }

    @Test fun `business expense edit and delete refuse wrong book and non expense rows without mutating`() =
        runTest(main.dispatcher) {
            vm.start(); advanceUntilIdle()
            val gharAccountId = ledger.createAccount(BookType.GHAR, "Ghar Cash", AccountKind.CASH, Money(0))
            val gharExpenseId = ledger.recordExpense(
                BookType.GHAR,
                gharAccountId,
                Money(1_000),
                note = "Ghar expense",
                atMillis = fixedClock.millis(),
            )

            vm.updateBusinessExpense(gharExpenseId, Money(2_000), null, "Changed"); advanceUntilIdle()
            assertEquals(UiTextKey.ENTRY_CANNOT_BE_EDITED, vm.state.value.error)
            assertEquals(1_000L, ledger.transaction(gharExpenseId)!!.amountPaisa)
            assertEquals("Ghar expense", ledger.transaction(gharExpenseId)!!.note)

            vm.consumeMessage()
            vm.deleteBusinessExpense(gharExpenseId); advanceUntilIdle()
            assertEquals(UiTextKey.ENTRY_CANNOT_BE_EDITED, vm.state.value.error)
            assertNotNull(ledger.transaction(gharExpenseId))

            vm.consumeMessage()
            vm.createCustomer("Ali", Money(5_000)); advanceUntilIdle()
            val ali = vm.state.value.customers.single().customer.id
            vm.recordCreditSale(ali, Money(2_000), note = "Kapre"); advanceUntilIdle()
            vm.recordPayment(ali, cashId, Money(1_000), note = "Jama"); advanceUntilIdle()
            val aliRows = vm.state.value.transactions.filter { it.contactId == ali }
            val opening = aliRows.first { it.kind == TxnKind.CUSTOMER_OPENING_BALANCE }
            val sale = aliRows.first { it.kind == TxnKind.SALE_CREDIT }
            val payment = aliRows.first { it.kind == TxnKind.PAYMENT_RECEIVED }

            for (row in listOf(opening, sale, payment)) {
                vm.consumeMessage()
                vm.updateBusinessExpense(row.id, Money(99_900), "sys-karobar-stock", "Hacked"); advanceUntilIdle()
                assertEquals(UiTextKey.ENTRY_CANNOT_BE_EDITED, vm.state.value.error)
                val afterUpdate = ledger.transaction(row.id)!!
                assertEquals(row.amountPaisa, afterUpdate.amountPaisa)
                assertEquals(row.note, afterUpdate.note)

                vm.consumeMessage()
                vm.deleteBusinessExpense(row.id); advanceUntilIdle()
                assertEquals(UiTextKey.ENTRY_CANNOT_BE_EDITED, vm.state.value.error)
                assertNotNull(ledger.transaction(row.id))
            }
        }

    @Test fun `business expense edit and delete refuse transfer rows without mutating`() =
        runTest(main.dispatcher) {
            val source = ledger.createAccount(BookType.KAROBAR, "Till", AccountKind.CASH, Money(10_000))
            val second = ledger.createAccount(BookType.KAROBAR, "JazzCash", AccountKind.WALLET, Money(0))
            ledger.recordTransfer(
                BookType.KAROBAR,
                source,
                second,
                Money(1_000),
                note = "Move",
                atMillis = fixedClock.millis(),
            )
            vm.start(); advanceUntilIdle()
            val transferRow = vm.state.value.transactions.first { it.kind == TxnKind.TRANSFER_OUT }

            vm.updateBusinessExpense(transferRow.id, Money(500), null, "Changed"); advanceUntilIdle()
            assertEquals(UiTextKey.ENTRY_CANNOT_BE_EDITED, vm.state.value.error)
            assertEquals(1_000L, ledger.transaction(transferRow.id)!!.amountPaisa)

            vm.consumeMessage()
            vm.deleteBusinessExpense(transferRow.id); advanceUntilIdle()
            assertEquals(UiTextKey.ENTRY_CANNOT_BE_EDITED, vm.state.value.error)
            assertNotNull(ledger.transaction(transferRow.id))
        }

    @Test fun `select customer loads ledger oldest to newest and refreshes after writes`() =
        runTest(main.dispatcher) {
            vm.start(); advanceUntilIdle()
            vm.createCustomer("Ali", Money(5_000)); advanceUntilIdle()
            val ali = vm.state.value.customers.single().customer.id
            vm.recordCreditSale(ali, Money(2_000), note = "Kapre", atMillis = fixedClock.millis() + 1_000)
            advanceUntilIdle()
            vm.recordPayment(ali, cashId, Money(1_000), note = "Jama", atMillis = fixedClock.millis() + 2_000)
            advanceUntilIdle()

            vm.selectCustomer(ali); advanceUntilIdle()
            assertEquals(Money(6_000), vm.state.value.selectedCustomer?.balance)
            assertEquals(
                listOf(
                    TxnKind.CUSTOMER_OPENING_BALANCE,
                    TxnKind.SALE_CREDIT,
                    TxnKind.PAYMENT_RECEIVED,
                ),
                vm.state.value.selectedCustomerLedger.map { it.kind },
            )

            vm.recordPayment(ali, cashId, Money(10_000), note = null, atMillis = fixedClock.millis() + 3_000)
            advanceUntilIdle()
            assertEquals(Money(-4_000), vm.state.value.selectedCustomer?.balance)
            assertEquals(4, vm.state.value.selectedCustomerLedger.size)

            vm.clearCustomer()
            assertNull(vm.state.value.selectedCustomer)
            assertTrue(vm.state.value.selectedCustomerLedger.isEmpty())
        }

    @Test fun `form save tokens close on success and stay open with inline error on failure`() =
        runTest(main.dispatcher) {
            vm.start(); advanceUntilIdle()
            assertEquals(0L, vm.state.value.formSaveToken)
            assertEquals(0L, vm.state.value.formSaveErrorToken)

            vm.recordCashSale(cashId, Money(0), note = "bad")
            advanceUntilIdle()
            assertEquals(0L, vm.state.value.formSaveToken)
            assertEquals(1L, vm.state.value.formSaveErrorToken)
            assertEquals(UiTextKey.INVALID_AMOUNT, vm.state.value.formSaveError)
            assertEquals(UiTextKey.INVALID_AMOUNT, vm.state.value.error)
            assertNull(vm.state.value.info)

            // Snackbar consumption keeps the inline error visible.
            vm.consumeMessage()
            assertNull(vm.state.value.error)
            assertEquals(UiTextKey.INVALID_AMOUNT, vm.state.value.formSaveError)

            vm.recordCashSale(cashId, Money(2_000), note = "ok", atMillis = fixedClock.millis())
            advanceUntilIdle()
            assertEquals(1L, vm.state.value.formSaveToken)
            assertEquals(1L, vm.state.value.formSaveErrorToken)
            assertNull(vm.state.value.formSaveError)
            assertEquals(UiTextKey.SAVED, vm.state.value.info)

            vm.createCustomer("Ali", Money(0))
            advanceUntilIdle()
            assertEquals(2L, vm.state.value.formSaveToken)
            vm.recordCreditSale("missing-customer", Money(100), note = "bad")
            advanceUntilIdle()
            assertEquals(2L, vm.state.value.formSaveToken)
            assertEquals(2L, vm.state.value.formSaveErrorToken)
            assertNotNull(vm.state.value.formSaveError)
        }

    @Test fun `missing category is rejected through the view model and stays on the form`() =
        runTest(main.dispatcher) {
            vm.start(); advanceUntilIdle()
            val initialSuccess = vm.state.value.formSaveToken

            vm.recordBusinessExpense(cashId, Money(1_000), categoryId = "missing", note = "Stock")
            advanceUntilIdle()

            assertEquals(UiTextKey.SOMETHING_WENT_WRONG, vm.state.value.error)
            assertEquals(UiTextKey.SOMETHING_WENT_WRONG, vm.state.value.formSaveError)
            assertEquals(initialSuccess, vm.state.value.formSaveToken)
            assertEquals(1L, vm.state.value.formSaveErrorToken)
            assertTrue(vm.state.value.transactions.isEmpty())
            assertEquals(Money(0), ledger.accountBalances(BookType.KAROBAR).single().balance)
        }

    @Test fun `refresh loads karobar expense categories and search filters newest first`() =
        runTest(main.dispatcher) {
            vm.start(); advanceUntilIdle()
            assertTrue(vm.state.value.expenseCategories.any { it.id == "sys-karobar-stock" })

            vm.recordBusinessExpense(
                cashId, Money(1_000), "sys-karobar-stock", "Stock",
                atMillis = fixedClock.millis() + 1_000,
            ); advanceUntilIdle()
            vm.recordCashSale(
                cashId, Money(2_000), "Counter sale",
                atMillis = fixedClock.millis() + 2_000,
            ); advanceUntilIdle()
            assertEquals(TxnKind.SALE_CASH, vm.state.value.transactions.first().kind)

            vm.setSearch("stock"); advanceUntilIdle()
            assertEquals(1, vm.state.value.transactions.size)
            assertEquals(TxnKind.EXPENSE, vm.state.value.transactions.single().kind)
            assertEquals("stock", vm.state.value.search)

            vm.setSearch(""); advanceUntilIdle()
            assertEquals(2, vm.state.value.transactions.size)
        }
}
