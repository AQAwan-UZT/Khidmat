package pk.khidmat.gharkarobar.data.backup

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.core.app.ApplicationProvider
import java.io.File
import java.time.Clock
import java.time.Instant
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
import pk.khidmat.gharkarobar.data.repository.LedgerRepository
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
            ReserveEntity("res-1", BookType.GHAR, ReserveKind.BILL, "Bijli", 5_000L, null, null, 20_000L, BillRecurrence.MONTHLY, null, false)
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
            ReserveMovementEntity("mov-1", "res-1", ReserveMovementKind.FUND, 5_000L, "txn-1", 1_700_000_000_000L)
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
