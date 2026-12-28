package pk.khidmat.gharkarobar.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import pk.khidmat.gharkarobar.domain.model.BookType
import pk.khidmat.gharkarobar.domain.model.ContactKind

@Dao
interface AccountDao {
    @Insert suspend fun insert(account: AccountEntity)

    @Query("SELECT * FROM accounts WHERE id = :id")
    suspend fun getById(id: String): AccountEntity?

    @Query("SELECT * FROM accounts")
    suspend fun getAll(): List<AccountEntity>

    @Query("DELETE FROM accounts")
    suspend fun deleteAll()
}

@Dao
interface ContactDao {
    @Insert suspend fun insert(contact: ContactEntity)

    @Update suspend fun update(contact: ContactEntity)

    @Query("SELECT * FROM contacts WHERE id = :id")
    suspend fun getById(id: String): ContactEntity?

    @Query("SELECT * FROM contacts")
    suspend fun getAll(): List<ContactEntity>

    @Query("SELECT * FROM contacts WHERE book = :book AND kind = :kind")
    suspend fun getByBookAndKind(book: BookType, kind: ContactKind): List<ContactEntity>

    @Query("DELETE FROM contacts")
    suspend fun deleteAll()
}

@Dao
interface CategoryDao {
    @Insert suspend fun insert(category: CategoryEntity)

    @Update suspend fun update(category: CategoryEntity)

    @Query("SELECT * FROM categories WHERE id = :id")
    suspend fun getById(id: String): CategoryEntity?

    @Query("SELECT * FROM categories")
    suspend fun getAll(): List<CategoryEntity>

    @Query("SELECT * FROM categories WHERE book = :book")
    suspend fun getByBook(book: BookType): List<CategoryEntity>

    @Query("DELETE FROM categories")
    suspend fun deleteAll()
}

@Dao
interface TransactionDao {
    @Insert suspend fun insert(transaction: LedgerTransactionEntity)

    @Update suspend fun update(transaction: LedgerTransactionEntity)

    @Query("SELECT * FROM transactions WHERE id = :id")
    suspend fun getById(id: String): LedgerTransactionEntity?

    @Query("SELECT * FROM transactions")
    suspend fun getAll(): List<LedgerTransactionEntity>

    @Query("SELECT * FROM transactions WHERE book = :book")
    suspend fun getByBook(book: BookType): List<LedgerTransactionEntity>

    @Query("SELECT * FROM transactions WHERE book = :book AND contactId = :contactId")
    suspend fun getByBookAndContact(book: BookType, contactId: String): List<LedgerTransactionEntity>

    @Query("SELECT * FROM transactions WHERE transferGroupId = :groupId")
    suspend fun getByTransferGroup(groupId: String): List<LedgerTransactionEntity>

    @Query("SELECT * FROM transactions WHERE reserveId = :reserveId")
    suspend fun getByReserveId(reserveId: String): List<LedgerTransactionEntity>

    @Query("SELECT * FROM transactions WHERE categoryId = :categoryId LIMIT 1")
    suspend fun firstByCategoryId(categoryId: String): LedgerTransactionEntity?

    @Query("DELETE FROM transactions WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM transactions")
    suspend fun deleteAll()
}

@Dao
interface ReserveDao {
    @Insert suspend fun insert(reserve: ReserveEntity)

    @Update suspend fun update(reserve: ReserveEntity)

    @Query("SELECT * FROM reserves WHERE id = :id")
    suspend fun getById(id: String): ReserveEntity?

    @Query("SELECT * FROM reserves")
    suspend fun getAll(): List<ReserveEntity>

    @Query("SELECT * FROM reserves WHERE book = :book")
    suspend fun getByBook(book: BookType): List<ReserveEntity>

    @Query("DELETE FROM reserves")
    suspend fun deleteAll()
}

@Dao
interface ReserveMovementDao {
    @Insert suspend fun insert(movement: ReserveMovementEntity)

    @Query("SELECT * FROM reserve_movements WHERE id = :id")
    suspend fun getById(id: String): ReserveMovementEntity?

    @Query("SELECT * FROM reserve_movements")
    suspend fun getAll(): List<ReserveMovementEntity>

    @Query("SELECT * FROM reserve_movements WHERE reserveId = :reserveId")
    suspend fun getByReserveId(reserveId: String): List<ReserveMovementEntity>

    @Query("DELETE FROM reserve_movements")
    suspend fun deleteAll()
}
