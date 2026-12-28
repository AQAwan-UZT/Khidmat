package pk.khidmat.gharkarobar.data.backup

import kotlinx.serialization.Serializable

@Serializable
data class BackupPayload(
    val schemaVersion: Int = 1,
    val accounts: List<AccountBackup>,
    val contacts: List<ContactBackup>,
    val categories: List<CategoryBackup>,
    val transactions: List<TransactionBackup>,
    val reserves: List<ReserveBackup>,
    val reserveMovements: List<ReserveMovementBackup>,
    val preferences: BackupPreferences,
)

@Serializable
data class AccountBackup(
    val id: String,
    val book: String,
    val name: String,
    val kind: String,
    val openingBalancePaisa: Long,
    val isArchived: Boolean = false,
)

@Serializable
data class ContactBackup(
    val id: String,
    val book: String,
    val kind: String,
    val name: String,
    val phone: String? = null,
    val isArchived: Boolean = false,
)

@Serializable
data class CategoryBackup(
    val id: String,
    val book: String,
    val kind: String,
    val name: String,
    val iconKey: String,
    val isSystem: Boolean = false,
    val nameKey: String? = null,
    val isArchived: Boolean = false,
)

@Serializable
data class TransactionBackup(
    val id: String,
    val book: String,
    val accountId: String? = null,
    val kind: String,
    val amountPaisa: Long,
    val categoryId: String? = null,
    val contactId: String? = null,
    val reserveId: String? = null,
    val transferGroupId: String? = null,
    val note: String? = null,
    val occurredAtEpochMillis: Long,
    val receiptPhotoName: String? = null,
    val dueDateEpochDay: Long? = null,
)

@Serializable
data class ReserveBackup(
    val id: String,
    val book: String,
    val kind: String,
    val name: String,
    val balancePaisa: Long = 0,
    val targetPaisa: Long? = null,
    val weeklyTargetPaisa: Long? = null,
    val dueDateEpochDay: Long? = null,
    val recurrence: String = "ONE_TIME",
    val lastPaidAtEpochMillis: Long? = null,
    val isArchived: Boolean = false,
)

@Serializable
data class ReserveMovementBackup(
    val id: String,
    val reserveId: String,
    val kind: String,
    val amountPaisa: Long,
    val transactionId: String? = null,
    val occurredAtEpochMillis: Long,
)

@Serializable
data class BackupPreferences(
    val languageTag: String,
    val mode: String?,
)

@Serializable
data class BackupPhotoMeta(
    val name: String,
    val sha256: String,
    val sizeBytes: Long,
)

@Serializable
data class BackupManifest(
    val schemaVersion: Int,
    val exportedAtEpochMillis: Long,
    val dataSha256: String,
    val photos: List<BackupPhotoMeta>,
)

data class BackupSnapshot(
    val payload: BackupPayload,
    val photos: Map<String, ByteArray>,
)
