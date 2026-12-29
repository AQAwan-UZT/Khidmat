package pk.khidmat.gharkarobar.data.repository

import androidx.room.withTransaction
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID
import pk.khidmat.gharkarobar.data.local.AccountEntity
import pk.khidmat.gharkarobar.data.local.AppDatabase
import pk.khidmat.gharkarobar.data.local.ContactEntity
import pk.khidmat.gharkarobar.data.local.LedgerTransactionEntity
import pk.khidmat.gharkarobar.domain.karobar.CustomerEntry
import pk.khidmat.gharkarobar.domain.karobar.CustomerEntryKind
import pk.khidmat.gharkarobar.domain.karobar.KarobarCalculator
import pk.khidmat.gharkarobar.domain.karobar.SaleRecord
import pk.khidmat.gharkarobar.domain.model.BookType
import pk.khidmat.gharkarobar.domain.model.ContactKind
import pk.khidmat.gharkarobar.domain.model.InvalidAmountException
import pk.khidmat.gharkarobar.domain.model.TxnKind
import pk.khidmat.gharkarobar.domain.money.Money

data class CustomerBalance(
    val customer: ContactEntity,
    val balance: Money,
)

data class KarobarSummary(
    val todaySales: Money,
    val cashReceived: Money,
    val todayExpenses: Money,
    val outstandingUdhaar: Money,
    val advances: Money,
)

class KarobarRepository(
    private val db: AppDatabase,
    private val ledger: LedgerRepository,
    private val clock: Clock = Clock.system(ZoneId.of("Asia/Karachi")),
    private val newId: () -> String = { UUID.randomUUID().toString() },
) {
    private val zone: ZoneId = ZoneId.of("Asia/Karachi")

    suspend fun createCustomer(
        name: String,
        openingUdhaar: Money,
        phone: String? = null,
        atMillis: Long = clock.millis(),
    ): String {
        require(name.isNotBlank()) { "Customer name is required" }
        if (openingUdhaar.paisa < 0L) throw InvalidAmountException()
        return db.withTransaction {
            val customerId = newId()
            db.contactDao().insert(
                ContactEntity(
                    id = customerId,
                    book = BookType.KAROBAR,
                    kind = ContactKind.CUSTOMER,
                    name = name.trim(),
                    phone = phone?.trim()?.takeIf { it.isNotEmpty() },
                )
            )
            if (openingUdhaar.paisa > 0L) {
                db.transactionDao().insert(
                    LedgerTransactionEntity(
                        id = newId(),
                        book = BookType.KAROBAR,
                        accountId = null,
                        kind = TxnKind.CUSTOMER_OPENING_BALANCE,
                        amountPaisa = openingUdhaar.paisa,
                        contactId = customerId,
                        occurredAtEpochMillis = atMillis,
                    )
                )
            }
            customerId
        }
    }

    suspend fun recordCreditSale(
        customerId: String,
        amount: Money,
        categoryId: String? = null,
        note: String? = null,
        dueDate: LocalDate? = null,
        atMillis: Long = clock.millis(),
    ): String {
        requirePositive(amount)
        return db.withTransaction {
            requireActiveCustomer(customerId)
            ledger.validateCategoryReference(BookType.KAROBAR, TxnKind.SALE_CREDIT, categoryId)
            val id = newId()
            db.transactionDao().insert(
                LedgerTransactionEntity(
                    id = id,
                    book = BookType.KAROBAR,
                    accountId = null,
                    kind = TxnKind.SALE_CREDIT,
                    amountPaisa = amount.paisa,
                    categoryId = categoryId,
                    contactId = customerId,
                    note = note,
                    occurredAtEpochMillis = atMillis,
                    dueDateEpochDay = dueDate?.toEpochDay(),
                )
            )
            id
        }
    }

    suspend fun recordCashSale(
        accountId: String,
        amount: Money,
        categoryId: String? = null,
        note: String? = null,
        atMillis: Long = clock.millis(),
    ): String {
        requirePositive(amount)
        return db.withTransaction {
            requireActiveKarobarAccount(accountId)
            ledger.validateCategoryReference(BookType.KAROBAR, TxnKind.SALE_CASH, categoryId)
            val id = newId()
            db.transactionDao().insert(
                LedgerTransactionEntity(
                    id = id,
                    book = BookType.KAROBAR,
                    accountId = accountId,
                    kind = TxnKind.SALE_CASH,
                    amountPaisa = amount.paisa,
                    categoryId = categoryId,
                    note = note,
                    occurredAtEpochMillis = atMillis,
                )
            )
            id
        }
    }

    suspend fun recordPayment(
        customerId: String,
        accountId: String,
        amount: Money,
        note: String? = null,
        atMillis: Long = clock.millis(),
    ): String {
        requirePositive(amount)
        return db.withTransaction {
            requireActiveCustomer(customerId)
            requireActiveKarobarAccount(accountId)
            val id = newId()
            db.transactionDao().insert(
                LedgerTransactionEntity(
                    id = id,
                    book = BookType.KAROBAR,
                    accountId = accountId,
                    kind = TxnKind.PAYMENT_RECEIVED,
                    amountPaisa = amount.paisa,
                    contactId = customerId,
                    note = note,
                    occurredAtEpochMillis = atMillis,
                )
            )
            id
        }
    }

    suspend fun recordBusinessExpense(
        accountId: String,
        amount: Money,
        categoryId: String? = null,
        note: String? = null,
        receiptPhotoPath: String? = null,
        atMillis: Long = clock.millis(),
    ): String {
        requirePositive(amount)
        return db.withTransaction {
            requireActiveKarobarAccount(accountId)
            ledger.validateCategoryReference(BookType.KAROBAR, TxnKind.EXPENSE, categoryId)
            val id = newId()
            db.transactionDao().insert(
                LedgerTransactionEntity(
                    id = id,
                    book = BookType.KAROBAR,
                    accountId = accountId,
                    kind = TxnKind.EXPENSE,
                    amountPaisa = amount.paisa,
                    categoryId = categoryId,
                    note = note,
                    occurredAtEpochMillis = atMillis,
                    receiptPhotoPath = receiptPhotoPath,
                )
            )
            id
        }
    }

    suspend fun customers(): List<CustomerBalance> {
        val contacts = db.contactDao()
            .getByBookAndKind(BookType.KAROBAR, ContactKind.CUSTOMER)
            .filterNot { it.isArchived }
        val txns = db.transactionDao().getByBook(BookType.KAROBAR)
        return contacts.map { customer ->
            val balance = customerBalanceFor(customer.id, txns)
            CustomerBalance(customer = customer, balance = balance)
        }.sortedByDescending { it.balance.paisa }
    }

    suspend fun customerLedger(customerId: String): List<LedgerTransactionEntity> {
        requireKarobarCustomer(customerId)
        return db.transactionDao().getByBookAndContact(BookType.KAROBAR, customerId)
            .filter { it.book == BookType.KAROBAR }
            .sortedWith(compareBy<LedgerTransactionEntity> { it.occurredAtEpochMillis }.thenBy { it.id })
    }

    suspend fun summary(atMillis: Long = clock.millis()): KarobarSummary {
        val txns = db.transactionDao().getByBook(BookType.KAROBAR)
        val dayRange = dayRange(atMillis)
        val today = txns.filter { it.occurredAtEpochMillis in dayRange }

        val sales = today
            .filter { it.kind == TxnKind.SALE_CASH || it.kind == TxnKind.SALE_CREDIT }
            .map { SaleRecord(paidInCash = it.kind == TxnKind.SALE_CASH, amount = Money(it.amountPaisa)) }
        val payments = today
            .filter { it.kind == TxnKind.PAYMENT_RECEIVED }
            .map { Money(it.amountPaisa) }
        val todayExpenses = today
            .filter { it.kind == TxnKind.EXPENSE }
            .fold(Money(0)) { acc, txn -> acc + Money(txn.amountPaisa) }

        val customerContacts = db.contactDao()
            .getByBookAndKind(BookType.KAROBAR, ContactKind.CUSTOMER)
            .filterNot { it.isArchived }
        val allBalances = customerContacts.map { customerBalanceFor(it.id, txns) }

        return KarobarSummary(
            todaySales = KarobarCalculator.aajKiSale(sales),
            cashReceived = KarobarCalculator.cashReceived(sales, payments),
            todayExpenses = todayExpenses,
            outstandingUdhaar = KarobarCalculator.udhaarBaqi(allBalances),
            advances = KarobarCalculator.advances(allBalances),
        )
    }

    private fun customerBalanceFor(customerId: String, txns: List<LedgerTransactionEntity>): Money {
        val entries = txns.mapNotNull { txn ->
            if (txn.contactId != customerId) return@mapNotNull null
            when (txn.kind) {
                TxnKind.CUSTOMER_OPENING_BALANCE -> CustomerEntry(CustomerEntryKind.OPENING_BALANCE, Money(txn.amountPaisa))
                TxnKind.SALE_CREDIT -> CustomerEntry(CustomerEntryKind.CREDIT_SALE, Money(txn.amountPaisa))
                TxnKind.PAYMENT_RECEIVED -> CustomerEntry(CustomerEntryKind.PAYMENT, Money(txn.amountPaisa))
                else -> null
            }
        }
        return KarobarCalculator.customerBalance(entries)
    }

    private fun dayRange(atMillis: Long): LongRange {
        val day = Instant.ofEpochMilli(atMillis).atZone(zone).toLocalDate()
        val start = day.atStartOfDay(zone).toInstant().toEpochMilli()
        val nextStart = day.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        return start until nextStart
    }

    private suspend fun requireKarobarCustomer(customerId: String): ContactEntity {
        val contact = db.contactDao().getById(customerId)
            ?: throw NoSuchElementException("Customer not found: $customerId")
        if (contact.book != BookType.KAROBAR || contact.kind != ContactKind.CUSTOMER) {
            throw IllegalArgumentException("Contact is not a Karobar customer: $customerId")
        }
        return contact
    }

    private suspend fun requireActiveCustomer(customerId: String): ContactEntity {
        val contact = requireKarobarCustomer(customerId)
        if (contact.isArchived) throw IllegalStateException("Customer is archived: $customerId")
        return contact
    }

    private suspend fun requireActiveKarobarAccount(accountId: String): AccountEntity {
        val account = db.accountDao().getById(accountId)
            ?: throw NoSuchElementException("Account not found: $accountId")
        if (account.book != BookType.KAROBAR) {
            throw IllegalArgumentException("Account does not belong to KAROBAR: $accountId")
        }
        if (account.isArchived) throw IllegalStateException("Account is archived: $accountId")
        return account
    }

    private fun requirePositive(amount: Money) {
        if (amount.paisa <= 0L) throw InvalidAmountException()
    }
}
