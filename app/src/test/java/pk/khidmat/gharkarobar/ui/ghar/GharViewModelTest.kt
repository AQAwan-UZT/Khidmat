package pk.khidmat.gharkarobar.ui.ghar

import androidx.test.core.app.ApplicationProvider
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch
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
import pk.khidmat.gharkarobar.data.reminders.BillReminderScheduler
import pk.khidmat.gharkarobar.data.repository.GharRepository
import pk.khidmat.gharkarobar.data.repository.LedgerRepository
import pk.khidmat.gharkarobar.data.repository.TaxonomyRepository
import pk.khidmat.gharkarobar.domain.model.AccountKind
import pk.khidmat.gharkarobar.domain.model.BillRecurrence
import pk.khidmat.gharkarobar.domain.model.BookType
import pk.khidmat.gharkarobar.domain.model.CategoryKind
import pk.khidmat.gharkarobar.domain.time.DateRanges.KARACHI
import pk.khidmat.gharkarobar.domain.money.Money
import pk.khidmat.gharkarobar.testing.MainDispatcherRule
import pk.khidmat.gharkarobar.ui.i18n.UiTextKey

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class GharViewModelTest {
    @get:Rule val main = MainDispatcherRule()
    private lateinit var db: AppDatabase
    private lateinit var ledger: LedgerRepository
    private lateinit var ghar: GharRepository
    private lateinit var taxonomy: TaxonomyRepository
    private lateinit var vm: GharViewModel
    private lateinit var accountId: String
    private val fixedClock = Clock.fixed(Instant.parse("2026-12-28T10:00:00Z"), KARACHI)

    @Before fun setUp() {
        db = DatabaseFactory.createInMemory(ApplicationProvider.getApplicationContext())
        ledger = LedgerRepository(db, clock = fixedClock)
        ghar = GharRepository(db, ledger, clock = fixedClock)
        taxonomy = TaxonomyRepository(db)
        runTest(main.dispatcher) {
            taxonomy.ensureDefaults()
            accountId = ledger.createAccount(BookType.GHAR, "Ghar Cash", AccountKind.CASH, Money(100_000))
        }
        vm = GharViewModel(ledger, ghar, taxonomy, fixedClock)
    }
    @After fun tearDown() { db.close() }

    @Test fun `expense lowers kharch and appears in hisaab`() = runTest(main.dispatcher) {
        vm.start(); advanceUntilIdle()
        vm.addExpense(
            accountId = accountId, amount = Money(10_000), categoryId = "sys-ghar-food",
            contactId = null, envelopeId = null, note = "Chai", receiptPhotoPath = null
        )
        advanceUntilIdle()
        assertEquals(Money(90_000), vm.state.value.home?.spendable)
        assertEquals("Chai", vm.state.value.transactions.single().note)
        assertNull(vm.state.value.error)
    }

    @Test fun `zero amount is rejected without writing a transaction`() = runTest(main.dispatcher) {
        vm.start(); advanceUntilIdle()
        vm.addExpense(accountId, Money(0), null, null, null, null, null)
        advanceUntilIdle()
        assertEquals(UiTextKey.INVALID_AMOUNT, vm.state.value.error)
        assertTrue(ledger.transactions(BookType.GHAR).isEmpty())
    }

    @Test fun `paying a fully funded monthly bill keeps kharch unchanged and clamps the next date`() = runTest(main.dispatcher) {
        vm.start(); advanceUntilIdle()
        vm.createBill("Rent", Money(100_000), LocalDate.of(2026, 1, 31), BillRecurrence.MONTHLY)
        advanceUntilIdle()
        val billId = vm.state.value.home!!.upcomingBills.single().reserve.id
        vm.fundBill(billId, Money(100_000))
        advanceUntilIdle()
        assertEquals(Money(0), vm.state.value.home?.spendable)

        vm.payBill(billId, accountId)
        advanceUntilIdle()
        assertEquals(Money(0), vm.state.value.home?.spendable)
        assertEquals(LocalDate.of(2026, 2, 28).toEpochDay(), db.reserveDao().getById(billId)!!.dueDateEpochDay)
        assertNull(vm.state.value.error)
    }

    @Test fun `bill create and pay reschedule reminders even if scheduler fails`() = runTest(main.dispatcher) {
        val scheduler = ThrowingBillReminderScheduler()
        val vmWithReminders = GharViewModel(ledger, ghar, taxonomy, fixedClock, scheduler)
        vmWithReminders.start(); advanceUntilIdle()

        vmWithReminders.createBill("Bijli", Money(10_000), LocalDate.of(2026, 12, 30), BillRecurrence.ONE_TIME)
        advanceUntilIdle()
        assertEquals(1, scheduler.calls)
        assertNull(vmWithReminders.state.value.error)
        val billId = vmWithReminders.state.value.home!!.upcomingBills.single().reserve.id

        vmWithReminders.payBill(billId, accountId)
        advanceUntilIdle()
        assertEquals(2, scheduler.calls)
        assertNull(vmWithReminders.state.value.error)
    }

    @Test fun `undo removes the just added ordinary expense and restores kharch`() = runTest(main.dispatcher) {
        vm.start(); advanceUntilIdle()
        vm.addExpense(accountId, Money(10_000), null, null, null, null, null)
        advanceUntilIdle()
        assertEquals(Money(90_000), vm.state.value.home?.spendable)
        assertTrue(vm.state.value.undoId != null)

        vm.undoLastAdd(); advanceUntilIdle()
        assertEquals(Money(100_000), vm.state.value.home?.spendable)
        assertTrue(vm.state.value.transactions.isEmpty())
        assertNull(vm.state.value.undoId)
        assertEquals(UiTextKey.UNDONE, vm.state.value.info)
    }

    @Test fun `income offers optional allocation and funds the chosen envelope`() = runTest(main.dispatcher) {
        vm.start(); advanceUntilIdle()
        vm.createEnvelope("Rasoi", null); advanceUntilIdle()
        val envelopeId = vm.state.value.home!!.envelopes.single().reserve.id
        vm.addIncome(accountId, Money(20_000), null, null, null)
        advanceUntilIdle()
        assertTrue(vm.state.value.offerIncomeAllocation)

        vm.allocateIncome(AllocationTarget.Envelope(envelopeId), Money(5_000)); advanceUntilIdle()
        val snap = vm.state.value.home!!
        assertEquals(Money(115_000), snap.unallocatedSpendable)
        assertEquals(Money(5_000), Money(snap.envelopes.single().reserve.balancePaisa))
        assertFalse(vm.state.value.offerIncomeAllocation)
        assertEquals(UiTextKey.INCOME_ALLOCATED, vm.state.value.info)
    }

    @Test fun `envelope expense is saved without a quick undo id`() = runTest(main.dispatcher) {
        vm.start(); advanceUntilIdle()
        vm.createEnvelope("Rasoi", null); advanceUntilIdle()
        val envelopeId = vm.state.value.home!!.envelopes.single().reserve.id
        vm.fundEnvelope(envelopeId, Money(10_000)); advanceUntilIdle()
        vm.addExpense(accountId, Money(5_000), null, null, envelopeId, null, null); advanceUntilIdle()
        assertEquals(Money(5_000), Money(vm.state.value.home!!.envelopes.single().reserve.balancePaisa))
        assertNull(vm.state.value.undoId)
        assertNull(vm.state.value.error)
    }

    @Test fun `binding envelope does not allow overspending beyond unallocated spendable`() = runTest(main.dispatcher) {
        vm.start(); advanceUntilIdle()
        vm.createEnvelope("Rasoi", null); advanceUntilIdle()
        val envelopeId = vm.state.value.home!!.envelopes.single().reserve.id
        vm.fundEnvelope(envelopeId, Money(100_001)); advanceUntilIdle()
        assertEquals(UiTextKey.NOT_ENOUGH_SPENDABLE, vm.state.value.error)
        assertEquals(Money(0), Money(vm.state.value.home!!.envelopes.single().reserve.balancePaisa))
    }

    @Test fun `envelope can be spent into negative and weekly target is computed`() = runTest(main.dispatcher) {
        vm.start(); advanceUntilIdle()
        vm.createEnvelope("Rasoi", Money(8_000)); advanceUntilIdle()
        val envelopeId = vm.state.value.home!!.envelopes.single().reserve.id
        vm.fundEnvelope(envelopeId, Money(10_000)); advanceUntilIdle()
        vm.addExpense(accountId, Money(12_000), null, null, envelopeId, "Bazaar", null); advanceUntilIdle()
        val env = vm.state.value.home!!.envelopes.single()
        assertEquals(Money(-2_000), Money(env.reserve.balancePaisa))
        assertEquals(Money(12_000), env.spentThisWeek)
        assertEquals(Money(-4_000), env.targetLeft)
        assertNull(vm.state.value.error)
    }

    @Test fun `income undo restores cash and clears allocation prompt`() = runTest(main.dispatcher) {
        vm.start(); advanceUntilIdle()
        vm.addIncome(accountId, Money(20_000), "sys-ghar-income", null, "Salary")
        advanceUntilIdle()
        assertEquals(Money(120_000), vm.state.value.home?.spendable)
        assertNotNull(vm.state.value.undoId)
        assertTrue(vm.state.value.offerIncomeAllocation)

        vm.undoLastAdd(); advanceUntilIdle()
        assertEquals(Money(100_000), vm.state.value.home?.spendable)
        assertNull(vm.state.value.undoId)
        assertFalse(vm.state.value.offerIncomeAllocation)
        assertEquals(UiTextKey.UNDONE, vm.state.value.info)
    }

    @Test fun `allocation to bill and goal works and failure keeps prompt open`() = runTest(main.dispatcher) {
        vm.start(); advanceUntilIdle()
        vm.createBill("Bijli", Money(5_000), LocalDate.of(2026, 12, 30), BillRecurrence.ONE_TIME); advanceUntilIdle()
        val billId = vm.state.value.home!!.upcomingBills.single().reserve.id
        vm.createGoal("Eid", Money(20_000)); advanceUntilIdle()
        val goalId = ghar.savingsGoals().single().id
        vm.addIncome(accountId, Money(10_000), null, null, null); advanceUntilIdle()

        vm.allocateIncome(AllocationTarget.Bill(billId), Money(4_000)); advanceUntilIdle()
        assertFalse(vm.state.value.offerIncomeAllocation)
        assertEquals(Money(106_000), vm.state.value.home?.spendable)
        assertEquals(UiTextKey.INCOME_ALLOCATED, vm.state.value.info)

        // Another income offers allocation again.
        vm.addIncome(accountId, Money(10_000), null, null, null); advanceUntilIdle()
        assertTrue(vm.state.value.offerIncomeAllocation)
        // Too much fails, prompt stays open.
        vm.allocateIncome(AllocationTarget.Goal(goalId), Money(999_999)); advanceUntilIdle()
        assertEquals(UiTextKey.NOT_ENOUGH_SPENDABLE, vm.state.value.error)
        assertTrue(vm.state.value.offerIncomeAllocation)

        // Invalid amount fails, prompt stays open.
        vm.allocateIncome(AllocationTarget.Goal(goalId), Money(0)); advanceUntilIdle()
        assertEquals(UiTextKey.INVALID_AMOUNT, vm.state.value.error)
        assertTrue(vm.state.value.offerIncomeAllocation)

        vm.allocateIncome(AllocationTarget.Goal(goalId), Money(3_000)); advanceUntilIdle()
        assertFalse(vm.state.value.offerIncomeAllocation)
        assertEquals(UiTextKey.INCOME_ALLOCATED, vm.state.value.info)
    }

    @Test fun `dismiss allocation clears prompt without writing money`() = runTest(main.dispatcher) {
        vm.start(); advanceUntilIdle()
        vm.addIncome(accountId, Money(10_000), null, null, null); advanceUntilIdle()
        assertTrue(vm.state.value.offerIncomeAllocation)
        vm.dismissIncomeAllocation()
        assertFalse(vm.state.value.offerIncomeAllocation)
        assertEquals(Money(110_000), vm.state.value.home?.spendable)
    }

    @Test fun `bill payment can be rejected and duplicate pay maps to bill already paid`() = runTest(main.dispatcher) {
        vm.start(); advanceUntilIdle()
        vm.createBill("Rent", Money(30_000), LocalDate.of(2026, 12, 30), BillRecurrence.MONTHLY); advanceUntilIdle()
        val billId = vm.state.value.home!!.upcomingBills.single().reserve.id
        vm.payBill(billId, accountId); advanceUntilIdle()
        assertEquals(Money(70_000), vm.state.value.home?.spendable)

        vm.payBill(billId, accountId); advanceUntilIdle()
        assertEquals(UiTextKey.BILL_ALREADY_PAID, vm.state.value.error)
        assertEquals(Money(70_000), vm.state.value.home?.spendable)
    }

    @Test fun `linked reserve payment cannot be edited or deleted from hisaab`() = runTest(main.dispatcher) {
        vm.start(); advanceUntilIdle()
        vm.createBill("Rent", Money(30_000), LocalDate.of(2026, 12, 30), BillRecurrence.ONE_TIME); advanceUntilIdle()
        val billId = vm.state.value.home!!.upcomingBills.single().reserve.id
        vm.payBill(billId, accountId); advanceUntilIdle()
        val paidId = vm.state.value.transactions.single().id

        vm.deleteOrdinary(paidId); advanceUntilIdle()
        assertEquals(UiTextKey.ENTRY_CANNOT_BE_EDITED, vm.state.value.error)
        assertEquals(1, vm.state.value.transactions.size)

        vm.updateOrdinary(paidId, Money(1_000), null, null, "x"); advanceUntilIdle()
        assertEquals(UiTextKey.ENTRY_CANNOT_BE_EDITED, vm.state.value.error)
        assertEquals(30_000L, vm.state.value.transactions.single().amountPaisa)
    }

    @Test fun `ordinary transaction can be updated and deleted`() = runTest(main.dispatcher) {
        vm.start(); advanceUntilIdle()
        vm.addExpense(accountId, Money(10_000), null, null, null, "Chai", null); advanceUntilIdle()
        val id = vm.state.value.transactions.single().id
        vm.updateOrdinary(id, Money(4_000), "sys-ghar-food", null, "Chai edit"); advanceUntilIdle()
        assertEquals(4_000L, vm.state.value.transactions.single().amountPaisa)
        assertEquals("sys-ghar-food", vm.state.value.transactions.single().categoryId)
        assertEquals(Money(96_000), vm.state.value.home?.spendable)

        vm.deleteOrdinary(id); advanceUntilIdle()
        assertTrue(vm.state.value.transactions.isEmpty())
        assertEquals(Money(100_000), vm.state.value.home?.spendable)
    }

    @Test fun `unknown failures map to generic error`() = runTest(main.dispatcher) {
        vm.start(); advanceUntilIdle()
        vm.createEnvelope("Rasoi", null); advanceUntilIdle()
        val envelopeId = vm.state.value.home!!.envelopes.single().reserve.id
        vm.fundEnvelope(envelopeId, Money(10_000)); advanceUntilIdle()
        vm.releaseEnvelope(envelopeId, Money(20_000)); advanceUntilIdle()
        assertEquals(UiTextKey.SOMETHING_WENT_WRONG, vm.state.value.error)
    }

    @Test fun `search filters ghar transactions`() = runTest(main.dispatcher) {
        vm.start(); advanceUntilIdle()
        vm.addExpense(accountId, Money(10_000), "sys-ghar-food", null, null, "Chai", null); advanceUntilIdle()
        vm.addExpense(accountId, Money(5_000), "sys-ghar-transport", null, null, "Bus", null); advanceUntilIdle()
        vm.setSearch("chai"); advanceUntilIdle()
        assertEquals(1, vm.state.value.transactions.size)
        assertEquals("Chai", vm.state.value.transactions.single().note)
        vm.setSearch(""); advanceUntilIdle()
        assertEquals(2, vm.state.value.transactions.size)
    }

    @Test fun `create goal and contribute withdraw`() = runTest(main.dispatcher) {
        vm.start(); advanceUntilIdle()
        vm.createGoal("Eid", Money(50_000)); advanceUntilIdle()
        val goal = ghar.savingsGoals().single()
        vm.contributeGoal(goal.id, Money(10_000)); advanceUntilIdle()
        assertEquals(Money(90_000), vm.state.value.home?.spendable)
        vm.withdrawGoal(goal.id, Money(4_000)); advanceUntilIdle()
        assertEquals(Money(94_000), vm.state.value.home?.spendable)
        assertEquals(0L, ghar.savingsGoals().single().balancePaisa - 6_000)
    }

    @Test fun `bill payment publishes explicit completion token without needing an observed busy frame`() =
        runTest(main.dispatcher) {
            vm.start(); advanceUntilIdle()
            vm.createBill("Rent", Money(30_000), LocalDate.of(2026, 12, 30), BillRecurrence.ONE_TIME)
            advanceUntilIdle()
            val billId = vm.state.value.home!!.upcomingBills.single().reserve.id
            val initialToken = vm.state.value.payBillCompletionToken
            val observed = mutableListOf<GharUiState>()
            val job = launch(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) {
                vm.state.filter { !it.busy }.collect { observed += it }
            }

            vm.payBill(billId, accountId)
            advanceUntilIdle()

            val finalState = vm.state.value
            assertEquals(initialToken + 1, finalState.payBillCompletionToken)
            assertFalse(finalState.busy)
            assertNull(finalState.error)
            assertTrue(finalState.home!!.upcomingBills.none { it.reserve.id == billId })
            assertTrue(observed.isNotEmpty())
            assertEquals(initialToken + 1, observed.last().payBillCompletionToken)
            job.cancel()

            // A failed attempt also advances the token so the dialog cannot get stuck.
            vm.payBill(billId, accountId)
            advanceUntilIdle()
            assertEquals(initialToken + 2, vm.state.value.payBillCompletionToken)
            assertEquals(UiTextKey.BILL_ALREADY_PAID, vm.state.value.error)
        }

    @Test fun `form save tokens distinguish success from failure and keep inline error`() =
        runTest(main.dispatcher) {
            vm.start(); advanceUntilIdle()
            assertEquals(0L, vm.state.value.formSaveToken)
            assertEquals(0L, vm.state.value.formSaveErrorToken)
            assertNull(vm.state.value.formSaveError)

            vm.addExpense(accountId, Money(0), null, null, null, null, null)
            advanceUntilIdle()
            assertEquals(0L, vm.state.value.formSaveToken)
            assertEquals(1L, vm.state.value.formSaveErrorToken)
            assertEquals(UiTextKey.INVALID_AMOUNT, vm.state.value.formSaveError)
            assertEquals(UiTextKey.INVALID_AMOUNT, vm.state.value.error)

            // Consuming the snackbar must not hide the inline form error.
            vm.consumeMessage()
            assertNull(vm.state.value.error)
            assertEquals(UiTextKey.INVALID_AMOUNT, vm.state.value.formSaveError)
            assertEquals(0L, vm.state.value.formSaveToken)

            // Retrying still fails: the error token advances again.
            vm.addExpense(accountId, Money(0), null, null, null, null, null)
            advanceUntilIdle()
            assertEquals(2L, vm.state.value.formSaveErrorToken)
            assertEquals(0L, vm.state.value.formSaveToken)

            // Success advances only the success token and clears the inline error.
            vm.addExpense(accountId, Money(10_000), "sys-ghar-food", null, null, null, null)
            advanceUntilIdle()
            assertEquals(1L, vm.state.value.formSaveToken)
            assertEquals(2L, vm.state.value.formSaveErrorToken)
            assertNull(vm.state.value.formSaveError)

            // A later failure advances the error token without moving the success token.
            vm.fundEnvelope("missing-envelope", Money(1_000))
            advanceUntilIdle()
            assertEquals(1L, vm.state.value.formSaveToken)
            assertEquals(3L, vm.state.value.formSaveErrorToken)
            assertEquals(UiTextKey.SOMETHING_WENT_WRONG, vm.state.value.formSaveError)
        }

    @Test fun `archived category is rejected through the view model without writing`() = runTest(main.dispatcher) {
        val archived = taxonomy.createCategory(BookType.GHAR, CategoryKind.EXPENSE, "Old")
        taxonomy.archiveCategory(archived)
        vm.start(); advanceUntilIdle()
        val initialSuccess = vm.state.value.formSaveToken

        vm.addExpense(accountId, Money(10_000), archived, null, null, "Old cat", null)
        advanceUntilIdle()

        assertEquals(UiTextKey.SOMETHING_WENT_WRONG, vm.state.value.error)
        assertEquals(UiTextKey.SOMETHING_WENT_WRONG, vm.state.value.formSaveError)
        assertEquals(initialSuccess, vm.state.value.formSaveToken)
        assertEquals(1L, vm.state.value.formSaveErrorToken)
        assertTrue(vm.state.value.transactions.isEmpty())
    }

    @Test fun `consume message clears info error and undo id`() = runTest(main.dispatcher) {
        vm.start(); advanceUntilIdle()
        vm.addExpense(accountId, Money(10_000), null, null, null, null, null); advanceUntilIdle()
        assertNotNull(vm.state.value.undoId)
        vm.addExpense(accountId, Money(0), null, null, null, null, null); advanceUntilIdle()
        assertNotNull(vm.state.value.error)
        vm.consumeMessage()
        assertNull(vm.state.value.undoId)
        assertNull(vm.state.value.error)
        assertNull(vm.state.value.info)
    }
}

private class ThrowingBillReminderScheduler : BillReminderScheduler {
    var calls: Int = 0
        private set

    override suspend fun rescheduleAll() {
        calls++
        throw IllegalStateException("scheduler failed")
    }
}
