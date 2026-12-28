package pk.khidmat.gharkarobar.data.repository

import androidx.room.withTransaction
import java.util.UUID
import pk.khidmat.gharkarobar.data.local.AppDatabase
import pk.khidmat.gharkarobar.data.local.CategoryEntity
import pk.khidmat.gharkarobar.data.local.ContactEntity
import pk.khidmat.gharkarobar.domain.karobar.KarobarCalculator
import pk.khidmat.gharkarobar.domain.karobar.CustomerEntry
import pk.khidmat.gharkarobar.domain.karobar.CustomerEntryKind
import pk.khidmat.gharkarobar.domain.model.BookType
import pk.khidmat.gharkarobar.domain.model.CategoryKind
import pk.khidmat.gharkarobar.domain.model.ContactKind
import pk.khidmat.gharkarobar.domain.model.ItemInUseException
import pk.khidmat.gharkarobar.domain.model.SystemItemException
import pk.khidmat.gharkarobar.domain.model.TxnKind
import pk.khidmat.gharkarobar.domain.money.Money

class TaxonomyRepository(
    private val db: AppDatabase,
    private val newId: () -> String = { UUID.randomUUID().toString() },
) {
    suspend fun ensureDefaults() {
        db.withTransaction {
            val existing = db.categoryDao().getAll().map { it.id }.toSet()
            val defaults = defaultCategories().filterNot { it.id in existing }
            defaults.forEach { db.categoryDao().insert(it) }
        }
    }

    suspend fun categories(
        book: BookType,
        kind: CategoryKind? = null,
        includeArchived: Boolean = false,
    ): List<CategoryEntity> {
        return db.categoryDao().getByBook(book)
            .asSequence()
            .filter { kind == null || it.kind == kind }
            .filter { includeArchived || !it.isArchived }
            .sortedWith(compareBy<CategoryEntity> { !it.isSystem }.thenBy { displayName(it) }.thenBy { it.id })
            .toList()
    }

    suspend fun createCategory(book: BookType, kind: CategoryKind, name: String, iconKey: String = "other"): String {
        val trimmed = name.trim()
        require(trimmed.isNotBlank()) { "Category name is required" }
        val id = newId()
        db.categoryDao().insert(
            CategoryEntity(
                id = id,
                book = book,
                kind = kind,
                name = trimmed,
                iconKey = iconKey,
                isSystem = false,
                nameKey = null,
                isArchived = false,
            )
        )
        return id
    }

    suspend fun renameCategory(id: String, name: String) {
        val trimmed = name.trim()
        require(trimmed.isNotBlank()) { "Category name is required" }
        db.withTransaction {
            val category = db.categoryDao().getById(id) ?: throw NoSuchElementException("Category not found: $id")
            if (category.isSystem) throw SystemItemException()
            db.categoryDao().update(category.copy(name = trimmed))
        }
    }

    suspend fun archiveCategory(id: String) {
        db.withTransaction {
            val category = db.categoryDao().getById(id) ?: throw NoSuchElementException("Category not found: $id")
            if (category.isSystem) throw SystemItemException()
            val inUse = db.transactionDao().firstByCategoryId(id) != null
            if (inUse) throw ItemInUseException()
            if (!category.isArchived) db.categoryDao().update(category.copy(isArchived = true))
        }
    }

    suspend fun familyMembers(includeArchived: Boolean = false): List<ContactEntity> {
        return db.contactDao().getByBookAndKind(BookType.GHAR, ContactKind.FAMILY)
            .filter { includeArchived || !it.isArchived }
            .sortedWith(compareBy<ContactEntity> { it.name.lowercase() }.thenBy { it.id })
    }

    suspend fun createFamilyMember(name: String, phone: String? = null): String {
        val trimmed = name.trim()
        require(trimmed.isNotBlank()) { "Family member name is required" }
        val id = newId()
        db.contactDao().insert(
            ContactEntity(
                id = id,
                book = BookType.GHAR,
                kind = ContactKind.FAMILY,
                name = trimmed,
                phone = phone?.trim()?.takeIf { it.isNotEmpty() },
                isArchived = false,
            )
        )
        return id
    }

    suspend fun renameContact(id: String, name: String, phone: String?) {
        val trimmed = name.trim()
        require(trimmed.isNotBlank()) { "Contact name is required" }
        db.withTransaction {
            val contact = db.contactDao().getById(id) ?: throw NoSuchElementException("Contact not found: $id")
            db.contactDao().update(
                contact.copy(name = trimmed, phone = phone?.trim()?.takeIf { it.isNotEmpty() })
            )
        }
    }

    suspend fun archiveContact(id: String) {
        db.withTransaction {
            val contact = db.contactDao().getById(id) ?: throw NoSuchElementException("Contact not found: $id")
            if (contact.kind == ContactKind.CUSTOMER) {
                val balance = customerBalance(contact.id)
                if (balance.paisa != 0L) throw ItemInUseException()
            }
            if (!contact.isArchived) db.contactDao().update(contact.copy(isArchived = true))
        }
    }

    private suspend fun customerBalance(customerId: String): Money {
        val entries = db.transactionDao().getByBookAndContact(BookType.KAROBAR, customerId)
            .mapNotNull { txn ->
                when (txn.kind) {
                    TxnKind.CUSTOMER_OPENING_BALANCE -> CustomerEntry(CustomerEntryKind.OPENING_BALANCE, Money(txn.amountPaisa))
                    TxnKind.SALE_CREDIT -> CustomerEntry(CustomerEntryKind.CREDIT_SALE, Money(txn.amountPaisa))
                    TxnKind.PAYMENT_RECEIVED -> CustomerEntry(CustomerEntryKind.PAYMENT, Money(txn.amountPaisa))
                    else -> null
                }
            }
        return KarobarCalculator.customerBalance(entries)
    }

    private fun displayName(category: CategoryEntity): String = when {
        category.name.isNotBlank() -> category.name.lowercase()
        category.nameKey != null -> category.nameKey.lowercase()
        else -> ""
    }

    private fun defaultCategories(): List<CategoryEntity> = listOf(
        cat("sys-ghar-food", BookType.GHAR, CategoryKind.EXPENSE, "category.food", "food"),
        cat("sys-ghar-transport", BookType.GHAR, CategoryKind.EXPENSE, "category.transport", "transport"),
        cat("sys-ghar-bills", BookType.GHAR, CategoryKind.EXPENSE, "category.bills", "bills"),
        cat("sys-ghar-health", BookType.GHAR, CategoryKind.EXPENSE, "category.health", "health"),
        cat("sys-ghar-education", BookType.GHAR, CategoryKind.EXPENSE, "category.education", "education"),
        cat("sys-ghar-household", BookType.GHAR, CategoryKind.EXPENSE, "category.household", "household"),
        cat("sys-ghar-other", BookType.GHAR, CategoryKind.EXPENSE, "category.other", "other"),
        cat("sys-ghar-income", BookType.GHAR, CategoryKind.INCOME, "category.income", "income"),
        cat("sys-ghar-other-income", BookType.GHAR, CategoryKind.INCOME, "category.other_income", "other_income"),
        cat("sys-karobar-stock", BookType.KAROBAR, CategoryKind.BUSINESS_EXPENSE, "category.stock", "stock"),
        cat("sys-karobar-transport", BookType.KAROBAR, CategoryKind.BUSINESS_EXPENSE, "category.transport", "transport"),
        cat("sys-karobar-shop", BookType.KAROBAR, CategoryKind.BUSINESS_EXPENSE, "category.shop", "shop"),
        cat("sys-karobar-other", BookType.KAROBAR, CategoryKind.BUSINESS_EXPENSE, "category.other", "other"),
    )

    private fun cat(id: String, book: BookType, kind: CategoryKind, nameKey: String, iconKey: String): CategoryEntity =
        CategoryEntity(
            id = id,
            book = book,
            kind = kind,
            name = "",
            iconKey = iconKey,
            isSystem = true,
            nameKey = nameKey,
            isArchived = false,
        )
}
