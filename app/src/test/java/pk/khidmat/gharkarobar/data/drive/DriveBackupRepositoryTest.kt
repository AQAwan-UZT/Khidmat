package pk.khidmat.gharkarobar.data.drive

import androidx.test.core.app.ApplicationProvider
import java.io.File
import java.io.IOException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import pk.khidmat.gharkarobar.data.backup.BackupRepository
import pk.khidmat.gharkarobar.data.local.AccountEntity
import pk.khidmat.gharkarobar.data.local.AppDatabase
import pk.khidmat.gharkarobar.data.local.CategoryEntity
import pk.khidmat.gharkarobar.data.local.ContactEntity
import pk.khidmat.gharkarobar.data.local.DatabaseFactory
import pk.khidmat.gharkarobar.data.local.LedgerTransactionEntity
import pk.khidmat.gharkarobar.data.local.ReserveEntity
import pk.khidmat.gharkarobar.data.local.ReserveMovementEntity
import pk.khidmat.gharkarobar.data.repository.LedgerRepository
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
import pk.khidmat.gharkarobar.testing.FakeDriveStore
import pk.khidmat.gharkarobar.testing.MutableClock
import pk.khidmat.gharkarobar.testing.TestSecretStore
import pk.khidmat.gharkarobar.testing.testSettingsRepository

@RunWith(RobolectricTestRunner::class)
class DriveBackupRepositoryTest {
    @get:Rule val tempFolder = TemporaryFolder()

    private val dbs = mutableListOf<AppDatabase>()

    @After fun tearDown() {
        dbs.forEach { runCatching { it.close() } }
    }

    private fun newDb(): AppDatabase =
        DatabaseFactory.createInMemory(ApplicationProvider.getApplicationContext()).also { dbs += it }

    @Test fun `four backups keep the newest three and linked account stays`() = runTest {
        val db = newDb()
        val settings = testSettingsRepository(tempFolder)
        settings.completeOnboarding(AppLanguage.ENGLISH, UserMode.BOTH)
        val clock = MutableClock(1_800_000_000_000L)
        val ledger = LedgerRepository(db, clock = clock)
        ledger.createAccount(BookType.GHAR, "Cash", AccountKind.CASH, Money(10_000))
        val backup = BackupRepository(db, settings, TestSecretStore(), tempFolder.newFolder("files"), clock = clock)
        val store = FakeDriveStore()
        val repo = DriveBackupRepository(settings, backup, store, clock)
        val session = DriveSession("ali@example.com", "token")

        repo.link(session)
        assertEquals(0, store.uploadCount)
        assertEquals(1, store.listCalls)
        assertTrue(settings.settings.first().backupEnabled)
        assertEquals("ali@example.com", settings.settings.first().backupAccountEmail)

        val infos = mutableListOf<DriveBackupInfo>()
        repeat(4) {
            clock.nowMillis += 1_000
            infos += repo.backupNow(session)
        }

        assertEquals(3, store.files.size)
        assertEquals(listOf("ali@example.com"), listOf(settings.settings.first().backupAccountEmail))
        assertEquals(clock.nowMillis, settings.settings.first().lastBackupAtEpochMillis)
        assertEquals(clock.nowMillis, settings.settings.first().lastBackupAttemptAtEpochMillis)
        assertEquals(3, repo.backups(session).size)
        assertEquals(clock.nowMillis, repo.backups(session).first().epochMillis)
        assertTrue(repo.backups(session).first().entryCount > 0)

        assertEquals(clock.nowMillis, infos.last().epochMillis)
        assertEquals(1, infos.last().entryCount)
        assertEquals("khidmat-backup-${clock.nowMillis}.gkar", infos.last().name)
        val oldestName = "khidmat-backup-${1_800_000_000_000L + 1_000}.gkar"
        assertTrue(store.files.none { it.name == oldestName })

        val wrong = DriveSession("other@example.com", "token")
        val callsBefore = store.totalCalls
        val wrongError = runCatching { repo.backupNow(wrong) }.exceptionOrNull()
        assertTrue(wrongError is WrongGoogleAccountException)
        assertEquals(callsBefore, store.totalCalls)
        assertEquals(3, store.files.size)

        assertEquals(3, repo.deleteAllBackups(session))
        assertTrue(store.files.isEmpty())
        assertTrue(settings.settings.first().backupEnabled)
        assertEquals("ali@example.com", settings.settings.first().backupAccountEmail)
        assertEquals(clock.nowMillis, settings.settings.first().lastBackupAtEpochMillis)
        assertEquals(clock.nowMillis, settings.settings.first().lastBackupAttemptAtEpochMillis)
    }

    @Test fun `link lists but never uploads and enables the session email`() = runTest {
        val db = newDb()
        val settings = testSettingsRepository(tempFolder)
        val backup = BackupRepository(db, settings, TestSecretStore(), tempFolder.newFolder("files-link"))
        val store = FakeDriveStore()
        val repo = DriveBackupRepository(settings, backup, store, MutableClock(1_000L))
        val session = DriveSession("ali@example.com", "token")

        repo.link(session)

        assertEquals(1, store.listCalls)
        assertEquals(0, store.uploadCount)
        assertEquals(0, store.downloadCalls)
        assertEquals(0, store.deleteCalls)
        val current = settings.settings.first()
        assertTrue(current.backupEnabled)
        assertEquals("ali@example.com", current.backupAccountEmail)
        assertNull(current.lastBackupAtEpochMillis)
    }

    @Test fun `wrong account is rejected before any store call for every operation`() = runTest {
        val db = newDb()
        val settings = testSettingsRepository(tempFolder)
        val backup = BackupRepository(db, settings, TestSecretStore(), tempFolder.newFolder("files-wrong"))
        val store = FakeDriveStore()
        val repo = DriveBackupRepository(settings, backup, store, MutableClock(1_000L))
        val session = DriveSession("ali@example.com", "token")
        repo.link(session)
        val seeded = store.seed("khidmat-backup-500.gkar")
        val callsBefore = store.totalCalls
        val wrong = DriveSession("other@example.com", "token")

        assertTrue(runCatching { repo.backupNow(wrong) }.exceptionOrNull() is WrongGoogleAccountException)
        assertTrue(runCatching { repo.backups(wrong) }.exceptionOrNull() is WrongGoogleAccountException)
        assertTrue(runCatching { repo.restore(wrong, seeded.id) }.exceptionOrNull() is WrongGoogleAccountException)
        assertTrue(runCatching { repo.deleteAllBackups(wrong) }.exceptionOrNull() is WrongGoogleAccountException)

        assertEquals(callsBefore, store.totalCalls)
        assertEquals(listOf(seeded), store.files)
    }

    @Test fun `backupNow rejects when backup is not linked`() = runTest {
        val db = newDb()
        val settings = testSettingsRepository(tempFolder)
        val backup = BackupRepository(db, settings, TestSecretStore(), tempFolder.newFolder("files-unlinked"))
        val store = FakeDriveStore()
        val repo = DriveBackupRepository(settings, backup, store, MutableClock(1_000L))

        val error = runCatching { repo.backupNow(DriveSession("ali@example.com", "token")) }.exceptionOrNull()

        assertTrue(error is WrongGoogleAccountException)
        assertEquals(0, store.totalCalls)
    }

    @Test fun `failed upload records attempt and keeps previous successful backup time`() = runTest {
        val db = newDb()
        val settings = testSettingsRepository(tempFolder)
        val clock = MutableClock(1_000L)
        val ledger = LedgerRepository(db, clock = clock)
        ledger.createAccount(BookType.GHAR, "Cash", AccountKind.CASH, Money(1_000))
        val backup = BackupRepository(db, settings, TestSecretStore(), tempFolder.newFolder("files-fail"), clock = clock)
        val store = FakeDriveStore()
        val repo = DriveBackupRepository(settings, backup, store, clock)
        val session = DriveSession("ali@example.com", "token")
        repo.link(session)
        repo.backupNow(session)
        assertEquals(1_000L, settings.settings.first().lastBackupAtEpochMillis)

        clock.nowMillis = 5_000L
        store.failUpload = IOException("upload failed")
        val error = runCatching { repo.backupNow(session) }.exceptionOrNull()

        assertTrue(error is IOException)
        val current = settings.settings.first()
        assertEquals(1_000L, current.lastBackupAtEpochMillis)
        assertEquals(5_000L, current.lastBackupAttemptAtEpochMillis)
        assertEquals(1, store.files.size)
    }

    @Test fun `failed export records attempt and keeps previous successful backup time`() = runTest {
        val db = newDb()
        val settings = testSettingsRepository(tempFolder)
        val clock = MutableClock(1_000L)
        val backup = BackupRepository(db, settings, TestSecretStore(), tempFolder.newFolder("files-export-fail"), clock = clock)
        val store = FakeDriveStore()
        val repo = DriveBackupRepository(settings, backup, store, clock)
        val session = DriveSession("ali@example.com", "token")
        repo.link(session)
        repo.backupNow(session)

        db.transactionDao().insert(
            LedgerTransactionEntity(
                id = "txn-missing-photo",
                book = BookType.GHAR,
                kind = TxnKind.EXPENSE,
                amountPaisa = 100L,
                occurredAtEpochMillis = 1_000L,
                receiptPhotoPath = File(tempFolder.root, "missing.jpg").absolutePath,
            )
        )
        clock.nowMillis = 7_000L
        val uploadsBefore = store.uploadCount
        val error = runCatching { repo.backupNow(session) }.exceptionOrNull()

        assertNotNull(error)
        assertEquals(uploadsBefore, store.uploadCount)
        val current = settings.settings.first()
        assertEquals(1_000L, current.lastBackupAtEpochMillis)
        assertEquals(7_000L, current.lastBackupAttemptAtEpochMillis)
    }

    @Test fun `prune failure after a successful upload does not mark the upload failed`() = runTest {
        val db = newDb()
        val settings = testSettingsRepository(tempFolder)
        val clock = MutableClock(1_800_000_000_000L)
        val ledger = LedgerRepository(db, clock = clock)
        ledger.createAccount(BookType.GHAR, "Cash", AccountKind.CASH, Money(1_000))
        val backup = BackupRepository(db, settings, TestSecretStore(), tempFolder.newFolder("files-prune-fail"), clock = clock)
        val store = FakeDriveStore()
        val repo = DriveBackupRepository(settings, backup, store, clock)
        val session = DriveSession("ali@example.com", "token")
        repo.link(session)
        repeat(4) { index ->
            store.seed("khidmat-backup-${clock.nowMillis - 10_000L + index}.gkar")
        }
        store.failDelete = IOException("cannot delete")

        clock.nowMillis = 1_800_000_100_000L
        val info = repo.backupNow(session)

        assertEquals(clock.nowMillis, info.epochMillis)
        assertEquals(5, store.files.size)
        val current = settings.settings.first()
        assertEquals(clock.nowMillis, current.lastBackupAtEpochMillis)
        assertEquals(clock.nowMillis, current.lastBackupAttemptAtEpochMillis)

        store.failDelete = null
        clock.nowMillis += 1_000L
        repo.backupNow(session)
        assertEquals(3, store.files.size)
        assertEquals(
            listOf(
                "khidmat-backup-${1_800_000_101_000L}.gkar",
                "khidmat-backup-${1_800_000_100_000L}.gkar",
                "khidmat-backup-${1_800_000_000_000L - 10_000L + 3}.gkar",
            ),
            store.files.map { it.name }.sortedDescending(),
        )
    }

    @Test fun `backups filters unrelated files and sorts newest first`() = runTest {
        val db = newDb()
        val settings = testSettingsRepository(tempFolder)
        val backup = BackupRepository(db, settings, TestSecretStore(), tempFolder.newFolder("files-list"))
        val store = FakeDriveStore()
        val repo = DriveBackupRepository(settings, backup, store, MutableClock(1_000L))
        val session = DriveSession("ali@example.com", "token")
        repo.link(session)
        store.seed("notes.txt")
        store.seed("khidmat-backup-abc.gkar")
        store.seed("khidmat-backup-9000.txt")
        store.seed("other-backup-5000.gkar")
        store.seed("khidmat-backup-1000.gkar")
        store.seed("khidmat-backup-3000.gkar", appProperties = mapOf("entryCount" to "5"))
        store.seed("khidmat-backup-2000.gkar", appProperties = mapOf("entryCount" to "2"))

        val backups = repo.backups(session)

        assertEquals(listOf(3000L, 2000L, 1000L), backups.map { it.epochMillis })
        assertEquals(listOf(5, 2, 0), backups.map { it.entryCount })
        assertEquals(
            listOf("khidmat-backup-3000.gkar", "khidmat-backup-2000.gkar", "khidmat-backup-1000.gkar"),
            backups.map { it.name },
        )
    }

    @Test fun `restore downloads archive replaces database without uploading and keeps linkage`() = runTest {
        val sourceDb = newDb()
        val sourceSettings = testSettingsRepository(tempFolder)
        sourceSettings.completeOnboarding(AppLanguage.URDU, UserMode.BOTH)
        sourceDb.accountDao().insert(AccountEntity("archived-acc", BookType.GHAR, "Archived Cash", AccountKind.CASH, 50_000L))
        val sourceBackup = BackupRepository(
            sourceDb,
            sourceSettings,
            TestSecretStore(),
            tempFolder.newFolder("source-files"),
            clock = MutableClock(1_000L),
        )
        val archive = sourceBackup.exportArchive()

        val targetDb = newDb()
        targetDb.accountDao().insert(AccountEntity("current-acc", BookType.GHAR, "Current Cash", AccountKind.CASH, 100L))
        val targetSettings = testSettingsRepository(tempFolder)
        targetSettings.completeOnboarding(AppLanguage.ENGLISH, UserMode.GHAR)
        val targetBackup = BackupRepository(
            targetDb,
            targetSettings,
            TestSecretStore(),
            tempFolder.newFolder("target-files"),
            clock = MutableClock(2_000L),
        )
        val store = FakeDriveStore()
        val repo = DriveBackupRepository(targetSettings, targetBackup, store, MutableClock(2_000L))
        val session = DriveSession("ali@example.com", "token")
        repo.link(session)
        val remote = store.seed("khidmat-backup-500.gkar", bytes = archive)
        val uploadsBefore = store.uploadCount
        val callsBefore = store.totalCalls

        repo.restore(session, remote.id)

        assertEquals(listOf("archived-acc"), targetDb.accountDao().getAll().map { it.id })
        assertEquals("Archived Cash", targetDb.accountDao().getById("archived-acc")?.name)
        assertEquals(uploadsBefore, store.uploadCount)
        assertEquals(callsBefore + 1, store.totalCalls)
        val current = targetSettings.settings.first()
        assertTrue(current.backupEnabled)
        assertEquals("ali@example.com", current.backupAccountEmail)
        assertEquals(AppLanguage.URDU, current.language)
    }

    @Test fun `deleteAllBackups removes matching files only and keeps settings and timestamps`() = runTest {
        val db = newDb()
        val settings = testSettingsRepository(tempFolder)
        val clock = MutableClock(1_000L)
        val ledger = LedgerRepository(db, clock = clock)
        ledger.createAccount(BookType.GHAR, "Cash", AccountKind.CASH, Money(1_000))
        val backup = BackupRepository(db, settings, TestSecretStore(), tempFolder.newFolder("files-delete-all"), clock = clock)
        val store = FakeDriveStore()
        val repo = DriveBackupRepository(settings, backup, store, clock)
        val session = DriveSession("ali@example.com", "token")
        repo.link(session)
        repo.backupNow(session)
        clock.nowMillis += 1_000L
        repo.backupNow(session)
        val unrelated = store.seed("unrelated-data.txt")
        val unrelatedMatchingPrefix = store.seed("khidmat-backup-not-a-number.gkar")
        val lastBackupAt = settings.settings.first().lastBackupAtEpochMillis
        val lastAttemptAt = settings.settings.first().lastBackupAttemptAtEpochMillis

        val deleted = repo.deleteAllBackups(session)

        assertEquals(2, deleted)
        assertEquals(setOf(unrelated.id, unrelatedMatchingPrefix.id), store.files.map { it.id }.toSet())
        val current = settings.settings.first()
        assertTrue(current.backupEnabled)
        assertEquals("ali@example.com", current.backupAccountEmail)
        assertEquals(lastBackupAt, current.lastBackupAtEpochMillis)
        assertEquals(lastAttemptAt, current.lastBackupAttemptAtEpochMillis)
    }

    @Test fun `deleteAllBackups rethrows after earlier deletes and next call removes remainder`() = runTest {
        val db = newDb()
        val settings = testSettingsRepository(tempFolder)
        val backup = BackupRepository(db, settings, TestSecretStore(), tempFolder.newFolder("files-delete-partial"))
        val store = FakeDriveStore()
        val repo = DriveBackupRepository(settings, backup, store, MutableClock(1_000L))
        val session = DriveSession("ali@example.com", "token")
        repo.link(session)
        val first = store.seed("khidmat-backup-1000.gkar")
        val second = store.seed("khidmat-backup-2000.gkar")
        val unrelated = store.seed("other.gkar")
        store.failDelete = IOException("delete failed")
        store.deleteFailureAfter = 1

        val error = runCatching { repo.deleteAllBackups(session) }.exceptionOrNull()

        assertTrue(error is IOException)
        assertEquals(setOf(second.id, unrelated.id), store.files.map { it.id }.toSet())
        assertTrue(store.files.none { it.id == first.id })

        store.failDelete = null
        assertEquals(1, repo.deleteAllBackups(session))
        assertEquals(listOf(unrelated.id), store.files.map { it.id })
    }

    @Test fun `entryCount sums six lists plus photos`() = runTest {
        val db = newDb()
        val settings = testSettingsRepository(tempFolder)
        val filesDir = tempFolder.newFolder("entry-files")
        val receipts = File(filesDir, "receipts").apply { mkdirs() }
        val photo = File(receipts, "receipt_1.jpg").apply { writeBytes("photo-bytes".toByteArray()) }
        db.accountDao().insert(AccountEntity("acc-1", BookType.GHAR, "Cash", AccountKind.CASH, 100_000L))
        db.contactDao().insert(ContactEntity("con-1", BookType.GHAR, ContactKind.FAMILY, "Ammi", "0300"))
        db.categoryDao().insert(
            CategoryEntity("cat-1", BookType.GHAR, CategoryKind.EXPENSE, "Food", "food", true, "category.food")
        )
        db.reserveDao().insert(
            ReserveEntity("res-1", BookType.GHAR, ReserveKind.BILL, "Bijli", 5_000L, null, null, 20_000L, BillRecurrence.MONTHLY, null)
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
                occurredAtEpochMillis = 1_700_000_000_000L,
                receiptPhotoPath = photo.absolutePath,
            )
        )
        db.reserveMovementDao().insert(
            ReserveMovementEntity("mov-1", "res-1", ReserveMovementKind.FUND, 5_000L, "txn-1", 1_700_000_000_000L)
        )
        val clock = MutableClock(1_000L)
        val backup = BackupRepository(db, settings, TestSecretStore(), filesDir, clock = clock)
        val store = FakeDriveStore()
        val repo = DriveBackupRepository(settings, backup, store, clock)
        val session = DriveSession("ali@example.com", "token")
        repo.link(session)

        val info = repo.backupNow(session)

        assertEquals(7, info.entryCount)
        val uploaded = store.files.single()
        assertEquals("7", uploaded.appProperties["entryCount"])
        assertEquals("1", uploaded.appProperties["schemaVersion"])
        assertEquals("1000", uploaded.appProperties["exportedAtEpochMillis"])
        val listed = repo.backups(session).single()
        assertEquals(7, listed.entryCount)
        assertEquals(1_000L, listed.epochMillis)
        assertFalse(store.bytesOf(uploaded.id)!!.isEmpty())
    }
}
