package pk.khidmat.gharkarobar.data.repository

import androidx.room.withTransaction
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.WeekFields
import java.util.UUID
import pk.khidmat.gharkarobar.data.local.AppDatabase
import pk.khidmat.gharkarobar.data.local.ReserveEntity
import pk.khidmat.gharkarobar.data.local.ReserveMovementEntity
import pk.khidmat.gharkarobar.domain.ghar.GharCalculator
import pk.khidmat.gharkarobar.domain.model.BillRecurrence
import pk.khidmat.gharkarobar.domain.model.BookType
import pk.khidmat.gharkarobar.domain.model.DuplicateBillPaymentException
import pk.khidmat.gharkarobar.domain.model.InsufficientAccountBalanceException
import pk.khidmat.gharkarobar.domain.model.InsufficientUnallocatedSpendableException
import pk.khidmat.gharkarobar.domain.model.InvalidAmountException
import pk.khidmat.gharkarobar.domain.model.ReserveKind
import pk.khidmat.gharkarobar.domain.model.ReserveMovementKind
import pk.khidmat.gharkarobar.domain.model.TxnKind
import pk.khidmat.gharkarobar.domain.money.Money

data class EnvelopeSnapshot(
    val reserve: ReserveEntity,
    val spentThisWeek: Money,
    val targetLeft: Money?,
)

data class BillSnapshot(
    val reserve: ReserveEntity,
    val amount: Money,
    val dueDate: LocalDate?,
)

data class GharHomeSnapshot(
    val gharCash: Money,
    val billReserved: Money,
    val savingsReserved: Money,
    val spendable: Money,
    val unallocatedSpendable: Money,
    val envelopes: List<EnvelopeSnapshot>,
    val upcomingBills: List<BillSnapshot>,
)

class GharRepository(
    private val db: AppDatabase,
    private val ledger: LedgerRepository,
    private val clock: Clock = Clock.system(ZoneId.of("Asia/Karachi")),
    private val newId: () -> String = { UUID.randomUUID().toString() },
) {
    private val zone: ZoneId = ZoneId.of("Asia/Karachi")

    suspend fun createEnvelope(name: String, weeklyTarget: Money? = null): String {
        require(name.isNotBlank()) { "Envelope name is required" }
        weeklyTarget?.let { requirePositive(it) }
        val id = newId()
        db.reserveDao().insert(
            ReserveEntity(
                id = id,
                book = BookType.GHAR,
                kind = ReserveKind.SPENDING_ENVELOPE,
                name = name.trim(),
                weeklyTargetPaisa = weeklyTarget?.paisa,
            )
        )
        return id
    }

    suspend fun fundEnvelope(envelopeId: String, amount: Money, atMillis: Long = clock.millis()) {
        requirePositive(amount)
        db.withTransaction {
            val envelope = requireReserve(envelopeId, ReserveKind.SPENDING_ENVELOPE)
            ensureUnallocatedAvailable(amount)
            db.reserveDao().update(envelope.copy(balancePaisa = envelope.balancePaisa + amount.paisa))
            insertMovement(envelopeId, ReserveMovementKind.FUND, amount.paisa, atMillis)
        }
    }

    suspend fun releaseEnvelope(envelopeId: String, amount: Money, atMillis: Long = clock.millis()) {
        requirePositive(amount)
        db.withTransaction {
            val envelope = requireReserve(envelopeId, ReserveKind.SPENDING_ENVELOPE)
            if (amount.paisa > envelope.balancePaisa) throw InsufficientAccountBalanceException()
            db.reserveDao().update(envelope.copy(balancePaisa = envelope.balancePaisa - amount.paisa))
            insertMovement(envelopeId, ReserveMovementKind.RELEASE, -amount.paisa, atMillis)
        }
    }

    suspend fun recordExpense(
        accountId: String,
        amount: Money,
        categoryId: String? = null,
        contactId: String? = null,
        envelopeId: String? = null,
        note: String? = null,
        receiptPhotoPath: String? = null,
        atMillis: Long = clock.millis(),
    ): String {
        requirePositive(amount)
        return db.withTransaction {
            val txId = ledger.recordExpense(
                book = BookType.GHAR,
                accountId = accountId,
                amount = amount,
                categoryId = categoryId,
                contactId = contactId,
                note = note,
                receiptPhotoPath = receiptPhotoPath,
                atMillis = atMillis,
                reserveId = envelopeId,
            )
            if (envelopeId != null) {
                val envelope = requireReserve(envelopeId, ReserveKind.SPENDING_ENVELOPE)
                db.reserveDao().update(envelope.copy(balancePaisa = envelope.balancePaisa - amount.paisa))
                insertMovement(
                    reserveId = envelopeId,
                    kind = ReserveMovementKind.SPEND,
                    amountPaisa = -amount.paisa,
                    atMillis = atMillis,
                    transactionId = txId,
                )
            }
            txId
        }
    }

    suspend fun recordIncome(
        accountId: String,
        amount: Money,
        categoryId: String? = null,
        contactId: String? = null,
        note: String? = null,
        atMillis: Long = clock.millis(),
    ): String = ledger.recordIncome(
        book = BookType.GHAR,
        accountId = accountId,
        amount = amount,
        categoryId = categoryId,
        contactId = contactId,
        note = note,
        atMillis = atMillis,
    )

    suspend fun createBill(name: String, amount: Money, dueDate: LocalDate, recurrence: BillRecurrence): String {
        require(name.isNotBlank()) { "Bill name is required" }
        requirePositive(amount)
        val id = newId()
        db.reserveDao().insert(
            ReserveEntity(
                id = id,
                book = BookType.GHAR,
                kind = ReserveKind.BILL,
                name = name.trim(),
                targetPaisa = amount.paisa,
                dueDateEpochDay = dueDate.toEpochDay(),
                recurrence = recurrence,
            )
        )
        return id
    }

    suspend fun fundBill(billId: String, amount: Money, atMillis: Long = clock.millis()) {
        requirePositive(amount)
        db.withTransaction {
            val bill = requireReserve(billId, ReserveKind.BILL)
            ensureUnallocatedAvailable(amount)
            db.reserveDao().update(bill.copy(balancePaisa = bill.balancePaisa + amount.paisa))
            insertMovement(billId, ReserveMovementKind.FUND, amount.paisa, atMillis)
        }
    }

    suspend fun markBillPaid(
        billId: String,
        accountId: String,
        categoryId: String? = null,
        atMillis: Long = clock.millis(),
    ): String {
        return db.withTransaction {
            val bill = requireReserve(billId, ReserveKind.BILL, allowArchived = true)
            val lastPaid = bill.lastPaidAtEpochMillis
            if (lastPaid != null && atMillis - lastPaid < 60_000L) {
                throw DuplicateBillPaymentException()
            }
            if (bill.isArchived) throw IllegalStateException("Reserve is archived: $billId")
            val amount = Money(bill.targetPaisa ?: 0L)
            requirePositive(amount)
            val txId = ledger.recordExpense(
                book = BookType.GHAR,
                accountId = accountId,
                amount = amount,
                categoryId = categoryId,
                note = bill.name,
                atMillis = atMillis,
                reserveId = billId,
            )
            val reserveDeduction = minOf(bill.balancePaisa, amount.paisa)
            val updated = when (bill.recurrence) {
                BillRecurrence.ONE_TIME -> bill.copy(
                    balancePaisa = bill.balancePaisa - reserveDeduction,
                    lastPaidAtEpochMillis = atMillis,
                    isArchived = true,
                )
                BillRecurrence.MONTHLY -> {
                    val due = bill.dueDateEpochDay?.let(LocalDate::ofEpochDay)
                        ?: LocalDate.ofInstant(Instant.ofEpochMilli(atMillis), zone)
                    bill.copy(
                        balancePaisa = 0L,
                        dueDateEpochDay = GharCalculator.nextMonthlyDueDate(due).toEpochDay(),
                        lastPaidAtEpochMillis = atMillis,
                    )
                }
            }
            db.reserveDao().update(updated)
            insertMovement(
                reserveId = billId,
                kind = ReserveMovementKind.BILL_PAYMENT,
                amountPaisa = -reserveDeduction,
                atMillis = atMillis,
                transactionId = txId,
            )
            txId
        }
    }

    suspend fun createSavingsGoal(name: String, target: Money): String {
        require(name.isNotBlank()) { "Savings goal name is required" }
        requirePositive(target)
        val id = newId()
        db.reserveDao().insert(
            ReserveEntity(
                id = id,
                book = BookType.GHAR,
                kind = ReserveKind.SAVINGS_GOAL,
                name = name.trim(),
                targetPaisa = target.paisa,
            )
        )
        return id
    }

    suspend fun contributeSavings(goalId: String, amount: Money, atMillis: Long = clock.millis()) {
        requirePositive(amount)
        db.withTransaction {
            val goal = requireReserve(goalId, ReserveKind.SAVINGS_GOAL)
            ensureUnallocatedAvailable(amount)
            db.reserveDao().update(goal.copy(balancePaisa = goal.balancePaisa + amount.paisa))
            insertMovement(goalId, ReserveMovementKind.SAVINGS_CONTRIBUTION, amount.paisa, atMillis)
        }
    }

    suspend fun withdrawSavings(goalId: String, amount: Money, atMillis: Long = clock.millis()) {
        requirePositive(amount)
        db.withTransaction {
            val goal = requireReserve(goalId, ReserveKind.SAVINGS_GOAL)
            if (amount.paisa > goal.balancePaisa) throw InsufficientAccountBalanceException()
            db.reserveDao().update(goal.copy(balancePaisa = goal.balancePaisa - amount.paisa))
            insertMovement(goalId, ReserveMovementKind.SAVINGS_WITHDRAWAL, -amount.paisa, atMillis)
        }
    }

    suspend fun savingsGoals(): List<ReserveEntity> {
        return db.reserveDao().getByBook(BookType.GHAR)
            .filter { it.kind == ReserveKind.SAVINGS_GOAL && !it.isArchived }
            .sortedBy { it.name.lowercase() }
    }

    suspend fun homeSnapshot(atMillis: Long = clock.millis()): GharHomeSnapshot {
        val state = currentCashAndReserved()
        val spendable = GharCalculator.spendable(state.gharCash, state.billReserved, state.savingsReserved)
        val unallocated = GharCalculator.unallocatedSpendable(spendable, state.envelopes.map { Money(it.balancePaisa) })

        val weekRange = currentWeekRange(atMillis)
        val envelopeSnapshots = state.envelopes.map { env ->
            val spent = db.transactionDao().getByReserveId(env.id)
                .asSequence()
                .filter { it.kind == TxnKind.EXPENSE }
                .filter { it.occurredAtEpochMillis in weekRange.first..weekRange.second }
                .sumOf { it.amountPaisa }
                .let(::Money)
            val targetLeft = env.weeklyTargetPaisa?.let { GharCalculator.targetLeft(Money(it), spent) }
            EnvelopeSnapshot(reserve = env, spentThisWeek = spent, targetLeft = targetLeft)
        }

        val billSnapshots = state.bills
            .sortedBy { it.dueDateEpochDay ?: Long.MAX_VALUE }
            .map { bill ->
                BillSnapshot(
                    reserve = bill,
                    amount = Money(bill.targetPaisa ?: 0L),
                    dueDate = bill.dueDateEpochDay?.let(LocalDate::ofEpochDay),
                )
            }

        return GharHomeSnapshot(
            gharCash = state.gharCash,
            billReserved = state.billReserved,
            savingsReserved = state.savingsReserved,
            spendable = spendable,
            unallocatedSpendable = unallocated,
            envelopes = envelopeSnapshots,
            upcomingBills = billSnapshots,
        )
    }

    private suspend fun ensureUnallocatedAvailable(amount: Money) {
        val state = currentCashAndReserved()
        val spendable = GharCalculator.spendable(state.gharCash, state.billReserved, state.savingsReserved)
        val unallocated = GharCalculator.unallocatedSpendable(spendable, state.envelopes.map { Money(it.balancePaisa) })
        if (amount.paisa > unallocated.paisa) throw InsufficientUnallocatedSpendableException()
    }

    private data class CashReserved(
        val gharCash: Money,
        val billReserved: Money,
        val savingsReserved: Money,
        val envelopes: List<ReserveEntity>,
        val bills: List<ReserveEntity>,
    )

    private suspend fun currentCashAndReserved(): CashReserved {
        val gharCash = ledger.accountBalances(BookType.GHAR).fold(Money(0)) { acc, b -> acc + b.balance }
        val reserves = db.reserveDao().getByBook(BookType.GHAR).filterNot { it.isArchived }
        val bills = reserves.filter { it.kind == ReserveKind.BILL }
        val savings = reserves.filter { it.kind == ReserveKind.SAVINGS_GOAL }
        val envelopes = reserves.filter { it.kind == ReserveKind.SPENDING_ENVELOPE }
        val billReserved = bills.fold(Money(0)) { acc, r -> acc + Money(r.balancePaisa) }
        val savingsReserved = savings.fold(Money(0)) { acc, r -> acc + Money(r.balancePaisa) }
        return CashReserved(gharCash, billReserved, savingsReserved, envelopes, bills)
    }

    private suspend fun requireReserve(
        id: String,
        expectedKind: ReserveKind,
        allowArchived: Boolean = false,
    ): ReserveEntity {
        val reserve = db.reserveDao().getById(id) ?: throw NoSuchElementException("Reserve not found: $id")
        if (reserve.book != BookType.GHAR) throw IllegalArgumentException("Reserve does not belong to GHAR: $id")
        if (reserve.kind != expectedKind) throw IllegalArgumentException("Reserve kind mismatch for: $id")
        if (!allowArchived && reserve.isArchived) throw IllegalStateException("Reserve is archived: $id")
        return reserve
    }

    private suspend fun insertMovement(
        reserveId: String,
        kind: ReserveMovementKind,
        amountPaisa: Long,
        atMillis: Long,
        transactionId: String? = null,
    ) {
        db.reserveMovementDao().insert(
            ReserveMovementEntity(
                id = newId(),
                reserveId = reserveId,
                kind = kind,
                amountPaisa = amountPaisa,
                transactionId = transactionId,
                occurredAtEpochMillis = atMillis,
            )
        )
    }

    private fun currentWeekRange(atMillis: Long): Pair<Long, Long> {
        val localDate = Instant.ofEpochMilli(atMillis).atZone(zone).toLocalDate()
        val wf = WeekFields.ISO
        val startOfWeek = localDate.with(wf.dayOfWeek(), 1)
        val startMillis = startOfWeek.atStartOfDay(zone).toInstant().toEpochMilli()
        val endMillis = startOfWeek.plusDays(7).atStartOfDay(zone).toInstant().toEpochMilli() - 1
        return startMillis to endMillis
    }

    private fun requirePositive(amount: Money) {
        if (amount.paisa <= 0L) throw InvalidAmountException()
    }
}

