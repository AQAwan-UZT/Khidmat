package pk.khidmat.gharkarobar.data.repository

import androidx.room.withTransaction
import java.time.Clock
import java.time.ZoneId
import java.util.UUID
import pk.khidmat.gharkarobar.data.local.AccountEntity
import pk.khidmat.gharkarobar.data.local.AppDatabase
import pk.khidmat.gharkarobar.data.local.LedgerTransactionEntity
import pk.khidmat.gharkarobar.domain.model.AccountKind
import pk.khidmat.gharkarobar.domain.model.BookType
import pk.khidmat.gharkarobar.domain.model.CategoryKind
import pk.khidmat.gharkarobar.domain.model.ContactKind
import pk.khidmat.gharkarobar.domain.model.InsufficientAccountBalanceException
import pk.khidmat.gharkarobar.domain.model.InvalidAmountException
import pk.khidmat.gharkarobar.domain.model.LinkedEntryEditException
import pk.khidmat.gharkarobar.domain.model.TxnKind
import pk.khidmat.gharkarobar.domain.money.Money

class LedgerRepository(
    private val db: AppDatabase,
    private val clock: Clock = Clock.system(ZoneId.of("Asia/Karachi")),
    private val newId: () -> String = { UUID.randomUUID().toString() },
) {
    suspend fun createAccount(book: BookType, name: String, kind: AccountKind, openingBalance: Money): String {
        require(name.isNotBlank()) { "Account name is required" }
        val id = newId()
        db.accountDao().insert(
            AccountEntity(
                id = id,
                book = book,
                name = name.trim(),
                kind = kind,
                openingBalancePaisa = openingBalance.paisa,
            )
        )
        return id
    }

    suspend fun accountBalances(book: BookType): List<AccountBalance> {
        val accounts = db.accountDao().getAll().filter { it.book == book }
        val txns = db.transactionDao().getAll()
        return accounts.map { account ->
            val txnEffect = txns.asSequence()
                .filter { it.accountId == account.id }
                .sumOf { it.balanceEffectPaisa() }
            AccountBalance(account = account, balance = Money(account.openingBalancePaisa + txnEffect))
        }
    }

    suspend fun recordIncome(
        book: BookType,
        accountId: String,
        amount: Money,
        categoryId: String? = null,
        contactId: String? = null,
        note: String? = null,
        atMillis: Long = clock.millis(),
    ): String = recordSimple(
        book = book,
        accountId = accountId,
        kind = TxnKind.INCOME,
        amount = amount,
        categoryId = categoryId,
        contactId = contactId,
        note = note,
        atMillis = atMillis,
    )

    suspend fun recordExpense(
        book: BookType,
        accountId: String,
        amount: Money,
        categoryId: String? = null,
        contactId: String? = null,
        note: String? = null,
        receiptPhotoPath: String? = null,
        atMillis: Long = clock.millis(),
        reserveId: String? = null,
    ): String = recordSimple(
        book = book,
        accountId = accountId,
        kind = TxnKind.EXPENSE,
        amount = amount,
        categoryId = categoryId,
        contactId = contactId,
        note = note,
        receiptPhotoPath = receiptPhotoPath,
        atMillis = atMillis,
        reserveId = reserveId,
    )

    suspend fun recordTransfer(
        book: BookType,
        fromAccountId: String,
        toAccountId: String,
        amount: Money,
        note: String? = null,
        atMillis: Long = clock.millis(),
    ): String {
        requirePositive(amount)
        if (fromAccountId == toAccountId) throw IllegalArgumentException("Transfer accounts must be different")
        return db.withTransaction {
            val from = requireAccount(fromAccountId)
            val to = requireAccount(toAccountId)
            if (from.book != book || to.book != book) {
                throw IllegalArgumentException("Transfer accounts must belong to the same book")
            }
            ensureSufficientBalance(fromAccountId, amount)
            val groupId = newId()
            val outId = newId()
            val inId = newId()
            db.transactionDao().insert(
                LedgerTransactionEntity(
                    id = outId,
                    book = book,
                    accountId = fromAccountId,
                    kind = TxnKind.TRANSFER_OUT,
                    amountPaisa = amount.paisa,
                    transferGroupId = groupId,
                    note = note,
                    occurredAtEpochMillis = atMillis,
                )
            )
            db.transactionDao().insert(
                LedgerTransactionEntity(
                    id = inId,
                    book = book,
                    accountId = toAccountId,
                    kind = TxnKind.TRANSFER_IN,
                    amountPaisa = amount.paisa,
                    transferGroupId = groupId,
                    note = note,
                    occurredAtEpochMillis = atMillis,
                )
            )
            groupId
        }
    }

    suspend fun recordCrossBookTransfer(
        fromAccountId: String,
        toAccountId: String,
        amount: Money,
        note: String? = null,
        atMillis: Long = clock.millis(),
    ): String {
        requirePositive(amount)
        if (fromAccountId == toAccountId) throw IllegalArgumentException("Transfer accounts must be different")
        return db.withTransaction {
            val from = requireAccount(fromAccountId)
            val to = requireAccount(toAccountId)
            if (from.book == to.book) {
                throw IllegalArgumentException("Cross-book transfer requires accounts in different books")
            }
            ensureSufficientBalance(fromAccountId, amount)
            val groupId = newId()
            db.transactionDao().insert(
                LedgerTransactionEntity(
                    id = newId(),
                    book = from.book,
                    accountId = fromAccountId,
                    kind = TxnKind.CROSS_BOOK_OUT,
                    amountPaisa = amount.paisa,
                    transferGroupId = groupId,
                    note = note,
                    occurredAtEpochMillis = atMillis,
                )
            )
            db.transactionDao().insert(
                LedgerTransactionEntity(
                    id = newId(),
                    book = to.book,
                    accountId = toAccountId,
                    kind = TxnKind.CROSS_BOOK_IN,
                    amountPaisa = amount.paisa,
                    transferGroupId = groupId,
                    note = note,
                    occurredAtEpochMillis = atMillis,
                )
            )
            groupId
        }
    }

    suspend fun updateTransfer(groupId: String, amount: Money, note: String? = null) {
        requirePositive(amount)
        db.withTransaction {
            val rows = db.transactionDao().getByTransferGroup(groupId)
            if (rows.isEmpty()) throw NoSuchElementException("Transfer group not found: $groupId")
            val outRow = rows.firstOrNull { it.isOutTransfer() }
                ?: throw IllegalStateException("Transfer group missing source row: $groupId")
            val sourceAccountId = outRow.accountId
                ?: throw IllegalStateException("Transfer source row missing account: $groupId")
            val sourceBalance = currentBalance(sourceAccountId)
            val maxAllowed = sourceBalance + Money(outRow.amountPaisa)
            if (amount.paisa > maxAllowed.paisa) throw InsufficientAccountBalanceException()

            rows.forEach { existing ->
                db.transactionDao().deleteById(existing.id)
                db.transactionDao().insert(existing.copy(amountPaisa = amount.paisa, note = note))
            }
        }
    }

    suspend fun deleteTransfer(groupId: String) {
        db.withTransaction {
            val rows = db.transactionDao().getByTransferGroup(groupId)
            if (rows.isEmpty()) throw NoSuchElementException("Transfer group not found: $groupId")
            rows.forEach { db.transactionDao().deleteById(it.id) }
        }
    }

    suspend fun deleteTransaction(id: String) {
        db.withTransaction {
            val txn = db.transactionDao().getById(id) ?: throw NoSuchElementException("Transaction not found: $id")
            if (txn.reserveId != null) throw LinkedEntryEditException()
            if (txn.transferGroupId != null) throw LinkedEntryEditException()
            if (txn.kind.isCustomerLedgerKind()) throw LinkedEntryEditException()
            db.transactionDao().deleteById(id)
        }
    }

    suspend fun transaction(id: String): LedgerTransactionEntity? = db.transactionDao().getById(id)

    suspend fun transactions(
        book: BookType,
        fromMillis: Long? = null,
        toMillis: Long? = null,
        search: String? = null,
        categoryId: String? = null,
        contactId: String? = null,
        kind: TxnKind? = null,
    ): List<LedgerTransactionEntity> {
        val q = search?.trim()?.takeIf { it.isNotEmpty() }?.lowercase()
        val categories = db.categoryDao().getByBook(book).associateBy { it.id }
        val contacts = db.contactDao().getAll().filter { it.book == book }.associateBy { it.id }
        return db.transactionDao().getByBook(book)
            .asSequence()
            .filter { fromMillis == null || it.occurredAtEpochMillis >= fromMillis }
            .filter { toMillis == null || it.occurredAtEpochMillis <= toMillis }
            .filter { categoryId == null || it.categoryId == categoryId }
            .filter { contactId == null || it.contactId == contactId }
            .filter { kind == null || it.kind == kind }
            .filter { txn ->
                if (q == null) return@filter true
                val note = txn.note?.lowercase().orEmpty()
                val categoryName = txn.categoryId?.let { categories[it]?.name }?.lowercase().orEmpty()
                val contactName = txn.contactId?.let { contacts[it]?.name }?.lowercase().orEmpty()
                note.contains(q) || categoryName.contains(q) || contactName.contains(q)
            }
            .sortedWith(compareByDescending<LedgerTransactionEntity> { it.occurredAtEpochMillis }.thenByDescending { it.id })
            .toList()
    }

    suspend fun updateOrdinaryTransaction(
        id: String,
        amount: Money,
        categoryId: String?,
        contactId: String?,
        note: String?,
        atMillis: Long,
    ) {
        requirePositive(amount)
        db.withTransaction {
            val existing = db.transactionDao().getById(id) ?: throw NoSuchElementException("Transaction not found: $id")
            if (existing.kind != TxnKind.INCOME && existing.kind != TxnKind.EXPENSE) {
                throw LinkedEntryEditException()
            }
            if (existing.reserveId != null || existing.transferGroupId != null) {
                throw LinkedEntryEditException()
            }
            validateCategoryReference(existing.book, existing.kind, categoryId, existing.categoryId)
            validateContactReference(existing.book, contactId, existing.contactId)
            db.transactionDao().update(
                existing.copy(
                    amountPaisa = amount.paisa,
                    categoryId = categoryId,
                    contactId = contactId,
                    note = note,
                    occurredAtEpochMillis = atMillis,
                )
            )
        }
    }

    suspend fun transactionCount(book: BookType): Int = db.transactionDao().getByBook(book).size

    suspend fun periodTotals(book: BookType, fromMillis: Long, toMillis: Long): PeriodTotals {
        val rows = db.transactionDao().getByBook(book)
            .filter { it.occurredAtEpochMillis in fromMillis..toMillis }
        val income = rows
            .filter { it.kind == TxnKind.INCOME || it.kind == TxnKind.SALE_CASH || it.kind == TxnKind.PAYMENT_RECEIVED }
            .sumOf { it.amountPaisa }
        val expenses = rows
            .filter { it.kind == TxnKind.EXPENSE }
            .sumOf { it.amountPaisa }
        return PeriodTotals(income = Money(income), expenses = Money(expenses))
    }

    private suspend fun recordSimple(
        book: BookType,
        accountId: String,
        kind: TxnKind,
        amount: Money,
        categoryId: String? = null,
        contactId: String? = null,
        note: String? = null,
        receiptPhotoPath: String? = null,
        atMillis: Long,
        reserveId: String? = null,
    ): String {
        requirePositive(amount)
        return db.withTransaction {
            val account = requireAccount(accountId)
            if (account.book != book) throw IllegalArgumentException("Account does not belong to book: $book")
            validateCategoryReference(book, kind, categoryId)
            validateContactReference(book, contactId)
            val id = newId()
            db.transactionDao().insert(
                LedgerTransactionEntity(
                    id = id,
                    book = book,
                    accountId = accountId,
                    kind = kind,
                    amountPaisa = amount.paisa,
                    categoryId = categoryId,
                    contactId = contactId,
                    note = note,
                    occurredAtEpochMillis = atMillis,
                    receiptPhotoPath = receiptPhotoPath,
                    reserveId = reserveId,
                )
            )
            id
        }
    }

    private suspend fun requireAccount(accountId: String): AccountEntity =
        db.accountDao().getById(accountId) ?: throw NoSuchElementException("Account not found: $accountId")

    internal suspend fun validateCategoryReference(
        book: BookType,
        txnKind: TxnKind,
        categoryId: String?,
        currentCategoryId: String? = null,
    ) {
        if (categoryId == null) return
        val category = db.categoryDao().getById(categoryId)
            ?: throw NoSuchElementException("Category not found: $categoryId")
        val expectedKind = when (txnKind) {
            TxnKind.INCOME -> CategoryKind.INCOME
            TxnKind.EXPENSE -> if (book == BookType.GHAR) CategoryKind.EXPENSE else CategoryKind.BUSINESS_EXPENSE
            TxnKind.SALE_CASH, TxnKind.SALE_CREDIT -> CategoryKind.BUSINESS_EXPENSE
            else -> throw IllegalArgumentException("Transaction kind does not accept a category: $txnKind")
        }
        if (category.book != book || category.kind != expectedKind) {
            throw IllegalArgumentException(
                "Category $categoryId does not match book $book and kind $expectedKind"
            )
        }
        // Archived rows stay on existing history entries but cannot be attached to new or changed ones.
        if (category.isArchived && categoryId != currentCategoryId) {
            throw IllegalStateException("Category is archived: $categoryId")
        }
    }

    internal suspend fun validateContactReference(
        book: BookType,
        contactId: String?,
        currentContactId: String? = null,
    ) {
        if (contactId == null) return
        val contact = db.contactDao().getById(contactId)
            ?: throw NoSuchElementException("Contact not found: $contactId")
        val expectedKind = if (book == BookType.GHAR) ContactKind.FAMILY else ContactKind.CUSTOMER
        if (contact.book != book || contact.kind != expectedKind) {
            throw IllegalArgumentException(
                "Contact $contactId does not match book $book and kind $expectedKind"
            )
        }
        if (contact.isArchived && contactId != currentContactId) {
            throw IllegalStateException("Contact is archived: $contactId")
        }
    }

    private suspend fun ensureSufficientBalance(accountId: String, amount: Money) {
        val balance = currentBalance(accountId)
        if (amount.paisa > balance.paisa) throw InsufficientAccountBalanceException()
    }

    private suspend fun currentBalance(accountId: String): Money {
        val account = requireAccount(accountId)
        val txnEffect = db.transactionDao().getAll()
            .asSequence()
            .filter { it.accountId == accountId }
            .sumOf { it.balanceEffectPaisa() }
        return Money(account.openingBalancePaisa + txnEffect)
    }

    private fun requirePositive(amount: Money) {
        if (amount.paisa <= 0L) throw InvalidAmountException()
    }

    private fun LedgerTransactionEntity.balanceEffectPaisa(): Long = when (kind) {
        TxnKind.INCOME,
        TxnKind.SALE_CASH,
        TxnKind.PAYMENT_RECEIVED,
        TxnKind.TRANSFER_IN,
        TxnKind.CROSS_BOOK_IN -> amountPaisa

        TxnKind.EXPENSE,
        TxnKind.TRANSFER_OUT,
        TxnKind.CROSS_BOOK_OUT -> -amountPaisa

        TxnKind.SALE_CREDIT,
        TxnKind.CUSTOMER_OPENING_BALANCE -> 0L
    }

    private fun LedgerTransactionEntity.isOutTransfer(): Boolean =
        kind == TxnKind.TRANSFER_OUT || kind == TxnKind.CROSS_BOOK_OUT

    private fun TxnKind.isCustomerLedgerKind(): Boolean =
        this == TxnKind.SALE_CASH ||
            this == TxnKind.SALE_CREDIT ||
            this == TxnKind.PAYMENT_RECEIVED ||
            this == TxnKind.CUSTOMER_OPENING_BALANCE
}
