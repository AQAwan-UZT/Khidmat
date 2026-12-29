package pk.khidmat.gharkarobar.data.backup

import androidx.room.withTransaction
import java.io.File
import java.io.IOException
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.time.Clock
import java.util.UUID
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.flow.first
import pk.khidmat.gharkarobar.data.local.AccountEntity
import pk.khidmat.gharkarobar.data.local.AppDatabase
import pk.khidmat.gharkarobar.data.local.CategoryEntity
import pk.khidmat.gharkarobar.data.local.ContactEntity
import pk.khidmat.gharkarobar.data.local.LedgerTransactionEntity
import pk.khidmat.gharkarobar.data.local.ReserveEntity
import pk.khidmat.gharkarobar.data.local.ReserveMovementEntity
import pk.khidmat.gharkarobar.data.prefs.SettingsRepository
import pk.khidmat.gharkarobar.data.security.SecretStore
import pk.khidmat.gharkarobar.domain.model.AccountKind
import pk.khidmat.gharkarobar.domain.model.AppLanguage
import pk.khidmat.gharkarobar.domain.model.BillRecurrence
import pk.khidmat.gharkarobar.domain.model.BookType
import pk.khidmat.gharkarobar.domain.model.CategoryKind
import pk.khidmat.gharkarobar.domain.model.ContactKind
import pk.khidmat.gharkarobar.domain.model.ReserveKind
import pk.khidmat.gharkarobar.domain.model.ReserveMovementKind
import pk.khidmat.gharkarobar.domain.model.TxnKind
import pk.khidmat.gharkarobar.domain.model.UserMode
import pk.khidmat.gharkarobar.domain.time.DateRanges

class BackupRepository(
    private val db: AppDatabase,
    private val settings: SettingsRepository,
    private val secretStore: SecretStore,
    private val filesDir: File,
    private val newId: () -> String = { UUID.randomUUID().toString() },
    private val clock: Clock = Clock.system(DateRanges.KARACHI),
) {
    suspend fun exportSnapshot(): BackupSnapshot {
        val tables = db.withTransaction {
            ExportTables(
                accounts = db.accountDao().getAll(),
                contacts = db.contactDao().getAll(),
                categories = db.categoryDao().getAll(),
                transactions = db.transactionDao().getAll(),
                reserves = db.reserveDao().getAll(),
                reserveMovements = db.reserveMovementDao().getAll(),
            )
        }
        val currentSettings = settings.settings.first()
        val photos = LinkedHashMap<String, ByteArray>()
        val transactionBackups = tables.transactions.map { entity ->
            val photoName = entity.receiptPhotoPath?.let { path ->
                val file = File(path)
                val name = file.name
                BackupCodec.validatePhotoName(name)
                if (!file.isFile) throw InvalidBackupException()
                if (file.length() > BackupCodec.MAX_PHOTO_BYTES) throw InvalidBackupException()
                val bytes = try {
                    file.readBytes()
                } catch (e: IOException) {
                    throw InvalidBackupException(e)
                } catch (e: SecurityException) {
                    throw InvalidBackupException(e)
                }
                if (bytes.size.toLong() > BackupCodec.MAX_PHOTO_BYTES) throw InvalidBackupException()
                val existing = photos[name]
                if (existing != null && !existing.contentEquals(bytes)) {
                    throw InvalidBackupException()
                }
                photos[name] = bytes
                name
            }
            TransactionBackup(
                id = entity.id,
                book = entity.book.name,
                accountId = entity.accountId,
                kind = entity.kind.name,
                amountPaisa = entity.amountPaisa,
                categoryId = entity.categoryId,
                contactId = entity.contactId,
                reserveId = entity.reserveId,
                transferGroupId = entity.transferGroupId,
                note = entity.note,
                occurredAtEpochMillis = entity.occurredAtEpochMillis,
                receiptPhotoName = photoName,
                dueDateEpochDay = entity.dueDateEpochDay,
            )
        }
        val payload = BackupPayload(
            schemaVersion = BackupCodec.SUPPORTED_SCHEMA_VERSION,
            accounts = tables.accounts.map { entity ->
                AccountBackup(
                    id = entity.id,
                    book = entity.book.name,
                    name = entity.name,
                    kind = entity.kind.name,
                    openingBalancePaisa = entity.openingBalancePaisa,
                    isArchived = entity.isArchived,
                )
            },
            contacts = tables.contacts.map { entity ->
                ContactBackup(
                    id = entity.id,
                    book = entity.book.name,
                    kind = entity.kind.name,
                    name = entity.name,
                    phone = entity.phone,
                    isArchived = entity.isArchived,
                )
            },
            categories = tables.categories.map { entity ->
                CategoryBackup(
                    id = entity.id,
                    book = entity.book.name,
                    kind = entity.kind.name,
                    name = entity.name,
                    iconKey = entity.iconKey,
                    isSystem = entity.isSystem,
                    nameKey = entity.nameKey,
                    isArchived = entity.isArchived,
                )
            },
            transactions = transactionBackups,
            reserves = tables.reserves.map { entity ->
                ReserveBackup(
                    id = entity.id,
                    book = entity.book.name,
                    kind = entity.kind.name,
                    name = entity.name,
                    balancePaisa = entity.balancePaisa,
                    targetPaisa = entity.targetPaisa,
                    weeklyTargetPaisa = entity.weeklyTargetPaisa,
                    dueDateEpochDay = entity.dueDateEpochDay,
                    recurrence = entity.recurrence.name,
                    lastPaidAtEpochMillis = entity.lastPaidAtEpochMillis,
                    isArchived = entity.isArchived,
                )
            },
            reserveMovements = tables.reserveMovements.map { entity ->
                ReserveMovementBackup(
                    id = entity.id,
                    reserveId = entity.reserveId,
                    kind = entity.kind.name,
                    amountPaisa = entity.amountPaisa,
                    transactionId = entity.transactionId,
                    occurredAtEpochMillis = entity.occurredAtEpochMillis,
                )
            },
            preferences = BackupPreferences(
                languageTag = currentSettings.language.tag,
                mode = currentSettings.mode?.name,
            ),
        )
        return BackupSnapshot(payload = payload, photos = photos)
    }

    suspend fun exportArchive(): ByteArray = BackupCodec.encode(exportSnapshot())

    suspend fun exportEncrypted(password: CharArray): ByteArray {
        try {
            return ManualBackupCipher.encrypt(exportArchive(), password)
        } finally {
            password.fill('\u0000')
        }
    }

    suspend fun restoreArchive(bytes: ByteArray) {
        val snapshot = BackupCodec.decode(bytes)
        val validated = validateAndMap(snapshot)
        writeSafetySnapshot()
        val staged = stagePhotos(snapshot.photos)
        try {
            val transactions = validated.transactions.map { prepared ->
                prepared.entity.copy(
                    receiptPhotoPath = prepared.photoName?.let { name ->
                        staged.pathsByName[name] ?: throw InvalidBackupException()
                    }
                )
            }
            db.withTransaction {
                db.reserveMovementDao().deleteAll()
                db.transactionDao().deleteAll()
                db.reserveDao().deleteAll()
                db.categoryDao().deleteAll()
                db.contactDao().deleteAll()
                db.accountDao().deleteAll()

                validated.accounts.forEach { db.accountDao().insert(it) }
                validated.contacts.forEach { db.contactDao().insert(it) }
                validated.categories.forEach { db.categoryDao().insert(it) }
                validated.reserves.forEach { db.reserveDao().insert(it) }
                transactions.forEach { db.transactionDao().insert(it) }
                validated.reserveMovements.forEach { db.reserveMovementDao().insert(it) }
            }
        } catch (t: Throwable) {
            staged.dir?.deleteRecursively()
            throw t
        }
        try {
            settings.restoreUserPreferences(validated.language, validated.mode)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // The database commit already succeeded; keep the restored ledger and report the failure.
            throw BackupException(e)
        }
    }

    suspend fun restoreEncrypted(file: ByteArray, password: CharArray) {
        val archive = ManualBackupCipher.decrypt(file, password)
        restoreArchive(archive)
    }

    fun safetySnapshotFiles(): List<File> = allSafetySnapshots()

    private data class ExportTables(
        val accounts: List<AccountEntity>,
        val contacts: List<ContactEntity>,
        val categories: List<CategoryEntity>,
        val transactions: List<LedgerTransactionEntity>,
        val reserves: List<ReserveEntity>,
        val reserveMovements: List<ReserveMovementEntity>,
    )

    private data class PreparedTransaction(
        val entity: LedgerTransactionEntity,
        val photoName: String?,
    )

    private data class ValidatedBackup(
        val accounts: List<AccountEntity>,
        val contacts: List<ContactEntity>,
        val categories: List<CategoryEntity>,
        val reserves: List<ReserveEntity>,
        val transactions: List<PreparedTransaction>,
        val reserveMovements: List<ReserveMovementEntity>,
        val language: AppLanguage,
        val mode: UserMode?,
    )

    private data class StagedPhotos(
        val dir: File?,
        val pathsByName: Map<String, String>,
    )

    private fun validateAndMap(snapshot: BackupSnapshot): ValidatedBackup {
        val payload = snapshot.payload
        if (payload.schemaVersion != BackupCodec.SUPPORTED_SCHEMA_VERSION) {
            throw UnsupportedBackupVersionException()
        }
        for ((name, bytes) in snapshot.photos) {
            BackupCodec.validatePhotoName(name)
            if (bytes.size.toLong() > BackupCodec.MAX_PHOTO_BYTES) throw InvalidBackupException()
        }
        val language = AppLanguage.entries.firstOrNull { it.tag == payload.preferences.languageTag }
            ?: throw InvalidBackupException()
        val mode = payload.preferences.mode?.let { stored ->
            UserMode.entries.firstOrNull { it.name == stored } ?: throw InvalidBackupException()
        }

        requireUniqueIds(payload.accounts.map { it.id })
        requireUniqueIds(payload.contacts.map { it.id })
        requireUniqueIds(payload.categories.map { it.id })
        requireUniqueIds(payload.transactions.map { it.id })
        requireUniqueIds(payload.reserves.map { it.id })
        requireUniqueIds(payload.reserveMovements.map { it.id })

        val accounts = payload.accounts.map { backup ->
            AccountEntity(
                id = backup.id,
                book = parseEnumName<BookType>(backup.book),
                name = backup.name,
                kind = parseEnumName<AccountKind>(backup.kind),
                openingBalancePaisa = backup.openingBalancePaisa,
                isArchived = backup.isArchived,
            )
        }
        val contacts = payload.contacts.map { backup ->
            ContactEntity(
                id = backup.id,
                book = parseEnumName<BookType>(backup.book),
                kind = parseEnumName<ContactKind>(backup.kind),
                name = backup.name,
                phone = backup.phone,
                isArchived = backup.isArchived,
            )
        }
        val categories = payload.categories.map { backup ->
            CategoryEntity(
                id = backup.id,
                book = parseEnumName<BookType>(backup.book),
                kind = parseEnumName<CategoryKind>(backup.kind),
                name = backup.name,
                iconKey = backup.iconKey,
                isSystem = backup.isSystem,
                nameKey = backup.nameKey,
                isArchived = backup.isArchived,
            )
        }
        val reserves = payload.reserves.map { backup ->
            ReserveEntity(
                id = backup.id,
                book = parseEnumName<BookType>(backup.book),
                kind = parseEnumName<ReserveKind>(backup.kind),
                name = backup.name,
                balancePaisa = backup.balancePaisa,
                targetPaisa = backup.targetPaisa,
                weeklyTargetPaisa = backup.weeklyTargetPaisa,
                dueDateEpochDay = backup.dueDateEpochDay,
                recurrence = parseEnumName<BillRecurrence>(backup.recurrence),
                lastPaidAtEpochMillis = backup.lastPaidAtEpochMillis,
                isArchived = backup.isArchived,
            )
        }
        val reserveMovements = payload.reserveMovements.map { backup ->
            ReserveMovementEntity(
                id = backup.id,
                reserveId = backup.reserveId,
                kind = parseEnumName<ReserveMovementKind>(backup.kind),
                amountPaisa = backup.amountPaisa,
                transactionId = backup.transactionId,
                occurredAtEpochMillis = backup.occurredAtEpochMillis,
            )
        }
        val transactions = payload.transactions.map { backup ->
            val photoName = backup.receiptPhotoName
            if (photoName != null) {
                BackupCodec.validatePhotoName(photoName)
                if (photoName !in snapshot.photos) throw InvalidBackupException()
            }
            PreparedTransaction(
                entity = LedgerTransactionEntity(
                    id = backup.id,
                    book = parseEnumName<BookType>(backup.book),
                    accountId = backup.accountId,
                    kind = parseEnumName<TxnKind>(backup.kind),
                    amountPaisa = backup.amountPaisa,
                    categoryId = backup.categoryId,
                    contactId = backup.contactId,
                    reserveId = backup.reserveId,
                    transferGroupId = backup.transferGroupId,
                    note = backup.note,
                    occurredAtEpochMillis = backup.occurredAtEpochMillis,
                    receiptPhotoPath = null,
                    dueDateEpochDay = backup.dueDateEpochDay,
                ),
                photoName = photoName,
            )
        }
        validateSemantics(
            accounts = accounts,
            contacts = contacts,
            categories = categories,
            reserves = reserves,
            transactions = transactions,
            reserveMovements = reserveMovements,
        )
        return ValidatedBackup(
            accounts = accounts,
            contacts = contacts,
            categories = categories,
            reserves = reserves,
            transactions = transactions,
            reserveMovements = reserveMovements,
            language = language,
            mode = mode,
        )
    }

    private fun validateSemantics(
        accounts: List<AccountEntity>,
        contacts: List<ContactEntity>,
        categories: List<CategoryEntity>,
        reserves: List<ReserveEntity>,
        transactions: List<PreparedTransaction>,
        reserveMovements: List<ReserveMovementEntity>,
    ) {
        if (accounts.any { it.id.isBlank() || it.name.isBlank() }) invalid()
        if (contacts.any { it.id.isBlank() || it.name.isBlank() }) invalid()
        if (contacts.any { contact ->
                when (contact.book) {
                    BookType.GHAR -> contact.kind != ContactKind.FAMILY
                    BookType.KAROBAR -> contact.kind != ContactKind.CUSTOMER
                }
            }
        ) invalid()
        if (categories.any { category ->
                category.id.isBlank() ||
                    (category.name.isBlank() && category.nameKey.isNullOrBlank()) ||
                    when (category.book) {
                        BookType.GHAR -> category.kind != CategoryKind.EXPENSE && category.kind != CategoryKind.INCOME
                        BookType.KAROBAR -> category.kind != CategoryKind.BUSINESS_EXPENSE
                    }
            }
        ) invalid()
        if (reserves.any { it.id.isBlank() || it.name.isBlank() || it.book != BookType.GHAR }) invalid()
        for (reserve in reserves) {
            // Spending envelopes may be overspent (recordExpense can drive them negative).
            if (reserve.balancePaisa < 0L && reserve.kind != ReserveKind.SPENDING_ENVELOPE) invalid()
            if (reserve.targetPaisa != null && reserve.targetPaisa <= 0L) invalid()
            if (reserve.weeklyTargetPaisa != null && reserve.weeklyTargetPaisa <= 0L) invalid()
            when (reserve.kind) {
                ReserveKind.SPENDING_ENVELOPE -> if (reserve.dueDateEpochDay != null) invalid()
                ReserveKind.BILL -> if (reserve.targetPaisa == null || reserve.dueDateEpochDay == null) invalid()
                ReserveKind.SAVINGS_GOAL -> if (reserve.targetPaisa == null) invalid()
            }
        }

        val accountsById = accounts.associateBy { it.id }
        val contactsById = contacts.associateBy { it.id }
        val categoriesById = categories.associateBy { it.id }
        val reservesById = reserves.associateBy { it.id }
        val txns = transactions.map { it.entity }
        val txnsById = txns.associateBy { it.id }
        if (txns.any { it.id.isBlank() }) invalid()

        for (txn in txns) {
            if (txn.amountPaisa <= 0L) invalid()
            val account = txn.accountId?.let { accountsById[it] ?: invalid() }
            val category = txn.categoryId?.let { categoriesById[it] ?: invalid() }
            val contact = txn.contactId?.let { contactsById[it] ?: invalid() }
            val reserve = txn.reserveId?.let { reservesById[it] ?: invalid() }
            if (account != null && account.book != txn.book) invalid()
            if (category != null && category.book != txn.book) invalid()
            if (contact != null && contact.book != txn.book) invalid()
            if (reserve != null && reserve.book != txn.book) invalid()

            val isTransfer = txn.kind == TxnKind.TRANSFER_OUT ||
                txn.kind == TxnKind.TRANSFER_IN ||
                txn.kind == TxnKind.CROSS_BOOK_OUT ||
                txn.kind == TxnKind.CROSS_BOOK_IN
            if (isTransfer != (txn.transferGroupId != null)) invalid()
            if (txn.kind != TxnKind.SALE_CREDIT && txn.dueDateEpochDay != null) invalid()

            when (txn.kind) {
                TxnKind.EXPENSE -> {
                    if (account == null) invalid()
                    if (txn.book == BookType.GHAR) {
                        if (category != null && category.kind != CategoryKind.EXPENSE) invalid()
                        if (contact != null && contact.kind != ContactKind.FAMILY) invalid()
                        if (reserve != null &&
                            reserve.kind != ReserveKind.SPENDING_ENVELOPE &&
                            reserve.kind != ReserveKind.BILL
                        ) invalid()
                    } else {
                        if (category != null && category.kind != CategoryKind.BUSINESS_EXPENSE) invalid()
                        if (contact != null || reserve != null) invalid()
                    }
                }

                TxnKind.INCOME -> {
                    if (txn.book != BookType.GHAR) invalid()
                    if (account == null) invalid()
                    if (category != null && category.kind != CategoryKind.INCOME) invalid()
                    if (contact != null && contact.kind != ContactKind.FAMILY) invalid()
                    if (reserve != null) invalid()
                }

                TxnKind.SALE_CASH -> {
                    if (txn.book != BookType.KAROBAR) invalid()
                    if (account == null) invalid()
                    if (contact != null || reserve != null) invalid()
                    if (category != null && category.kind != CategoryKind.BUSINESS_EXPENSE) invalid()
                }

                TxnKind.SALE_CREDIT -> {
                    if (txn.book != BookType.KAROBAR) invalid()
                    if (account != null || reserve != null) invalid()
                    if (contact == null || contact.kind != ContactKind.CUSTOMER) invalid()
                    if (category != null && category.kind != CategoryKind.BUSINESS_EXPENSE) invalid()
                }

                TxnKind.PAYMENT_RECEIVED -> {
                    if (txn.book != BookType.KAROBAR) invalid()
                    if (account == null) invalid()
                    if (contact == null || contact.kind != ContactKind.CUSTOMER) invalid()
                    if (category != null || reserve != null) invalid()
                }

                TxnKind.CUSTOMER_OPENING_BALANCE -> {
                    if (txn.book != BookType.KAROBAR) invalid()
                    if (account != null || category != null || reserve != null) invalid()
                    if (contact == null || contact.kind != ContactKind.CUSTOMER) invalid()
                }

                TxnKind.TRANSFER_OUT,
                TxnKind.TRANSFER_IN,
                TxnKind.CROSS_BOOK_OUT,
                TxnKind.CROSS_BOOK_IN -> {
                    if (account == null) invalid()
                    if (category != null || contact != null || reserve != null) invalid()
                }
            }
        }

        val transfersByGroup = txns
            .filter { it.transferGroupId != null }
            .groupBy { it.transferGroupId.orEmpty() }
        for ((groupId, rows) in transfersByGroup) {
            if (groupId.isBlank() || rows.size != 2) invalid()
            val out = rows.firstOrNull { it.kind == TxnKind.TRANSFER_OUT || it.kind == TxnKind.CROSS_BOOK_OUT }
                ?: invalid()
            val incoming = rows.firstOrNull { it.kind == TxnKind.TRANSFER_IN || it.kind == TxnKind.CROSS_BOOK_IN }
                ?: invalid()
            if (out.amountPaisa != incoming.amountPaisa) invalid()
            val crossBook = out.kind == TxnKind.CROSS_BOOK_OUT
            if (crossBook != (incoming.kind == TxnKind.CROSS_BOOK_IN)) invalid()
            if (crossBook) {
                if (out.book == incoming.book) invalid()
            } else {
                if (out.book != incoming.book) invalid()
                if (out.accountId == incoming.accountId) invalid()
            }
        }

        val movementsByTransaction = reserveMovements
            .filter { it.transactionId != null }
            .groupBy { it.transactionId.orEmpty() }
        for (txn in txns) {
            if (txn.reserveId == null) continue
            val linked = movementsByTransaction[txn.id] ?: invalid()
            if (linked.size != 1) invalid()
            val movement = linked.single()
            if (movement.reserveId != txn.reserveId) invalid()
            val reserve = reservesById[txn.reserveId] ?: invalid()
            val expectedKind = when (reserve.kind) {
                ReserveKind.SPENDING_ENVELOPE -> ReserveMovementKind.SPEND
                ReserveKind.BILL -> ReserveMovementKind.BILL_PAYMENT
                ReserveKind.SAVINGS_GOAL -> invalid()
            }
            if (movement.kind != expectedKind) invalid()
        }

        for (movement in reserveMovements) {
            if (movement.id.isBlank()) invalid()
            val reserve = reservesById[movement.reserveId] ?: invalid()
            val txn = movement.transactionId?.let { txnsById[it] ?: invalid() }
            when (movement.kind) {
                ReserveMovementKind.FUND -> {
                    if (reserve.kind != ReserveKind.SPENDING_ENVELOPE && reserve.kind != ReserveKind.BILL) invalid()
                    if (movement.amountPaisa <= 0L || txn != null) invalid()
                }

                ReserveMovementKind.RELEASE -> {
                    if (reserve.kind != ReserveKind.SPENDING_ENVELOPE) invalid()
                    if (movement.amountPaisa >= 0L || txn != null) invalid()
                }

                ReserveMovementKind.SPEND -> {
                    if (reserve.kind != ReserveKind.SPENDING_ENVELOPE) invalid()
                    if (movement.amountPaisa >= 0L || txn == null) invalid()
                    if (txn.book != BookType.GHAR || txn.kind != TxnKind.EXPENSE) invalid()
                    if (txn.reserveId != movement.reserveId) invalid()
                    if (movement.amountPaisa != -txn.amountPaisa) invalid()
                }

                ReserveMovementKind.BILL_PAYMENT -> {
                    if (reserve.kind != ReserveKind.BILL) invalid()
                    if (movement.amountPaisa > 0L || txn == null) invalid()
                    if (txn.book != BookType.GHAR || txn.kind != TxnKind.EXPENSE) invalid()
                    if (txn.reserveId != movement.reserveId) invalid()
                    if (movement.amountPaisa < -txn.amountPaisa) invalid()
                }

                ReserveMovementKind.SAVINGS_CONTRIBUTION -> {
                    if (reserve.kind != ReserveKind.SAVINGS_GOAL) invalid()
                    if (movement.amountPaisa <= 0L || txn != null) invalid()
                }

                ReserveMovementKind.SAVINGS_WITHDRAWAL -> {
                    if (reserve.kind != ReserveKind.SAVINGS_GOAL) invalid()
                    if (movement.amountPaisa >= 0L || txn != null) invalid()
                }
            }
        }
    }

    private fun invalid(): Nothing = throw InvalidBackupException()

    private suspend fun writeSafetySnapshot() {
        val archive = BackupCodec.encode(exportSnapshot())
        val encrypted = try {
            secretStore.encryptLocal(archive)
        } catch (e: Exception) {
            throw BackupException(e)
        }
        val safetyDir = File(filesDir, SAFETY_DIR)
        if (!safetyDir.exists() && !safetyDir.mkdirs()) {
            throw BackupException(IOException("Cannot create safety snapshot directory"))
        }
        if (!safetyDir.isDirectory) {
            throw BackupException(IOException("Safety snapshot path is not a directory"))
        }
        val target = File(safetyDir, "$SAFETY_PREFIX${clock.millis()}$SAFETY_SUFFIX")
        val temp = File(safetyDir, "${target.name}.tmp")
        try {
            temp.writeBytes(encrypted)
            try {
                Files.move(
                    temp.toPath(),
                    target.toPath(),
                    StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE,
                )
            } catch (_: AtomicMoveNotSupportedException) {
                Files.move(temp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
            }
        } catch (e: IOException) {
            temp.delete()
            throw BackupException(e)
        } catch (e: SecurityException) {
            temp.delete()
            throw BackupException(e)
        }
        pruneSafetySnapshots()
    }

    private fun stagePhotos(photos: Map<String, ByteArray>): StagedPhotos {
        if (photos.isEmpty()) return StagedPhotos(dir = null, pathsByName = emptyMap())
        val receiptsDir = File(filesDir, RECEIPTS_DIR)
        if (!receiptsDir.exists() && !receiptsDir.mkdirs()) {
            throw BackupException(IOException("Cannot create receipts directory"))
        }
        if (!receiptsDir.isDirectory) {
            throw BackupException(IOException("Receipts path is not a directory"))
        }
        val stagedDir = File(receiptsDir, "restored-${sanitizeId(newId())}")
        if (!stagedDir.mkdirs()) {
            throw BackupException(IOException("Cannot create restored photos directory"))
        }
        try {
            val pathsByName = HashMap<String, String>()
            for ((name, bytes) in photos) {
                BackupCodec.validatePhotoName(name)
                val file = File(stagedDir, name)
                try {
                    file.writeBytes(bytes)
                } catch (e: IOException) {
                    throw BackupException(e)
                }
                pathsByName[name] = file.absolutePath
            }
            return StagedPhotos(dir = stagedDir, pathsByName = pathsByName)
        } catch (e: BackupException) {
            stagedDir.deleteRecursively()
            throw e
        } catch (e: IOException) {
            stagedDir.deleteRecursively()
            throw BackupException(e)
        } catch (t: Throwable) {
            stagedDir.deleteRecursively()
            throw t
        }
    }

    private fun sanitizeId(raw: String): String {
        val cleaned = buildString {
            for (character in raw) {
                if (character.isLetterOrDigit() || character == '-' || character == '_' || character == '.') {
                    append(character)
                } else {
                    append('_')
                }
            }
        }
        return cleaned.ifEmpty { "restore" }
    }

    private fun pruneSafetySnapshots() {
        allSafetySnapshots().drop(MAX_SAFETY_SNAPSHOTS).forEach { file ->
            runCatching { file.delete() }
        }
    }

    private fun allSafetySnapshots(): List<File> {
        val safetyDir = File(filesDir, SAFETY_DIR)
        val files = safetyDir.listFiles()?.filter { file ->
            file.isFile && file.name.startsWith(SAFETY_PREFIX) && file.name.endsWith(SAFETY_SUFFIX)
        } ?: return emptyList()
        return files.sortedWith(
            compareByDescending<File> { safetyTimestamp(it) ?: -1L }
                .thenByDescending { it.lastModified() }
                .thenByDescending { it.name }
        )
    }

    private fun safetyTimestamp(file: File): Long? =
        file.name.removePrefix(SAFETY_PREFIX).removeSuffix(SAFETY_SUFFIX).toLongOrNull()

    private fun requireUniqueIds(ids: List<String>) {
        val seen = HashSet<String>(ids.size)
        for (id in ids) {
            if (!seen.add(id)) throw InvalidBackupException()
        }
    }

    private inline fun <reified T : Enum<T>> parseEnumName(name: String): T =
        enumValues<T>().firstOrNull { it.name == name } ?: throw InvalidBackupException()

    private companion object {
        const val SAFETY_DIR = "safety"
        const val SAFETY_PREFIX = "pre-restore-"
        const val SAFETY_SUFFIX = ".gksafety"
        const val RECEIPTS_DIR = "receipts"
        const val MAX_SAFETY_SNAPSHOTS = 3
    }
}
