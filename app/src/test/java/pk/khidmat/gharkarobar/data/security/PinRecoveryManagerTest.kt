package pk.khidmat.gharkarobar.data.security

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import pk.khidmat.gharkarobar.data.drive.DriveSession
import pk.khidmat.gharkarobar.data.prefs.SettingsRepository
import pk.khidmat.gharkarobar.testing.testSettingsRepository

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class PinRecoveryManagerTest {
    @get:Rule val tempFolder = TemporaryFolder()

    private lateinit var settings: SettingsRepository
    private lateinit var store: InMemoryPinStore
    private lateinit var pinManager: PinManager
    private lateinit var recovery: PinRecoveryManager
    private var deviceSecure = false

    @Before fun setUp() {
        settings = testSettingsRepository(tempFolder)
        store = InMemoryPinStore()
        pinManager = PinManager(store, iterations = 1_000, ioDispatcher = UnconfinedTestDispatcher())
        recovery = PinRecoveryManager(pinManager, settings, DeviceLockChecker { deviceSecure })
    }

    @Test fun `google linked with matching session email clears pin`() = runTest {
        settings.enableBackup("ali@example.com")
        pinManager.setPin("1234".toCharArray())
        assertEquals(RecoveryMethod.Google, recovery.availableMethod())

        val result = recovery.recoverWithGoogleSession(DriveSession("ALI@EXAMPLE.COM", "token"))
        assertTrue(result)
        assertFalse(pinManager.hasPin())
    }

    @Test fun `google linked with different email returns false and keeps pin`() = runTest {
        settings.enableBackup("ali@example.com")
        pinManager.setPin("1234".toCharArray())

        val result = recovery.recoverWithGoogleSession(DriveSession("other@example.com", "token"))
        assertFalse(result)
        assertTrue(pinManager.hasPin())
    }

    @Test fun `google linked blocks device credential path without calling verify`() = runTest {
        settings.enableBackup("ali@example.com")
        pinManager.setPin("1234".toCharArray())
        deviceSecure = true
        var verifyCalled = false

        val result = recovery.recoverWithDeviceCredential {
            verifyCalled = true
            true
        }
        assertFalse(result)
        assertFalse(verifyCalled)
        assertTrue(pinManager.hasPin())
    }

    @Test fun `no google with device secure false verify keeps pin and true clears`() = runTest {
        deviceSecure = true
        pinManager.setPin("1234".toCharArray())
        assertEquals(RecoveryMethod.DeviceLock, recovery.availableMethod())

        var verifyCalled = false
        val failed = recovery.recoverWithDeviceCredential {
            verifyCalled = true
            false
        }
        assertFalse(failed)
        assertTrue(verifyCalled)
        assertTrue(pinManager.hasPin())

        val succeeded = recovery.recoverWithDeviceCredential { true }
        assertTrue(succeeded)
        assertFalse(pinManager.hasPin())
    }

    @Test fun `no google with insecure device returns false without calling verify`() = runTest {
        deviceSecure = false
        pinManager.setPin("1234".toCharArray())
        assertEquals(RecoveryMethod.None, recovery.availableMethod())
        var verifyCalled = false

        val result = recovery.recoverWithDeviceCredential {
            verifyCalled = true
            true
        }
        assertFalse(result)
        assertFalse(verifyCalled)
        assertTrue(pinManager.hasPin())
    }

    @Test fun `google recovery is refused when backup is not enabled`() = runTest {
        deviceSecure = true
        pinManager.setPin("1234".toCharArray())
        assertEquals(RecoveryMethod.DeviceLock, recovery.availableMethod())

        val result = recovery.recoverWithGoogleSession(DriveSession("ali@example.com", "token"))
        assertFalse(result)
        assertTrue(pinManager.hasPin())
    }

    @Test fun `available method returns none when no google and device insecure`() = runTest {
        deviceSecure = false
        assertEquals(RecoveryMethod.None, recovery.availableMethod())

        settings.enableBackup("ali@example.com")
        assertEquals(RecoveryMethod.Google, recovery.availableMethod())
    }
}
