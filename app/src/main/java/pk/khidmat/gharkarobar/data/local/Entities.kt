package pk.khidmat.gharkarobar.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import pk.khidmat.gharkarobar.domain.model.AccountKind
import pk.khidmat.gharkarobar.domain.model.BillRecurrence
import pk.khidmat.gharkarobar.domain.model.BookType
import pk.khidmat.gharkarobar.domain.model.CategoryKind
import pk.khidmat.gharkarobar.domain.model.ContactKind
import pk.khidmat.gharkarobar.domain.model.ReserveKind
import pk.khidmat.gharkarobar.domain.model.ReserveMovementKind
import pk.khidmat.gharkarobar.domain.model.TxnKind

@Entity(tableName = "accounts")
data class AccountEntity(
    @PrimaryKey val id: String,
    val book: BookType,
    val name: String,
    val kind: AccountKind,
    val openingBalancePaisa: Long,
    val isArchived: Boolean = false,
)

@Entity(tableName = "contacts")
data class ContactEntity(
    @PrimaryKey val id: String,
    val book: BookType,
    val kind: ContactKind,
    val name: String,
    val phone: String? = null,
    val isArchived: Boolean = false,
)

@Entity(tableName = "categories")
data class CategoryEntity(
    @PrimaryKey val id: String,
    val book: BookType,
    val kind: CategoryKind,
    val name: String,
    val iconKey: String,
    val isSystem: Boolean = false,
    val nameKey: String? = null,
    val isArchived: Boolean = false,
)

@Entity(tableName = "transactions")
data class LedgerTransactionEntity(
    @PrimaryKey val id: String,
    val book: BookType,
    val accountId: String? = null,
    val kind: TxnKind,
    val amountPaisa: Long,
    val categoryId: String? = null,
    val contactId: String? = null,
    val reserveId: String? = null,
    val transferGroupId: String? = null,
    val note: String? = null,
    val occurredAtEpochMillis: Long,
    val receiptPhotoPath: String? = null,
    val dueDateEpochDay: Long? = null,
)

@Entity(tableName = "reserves")
data class ReserveEntity(
    @PrimaryKey val id: String,
    val book: BookType,
    val kind: ReserveKind,
    val name: String,
    val balancePaisa: Long = 0,
    val targetPaisa: Long? = null,
    val weeklyTargetPaisa: Long? = null,
    val dueDateEpochDay: Long? = null,
    val recurrence: BillRecurrence = BillRecurrence.ONE_TIME,
    val lastPaidAtEpochMillis: Long? = null,
    val isArchived: Boolean = false,
)

@Entity(tableName = "reserve_movements")
data class ReserveMovementEntity(
    @PrimaryKey val id: String,
    val reserveId: String,
    val kind: ReserveMovementKind,
    val amountPaisa: Long,
    val transactionId: String? = null,
    val occurredAtEpochMillis: Long,
)
