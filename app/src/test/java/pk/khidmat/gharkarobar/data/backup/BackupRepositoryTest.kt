package pk.khidmat.gharkarobar.data.backup

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.core.app.ApplicationProvider
import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import javax.crypto.spec.SecretKeySpec
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import pk.khidmat.gharkarobar.data.local.AccountEntity
import pk.khidmat.gharkarobar.data.local.AppDatabase
import pk.khidmat.gharkarobar.data.local.CategoryEntity
import pk.khidmat.gharkarobar.data.local.ContactEntity
import pk.khidmat.gharkarobar.data.local.DatabaseFactory
import pk.khidmat.gharkarobar.data.local.LedgerTransactionEntity
import pk.khidmat.gharkarobar.data.local.ReserveEntity
import pk.khidmat.gharkarobar.data.local.ReserveMovementEntity
import pk.khidmat.gharkarobar.data.prefs.SettingsRepository
import pk.khidmat.gharkarobar.data.repository.GharRepository
import pk.khidmat.gharkarobar.data.repository.KarobarRepository
import pk.khidmat.gharkarobar.data.repository.LedgerRepository
import pk.khidmat.gharkarobar.data.repository.TaxonomyRepository
import pk.khidmat.gharkarobar.data.security.AesGcmBox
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
import pk.khidmat.gharkarobar.domain.money.Money

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class BackupRepositoryTest {
    @get:Rule val tempFolder = TemporaryFolder()

    private val dbs = mutableListOf<AppDatabase>()
    private val scopes = mutableListOf<CoroutineScope>()
    private val secretStore = TestSecretStore()

    @After fun tearDown() {
        dbs.forEach { runCatching { it.close() } }
        scopes.forEach { runCatching { it.cancel() } }
    }

    private fun newDb(): AppDatabase =
        DatabaseFactory.createInMemory(ApplicationProvider.getApplicationContext()).also { dbs += it }

    private fun settingsAt(root: File): SettingsRepository {
        val scope = CoroutineScope(UnconfinedTestDispatcher() + SupervisorJob())
        scopes += scope
        val store = PreferenceDataStoreFactory.create(
            scope = scope,
            produceFile = { File(root, "settings.preferences_pb").also { it.parentFile?.mkdirs() } },
        )
        return SettingsRepository(store)
    }

    private suspend fun populateSource(db: AppDatabase, root: File) {
        val receipts = File(root, "receipts").apply { mkdirs() }
        val photo = File(receipts, "receipt_1.jpg").apply { writeBytes(PHOTO_BYTES) }
        db.accountDao().insert(AccountEntity("acc-1", BookType.GHAR, "Cash", AccountKind.CASH, 100_000L, false))
        db.contactDao().insert(ContactEntity("con-1", BookType.GHAR, ContactKind.FAMILY, "Ammi", "0300", false))
        db.categoryDao().insert(
            CategoryEntity("cat-1", BookType.GHAR, CategoryKind.EXPENSE, "Food", "food", true, "category.food", false)
        )
        db.reserveDao().insert(
            ReserveEntity("res-1", BookType.GHAR, ReserveKind.BILL, "Bijli", 5_000L, 10_000L, null, 20_000L, BillRecurrence.MONTHLY, null, false)
        )
        db.transactionDao().insert(
            LedgerTransactionEntity(
                id = "txn-1",
                book = BookType.GHAR,
                accountId = "acc-1",
                kind = TxnKind.EXPENSE,
                amountPaisa = 2_500L,
                categoryId = "cat-1",
                contactId = "con-1",
                reserveId = null,
                transferGroupId = null,
                note = "Chai",
                occurredAtEpochMillis = 1_700_000_000_000L,
                receiptPhotoPath = photo.absolutePath,
                dueDateEpochDay = null,
            )
        )
        db.reserveMovementDao().insert(
            ReserveMovementEntity("mov-1", "res-1", ReserveMovementKind.FUND, 5_000L, null, 1_700_000_000_000L)
        )
    }

    @Test fun `export then restore into fresh db restores all tables preferences and receipt photo`() = runTest {
        val sourceRoot = tempFolder.newFolder("source")
        val targetRoot = tempFolder.newFolder("target")
        val sourceDb = newDb()
        val targetDb = newDb()
        val sourceSettings = settingsAt(sourceRoot)
        val targetSettings = settingsAt(targetRoot)
        sourceSettings.completeOnboarding(AppLanguage.URDU, UserMode.BOTH)
        targetSettings.completeOnboarding(AppLanguage.ENGLISH, UserMode.GHAR)
        populateSource(sourceDb, sourceRoot)

        val sourceRepo = BackupRepository(sourceDb, sourceSettings, secretStore, sourceRoot, newId = { "source-id" })
        val targetRepo = BackupRepository(targetDb, targetSettings, secretStore, targetRoot, newId = { "restored-id" })

        targetRepo.restoreArchive(sourceRepo.exportArchive())

        val account = targetDb.accountDao().getAll().single()
        assertEquals("acc-1", account.id)
        assertEquals(BookType.GHAR, account.book)
        assertEquals("Cash", account.name)
        assertEquals(AccountKind.CASH, account.kind)
        assertEquals(100_000L, account.openingBalancePaisa)
        assertFalse(account.isArchived)

        assertEquals(sourceDb.contactDao().getAll(), targetDb.contactDao().getAll())
        assertEquals(sourceDb.categoryDao().getAll(), targetDb.categoryDao().getAll())
        assertEquals(sourceDb.reserveDao().getAll(), targetDb.reserveDao().getAll())
        assertEquals(sourceDb.reserveMovementDao().getAll(), targetDb.reserveMovementDao().getAll())

        val sourceTxn = sourceDb.transactionDao().getAll().single()
        val restoredTxn = targetDb.transactionDao().getAll().single()
        assertEquals(sourceTxn.copy(receiptPhotoPath = null), restoredTxn.copy(receiptPhotoPath = null))
        assertNotEquals(sourceTxn.receiptPhotoPath, restoredTxn.receiptPhotoPath)
        val expectedPath = File(File(targetRoot, "receipts/restored-restored-id"), "receipt_1.jpg").absolutePath
        assertEquals(expectedPath, restoredTxn.receiptPhotoPath)
        val restoredPhoto = File(restoredTxn.receiptPhotoPath!!)
        assertTrue(restoredPhoto.isFile)
        assertArrayEquals(PHOTO_BYTES, restoredPhoto.readBytes())

        val restoredSettings = targetSettings.settings.first()
        assertEquals(AppLanguage.URDU, restoredSettings.language)
        assertEquals(UserMode.BOTH, restoredSettings.mode)
    }

    @Test fun `restore writes exactly one encrypted safety snapshot of old state`() = runTest {
        val sourceRoot = tempFolder.newFolder("source-safety")
        val targetRoot = tempFolder.newFolder("target-safety")
        val sourceDb = newDb()
        val targetDb = newDb()
        val sourceSettings = settingsAt(sourceRoot)
        val targetSettings = settingsAt(targetRoot)
        sourceSettings.completeOnboarding(AppLanguage.ENGLISH, UserMode.BOTH)
        targetSettings.completeOnboarding(AppLanguage.ENGLISH, UserMode.GHAR)
        populateSource(sourceDb, sourceRoot)
        targetDb.accountDao().insert(AccountEntity("old-acc", BookType.GHAR, "Old Cash", AccountKind.CASH, 55_000L))

        val sourceRepo = BackupRepository(sourceDb, sourceSettings, secretStore, sourceRoot)
        val clock = Clock.fixed(Instant.ofEpochMilli(1_234_567L), ZoneId.of("Asia/Karachi"))
        val targetRepo = BackupRepository(targetDb, targetSettings, secretStore, targetRoot, clock = clock)

        targetRepo.restoreArchive(sourceRepo.exportArchive())

        val safetyDir = File(targetRoot, "safety")
        val safetyFiles = safetyDir.listFiles()
            ?.filter { it.name.startsWith("pre-restore-") && it.name.endsWith(".gksafety") }
            ?: emptyList()
        assertEquals(1, safetyFiles.size)
        assertEquals("pre-restore-1234567.gksafety", safetyFiles.single().name)
        val listed = targetRepo.safetySnapshotFiles()
        assertEquals(listOf(safetyFiles.single().absolutePath), listed.map { it.absolutePath })

        val oldSnapshot = BackupCodec.decode(secretStore.decryptLocal(safetyFiles.single().readBytes()))
        assertEquals(listOf("old-acc"), oldSnapshot.payload.accounts.map { it.id })
        assertTrue(oldSnapshot.payload.transactions.isEmpty())
        assertEquals(listOf("acc-1"), targetDb.accountDao().getAll().map { it.id })
    }

    @Test fun `tampered encrypted backup fails auth and leaves target data and safety snapshots untouched`() = runTest {
        val sourceRoot = tempFolder.newFolder("source-tamper")
        val targetRoot = tempFolder.newFolder("target-tamper")
        val sourceDb = newDb()
        val targetDb = newDb()
        val sourceSettings = settingsAt(sourceRoot)
        val targetSettings = settingsAt(targetRoot)
        sourceSettings.completeOnboarding(AppLanguage.URDU, UserMode.BOTH)
        targetSettings.completeOnboarding(AppLanguage.ENGLISH, UserMode.GHAR)
        populateSource(sourceDb, sourceRoot)
        targetDb.accountDao().insert(AccountEntity("old-acc", BookType.GHAR, "Old Cash", AccountKind.CASH, 50_000L))
        targetDb.transactionDao().insert(
            LedgerTransactionEntity(
                id = "old-txn",
                book = BookType.GHAR,
                accountId = "old-acc",
                kind = TxnKind.INCOME,
                amountPaisa = 10_000L,
                occurredAtEpochMillis = 1L,
            )
        )
        val ledger = LedgerRepository(targetDb)
        val balancesBefore = ledger.accountBalances(BookType.GHAR).associate { it.account.id to it.balance.paisa }
        val txnCountBefore = targetDb.transactionDao().getAll().size

        val sourceRepo = BackupRepository(sourceDb, sourceSettings, secretStore, sourceRoot)
        val targetRepo = BackupRepository(targetDb, targetSettings, secretStore, targetRoot)
        val encrypted = sourceRepo.exportEncrypted("correct horse".toCharArray())
        val tampered = encrypted.copyOf().also { it[it.lastIndex] = (it.last() + 1).toByte() }

        val password = "correct horse".toCharArray()
        val error = runCatching { targetRepo.restoreEncrypted(tampered, password) }.exceptionOrNull()

        assertTrue(error is BackupAuthenticationException)
        assertTrue(password.all { it == '\u0000' })
        val balancesAfter = ledger.accountBalances(BookType.GHAR).associate { it.account.id to it.balance.paisa }
        assertEquals(balancesBefore, balancesAfter)
        assertEquals(txnCountBefore, targetDb.transactionDao().getAll().size)
        assertTrue(targetRepo.safetySnapshotFiles().isEmpty())
        assertFalse(File(targetRoot, "safety").exists())
        assertFalse(File(targetRoot, "receipts").exists())
    }

    @Test fun `valid restore replaces all previous rows`() = runTest {
        val sourceRoot = tempFolder.newFolder("source-replace")
        val targetRoot = tempFolder.newFolder("target-replace")
        val sourceDb = newDb()
        val targetDb = newDb()
        val sourceSettings = settingsAt(sourceRoot)
        val targetSettings = settingsAt(targetRoot)
        sourceSettings.completeOnboarding(AppLanguage.ENGLISH, UserMode.BOTH)
        targetSettings.completeOnboarding(AppLanguage.ENGLISH, UserMode.GHAR)
        populateSource(sourceDb, sourceRoot)
        targetDb.accountDao().insert(AccountEntity("old-account", BookType.GHAR, "Old", AccountKind.CASH, 1_000L))
        targetDb.contactDao().insert(ContactEntity("old-contact", BookType.GHAR, ContactKind.FAMILY, "Old"))
        targetDb.categoryDao().insert(CategoryEntity("old-cat", BookType.GHAR, CategoryKind.EXPENSE, "Old", "other"))
        targetDb.reserveDao().insert(ReserveEntity("old-res", BookType.GHAR, ReserveKind.BILL, "Old"))
        targetDb.transactionDao().insert(
            LedgerTransactionEntity("old-txn", BookType.GHAR, "old-account", TxnKind.INCOME, 500L, occurredAtEpochMillis = 1L)
        )
        targetDb.reserveMovementDao().insert(
            ReserveMovementEntity("old-mov", "old-res", ReserveMovementKind.FUND, 500L, occurredAtEpochMillis = 1L)
        )

        val sourceRepo = BackupRepository(sourceDb, sourceSettings, secretStore, sourceRoot)
        val targetRepo = BackupRepository(targetDb, targetSettings, secretStore, targetRoot)
        targetRepo.restoreArchive(sourceRepo.exportArchive())

        assertTrue(targetDb.accountDao().getAll().none { it.id == "old-account" })
        assertTrue(targetDb.contactDao().getAll().none { it.id == "old-contact" })
        assertTrue(targetDb.categoryDao().getAll().none { it.id == "old-cat" })
        assertTrue(targetDb.reserveDao().getAll().none { it.id == "old-res" })
        assertTrue(targetDb.transactionDao().getAll().none { it.id == "old-txn" })
        assertTrue(targetDb.reserveMovementDao().getAll().none { it.id == "old-mov" })
        assertEquals(listOf("acc-1"), targetDb.accountDao().getAll().map { it.id })
        assertEquals(listOf("con-1"), targetDb.contactDao().getAll().map { it.id })
        assertEquals(listOf("cat-1"), targetDb.categoryDao().getAll().map { it.id })
        assertEquals(listOf("res-1"), targetDb.reserveDao().getAll().map { it.id })
        assertEquals(listOf("txn-1"), targetDb.transactionDao().getAll().map { it.id })
        assertEquals(listOf("mov-1"), targetDb.reserveMovementDao().getAll().map { it.id })
    }

    @Test fun `export rejects a missing referenced photo instead of producing incomplete backup`() = runTest {
        val sourceRoot = tempFolder.newFolder("source-missing")
        val sourceDb = newDb()
        val sourceSettings = settingsAt(sourceRoot)
        val sourceRepo = BackupRepository(sourceDb, sourceSettings, secretStore, sourceRoot)
        sourceDb.accountDao().insert(AccountEntity("acc-1", BookType.GHAR, "Cash", AccountKind.CASH, 0L))
        sourceDb.transactionDao().insert(
            LedgerTransactionEntity(
                id = "txn-missing",
                book = BookType.GHAR,
                accountId = "acc-1",
                kind = TxnKind.EXPENSE,
                amountPaisa = 1_000L,
                occurredAtEpochMillis = 1L,
                receiptPhotoPath = File(File(sourceRoot, "receipts"), "missing.jpg").absolutePath,
            )
        )

        val snapshotError = runCatching { sourceRepo.exportSnapshot() }.exceptionOrNull()
        assertTrue(snapshotError is InvalidBackupException)
        val archiveError = runCatching { sourceRepo.exportArchive() }.exceptionOrNull()
        assertTrue(archiveError is InvalidBackupException)
        val password = "correct horse".toCharArray()
        val encryptedError = runCatching { sourceRepo.exportEncrypted(password) }.exceptionOrNull()
        assertTrue(encryptedError is InvalidBackupException)
        assertTrue(password.all { it == '\u0000' })
    }

    @Test fun `corrupt archive fails cleanly without touching target data or safety snapshots`() = runTest {
        val targetRoot = tempFolder.newFolder("target-corrupt")
        val targetDb = newDb()
        val targetSettings = settingsAt(targetRoot)
        val targetRepo = BackupRepository(targetDb, targetSettings, secretStore, targetRoot)
        targetDb.accountDao().insert(AccountEntity("old-acc", BookType.GHAR, "Old Cash", AccountKind.CASH, 50_000L))
        targetDb.transactionDao().insert(
            LedgerTransactionEntity("old-txn", BookType.GHAR, "old-acc", TxnKind.INCOME, 10_000L, occurredAtEpochMillis = 1L)
        )

        val error = runCatching { targetRepo.restoreArchive(byteArrayOf(1, 2, 3)) }.exceptionOrNull()

        assertTrue(error is InvalidBackupException)
        assertEquals(listOf("old-acc"), targetDb.accountDao().getAll().map { it.id })
        assertEquals(listOf("old-txn"), targetDb.transactionDao().getAll().map { it.id })
        assertTrue(targetRepo.safetySnapshotFiles().isEmpty())
        assertFalse(File(targetRoot, "safety").exists())
        assertFalse(File(targetRoot, "receipts").exists())
    }

    @Test fun `invalid payload enum fails before safety snapshot or live changes`() = runTest {
        val targetRoot = tempFolder.newFolder("target-invalid")
        val targetDb = newDb()
        val targetSettings = settingsAt(targetRoot)
        val targetRepo = BackupRepository(targetDb, targetSettings, secretStore, targetRoot)
        targetDb.accountDao().insert(AccountEntity("old-acc", BookType.GHAR, "Old Cash", AccountKind.CASH, 50_000L))
        val payload = BackupPayload(
            schemaVersion = 1,
            accounts = listOf(AccountBackup("bad-acc", "NOT_A_BOOK", "Bad", "CASH", 0L)),
            contacts = emptyList(),
            categories = emptyList(),
            transactions = emptyList(),
            reserves = emptyList(),
            reserveMovements = emptyList(),
            preferences = BackupPreferences("en", "GHAR"),
        )
        val archive = BackupCodec.encode(BackupSnapshot(payload, emptyMap()))

        val error = runCatching { targetRepo.restoreArchive(archive) }.exceptionOrNull()

        assertTrue(error is InvalidBackupException)
        assertEquals(listOf("old-acc"), targetDb.accountDao().getAll().map { it.id })
        assertTrue(targetRepo.safetySnapshotFiles().isEmpty())
        assertFalse(File(targetRoot, "safety").exists())
        assertFalse(File(targetRoot, "receipts").exists())
    }

    @Test fun `safety snapshots keep newest three newest first`() = runTest {
        val sourceRoot = tempFolder.newFolder("source-prune")
        val targetRoot = tempFolder.newFolder("target-prune")
        val sourceDb = newDb()
        val targetDb = newDb()
        val sourceSettings = settingsAt(sourceRoot)
        val targetSettings = settingsAt(targetRoot)
        sourceSettings.completeOnboarding(AppLanguage.ENGLISH, UserMode.BOTH)
        targetSettings.completeOnboarding(AppLanguage.ENGLISH, UserMode.GHAR)
        populateSource(sourceDb, sourceRoot)
        val sourceRepo = BackupRepository(sourceDb, sourceSettings, secretStore, sourceRoot)
        val archive = sourceRepo.exportArchive()
        val clock = MutableClock(1_000L)
        val targetRepo = BackupRepository(targetDb, targetSettings, secretStore, targetRoot, clock = clock)

        repeat(4) { index ->
            clock.now = (index + 1) * 1_000L
            targetRepo.restoreArchive(archive)
        }

        assertEquals(
            listOf("pre-restore-4000.gksafety", "pre-restore-3000.gksafety", "pre-restore-2000.gksafety"),
            targetRepo.safetySnapshotFiles().map { it.name },
        )
        val remaining = File(targetRoot, "safety").listFiles()
            ?.filter { it.name.endsWith(".gksafety") }
            ?.map { it.name }
            ?.toSet()
        assertEquals(
            setOf("pre-restore-4000.gksafety", "pre-restore-3000.gksafety", "pre-restore-2000.gksafety"),
            remaining,
        )
    }

    @Test fun `restore with null backup mode preserves existing mode`() = runTest {
        val sourceRoot = tempFolder.newFolder("source-mode")
        val targetRoot = tempFolder.newFolder("target-mode")
        val sourceDb = newDb()
        val targetDb = newDb()
        val sourceSettings = settingsAt(sourceRoot)
        val targetSettings = settingsAt(targetRoot)
        sourceSettings.completeOnboarding(AppLanguage.URDU, UserMode.BOTH)
        targetSettings.completeOnboarding(AppLanguage.ENGLISH, UserMode.KAROBAR)
        val sourceRepo = BackupRepository(sourceDb, sourceSettings, secretStore, sourceRoot)
        val targetRepo = BackupRepository(targetDb, targetSettings, secretStore, targetRoot)
        val snapshot = sourceRepo.exportSnapshot()
        val payload = snapshot.payload.copy(
            preferences = snapshot.payload.preferences.copy(languageTag = AppLanguage.ROMAN_URDU.tag, mode = null)
        )

        targetRepo.restoreArchive(BackupCodec.encode(snapshot.copy(payload = payload)))

        val restored = targetSettings.settings.first()
        assertEquals(AppLanguage.ROMAN_URDU, restored.language)
        assertEquals(UserMode.KAROBAR, restored.mode)
    }

    private fun payload(
        accounts: List<AccountBackup> = listOf(AccountBackup("acc-1", "GHAR", "Cash", "CASH", 100_000L)),
        contacts: List<ContactBackup> = emptyList(),
        categories: List<CategoryBackup> = emptyList(),
        transactions: List<TransactionBackup> = emptyList(),
        reserves: List<ReserveBackup> = emptyList(),
        reserveMovements: List<ReserveMovementBackup> = emptyList(),
    ) = BackupPayload(
        schemaVersion = 1,
        accounts = accounts,
        contacts = contacts,
        categories = categories,
        transactions = transactions,
        reserves = reserves,
        reserveMovements = reserveMovements,
        preferences = BackupPreferences("en", "GHAR"),
    )

    private fun txn(
        id: String = "txn-1",
        book: String = "GHAR",
        accountId: String? = "acc-1",
        kind: String = "EXPENSE",
        amountPaisa: Long = 1_000L,
        categoryId: String? = null,
        contactId: String? = null,
        reserveId: String? = null,
        transferGroupId: String? = null,
        receiptPhotoName: String? = null,
        dueDateEpochDay: Long? = null,
    ) = TransactionBackup(
        id = id,
        book = book,
        accountId = accountId,
        kind = kind,
        amountPaisa = amountPaisa,
        categoryId = categoryId,
        contactId = contactId,
        reserveId = reserveId,
        transferGroupId = transferGroupId,
        note = null,
        occurredAtEpochMillis = 1_000L,
        receiptPhotoName = receiptPhotoName,
        dueDateEpochDay = dueDateEpochDay,
    )

    private fun movement(
        id: String = "mov-1",
        reserveId: String = "res-1",
        kind: String = "FUND",
        amountPaisa: Long = 1_000L,
        transactionId: String? = null,
    ) = ReserveMovementBackup(
        id = id,
        reserveId = reserveId,
        kind = kind,
        amountPaisa = amountPaisa,
        transactionId = transactionId,
        occurredAtEpochMillis = 2_000L,
    )

    private fun billReserve(
        id: String = "res-1",
        balancePaisa: Long = 0L,
        targetPaisa: Long? = 10_000L,
        dueDateEpochDay: Long? = 20_000L,
    ) = ReserveBackup(
        id = id,
        book = "GHAR",
        kind = "BILL",
        name = "Bill",
        balancePaisa = balancePaisa,
        targetPaisa = targetPaisa,
        weeklyTargetPaisa = null,
        dueDateEpochDay = dueDateEpochDay,
        recurrence = "MONTHLY",
    )

    private fun envelopeReserve(
        id: String = "res-env",
        balancePaisa: Long = 0L,
        weeklyTargetPaisa: Long? = 5_000L,
    ) = ReserveBackup(
        id = id,
        book = "GHAR",
        kind = "SPENDING_ENVELOPE",
        name = "Envelope",
        balancePaisa = balancePaisa,
        targetPaisa = null,
        weeklyTargetPaisa = weeklyTargetPaisa,
        dueDateEpochDay = null,
        recurrence = "ONE_TIME",
    )

    private fun savingsReserve(
        id: String = "res-goal",
        balancePaisa: Long = 0L,
        targetPaisa: Long? = 10_000L,
    ) = ReserveBackup(
        id = id,
        book = "GHAR",
        kind = "SAVINGS_GOAL",
        name = "Goal",
        balancePaisa = balancePaisa,
        targetPaisa = targetPaisa,
        weeklyTargetPaisa = null,
        dueDateEpochDay = null,
        recurrence = "ONE_TIME",
    )

    private fun gharCategory(
        id: String = "cat-1",
        kind: String = "EXPENSE",
        name: String = "Food",
        nameKey: String? = null,
        isSystem: Boolean = false,
    ) = CategoryBackup(
        id = id,
        book = "GHAR",
        kind = kind,
        name = name,
        iconKey = "food",
        isSystem = isSystem,
        nameKey = nameKey,
    )

    private fun karobarCategory(
        id: String = "cat-k",
        name: String = "Stock",
        nameKey: String? = null,
        isSystem: Boolean = false,
    ) = CategoryBackup(
        id = id,
        book = "KAROBAR",
        kind = "BUSINESS_EXPENSE",
        name = name,
        iconKey = "stock",
        isSystem = isSystem,
        nameKey = nameKey,
    )

    private suspend fun assertRejected(
        label: String,
        payload: BackupPayload,
        photos: Map<String, ByteArray> = emptyMap(),
    ) {
        val root = tempFolder.newFolder("crafted-$label")
        val db = newDb()
        val settings = settingsAt(root)
        val repo = BackupRepository(db, settings, secretStore, root)
        db.accountDao().insert(AccountEntity("old-acc", BookType.GHAR, "Old Cash", AccountKind.CASH, 50_000L))
        db.contactDao().insert(ContactEntity("old-contact", BookType.GHAR, ContactKind.FAMILY, "Old"))
        db.categoryDao().insert(CategoryEntity("old-cat", BookType.GHAR, CategoryKind.EXPENSE, "Old", "other"))
        db.reserveDao().insert(ReserveEntity("old-res", BookType.GHAR, ReserveKind.BILL, "Old"))
        db.transactionDao().insert(
            LedgerTransactionEntity("old-txn", BookType.GHAR, "old-acc", TxnKind.INCOME, 10_000L, occurredAtEpochMillis = 1L)
        )
        db.reserveMovementDao().insert(
            ReserveMovementEntity("old-mov", "old-res", ReserveMovementKind.FUND, 500L, occurredAtEpochMillis = 1L)
        )
        val accountsBefore = db.accountDao().getAll().associateBy { it.id }
        val contactsBefore = db.contactDao().getAll().associateBy { it.id }
        val categoriesBefore = db.categoryDao().getAll().associateBy { it.id }
        val reservesBefore = db.reserveDao().getAll().associateBy { it.id }
        val txnsBefore = db.transactionDao().getAll().associateBy { it.id }
        val movementsBefore = db.reserveMovementDao().getAll().associateBy { it.id }

        val error = runCatching {
            repo.restoreArchive(BackupCodec.encode(BackupSnapshot(payload, photos)))
        }.exceptionOrNull()

        assertTrue("$label: expected InvalidBackupException but got $error", error is InvalidBackupException)
        assertEquals("$label: accounts changed", accountsBefore, db.accountDao().getAll().associateBy { it.id })
        assertEquals("$label: contacts changed", contactsBefore, db.contactDao().getAll().associateBy { it.id })
        assertEquals("$label: categories changed", categoriesBefore, db.categoryDao().getAll().associateBy { it.id })
        assertEquals("$label: reserves changed", reservesBefore, db.reserveDao().getAll().associateBy { it.id })
        assertEquals("$label: transactions changed", txnsBefore, db.transactionDao().getAll().associateBy { it.id })
        assertEquals("$label: movements changed", movementsBefore, db.reserveMovementDao().getAll().associateBy { it.id })
        assertTrue("$label: safety snapshot written", repo.safetySnapshotFiles().isEmpty())
        assertFalse("$label: safety dir created", File(root, "safety").exists())
        assertFalse("$label: receipts dir created", File(root, "receipts").exists())
    }

    @Test fun `crafted archive with orphan references is rejected without touching live data`() = runTest {
        val cases = listOf(
            "orphan-account" to payload(transactions = listOf(txn(accountId = "missing"))),
            "orphan-category" to payload(
                categories = listOf(gharCategory()),
                transactions = listOf(txn(categoryId = "missing")),
            ),
            "orphan-contact" to payload(
                contacts = listOf(ContactBackup("con-1", "GHAR", "FAMILY", "Ammi")),
                transactions = listOf(txn(contactId = "missing")),
            ),
            "orphan-reserve" to payload(
                reserves = listOf(envelopeReserve()),
                transactions = listOf(txn(reserveId = "missing")),
            ),
            "orphan-movement-reserve" to payload(
                reserves = listOf(billReserve()),
                reserveMovements = listOf(movement(reserveId = "missing")),
            ),
            "orphan-movement-txn" to payload(
                reserves = listOf(envelopeReserve()),
                reserveMovements = listOf(
                    movement(reserveId = "res-env", kind = "SPEND", amountPaisa = -500L, transactionId = "missing")
                ),
            ),
            "orphan-bill-movement-txn" to payload(
                reserves = listOf(billReserve()),
                reserveMovements = listOf(
                    movement(kind = "BILL_PAYMENT", amountPaisa = -500L, transactionId = "missing")
                ),
            ),
        )
        for ((label, badPayload) in cases) assertRejected(label, badPayload)
    }

    @Test fun `crafted archive with orphan photo fails before staging receipt files`() = runTest {
        val photoBytes = "not-staged".toByteArray()
        assertRejected(
            label = "orphan-photo",
            payload = payload(
                transactions = listOf(txn(accountId = "missing", receiptPhotoName = "receipt.jpg"))
            ),
            photos = mapOf("receipt.jpg" to photoBytes),
        )
    }

    @Test fun `crafted archive with book kind or contact mismatches is rejected`() = runTest {
        val karobarAccount = AccountBackup("acc-k", "KAROBAR", "Dukan Cash", "CASH", 0L)
        val gharAccount = AccountBackup("acc-1", "GHAR", "Cash", "CASH", 100_000L)
        val customer = ContactBackup("con-k", "KAROBAR", "CUSTOMER", "Ali")
        val cases = listOf(
            "ghar-txn-karobar-account" to payload(
                accounts = listOf(gharAccount, karobarAccount),
                transactions = listOf(txn(accountId = "acc-k")),
            ),
            "ghar-expense-with-business-category" to payload(
                accounts = listOf(gharAccount),
                categories = listOf(karobarCategory()),
                transactions = listOf(txn(categoryId = "cat-k")),
            ),
            "karobar-expense-with-ghar-category" to payload(
                accounts = listOf(karobarAccount),
                categories = listOf(gharCategory()),
                transactions = listOf(txn(book = "KAROBAR", accountId = "acc-k", categoryId = "cat-1")),
            ),
            "contact-book-kind-mismatch" to payload(
                contacts = listOf(ContactBackup("con-1", "GHAR", "CUSTOMER", "Bad")),
            ),
            "category-book-kind-mismatch" to payload(
                categories = listOf(
                    CategoryBackup("cat-1", "GHAR", "BUSINESS_EXPENSE", "Bad", "food")
                ),
            ),
            "expense-with-income-category" to payload(
                accounts = listOf(gharAccount),
                categories = listOf(gharCategory(id = "cat-inc", kind = "INCOME", name = "Income")),
                transactions = listOf(txn(categoryId = "cat-inc")),
            ),
            "ghar-expense-with-karobar-contact" to payload(
                accounts = listOf(gharAccount),
                contacts = listOf(customer),
                transactions = listOf(txn(contactId = "con-k")),
            ),
            "karobar-income-book" to payload(
                accounts = listOf(karobarAccount),
                categories = listOf(karobarCategory()),
                transactions = listOf(txn(book = "KAROBAR", accountId = "acc-k", kind = "INCOME", categoryId = "cat-k")),
            ),
            "karobar-expense-with-contact" to payload(
                accounts = listOf(karobarAccount),
                contacts = listOf(customer),
                categories = listOf(karobarCategory()),
                transactions = listOf(txn(book = "KAROBAR", accountId = "acc-k", categoryId = "cat-k", contactId = "con-k")),
            ),
            "credit-sale-with-account" to payload(
                accounts = listOf(karobarAccount),
                contacts = listOf(customer),
                transactions = listOf(
                    txn(id = "txn-1", book = "KAROBAR", accountId = "acc-k", kind = "SALE_CREDIT", contactId = "con-k")
                ),
            ),
            "credit-sale-without-customer" to payload(
                accounts = listOf(karobarAccount),
                transactions = listOf(txn(book = "KAROBAR", accountId = null, kind = "SALE_CREDIT")),
            ),
            "payment-without-customer" to payload(
                accounts = listOf(karobarAccount),
                transactions = listOf(txn(book = "KAROBAR", accountId = "acc-k", kind = "PAYMENT_RECEIVED")),
            ),
            "opening-balance-with-account" to payload(
                accounts = listOf(karobarAccount),
                contacts = listOf(customer),
                transactions = listOf(
                    txn(book = "KAROBAR", accountId = "acc-k", kind = "CUSTOMER_OPENING_BALANCE", contactId = "con-k")
                ),
            ),
        )
        for ((label, badPayload) in cases) assertRejected(label, badPayload)
    }

    @Test fun `crafted archive with malformed transfers is rejected`() = runTest {
        val twoGharAccounts = listOf(
            AccountBackup("acc-1", "GHAR", "Cash", "CASH", 100_000L),
            AccountBackup("acc-2", "GHAR", "Bank", "BANK", 100_000L),
        )
        val mixedAccounts = twoGharAccounts + AccountBackup("acc-k", "KAROBAR", "Dukan Cash", "CASH", 0L)
        val cases = listOf(
            "single-transfer-row" to payload(
                accounts = twoGharAccounts,
                transactions = listOf(txn(kind = "TRANSFER_OUT", transferGroupId = "g1")),
            ),
            "transfer-without-group" to payload(
                accounts = twoGharAccounts,
                transactions = listOf(txn(kind = "TRANSFER_OUT")),
            ),
            "expense-with-group" to payload(
                accounts = twoGharAccounts,
                transactions = listOf(txn(transferGroupId = "g1")),
            ),
            "transfer-amount-mismatch" to payload(
                accounts = twoGharAccounts,
                transactions = listOf(
                    txn(id = "out", kind = "TRANSFER_OUT", accountId = "acc-1", amountPaisa = 1_000L, transferGroupId = "g1"),
                    txn(id = "in", kind = "TRANSFER_IN", accountId = "acc-2", amountPaisa = 900L, transferGroupId = "g1"),
                ),
            ),
            "transfer-same-account" to payload(
                accounts = twoGharAccounts,
                transactions = listOf(
                    txn(id = "out", kind = "TRANSFER_OUT", accountId = "acc-1", transferGroupId = "g1"),
                    txn(id = "in", kind = "TRANSFER_IN", accountId = "acc-1", transferGroupId = "g1"),
                ),
            ),
            "transfer-book-mismatch" to payload(
                accounts = mixedAccounts,
                transactions = listOf(
                    txn(id = "out", kind = "TRANSFER_OUT", accountId = "acc-1", transferGroupId = "g1"),
                    txn(id = "in", kind = "TRANSFER_IN", book = "KAROBAR", accountId = "acc-k", transferGroupId = "g1"),
                ),
            ),
            "cross-book-same-book" to payload(
                accounts = twoGharAccounts,
                transactions = listOf(
                    txn(id = "out", kind = "CROSS_BOOK_OUT", accountId = "acc-1", transferGroupId = "g1"),
                    txn(id = "in", kind = "CROSS_BOOK_IN", accountId = "acc-2", transferGroupId = "g1"),
                ),
            ),
            "cross-book-kind-mismatch" to payload(
                accounts = mixedAccounts,
                transactions = listOf(
                    txn(id = "out", kind = "TRANSFER_OUT", accountId = "acc-1", transferGroupId = "g1"),
                    txn(id = "in", kind = "CROSS_BOOK_IN", book = "KAROBAR", accountId = "acc-k", transferGroupId = "g1"),
                ),
            ),
        )
        for ((label, badPayload) in cases) assertRejected(label, badPayload)
    }

    @Test fun `crafted archive with invalid reserve movements is rejected`() = runTest {
        val cases = listOf(
            "fund-linked-to-txn" to payload(
                reserves = listOf(billReserve()),
                transactions = listOf(txn()),
                reserveMovements = listOf(movement(transactionId = "txn-1")),
            ),
            "fund-negative-amount" to payload(
                reserves = listOf(billReserve()),
                reserveMovements = listOf(movement(amountPaisa = -500L)),
            ),
            "spend-missing-transaction" to payload(
                reserves = listOf(envelopeReserve()),
                reserveMovements = listOf(movement(reserveId = "res-env", kind = "SPEND", amountPaisa = -500L)),
            ),
            "spend-wrong-reserve-kind" to payload(
                reserves = listOf(billReserve()),
                transactions = listOf(txn(reserveId = "res-1")),
                reserveMovements = listOf(
                    movement(kind = "SPEND", amountPaisa = -1_000L, transactionId = "txn-1")
                ),
            ),
            "spend-amount-mismatch" to payload(
                reserves = listOf(envelopeReserve()),
                transactions = listOf(txn(reserveId = "res-env", amountPaisa = 1_000L)),
                reserveMovements = listOf(
                    movement(reserveId = "res-env", kind = "SPEND", amountPaisa = -900L, transactionId = "txn-1")
                ),
            ),
            "bill-payment-exceeds-txn" to payload(
                reserves = listOf(billReserve()),
                transactions = listOf(txn(reserveId = "res-1", amountPaisa = 1_000L)),
                reserveMovements = listOf(
                    movement(kind = "BILL_PAYMENT", amountPaisa = -1_500L, transactionId = "txn-1")
                ),
            ),
            "reserve-txn-without-movement" to payload(
                reserves = listOf(envelopeReserve()),
                transactions = listOf(txn(reserveId = "res-env")),
            ),
            "savings-contribution-on-bill" to payload(
                reserves = listOf(billReserve()),
                reserveMovements = listOf(movement(kind = "SAVINGS_CONTRIBUTION", amountPaisa = 500L)),
            ),
            "expense-referencing-savings-goal" to payload(
                reserves = listOf(savingsReserve()),
                transactions = listOf(txn(reserveId = "res-goal")),
                reserveMovements = listOf(
                    movement(reserveId = "res-goal", kind = "BILL_PAYMENT", amountPaisa = -500L, transactionId = "txn-1")
                ),
            ),
        )
        for ((label, badPayload) in cases) assertRejected(label, badPayload)
    }

    @Test fun `crafted archive with invalid values or names is rejected`() = runTest {
        val karobarAccount = AccountBackup("acc-k", "KAROBAR", "Dukan Cash", "CASH", 0L)
        val customer = ContactBackup("con-k", "KAROBAR", "CUSTOMER", "Ali")
        val cases = listOf(
            "blank-account-id" to payload(accounts = listOf(AccountBackup("", "GHAR", "Cash", "CASH", 0L))),
            "blank-account-name" to payload(accounts = listOf(AccountBackup("acc-1", "GHAR", " ", "CASH", 0L))),
            "blank-contact-name" to payload(
                contacts = listOf(ContactBackup("con-1", "GHAR", "FAMILY", " ")),
            ),
            "blank-category-name-and-key" to payload(
                categories = listOf(CategoryBackup("cat-1", "GHAR", "EXPENSE", " ", "food", true, null)),
            ),
            "blank-reserve-name" to payload(reserves = listOf(billReserve().copy(name = " "))),
            "reserve-wrong-book" to payload(reserves = listOf(billReserve().copy(book = "KAROBAR"))),
            "negative-reserve-balance" to payload(reserves = listOf(billReserve(balancePaisa = -1L))),
            "negative-savings-balance" to payload(reserves = listOf(savingsReserve(balancePaisa = -1L))),
            "zero-bill-target" to payload(reserves = listOf(billReserve(targetPaisa = 0L))),
            "bill-missing-target" to payload(reserves = listOf(billReserve(targetPaisa = null))),
            "bill-missing-due-date" to payload(reserves = listOf(billReserve(dueDateEpochDay = null))),
            "savings-missing-target" to payload(reserves = listOf(savingsReserve(targetPaisa = null))),
            "zero-envelope-weekly-target" to payload(reserves = listOf(envelopeReserve(weeklyTargetPaisa = 0L))),
            "zero-txn-amount" to payload(transactions = listOf(txn(amountPaisa = 0L))),
            "negative-txn-amount" to payload(transactions = listOf(txn(amountPaisa = -500L))),
            "due-date-on-expense" to payload(transactions = listOf(txn(dueDateEpochDay = 20_000L))),
            "blank-movement-id" to payload(
                reserves = listOf(billReserve()),
                reserveMovements = listOf(movement(id = "")),
            ),
            "cash-sale-with-contact" to payload(
                accounts = listOf(karobarAccount),
                contacts = listOf(customer),
                transactions = listOf(txn(book = "KAROBAR", accountId = "acc-k", kind = "SALE_CASH", contactId = "con-k")),
            ),
        )
        for ((label, badPayload) in cases) assertRejected(label, badPayload)
    }

    @Test fun `valid archive with all ledger forms and system categories restores`() = runTest {
        val sourceRoot = tempFolder.newFolder("source-all-forms")
        val targetRoot = tempFolder.newFolder("target-all-forms")
        val sourceDb = newDb()
        val targetDb = newDb()
        val sourceSettings = settingsAt(sourceRoot)
        val targetSettings = settingsAt(targetRoot)
        sourceSettings.completeOnboarding(AppLanguage.URDU, UserMode.BOTH)
        targetSettings.completeOnboarding(AppLanguage.ENGLISH, UserMode.GHAR)
        val clock = MutableClock(1_800_000_000_000L)
        val ledger = LedgerRepository(sourceDb, clock)
        val ghar = GharRepository(sourceDb, ledger, clock)
        val karobar = KarobarRepository(sourceDb, ledger, clock)
        val taxonomy = TaxonomyRepository(sourceDb)
        taxonomy.ensureDefaults()
        val gharCash = ledger.createAccount(BookType.GHAR, "Ghar Cash", AccountKind.CASH, Money(500_000))
        val gharBank = ledger.createAccount(BookType.GHAR, "Ghar Bank", AccountKind.BANK, Money(100_000))
        val karobarCash = ledger.createAccount(BookType.KAROBAR, "Dukan Cash", AccountKind.CASH, Money(50_000))
        val family = taxonomy.createFamilyMember("Ammi", "0300")
        val gharExpenseCategory = taxonomy.categories(BookType.GHAR, CategoryKind.EXPENSE).first().id
        val gharIncomeCategory = taxonomy.categories(BookType.GHAR, CategoryKind.INCOME).first().id
        val karobarExpenseCategory = taxonomy.categories(BookType.KAROBAR, CategoryKind.BUSINESS_EXPENSE).first().id
        val envelope = ghar.createEnvelope("Rashan", Money(5_000))
        ghar.fundEnvelope(envelope, Money(10_000), atMillis = 10L)
        ghar.recordExpense(
            accountId = gharCash,
            amount = Money(2_000),
            categoryId = gharExpenseCategory,
            contactId = family,
            envelopeId = envelope,
            atMillis = 20L,
        )
        ghar.recordExpense(gharCash, Money(500), categoryId = gharExpenseCategory, atMillis = 30L)
        ghar.recordIncome(
            accountId = gharCash,
            amount = Money(20_000),
            categoryId = gharIncomeCategory,
            contactId = family,
            atMillis = 40L,
        )
        ghar.recordIncome(gharBank, Money(1_000), atMillis = 50L)
        val bill = ghar.createBill("Bijli", Money(4_000), LocalDate.ofEpochDay(20_000L), BillRecurrence.MONTHLY)
        ghar.fundBill(bill, Money(4_000), atMillis = 60L)
        ghar.markBillPaid(bill, gharCash, categoryId = gharExpenseCategory, atMillis = 70L)
        val goal = ghar.createSavingsGoal("Eid", Money(30_000))
        ghar.contributeSavings(goal, Money(3_000), atMillis = 80L)
        ghar.withdrawSavings(goal, Money(1_000), atMillis = 90L)
        ledger.recordTransfer(BookType.GHAR, gharCash, gharBank, Money(1_000), note = "move", atMillis = 100L)
        ledger.recordCrossBookTransfer(gharBank, karobarCash, Money(2_000), note = "to shop", atMillis = 110L)
        karobar.recordCashSale(karobarCash, Money(1_500), note = "sale", atMillis = 120L)
        val customer = karobar.createCustomer("Ali", Money(500), phone = "0311", atMillis = 130L)
        karobar.recordCreditSale(
            customerId = customer,
            amount = Money(1_200),
            dueDate = LocalDate.ofEpochDay(20_100L),
            atMillis = 140L,
        )
        karobar.recordPayment(customer, karobarCash, Money(700), atMillis = 150L)
        karobar.recordBusinessExpense(
            accountId = karobarCash,
            amount = Money(300),
            categoryId = karobarExpenseCategory,
            atMillis = 160L,
        )

        val sourceRepo = BackupRepository(sourceDb, sourceSettings, secretStore, sourceRoot, clock = clock)
        val targetRepo = BackupRepository(targetDb, targetSettings, secretStore, targetRoot, clock = clock)
        targetRepo.restoreArchive(sourceRepo.exportArchive())

        assertEquals(sourceDb.accountDao().getAll().toSet(), targetDb.accountDao().getAll().toSet())
        assertEquals(sourceDb.contactDao().getAll().toSet(), targetDb.contactDao().getAll().toSet())
        assertEquals(sourceDb.categoryDao().getAll().toSet(), targetDb.categoryDao().getAll().toSet())
        assertEquals(sourceDb.reserveDao().getAll().toSet(), targetDb.reserveDao().getAll().toSet())
        assertEquals(sourceDb.transactionDao().getAll().toSet(), targetDb.transactionDao().getAll().toSet())
        assertEquals(sourceDb.reserveMovementDao().getAll().toSet(), targetDb.reserveMovementDao().getAll().toSet())
        assertTrue(targetDb.transactionDao().getAll().any { it.kind == TxnKind.CROSS_BOOK_IN })
        assertTrue(targetDb.transactionDao().getAll().any { it.kind == TxnKind.TRANSFER_IN })
        assertTrue(targetDb.reserveMovementDao().getAll().any { it.kind == ReserveMovementKind.BILL_PAYMENT })
        assertTrue(targetDb.reserveMovementDao().getAll().any { it.kind == ReserveMovementKind.SPEND })
        assertEquals(AppLanguage.URDU, targetSettings.settings.first().language)
        assertEquals(UserMode.BOTH, targetSettings.settings.first().mode)
    }

    @Test fun `real archive with an overspent spending envelope restores`() = runTest {
        val sourceRoot = tempFolder.newFolder("source-overspent")
        val targetRoot = tempFolder.newFolder("target-overspent")
        val sourceDb = newDb()
        val targetDb = newDb()
        val sourceSettings = settingsAt(sourceRoot)
        val targetSettings = settingsAt(targetRoot)
        sourceSettings.completeOnboarding(AppLanguage.ENGLISH, UserMode.GHAR)
        targetSettings.completeOnboarding(AppLanguage.ENGLISH, UserMode.GHAR)
        val clock = MutableClock(1_800_000_000_000L)
        val ledger = LedgerRepository(sourceDb, clock)
        val ghar = GharRepository(sourceDb, ledger, clock)
        val gharCash = ledger.createAccount(BookType.GHAR, "Ghar Cash", AccountKind.CASH, Money(100_000))
        val envelope = ghar.createEnvelope("Rashan", Money(5_000))
        ghar.fundEnvelope(envelope, Money(2_000), atMillis = 10L)
        ghar.recordExpense(
            accountId = gharCash,
            amount = Money(3_000),
            envelopeId = envelope,
            atMillis = 20L,
        )
        assertEquals(-1_000L, sourceDb.reserveDao().getAll().single().balancePaisa)

        val sourceRepo = BackupRepository(sourceDb, sourceSettings, secretStore, sourceRoot, clock = clock)
        val targetRepo = BackupRepository(targetDb, targetSettings, secretStore, targetRoot, clock = clock)
        targetRepo.restoreArchive(sourceRepo.exportArchive())

        val restored = targetDb.reserveDao().getAll().single()
        assertEquals(ReserveKind.SPENDING_ENVELOPE, restored.kind)
        assertEquals(-1_000L, restored.balancePaisa)
        assertEquals(sourceDb.reserveDao().getAll().toSet(), targetDb.reserveDao().getAll().toSet())
        assertEquals(sourceDb.transactionDao().getAll().toSet(), targetDb.transactionDao().getAll().toSet())
        assertEquals(sourceDb.reserveMovementDao().getAll().toSet(), targetDb.reserveMovementDao().getAll().toSet())
    }

    private class TestSecretStore : SecretStore {
        private val key = SecretKeySpec(ByteArray(32) { (it + 1).toByte() }, "AES")

        override fun databasePassphrase(): CharArray = "test-passphrase".toCharArray()

        override fun encryptLocal(plaintext: ByteArray): ByteArray = AesGcmBox.encrypt(key, plaintext)

        override fun decryptLocal(ciphertext: ByteArray): ByteArray = AesGcmBox.decrypt(key, ciphertext)
    }

    private class MutableClock(var now: Long) : Clock() {
        override fun getZone(): ZoneId = ZoneId.of("Asia/Karachi")
        override fun withZone(zone: ZoneId): Clock = this
        override fun instant(): Instant = Instant.ofEpochMilli(now)
        override fun millis(): Long = now
    }

    companion object {
        private val PHOTO_BYTES = "PHOTO-BYTES-123".toByteArray()
    }
}
