package pk.khidmat.gharkarobar.ui.backup

import androidx.test.core.app.ApplicationProvider
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import pk.khidmat.gharkarobar.data.backup.BackupRepository
import pk.khidmat.gharkarobar.data.drive.DriveAuthRequiredException
import pk.khidmat.gharkarobar.data.drive.DriveBackupRepository
import pk.khidmat.gharkarobar.data.drive.DriveBackupException
import pk.khidmat.gharkarobar.data.drive.DriveSession
import pk.khidmat.gharkarobar.data.local.AppDatabase
import pk.khidmat.gharkarobar.data.local.DatabaseFactory
import pk.khidmat.gharkarobar.data.prefs.SettingsRepository
import pk.khidmat.gharkarobar.data.repository.LedgerRepository
import pk.khidmat.gharkarobar.domain.model.AccountKind
import pk.khidmat.gharkarobar.domain.model.AppLanguage
import pk.khidmat.gharkarobar.domain.model.BookType
import pk.khidmat.gharkarobar.domain.model.UserMode
import pk.khidmat.gharkarobar.domain.money.Money
import pk.khidmat.gharkarobar.testing.FakeBackupScheduler
import pk.khidmat.gharkarobar.testing.FakeDriveStore
import pk.khidmat.gharkarobar.testing.FakeGoogleAuth
import pk.khidmat.gharkarobar.testing.MainDispatcherRule
import pk.khidmat.gharkarobar.testing.MutableClock
import pk.khidmat.gharkarobar.testing.TestSecretStore
import pk.khidmat.gharkarobar.testing.testSettingsRepository
import pk.khidmat.gharkarobar.ui.i18n.UiTextKey

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class BackupViewModelTest {
    @get:Rule val main = MainDispatcherRule()
    @get:Rule val tempFolder = TemporaryFolder()
    private lateinit var db: AppDatabase
    private lateinit var settings: SettingsRepository
    private lateinit var backup: BackupRepository
    private lateinit var drive: DriveBackupRepository
    private lateinit var store: FakeDriveStore
    private lateinit var scheduler: FakeBackupScheduler
    private lateinit var auth: FakeGoogleAuth
    private lateinit var shareDir: File
    private lateinit var vm: BackupViewModel
    private val clock = MutableClock(1_800_000_000_000L)

    @Before fun setUp() = runBlocking {
        db = DatabaseFactory.createInMemory(ApplicationProvider.getApplicationContext())
        settings = testSettingsRepository(tempFolder)
        settings.completeOnboarding(AppLanguage.ENGLISH, UserMode.BOTH)
        LedgerRepository(db, clock = clock)
            .createAccount(BookType.GHAR, "Cash", AccountKind.CASH, Money(10_000))
        backup = BackupRepository(db, settings, TestSecretStore(), tempFolder.newFolder("files"), clock = clock)
        store = FakeDriveStore()
        drive = DriveBackupRepository(settings, backup, store, clock)
        scheduler = FakeBackupScheduler()
        auth = FakeGoogleAuth()
        shareDir = tempFolder.newFolder("share")
        vm = BackupViewModel(settings, drive, backup, auth, scheduler, shareDir, clock, main.dispatcher)
    }

    @After fun tearDown() {
        db.close()
    }

    private fun startedVm(share: File = shareDir): BackupViewModel =
        BackupViewModel(settings, drive, backup, auth, scheduler, share, clock, main.dispatcher).also {
            it.start()
        }

    private suspend fun seedValidBackup(
        nameTimestamp: Long = clock.millis(),
        entryCount: Int = 5,
    ): String {
        val archive = backup.exportArchive()
        val file = store.seed(
            name = "${DriveBackupRepository.BACKUP_PREFIX}$nameTimestamp${DriveBackupRepository.BACKUP_SUFFIX}",
            bytes = archive,
            appProperties = mapOf("entryCount" to entryCount.toString()),
        )
        return file.id
    }

    @Test fun `start collects settings and never touches auth or drive`() = runTest(main.dispatcher) {
        vm.start()
        advanceUntilIdle()
        assertTrue(vm.state.value.settings.onboardingComplete)
        assertEquals(0, auth.silentCalls)
        assertEquals(0, auth.authorizationRequestCalls)
        assertEquals(0, auth.completeAuthorizationCalls)
        assertEquals(0, store.totalCalls)
        assertNull(vm.state.value.needsGoogleAuth)

        settings.setLanguage(AppLanguage.URDU)
        advanceUntilIdle()
        assertEquals(AppLanguage.URDU, vm.state.value.settings.language)
        assertEquals(0, store.totalCalls)
    }

    @Test fun `begin enable and restore only request google auth and cancel clears it`() = runTest(main.dispatcher) {
        vm.start()
        advanceUntilIdle()

        vm.beginEnable()
        assertEquals(BackupAuthAction.ENABLE_AND_BACKUP, vm.state.value.needsGoogleAuth)
        advanceUntilIdle()
        assertEquals(0, store.totalCalls)
        assertEquals(0, auth.silentCalls)

        vm.onGoogleAuthLaunched()
        assertNull(vm.state.value.needsGoogleAuth)

        vm.beginRestoreFromDrive()
        assertEquals(BackupAuthAction.LIST_FOR_RESTORE, vm.state.value.needsGoogleAuth)
        advanceUntilIdle()
        assertEquals(0, store.totalCalls)

        vm.onGoogleAuthCancelled()
        assertNull(vm.state.value.needsGoogleAuth)
        assertFalse(vm.state.value.busy)
        assertEquals(0, store.totalCalls)
    }

    @Test fun `enabling drive links schedules and uploads the first backup`() = runTest(main.dispatcher) {
        vm.start(); advanceUntilIdle()
        vm.beginEnable()
        assertEquals(BackupAuthAction.ENABLE_AND_BACKUP, vm.state.value.needsGoogleAuth)
        assertEquals(0, store.uploadCount)

        vm.onAuthorized(DriveSession("ali@example.com", "token"), BackupAuthAction.ENABLE_AND_BACKUP)
        advanceUntilIdle()

        assertTrue(settings.settings.first().backupEnabled)
        assertEquals("ali@example.com", settings.settings.first().backupAccountEmail)
        assertTrue(scheduler.scheduled)
        assertEquals(1, store.uploadCount)
        assertEquals(1, vm.state.value.backups.size)
        assertNull(vm.state.value.needsGoogleAuth)
        assertFalse(vm.state.value.busy)
        assertNull(vm.state.value.error)
    }

    @Test fun `enabling with a first upload failure stays enabled and scheduled with backup failed`() = runTest(main.dispatcher) {
        store.failUpload = IOException("boom")
        vm.start(); advanceUntilIdle()
        vm.onAuthorized(DriveSession("ali@example.com", "token"), BackupAuthAction.ENABLE_AND_BACKUP)
        advanceUntilIdle()

        assertEquals(UiTextKey.BACKUP_FAILED, vm.state.value.error)
        assertTrue(settings.settings.first().backupEnabled)
        assertEquals("ali@example.com", settings.settings.first().backupAccountEmail)
        assertTrue(scheduler.scheduled)
        assertEquals(1, scheduler.scheduleCalls)
        assertEquals(1, store.uploadCount)
        assertFalse(vm.state.value.busy)
        assertNull(vm.state.value.needsGoogleAuth)
        assertTrue(vm.state.value.backups.isEmpty())

        // The linked session stays usable for a later retry without silent auth.
        store.failUpload = null
        vm.requestBackupNow()
        advanceUntilIdle()
        assertEquals(0, auth.silentCalls)
        assertEquals(2, store.uploadCount)
        assertEquals(1, vm.state.value.backups.size)
        assertNull(vm.state.value.error)
    }

    @Test fun `backup now action uses session uploads and reloads backups without scheduling again`() = runTest(main.dispatcher) {
        vm.start(); advanceUntilIdle()
        vm.onAuthorized(DriveSession("ali@example.com", "token"), BackupAuthAction.ENABLE_AND_BACKUP)
        advanceUntilIdle()
        assertEquals(1, scheduler.scheduleCalls)
        clock.nowMillis += 5_000L

        vm.onAuthorized(DriveSession("ali@example.com", "token"), BackupAuthAction.BACKUP_NOW)
        advanceUntilIdle()

        assertEquals(2, store.uploadCount)
        assertEquals(2, vm.state.value.backups.size)
        assertEquals(1, scheduler.scheduleCalls)
        assertNull(vm.state.value.error)
        assertNull(vm.state.value.needsGoogleAuth)
    }

    @Test fun `backup action with a wrong google account maps to wrong account`() = runTest(main.dispatcher) {
        runBlocking { settings.enableBackup("ali@example.com") }
        val started = startedVm()
        advanceUntilIdle()

        started.onAuthorized(DriveSession("other@example.com", "token"), BackupAuthAction.BACKUP_NOW)
        advanceUntilIdle()

        assertEquals(UiTextKey.WRONG_GOOGLE_ACCOUNT, started.state.value.error)
        assertEquals(0, store.uploadCount)
        assertFalse(started.state.value.busy)
    }

    @Test fun `request backup now uses the in-memory session without silent auth`() = runTest(main.dispatcher) {
        vm.start(); advanceUntilIdle()
        vm.onAuthorized(DriveSession("ali@example.com", "token"), BackupAuthAction.ENABLE_AND_BACKUP)
        advanceUntilIdle()
        clock.nowMillis += 5_000L

        vm.requestBackupNow()
        advanceUntilIdle()

        assertEquals(0, auth.silentCalls)
        assertEquals(2, store.uploadCount)
        assertEquals(2, vm.state.value.backups.size)
        assertNull(vm.state.value.error)
        assertNull(vm.state.value.needsGoogleAuth)
    }

    @Test fun `request backup now falls back to silent auth and requests google auth`() = runTest(main.dispatcher) {
        runBlocking { settings.enableBackup("ali@example.com") }
        val started = startedVm()
        advanceUntilIdle()

        started.requestBackupNow()
        advanceUntilIdle()

        assertEquals(1, auth.silentCalls)
        assertEquals("ali@example.com", auth.silentEmails.first())
        assertEquals(BackupAuthAction.BACKUP_NOW, started.state.value.needsGoogleAuth)
        assertEquals(0, store.uploadCount)
        assertNull(started.state.value.error)

        started.onGoogleAuthLaunched()
        assertNull(started.state.value.needsGoogleAuth)
        started.onAuthorized(DriveSession("ali@example.com", "token"), BackupAuthAction.BACKUP_NOW)
        advanceUntilIdle()

        assertEquals(1, store.uploadCount)
        assertEquals(1, started.state.value.backups.size)
        assertNull(started.state.value.error)
        assertFalse(started.state.value.busy)
    }

    @Test fun `request backup now with a silent session uploads`() = runTest(main.dispatcher) {
        runBlocking { settings.enableBackup("ali@example.com") }
        auth.session = DriveSession("ali@example.com", "silent-token")
        val started = startedVm()
        advanceUntilIdle()

        started.requestBackupNow()
        advanceUntilIdle()

        assertEquals(1, auth.silentCalls)
        assertEquals(1, store.uploadCount)
        assertEquals(1, started.state.value.backups.size)
        assertNull(started.state.value.needsGoogleAuth)
        assertNull(started.state.value.error)
    }

    @Test fun `request backup now upload failure maps to backup failed`() = runTest(main.dispatcher) {
        vm.start(); advanceUntilIdle()
        vm.onAuthorized(DriveSession("ali@example.com", "token"), BackupAuthAction.ENABLE_AND_BACKUP)
        advanceUntilIdle()
        store.failUpload = IOException("offline")

        vm.requestBackupNow()
        advanceUntilIdle()

        assertEquals(UiTextKey.BACKUP_FAILED, vm.state.value.error)
        assertFalse(vm.state.value.busy)
        assertNull(vm.state.value.needsGoogleAuth)
    }

    @Test fun `request backup now auth required during upload maps to google sign in needed`() = runTest(main.dispatcher) {
        vm.start(); advanceUntilIdle()
        vm.onAuthorized(DriveSession("ali@example.com", "token"), BackupAuthAction.ENABLE_AND_BACKUP)
        advanceUntilIdle()
        store.uploadThrowable = DriveAuthRequiredException()

        vm.requestBackupNow()
        advanceUntilIdle()

        assertEquals(UiTextKey.GOOGLE_SIGN_IN_NEEDED, vm.state.value.error)
        assertFalse(vm.state.value.busy)
    }

    @Test fun `request backup now silent auth IOException maps to backup failed`() = runTest(main.dispatcher) {
        runBlocking { settings.enableBackup("ali@example.com") }
        auth.silentFailure = IOException("no network")
        val started = startedVm()
        advanceUntilIdle()

        started.requestBackupNow()
        advanceUntilIdle()

        assertEquals(UiTextKey.BACKUP_FAILED, started.state.value.error)
        assertNull(started.state.value.needsGoogleAuth)
        assertFalse(started.state.value.busy)
        assertEquals(0, store.uploadCount)
    }

    @Test fun `generic drive exception maps to backup failed without leaking raw text`() = runTest(main.dispatcher) {
        vm.start(); advanceUntilIdle()
        vm.onAuthorized(DriveSession("ali@example.com", "token"), BackupAuthAction.ENABLE_AND_BACKUP)
        advanceUntilIdle()
        store.uploadThrowable = DriveBackupException(IllegalStateException("secret raw text"))

        vm.requestBackupNow()
        advanceUntilIdle()

        assertEquals(UiTextKey.BACKUP_FAILED, vm.state.value.error)
        assertNull(vm.state.value.info)
    }

    @Test fun `restore backup without an in-memory session requests google auth`() = runTest(main.dispatcher) {
        vm.start(); advanceUntilIdle()
        vm.restoreBackup("file-1")
        advanceUntilIdle()

        assertEquals(BackupAuthAction.LIST_FOR_RESTORE, vm.state.value.needsGoogleAuth)
        assertEquals(0, store.downloadCalls)
        assertEquals(0, auth.silentCalls)
        assertFalse(vm.state.value.busy)
    }

    @Test fun `list for restore on fresh install links without upload and restores with session`() = runTest(main.dispatcher) {
        val fileId = seedValidBackup(entryCount = 5)
        vm.start(); advanceUntilIdle()

        vm.beginRestoreFromDrive()
        vm.onAuthorized(DriveSession("ali@example.com", "token"), BackupAuthAction.LIST_FOR_RESTORE)
        advanceUntilIdle()

        assertTrue(settings.settings.first().backupEnabled)
        assertEquals("ali@example.com", settings.settings.first().backupAccountEmail)
        assertEquals(0, store.uploadCount)
        assertFalse(scheduler.scheduled)
        assertEquals(1, vm.state.value.backups.size)
        assertEquals(5, vm.state.value.backups.first().entryCount)
        assertNull(vm.state.value.needsGoogleAuth)
        assertFalse(vm.state.value.busy)

        vm.restoreBackup(fileId)
        advanceUntilIdle()

        assertEquals(1, store.downloadCalls)
        assertEquals(0, store.uploadCount)
        assertTrue(vm.state.value.dataReplaced)
        assertEquals(UiTextKey.RESTORE_COMPLETE, vm.state.value.info)
        assertTrue(scheduler.scheduled)
        assertNull(vm.state.value.error)
        assertFalse(vm.state.value.busy)
    }

    @Test fun `list for restore when enabled rejects a different google account`() = runTest(main.dispatcher) {
        runBlocking { settings.enableBackup("ali@example.com") }
        val started = startedVm()
        advanceUntilIdle()

        started.onAuthorized(DriveSession("other@example.com", "token"), BackupAuthAction.LIST_FOR_RESTORE)
        advanceUntilIdle()

        assertEquals(UiTextKey.WRONG_GOOGLE_ACCOUNT, started.state.value.error)
        assertEquals(0, store.totalCalls)
        assertNull(started.state.value.needsGoogleAuth)
        assertFalse(started.state.value.busy)

        started.restoreBackup("any-file")
        advanceUntilIdle()
        assertEquals(BackupAuthAction.LIST_FOR_RESTORE, started.state.value.needsGoogleAuth)
    }

    @Test fun `list for restore with a drive failure maps to backup failed`() = runTest(main.dispatcher) {
        store.failList = IOException("down")
        vm.start(); advanceUntilIdle()

        vm.onAuthorized(DriveSession("ali@example.com", "token"), BackupAuthAction.LIST_FOR_RESTORE)
        advanceUntilIdle()

        assertEquals(UiTextKey.BACKUP_FAILED, vm.state.value.error)
        assertFalse(vm.state.value.busy)
        assertNull(vm.state.value.needsGoogleAuth)
    }

    @Test fun `fresh restore list leave cleanup disables backup and cancels schedule without deleting remote files`() = runTest(main.dispatcher) {
        val fileId = seedValidBackup(entryCount = 3)
        vm.start(); advanceUntilIdle()
        vm.onAuthorized(DriveSession("ali@example.com", "token"), BackupAuthAction.LIST_FOR_RESTORE)
        advanceUntilIdle()

        assertTrue(settings.settings.first().backupEnabled)
        assertEquals("ali@example.com", settings.settings.first().backupAccountEmail)
        assertEquals(0, store.uploadCount)
        assertFalse(scheduler.scheduled)
        assertEquals(fileId, vm.state.value.backups.single().fileId)

        vm.cleanupPendingRestoreLink()
        advanceUntilIdle()

        assertFalse(settings.settings.first().backupEnabled)
        assertNull(settings.settings.first().backupAccountEmail)
        assertFalse(scheduler.scheduled)
        assertEquals(1, scheduler.cancelCalls)
        assertTrue(vm.state.value.backups.isEmpty())
        assertFalse(vm.state.value.backupsLoaded)
        assertEquals(0, store.deleteCalls)
        assertEquals(1, store.files.size)
        assertEquals(fileId, store.files.single().id)

        // The in-memory session was cleared too.
        vm.restoreBackup(fileId)
        advanceUntilIdle()
        assertEquals(BackupAuthAction.LIST_FOR_RESTORE, vm.state.value.needsGoogleAuth)
    }

    @Test fun `leaving while fresh restore list is in flight rolls back link when list completes`() = runTest(main.dispatcher) {
        val fileId = seedValidBackup(entryCount = 4)
        val gate = CompletableDeferred<Unit>()
        store.listGateCallNumber = 2
        store.listGate = gate
        vm.start(); advanceUntilIdle()

        vm.onAuthorized(DriveSession("ali@example.com", "token"), BackupAuthAction.LIST_FOR_RESTORE)
        runCurrent()
        assertTrue(vm.state.value.busy)
        assertTrue(settings.settings.first().backupEnabled)

        vm.cleanupPendingRestoreLink()
        gate.complete(Unit)
        advanceUntilIdle()

        assertFalse(settings.settings.first().backupEnabled)
        assertNull(settings.settings.first().backupAccountEmail)
        assertFalse(scheduler.scheduled)
        assertEquals(1, scheduler.cancelCalls)
        assertEquals(0, store.uploadCount)
        assertEquals(0, store.deleteCalls)
        assertEquals(1, store.files.size)
        assertEquals(fileId, store.files.single().id)
        assertTrue(vm.state.value.backups.isEmpty())
        assertFalse(vm.state.value.backupsLoaded)
        assertFalse(vm.state.value.busy)
        assertNull(vm.state.value.needsGoogleAuth)

        vm.restoreBackup(fileId)
        advanceUntilIdle()
        assertEquals(BackupAuthAction.LIST_FOR_RESTORE, vm.state.value.needsGoogleAuth)
    }

    @Test fun `fresh restore list failure after linking rolls back the link`() = runTest(main.dispatcher) {
        store.seed("${DriveBackupRepository.BACKUP_PREFIX}${clock.millis()}${DriveBackupRepository.BACKUP_SUFFIX}")
        store.failListAfterCalls = 1
        store.failList = IOException("down")
        vm.start(); advanceUntilIdle()

        vm.onAuthorized(DriveSession("ali@example.com", "token"), BackupAuthAction.LIST_FOR_RESTORE)
        advanceUntilIdle()

        assertEquals(UiTextKey.BACKUP_FAILED, vm.state.value.error)
        assertFalse(settings.settings.first().backupEnabled)
        assertNull(settings.settings.first().backupAccountEmail)
        assertFalse(scheduler.scheduled)
        assertEquals(1, scheduler.cancelCalls)
        assertEquals(0, store.deleteCalls)
        assertEquals(1, store.files.size)
        assertFalse(vm.state.value.busy)
        assertNull(vm.state.value.needsGoogleAuth)

        vm.restoreBackup(store.files.single().id)
        advanceUntilIdle()
        assertEquals(BackupAuthAction.LIST_FOR_RESTORE, vm.state.value.needsGoogleAuth)
    }

    @Test fun `successful fresh restore keeps backup enabled after a later leave`() = runTest(main.dispatcher) {
        val fileId = seedValidBackup(entryCount = 2)
        vm.start(); advanceUntilIdle()
        vm.onAuthorized(DriveSession("ali@example.com", "token"), BackupAuthAction.LIST_FOR_RESTORE)
        advanceUntilIdle()

        vm.restoreBackup(fileId)
        advanceUntilIdle()

        assertTrue(vm.state.value.dataReplaced)
        assertTrue(settings.settings.first().backupEnabled)
        assertTrue(scheduler.scheduled)
        val cancelCallsBeforeLeave = scheduler.cancelCalls

        vm.cleanupPendingRestoreLink()
        advanceUntilIdle()

        assertTrue(settings.settings.first().backupEnabled)
        assertEquals("ali@example.com", settings.settings.first().backupAccountEmail)
        assertTrue(scheduler.scheduled)
        assertEquals(cancelCallsBeforeLeave, scheduler.cancelCalls)
        assertEquals(0, store.deleteCalls)
        assertEquals(1, store.files.size)
    }

    @Test fun `leave cleanup does nothing when backup was already enabled before listing`() = runTest(main.dispatcher) {
        runBlocking { settings.enableBackup("ali@example.com") }
        val fileId = seedValidBackup(entryCount = 7)
        val started = startedVm(); advanceUntilIdle()
        started.onAuthorized(DriveSession("ali@example.com", "token"), BackupAuthAction.LIST_FOR_RESTORE)
        advanceUntilIdle()

        started.cleanupPendingRestoreLink()
        advanceUntilIdle()

        assertTrue(settings.settings.first().backupEnabled)
        assertEquals("ali@example.com", settings.settings.first().backupAccountEmail)
        assertTrue(started.state.value.backupsLoaded)
        assertEquals(fileId, started.state.value.backups.single().fileId)
        assertEquals(0, scheduler.cancelCalls)
        assertEquals(0, store.deleteCalls)
    }

    @Test fun `request backup now reschedules enabled in-memory session after upload failure`() = runTest(main.dispatcher) {
        vm.start(); advanceUntilIdle()
        vm.onAuthorized(DriveSession("ali@example.com", "token"), BackupAuthAction.ENABLE_AND_BACKUP)
        advanceUntilIdle()
        assertTrue(scheduler.scheduled)
        scheduler.cancel()
        assertFalse(scheduler.scheduled)
        val scheduleCallsBefore = scheduler.scheduleCalls
        store.failUpload = IOException("offline")

        vm.requestBackupNow()
        advanceUntilIdle()

        assertEquals(UiTextKey.BACKUP_FAILED, vm.state.value.error)
        assertTrue(scheduler.scheduled)
        assertEquals(scheduleCallsBefore + 1, scheduler.scheduleCalls)
        assertEquals(0, auth.silentCalls)
        assertFalse(vm.state.value.busy)
    }

    @Test fun `request backup now reschedules enabled silent auth path after upload failure`() = runTest(main.dispatcher) {
        runBlocking { settings.enableBackup("ali@example.com") }
        auth.session = DriveSession("ali@example.com", "silent-token")
        store.failUpload = IOException("offline")
        val started = startedVm(); advanceUntilIdle()
        assertFalse(scheduler.scheduled)

        started.requestBackupNow()
        advanceUntilIdle()

        assertEquals(1, auth.silentCalls)
        assertEquals(UiTextKey.BACKUP_FAILED, started.state.value.error)
        assertTrue(scheduler.scheduled)
        assertEquals(1, scheduler.scheduleCalls)
        assertFalse(started.state.value.busy)
    }

    @Test fun `restore backup download failure maps to backup failed and does not replace data`() = runTest(main.dispatcher) {
        vm.start(); advanceUntilIdle()
        vm.onAuthorized(DriveSession("ali@example.com", "token"), BackupAuthAction.ENABLE_AND_BACKUP)
        advanceUntilIdle()
        val fileId = vm.state.value.backups.first().fileId
        store.failDownload = IOException("down")

        vm.restoreBackup(fileId)
        advanceUntilIdle()

        assertEquals(UiTextKey.BACKUP_FAILED, vm.state.value.error)
        assertFalse(vm.state.value.dataReplaced)
        assertNull(vm.state.value.info)
        assertFalse(vm.state.value.busy)
    }

    @Test fun `restore backup with damaged archive maps to damaged backup file`() = runTest(main.dispatcher) {
        val badId = store.seed(
            name = "${DriveBackupRepository.BACKUP_PREFIX}${clock.millis()}${DriveBackupRepository.BACKUP_SUFFIX}",
            bytes = "not a backup".toByteArray(),
        ).id
        vm.start(); advanceUntilIdle()
        vm.onAuthorized(DriveSession("ali@example.com", "token"), BackupAuthAction.LIST_FOR_RESTORE)
        advanceUntilIdle()

        vm.restoreBackup(badId)
        advanceUntilIdle()

        assertEquals(UiTextKey.DAMAGED_BACKUP_FILE, vm.state.value.error)
        assertFalse(vm.state.value.busy)
    }

    @Test fun `delete all backups clears drive copies but keeps backup enabled`() = runTest(main.dispatcher) {
        vm.start(); advanceUntilIdle()
        vm.onAuthorized(DriveSession("ali@example.com", "token"), BackupAuthAction.ENABLE_AND_BACKUP)
        advanceUntilIdle()
        assertEquals(1, store.files.size)
        assertTrue(scheduler.scheduled)
        val lastBackup = settings.settings.first().lastBackupAtEpochMillis

        vm.deleteAllBackups(); advanceUntilIdle()
        assertTrue(store.files.isEmpty())
        assertTrue(settings.settings.first().backupEnabled)
        assertTrue(scheduler.scheduled)
        assertTrue(vm.state.value.backups.isEmpty())
        assertEquals(UiTextKey.BACKUPS_DELETED, vm.state.value.info)
        assertEquals(lastBackup, settings.settings.first().lastBackupAtEpochMillis)
    }

    @Test fun `delete all backups on fresh install requests auth links without upload and deletes`() = runTest(main.dispatcher) {
        store.seed("${DriveBackupRepository.BACKUP_PREFIX}1000${DriveBackupRepository.BACKUP_SUFFIX}")
        store.seed("${DriveBackupRepository.BACKUP_PREFIX}2000${DriveBackupRepository.BACKUP_SUFFIX}")
        vm.start(); advanceUntilIdle()

        vm.deleteAllBackups()
        advanceUntilIdle()
        assertEquals(BackupAuthAction.DELETE_BACKUPS, vm.state.value.needsGoogleAuth)
        assertEquals(0, store.deleteCalls)

        vm.onAuthorized(DriveSession("ali@example.com", "token"), BackupAuthAction.DELETE_BACKUPS)
        advanceUntilIdle()

        assertTrue(store.files.isEmpty())
        assertTrue(settings.settings.first().backupEnabled)
        assertEquals(0, store.uploadCount)
        assertTrue(scheduler.scheduled)
        assertTrue(vm.state.value.backups.isEmpty())
        assertEquals(UiTextKey.BACKUPS_DELETED, vm.state.value.info)
        assertNull(vm.state.value.needsGoogleAuth)
        assertFalse(vm.state.value.busy)
    }

    @Test fun `delete all backups with a wrong account is rejected`() = runTest(main.dispatcher) {
        runBlocking { settings.enableBackup("ali@example.com") }
        store.seed("${DriveBackupRepository.BACKUP_PREFIX}1000${DriveBackupRepository.BACKUP_SUFFIX}")
        val started = startedVm()
        advanceUntilIdle()

        started.onAuthorized(DriveSession("other@example.com", "token"), BackupAuthAction.DELETE_BACKUPS)
        advanceUntilIdle()

        assertEquals(UiTextKey.WRONG_GOOGLE_ACCOUNT, started.state.value.error)
        assertEquals(0, store.deleteCalls)
        assertEquals(1, store.files.size)
        assertTrue(settings.settings.first().backupEnabled)
        assertFalse(started.state.value.busy)
    }

    @Test fun `delete all backups failure maps to backup failed and keeps backup enabled`() = runTest(main.dispatcher) {
        vm.start(); advanceUntilIdle()
        vm.onAuthorized(DriveSession("ali@example.com", "token"), BackupAuthAction.ENABLE_AND_BACKUP)
        advanceUntilIdle()
        store.failDelete = IOException("offline")

        vm.deleteAllBackups()
        advanceUntilIdle()

        assertEquals(UiTextKey.BACKUP_FAILED, vm.state.value.error)
        assertTrue(settings.settings.first().backupEnabled)
        assertFalse(vm.state.value.busy)
    }

    @Test fun `unlink cancels schedule clears session and list but leaves remote files`() = runTest(main.dispatcher) {
        vm.start(); advanceUntilIdle()
        vm.onAuthorized(DriveSession("ali@example.com", "token"), BackupAuthAction.ENABLE_AND_BACKUP)
        advanceUntilIdle()
        val remoteId = store.files.first().id

        vm.unlink()
        advanceUntilIdle()

        assertFalse(settings.settings.first().backupEnabled)
        assertNull(settings.settings.first().backupAccountEmail)
        assertEquals(1, scheduler.cancelCalls)
        assertFalse(scheduler.scheduled)
        assertTrue(vm.state.value.backups.isEmpty())
        assertEquals(0, store.deleteCalls)
        assertEquals(1, store.files.size)
        assertFalse(vm.state.value.busy)

        vm.restoreBackup(remoteId)
        advanceUntilIdle()
        assertEquals(BackupAuthAction.LIST_FOR_RESTORE, vm.state.value.needsGoogleAuth)
    }

    @Test fun `manual export validates length and writes a shareable gkbackup file`() = runTest(main.dispatcher) {
        vm.start(); advanceUntilIdle()
        val shortPassword = "short".toCharArray()
        val shortConfirm = "short".toCharArray()
        vm.exportManual(shortPassword, shortConfirm)
        advanceUntilIdle()
        assertEquals(UiTextKey.PASSWORD_TOO_SHORT, vm.state.value.error)
        assertNull(vm.state.value.manualShareFile)
        assertTrue(shortPassword.all { it == '\u0000' })
        assertTrue(shortConfirm.all { it == '\u0000' })

        vm.consumeMessages()
        assertNull(vm.state.value.error)
        val password = "correct horse".toCharArray()
        val confirm = "correct horse".toCharArray()
        vm.exportManual(password, confirm)
        advanceUntilIdle()
        val file = vm.state.value.manualShareFile
        assertTrue(file != null && file.name.endsWith(".gkbackup"))
        assertEquals(shareDir.absolutePath, file!!.parentFile?.absolutePath)
        assertEquals("khidmat-backup-${clock.millis()}.gkbackup", file.name)
        assertEquals("GKBK", file.readBytes().take(4).toByteArray().decodeToString())
        assertEquals(UiTextKey.MANUAL_BACKUP_READY, vm.state.value.info)
        assertTrue(password.all { it == '\u0000' })
        assertTrue(confirm.all { it == '\u0000' })
        assertFalse(vm.state.value.busy)

        vm.consumeShareFile()
        assertNull(vm.state.value.manualShareFile)
    }

    @Test fun `manual export rejects mismatched confirmation and creates no file`() = runTest(main.dispatcher) {
        vm.start(); advanceUntilIdle()
        val password = "correct horse".toCharArray()
        val confirm = "different pass".toCharArray()
        vm.exportManual(password, confirm)
        advanceUntilIdle()

        assertEquals(UiTextKey.PASSWORD_MISMATCH, vm.state.value.error)
        assertNull(vm.state.value.manualShareFile)
        assertNull(vm.state.value.info)
        assertTrue(shareDir.listFiles().isNullOrEmpty())
        assertTrue(password.all { it == '\u0000' })
        assertTrue(confirm.all { it == '\u0000' })
    }

    @Test fun `manual export failure maps to backup failed and zeroes arrays`() = runTest(main.dispatcher) {
        val notADirectory = tempFolder.newFile("share-not-a-dir")
        val started = startedVm(share = notADirectory)
        advanceUntilIdle()
        val password = "correct horse".toCharArray()
        val confirm = "correct horse".toCharArray()
        started.exportManual(password, confirm)
        advanceUntilIdle()

        assertEquals(UiTextKey.BACKUP_FAILED, started.state.value.error)
        assertNull(started.state.value.manualShareFile)
        assertTrue(password.all { it == '\u0000' })
        assertTrue(confirm.all { it == '\u0000' })
    }

    @Test fun `busy guard ignores duplicate taps and zeroes ignored arrays`() = runTest(main.dispatcher) {
        vm.start(); advanceUntilIdle()
        vm.exportManual("correct horse".toCharArray(), "correct horse".toCharArray())
        assertTrue(vm.state.value.busy)

        val ignoredPassword = "short".toCharArray()
        val ignoredConfirm = "short".toCharArray()
        vm.exportManual(ignoredPassword, ignoredConfirm)
        vm.requestBackupNow()
        vm.unlink()
        assertTrue(ignoredPassword.all { it == '\u0000' })
        assertTrue(ignoredConfirm.all { it == '\u0000' })

        advanceUntilIdle()
        assertFalse(vm.state.value.busy)
        assertEquals(UiTextKey.MANUAL_BACKUP_READY, vm.state.value.info)
        assertEquals(1, shareDir.listFiles()?.size)
        assertEquals(0, store.totalCalls)
    }

    @Test fun `manual restore success replaces data and restores preferences`() = runTest(main.dispatcher) {
        val encrypted = backup.exportEncrypted("correct horse".toCharArray())
        settings.setLanguage(AppLanguage.URDU)
        runBlocking {
            LedgerRepository(db, clock = clock)
                .createAccount(BookType.GHAR, "Extra", AccountKind.CASH, Money(50))
        }
        assertEquals(2, db.accountDao().getAll().size)
        vm.start(); advanceUntilIdle()

        val password = "correct horse".toCharArray()
        vm.restoreManual(encrypted, password)
        advanceUntilIdle()

        assertTrue(vm.state.value.dataReplaced)
        assertEquals(UiTextKey.RESTORE_COMPLETE, vm.state.value.info)
        assertNull(vm.state.value.error)
        assertEquals(1, db.accountDao().getAll().size)
        assertEquals(AppLanguage.ENGLISH, settings.settings.first().language)
        assertTrue(settings.settings.first().onboardingComplete)
        assertTrue(password.all { it == '\u0000' })
        assertFalse(vm.state.value.busy)
        assertEquals(0, store.totalCalls)
    }

    @Test fun `manual restore wrong password maps to wrong password or damaged file`() = runTest(main.dispatcher) {
        val encrypted = backup.exportEncrypted("correct horse".toCharArray())
        vm.start(); advanceUntilIdle()
        val password = "wrong pass".toCharArray()

        vm.restoreManual(encrypted, password)
        advanceUntilIdle()

        assertEquals(UiTextKey.WRONG_PASSWORD_OR_DAMAGED_FILE, vm.state.value.error)
        assertFalse(vm.state.value.dataReplaced)
        assertTrue(password.all { it == '\u0000' })
        assertFalse(vm.state.value.busy)
    }

    @Test fun `manual restore short password maps to password too short`() = runTest(main.dispatcher) {
        val encrypted = backup.exportEncrypted("correct horse".toCharArray())
        vm.start(); advanceUntilIdle()
        val password = "short".toCharArray()

        vm.restoreManual(encrypted, password)
        advanceUntilIdle()

        assertEquals(UiTextKey.PASSWORD_TOO_SHORT, vm.state.value.error)
        assertFalse(vm.state.value.dataReplaced)
        assertTrue(password.all { it == '\u0000' })
    }

    @Test fun `manual restore damaged file maps to damaged backup file`() = runTest(main.dispatcher) {
        vm.start(); advanceUntilIdle()
        val password = "correct horse".toCharArray()

        vm.restoreManual("not a gkbackup file".toByteArray(), password)
        advanceUntilIdle()

        assertEquals(UiTextKey.DAMAGED_BACKUP_FILE, vm.state.value.error)
        assertFalse(vm.state.value.dataReplaced)
        assertTrue(password.all { it == '\u0000' })
        assertFalse(vm.state.value.busy)
    }

    @Test fun `manual restore other failure maps to backup failed`() = runTest(main.dispatcher) {
        val badFilesDir = tempFolder.newFile("files-not-a-dir")
        val badBackup = BackupRepository(db, settings, TestSecretStore(), badFilesDir, clock = clock)
        val bytes = badBackup.exportEncrypted("correct horse".toCharArray())
        val badDrive = DriveBackupRepository(settings, badBackup, store, clock)
        val badVm = BackupViewModel(
            settings,
            badDrive,
            badBackup,
            auth,
            scheduler,
            tempFolder.newFolder("share-bad"),
            clock,
            main.dispatcher,
        )
        badVm.start(); advanceUntilIdle()
        val password = "correct horse".toCharArray()

        badVm.restoreManual(bytes, password)
        advanceUntilIdle()

        assertEquals(UiTextKey.BACKUP_FAILED, badVm.state.value.error)
        assertFalse(badVm.state.value.dataReplaced)
        assertTrue(password.all { it == '\u0000' })
        assertFalse(badVm.state.value.busy)
    }

    @Test fun `manual restore size limit constant is 250 MB`() {
        assertEquals(250L * 1024L * 1024L, BackupViewModel.MAX_MANUAL_BACKUP_BYTES)
    }

    @Test fun `consume messages clears error and info`() = runTest(main.dispatcher) {
        vm.start(); advanceUntilIdle()
        vm.exportManual("short".toCharArray(), "short".toCharArray())
        advanceUntilIdle()
        assertNotNull(vm.state.value.error)
        vm.consumeMessages()
        assertNull(vm.state.value.error)
        assertNull(vm.state.value.info)
    }

    @Test fun `list for restore on enabled settings lists backups without upload or scheduling`() = runTest(main.dispatcher) {
        runBlocking { settings.enableBackup("ali@example.com") }
        val fileId = seedValidBackup(entryCount = 7)
        val started = startedVm(); advanceUntilIdle()

        started.onAuthorized(DriveSession("ali@example.com", "token"), BackupAuthAction.LIST_FOR_RESTORE)
        advanceUntilIdle()

        assertEquals(0, store.uploadCount)
        assertEquals(0, store.deleteCalls)
        assertFalse(scheduler.scheduled)
        assertTrue(started.state.value.backupsLoaded)
        assertEquals(1, started.state.value.backups.size)
        assertEquals(fileId, started.state.value.backups.first().fileId)
        assertEquals(7, started.state.value.backups.first().entryCount)
        assertNull(started.state.value.error)
        assertNull(started.state.value.needsGoogleAuth)
        assertFalse(started.state.value.busy)
    }

    @Test fun `load backups on open uses silent auth without uploading`() = runTest(main.dispatcher) {
        runBlocking { settings.enableBackup("ali@example.com") }
        seedValidBackup(entryCount = 4)
        auth.session = DriveSession("ali@example.com", "silent-token")
        val started = startedVm(); advanceUntilIdle()

        started.loadBackupsOnOpen()
        advanceUntilIdle()

        assertEquals(1, auth.silentCalls)
        assertEquals(0, store.uploadCount)
        assertTrue(started.state.value.backupsLoaded)
        assertEquals(1, started.state.value.backups.size)
        assertEquals(4, started.state.value.backups.first().entryCount)
        assertNull(started.state.value.error)
        assertNull(started.state.value.needsGoogleAuth)
        assertFalse(started.state.value.busy)
    }

    @Test fun `load backups on open leaves consent prompt to the explicit action`() = runTest(main.dispatcher) {
        runBlocking { settings.enableBackup("ali@example.com") }
        seedValidBackup()
        val started = startedVm(); advanceUntilIdle()

        started.loadBackupsOnOpen()
        advanceUntilIdle()

        assertEquals(1, auth.silentCalls)
        assertFalse(started.state.value.backupsLoaded)
        assertTrue(started.state.value.backups.isEmpty())
        assertNull(started.state.value.needsGoogleAuth)
        assertNull(started.state.value.error)
        assertEquals(0, store.uploadCount)
        assertFalse(started.state.value.busy)
    }

    @Test fun `acknowledge restore complete clears completion state`() = runTest(main.dispatcher) {
        val encrypted = backup.exportEncrypted("correct horse".toCharArray())
        vm.start(); advanceUntilIdle()
        vm.restoreManual(encrypted, "correct horse".toCharArray())
        advanceUntilIdle()
        assertTrue(vm.state.value.dataReplaced)

        vm.acknowledgeRestoreComplete()

        assertFalse(vm.state.value.dataReplaced)
        assertNull(vm.state.value.info)
        assertNull(vm.state.value.error)
    }
}
