package pk.khidmat.gharkarobar.data.drive

import android.content.Context
import android.content.Intent
import androidx.activity.result.IntentSenderRequest
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.test.core.app.ApplicationProvider
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import pk.khidmat.gharkarobar.data.backup.BackupRepository
import pk.khidmat.gharkarobar.data.local.AppDatabase
import pk.khidmat.gharkarobar.data.local.DatabaseFactory
import pk.khidmat.gharkarobar.data.prefs.SettingsRepository
import pk.khidmat.gharkarobar.data.repository.LedgerRepository
import pk.khidmat.gharkarobar.domain.model.AccountKind
import pk.khidmat.gharkarobar.domain.model.AppLanguage
import pk.khidmat.gharkarobar.domain.model.BookType
import pk.khidmat.gharkarobar.domain.model.UserMode
import pk.khidmat.gharkarobar.domain.money.Money
import pk.khidmat.gharkarobar.testing.FakeDriveStore
import pk.khidmat.gharkarobar.testing.MutableClock
import pk.khidmat.gharkarobar.testing.TestSecretStore
import pk.khidmat.gharkarobar.testing.testSettingsRepository

@RunWith(RobolectricTestRunner::class)
class DriveAutoBackupCoordinatorTest {
    @get:Rule val tempFolder = TemporaryFolder()

    private val dbs = mutableListOf<AppDatabase>()

    @After fun tearDown() {
        dbs.forEach { runCatching { it.close() } }
    }

    private fun newDb(): AppDatabase =
        DatabaseFactory.createInMemory(ApplicationProvider.getApplicationContext()).also { dbs += it }

    private class FakeGoogleDriveAuth : GoogleDriveAuth {
        var silentCalls = 0
        val silentEmails = mutableListOf<String>()
        var authorizationRequestCalls = 0
        var completeAuthorizationCalls = 0
        var silentHandler: suspend (String) -> DriveSession = { email ->
            DriveSession(email, "token")
        }

        override suspend fun silent(email: String): DriveSession {
            silentCalls++
            silentEmails += email
            return silentHandler(email)
        }

        override fun authorizationRequest(context: Context): IntentSenderRequest {
            authorizationRequestCalls++
            throw AssertionError("authorizationRequest must not be called implicitly")
        }

        override suspend fun completeAuthorization(resultIntent: Intent?): DriveSession? {
            completeAuthorizationCalls++
            return null
        }
    }

    private data class Harness(
        val db: AppDatabase,
        val settings: SettingsRepository,
        val clock: MutableClock,
        val store: FakeDriveStore,
        val repo: DriveBackupRepository,
        val auth: FakeGoogleDriveAuth,
        val coordinator: DriveAutoBackupCoordinator,
    )

    private suspend fun harness(linkedEmail: String? = null): Harness {
        val db = newDb()
        val settings = testSettingsRepository(tempFolder)
        settings.completeOnboarding(AppLanguage.ENGLISH, UserMode.BOTH)
        val clock = MutableClock(1_800_000_000_000L)
        val ledger = LedgerRepository(db, clock = clock)
        ledger.createAccount(BookType.GHAR, "Cash", AccountKind.CASH, Money(10_000))
        val backup = BackupRepository(db, settings, TestSecretStore(), tempFolder.newFolder("files"), clock = clock)
        val store = FakeDriveStore()
        val repo = DriveBackupRepository(settings, backup, store, clock)
        if (linkedEmail != null) {
            repo.link(DriveSession(linkedEmail, "token"))
        }
        val auth = FakeGoogleDriveAuth()
        val coordinator = DriveAutoBackupCoordinator(settings, repo, auth, clock)
        return Harness(db, settings, clock, store, repo, auth, coordinator)
    }

    @Test fun `disabled settings return Disabled without auth or store calls`() = runTest {
        val h = harness()

        val outcome = h.coordinator.run()

        assertEquals(AutoBackupOutcome.Disabled, outcome)
        assertEquals(0, h.auth.silentCalls)
        assertEquals(0, h.auth.authorizationRequestCalls)
        assertEquals(0, h.auth.completeAuthorizationCalls)
        assertEquals(0, h.store.totalCalls)
        assertFalse(h.settings.settings.first().backupEnabled)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test fun `enabled without stored email returns Disabled without auth or store calls`() = runTest {
        val scope = CoroutineScope(UnconfinedTestDispatcher() + SupervisorJob())
        val dataStore = PreferenceDataStoreFactory.create(
            scope = scope,
            produceFile = { tempFolder.newFile("settings-enabled-no-email.preferences_pb") },
        )
        dataStore.edit { prefs -> prefs[SettingsRepository.BACKUP_ENABLED] = true }
        val settings = SettingsRepository(dataStore)
        val db = newDb()
        val clock = MutableClock(1_800_000_000_000L)
        val backup = BackupRepository(db, settings, TestSecretStore(), tempFolder.newFolder("files-no-email"), clock = clock)
        val store = FakeDriveStore()
        val repo = DriveBackupRepository(settings, backup, store, clock)
        val auth = FakeGoogleDriveAuth()
        val coordinator = DriveAutoBackupCoordinator(settings, repo, auth, clock)

        val outcome = coordinator.run()

        assertEquals(AutoBackupOutcome.Disabled, outcome)
        assertTrue(settings.settings.first().backupEnabled)
        assertNull(settings.settings.first().backupAccountEmail)
        assertEquals(0, auth.silentCalls)
        assertEquals(0, store.totalCalls)
    }

    @Test fun `auth required from silent records attempt and does not upload`() = runTest {
        val h = harness(linkedEmail = "ali@example.com")
        h.auth.silentHandler = { throw DriveAuthRequiredException() }
        val storeCallsBefore = h.store.totalCalls

        val outcome = h.coordinator.run()

        assertEquals(AutoBackupOutcome.AuthRequired, outcome)
        assertEquals(1, h.auth.silentCalls)
        assertEquals(listOf("ali@example.com"), h.auth.silentEmails)
        assertEquals(storeCallsBefore, h.store.totalCalls)
        assertEquals(0, h.store.uploadCount)
        val settings = h.settings.settings.first()
        assertEquals(h.clock.nowMillis, settings.lastBackupAttemptAtEpochMillis)
        assertNull(settings.lastBackupAtEpochMillis)
    }

    @Test fun `successful silent auth uploads once and keeps latest backup`() = runTest {
        val h = harness(linkedEmail = "ali@example.com")
        val storeCallsBefore = h.store.totalCalls

        val outcome = h.coordinator.run()

        assertEquals(AutoBackupOutcome.Success, outcome)
        assertEquals(1, h.auth.silentCalls)
        assertTrue(h.store.totalCalls > storeCallsBefore)
        assertEquals(1, h.store.uploadCount)
        assertEquals(1, h.store.files.size)
        assertEquals("khidmat-backup-${h.clock.nowMillis}.gkar", h.store.files.single().name)
        val settings = h.settings.settings.first()
        assertTrue(settings.backupEnabled)
        assertEquals("ali@example.com", settings.backupAccountEmail)
        assertEquals(h.clock.nowMillis, settings.lastBackupAtEpochMillis)
        assertEquals(h.clock.nowMillis, settings.lastBackupAttemptAtEpochMillis)
        assertEquals(1, h.repo.backups(DriveSession("ali@example.com", "token")).size)
    }

    @Test fun `upload IOException returns RetryLater and records failure attempt`() = runTest {
        val h = harness(linkedEmail = "ali@example.com")
        h.store.failUpload = IOException("no network")

        val outcome = h.coordinator.run()

        assertEquals(AutoBackupOutcome.RetryLater, outcome)
        assertEquals(1, h.store.uploadCount)
        assertTrue(h.store.files.isEmpty())
        val settings = h.settings.settings.first()
        assertNull(settings.lastBackupAtEpochMillis)
        assertEquals(h.clock.nowMillis, settings.lastBackupAttemptAtEpochMillis)
    }

    @Test fun `upload IOException after a previous success preserves last backup time`() = runTest {
        val h = harness(linkedEmail = "ali@example.com")
        assertEquals(AutoBackupOutcome.Success, h.coordinator.run())
        val firstSuccessAt = h.clock.nowMillis
        h.clock.nowMillis += 3_600_000L
        h.store.failUpload = IOException("no network")

        val outcome = h.coordinator.run()

        assertEquals(AutoBackupOutcome.RetryLater, outcome)
        val settings = h.settings.settings.first()
        assertEquals(firstSuccessAt, settings.lastBackupAtEpochMillis)
        assertEquals(h.clock.nowMillis, settings.lastBackupAttemptAtEpochMillis)
    }

    @Test fun `silent IOException returns RetryLater without store calls`() = runTest {
        val h = harness(linkedEmail = "ali@example.com")
        h.auth.silentHandler = { throw IOException("offline") }
        val storeCallsBefore = h.store.totalCalls

        val outcome = h.coordinator.run()

        assertEquals(AutoBackupOutcome.RetryLater, outcome)
        assertEquals(storeCallsBefore, h.store.totalCalls)
        assertEquals(0, h.store.uploadCount)
        assertEquals(h.clock.nowMillis, h.settings.settings.first().lastBackupAttemptAtEpochMillis)
    }

    @Test fun `upload auth required returns AuthRequired and records failure once`() = runTest {
        val h = harness(linkedEmail = "ali@example.com")
        h.store.uploadThrowable = DriveAuthRequiredException()

        val outcome = h.coordinator.run()

        assertEquals(AutoBackupOutcome.AuthRequired, outcome)
        assertEquals(1, h.store.uploadCount)
        val settings = h.settings.settings.first()
        assertNull(settings.lastBackupAtEpochMillis)
        assertEquals(h.clock.nowMillis, settings.lastBackupAttemptAtEpochMillis)
    }

    @Test fun `wrong account during upload returns Failed and records attempt`() = runTest {
        val h = harness(linkedEmail = "ali@example.com")
        h.auth.silentHandler = { email -> DriveSession("other@example.com", "token-$email") }
        val storeCallsBefore = h.store.totalCalls

        val outcome = h.coordinator.run()

        assertEquals(AutoBackupOutcome.Failed, outcome)
        assertEquals(storeCallsBefore, h.store.totalCalls)
        val settings = h.settings.settings.first()
        assertNull(settings.lastBackupAtEpochMillis)
        assertEquals(h.clock.nowMillis, settings.lastBackupAttemptAtEpochMillis)
    }

    @Test fun `unexpected auth failure returns Failed and records attempt`() = runTest {
        val h = harness(linkedEmail = "ali@example.com")
        h.auth.silentHandler = { throw IllegalStateException("unexpected") }

        val outcome = h.coordinator.run()

        assertEquals(AutoBackupOutcome.Failed, outcome)
        assertEquals(h.clock.nowMillis, h.settings.settings.first().lastBackupAttemptAtEpochMillis)
        assertNull(h.settings.settings.first().lastBackupAtEpochMillis)
    }
}
