package pk.khidmat.gharkarobar.data.prefs

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import pk.khidmat.gharkarobar.domain.model.AppLanguage
import pk.khidmat.gharkarobar.domain.model.AppSettings
import pk.khidmat.gharkarobar.domain.model.UserMode

@RunWith(RobolectricTestRunner::class)
class SettingsRepositoryTest {
    @get:Rule val tempFolder = TemporaryFolder()
    private lateinit var repo: SettingsRepository

    @Before fun setUp() {
        val store = PreferenceDataStoreFactory.create(
            scope = CoroutineScope(UnconfinedTestDispatcher() + SupervisorJob()),
            produceFile = { tempFolder.newFile("settings.preferences_pb") }
        )
        repo = SettingsRepository(store)
    }

    @Test fun `onboarding stores language and mode`() = runTest {
        repo.completeOnboarding(AppLanguage.ROMAN_URDU, UserMode.BOTH)
        val settings = repo.settings.first()
        assertEquals(AppLanguage.ROMAN_URDU, settings.language)
        assertEquals(UserMode.BOTH, settings.mode)
        assertTrue(settings.onboardingComplete)
    }

    @Test fun `failed backup keeps the previous successful backup time`() = runTest {
        repo.enableBackup("ali@example.com")
        repo.recordBackupSuccess(1_000L)
        repo.recordBackupFailure(2_000L)
        val settings = repo.settings.first()
        assertEquals(1_000L, settings.lastBackupAtEpochMillis)
        assertEquals(2_000L, settings.lastBackupAttemptAtEpochMillis)
    }

    @Test fun `disabling backup clears account and stops auto backup`() = runTest {
        repo.enableBackup("ali@example.com")
        repo.disableBackup()
        val settings = repo.settings.first()
        assertFalse(settings.backupEnabled)
        assertNull(settings.backupAccountEmail)
    }
}
