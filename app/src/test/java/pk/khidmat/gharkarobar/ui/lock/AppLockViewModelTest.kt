package pk.khidmat.gharkarobar.ui.lock

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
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
import pk.khidmat.gharkarobar.data.drive.DriveSession
import pk.khidmat.gharkarobar.data.prefs.SettingsRepository
import pk.khidmat.gharkarobar.data.security.DeviceLockChecker
import pk.khidmat.gharkarobar.data.security.InMemoryPinStore
import pk.khidmat.gharkarobar.data.security.PinManager
import pk.khidmat.gharkarobar.data.security.PinRecoveryManager
import pk.khidmat.gharkarobar.data.security.PinVerificationResult
import pk.khidmat.gharkarobar.data.security.RecoveryMethod
import pk.khidmat.gharkarobar.testing.MainDispatcherRule
import pk.khidmat.gharkarobar.testing.MutableClock
import pk.khidmat.gharkarobar.testing.testSettingsRepository
import pk.khidmat.gharkarobar.ui.i18n.UiTextKey

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class AppLockViewModelTest {
    @get:Rule val main = MainDispatcherRule()
    @get:Rule val tempFolder = TemporaryFolder()

    private lateinit var settings: SettingsRepository
    private lateinit var store: InMemoryPinStore
    private lateinit var pinManager: PinManager
    private lateinit var recoveryManager: PinRecoveryManager
    private val clock = MutableClock(1_800_000_000_000L)
    private var deviceSecure = true

    @Before fun setUp() {
        settings = testSettingsRepository(tempFolder)
        store = InMemoryPinStore()
        pinManager = PinManager(
            store = store,
            clock = clock,
            iterations = 1_000,
            ioDispatcher = UnconfinedTestDispatcher(),
        )
        recoveryManager = PinRecoveryManager(
            pinManager = pinManager,
            settings = settings,
            deviceLock = DeviceLockChecker { deviceSecure },
        )
    }

    private fun newVm() = AppLockViewModel(pinManager, recoveryManager, settings, clock).also {
        it.start()
    }

    private suspend fun installPin(pin: String = "1234") {
        pinManager.setPin(pin.toCharArray())
    }

    @Test fun `start without pin is unlocked and not loading`() = runTest(main.dispatcher) {
        val vm = newVm()
        advanceUntilIdle()
        val state = vm.state.value
        assertFalse(state.loading)
        assertFalse(state.pinEnabled)
        assertFalse(state.locked)
    }

    @Test fun `start with pin locks and refreshes recovery method`() = runTest(main.dispatcher) {
        installPin()
        val vm = newVm()
        advanceUntilIdle()
        val state = vm.state.value
        assertFalse(state.loading)
        assertTrue(state.pinEnabled)
        assertTrue(state.locked)
        assertEquals(RecoveryMethod.DeviceLock, state.recoveryMethod)
    }

    @Test fun `start is idempotent so unlocked state survives config reuse`() = runTest(main.dispatcher) {
        installPin()
        val vm = newVm()
        advanceUntilIdle()
        vm.unlock("1234".toCharArray(), clock.millis())
        advanceUntilIdle()
        assertFalse(vm.state.value.locked)

        vm.start()
        advanceUntilIdle()
        assertFalse(vm.state.value.locked)
    }

    @Test fun `unlock reports wrong attempts and unlocks on success`() = runTest(main.dispatcher) {
        installPin()
        val vm = newVm()
        advanceUntilIdle()

        vm.unlock("0000".toCharArray(), clock.millis())
        advanceUntilIdle()
        assertTrue(vm.state.value.locked)
        assertEquals(4, vm.state.value.failedAttemptsLeft)
        assertEquals(UiTextKey.PIN_WRONG_ATTEMPTS, vm.state.value.error)

        vm.unlock("1234".toCharArray(), clock.millis())
        advanceUntilIdle()
        val state = vm.state.value
        assertFalse(state.locked)
        assertNull(state.failedAttemptsLeft)
        assertNull(state.error)
    }

    @Test fun `not set verification unlocks and disables pin`() = runTest(main.dispatcher) {
        installPin()
        val vm = newVm()
        advanceUntilIdle()
        assertTrue(vm.state.value.locked)

        store.clear()
        vm.unlock("1234".toCharArray(), clock.millis())
        advanceUntilIdle()
        assertFalse(vm.state.value.locked)
        assertFalse(vm.state.value.pinEnabled)
    }

    @Test fun `five wrong attempts lock with countdown until deadline`() = runTest(main.dispatcher) {
        installPin()
        val vm = newVm()
        advanceUntilIdle()
        val start = clock.millis()
        val lockedUntil = start + 4 + 30_000

        repeat(4) { i ->
            vm.unlock("0000".toCharArray(), start + i)
            advanceUntilIdle()
            assertEquals(4 - i, vm.state.value.failedAttemptsLeft)
        }
        vm.unlock("0000".toCharArray(), start + 4)
        advanceUntilIdle()
        assertEquals(lockedUntil, vm.state.value.lockedUntilEpochMillis)
        assertEquals(UiTextKey.PIN_LOCKED_COUNTDOWN, vm.state.value.error)
        assertNull(vm.state.value.failedAttemptsLeft)
        assertTrue(vm.state.value.locked)

        vm.unlock("1234".toCharArray(), lockedUntil - 1)
        advanceUntilIdle()
        assertTrue(vm.state.value.locked)

        vm.unlock("1234".toCharArray(), lockedUntil)
        advanceUntilIdle()
        assertFalse(vm.state.value.locked)
        assertNull(vm.state.value.lockedUntilEpochMillis)
    }

    @Test fun `biometric unlock works only when pin is enabled and app is locked`() = runTest(main.dispatcher) {
        val vm = newVm()
        advanceUntilIdle()
        vm.onBiometricUnlocked()
        advanceUntilIdle()
        assertFalse(vm.state.value.locked)

        installPin()
        val lockedVm = newVm()
        advanceUntilIdle()
        assertTrue(lockedVm.state.value.locked)
        lockedVm.onBiometricUnlocked()
        advanceUntilIdle()
        assertFalse(lockedVm.state.value.locked)
    }

    @Test fun `biometric unlock does not bypass lockout`() = runTest(main.dispatcher) {
        installPin()
        val vm = newVm()
        advanceUntilIdle()
        val start = clock.millis()
        repeat(5) {
            vm.unlock("0000".toCharArray(), start + it)
            advanceUntilIdle()
        }
        assertTrue(vm.state.value.locked)

        vm.onBiometricUnlocked()
        advanceUntilIdle()
        assertTrue(vm.state.value.locked)
    }

    @Test fun `google recovery unlocks needs new pin and new pin setup works`() = runTest(main.dispatcher) {
        settings.enableBackup("ali@example.com")
        installPin()
        val vm = newVm()
        advanceUntilIdle()
        assertEquals(RecoveryMethod.Google, vm.state.value.recoveryMethod)

        vm.recoverWithGoogle(DriveSession("ALI@EXAMPLE.COM", "token"))
        advanceUntilIdle()
        assertFalse(vm.state.value.locked)
        assertFalse(vm.state.value.pinEnabled)
        assertTrue(vm.state.value.needsNewPin)
        assertFalse(pinManager.hasPin())

        vm.setNewPinAfterRecovery("5678".toCharArray(), "5679".toCharArray())
        advanceUntilIdle()
        assertEquals(UiTextKey.PIN_MISMATCH, vm.state.value.error)
        assertTrue(vm.state.value.needsNewPin)
        assertFalse(pinManager.hasPin())

        vm.setNewPinAfterRecovery("5678".toCharArray(), "5678".toCharArray())
        advanceUntilIdle()
        assertFalse(vm.state.value.needsNewPin)
        assertTrue(vm.state.value.pinEnabled)
        assertFalse(vm.state.value.locked)
        assertNull(vm.state.value.error)
        assertEquals(
            PinVerificationResult.Success,
            pinManager.verify("5678".toCharArray(), clock.millis()),
        )
    }

    @Test fun `skip new pin after recovery leaves pin disabled`() = runTest(main.dispatcher) {
        settings.enableBackup("ali@example.com")
        installPin()
        val vm = newVm()
        advanceUntilIdle()
        vm.recoverWithGoogle(DriveSession("ali@example.com", "token"))
        advanceUntilIdle()
        assertTrue(vm.state.value.needsNewPin)

        vm.skipNewPinAfterRecovery()
        advanceUntilIdle()
        assertFalse(vm.state.value.needsNewPin)
        assertFalse(vm.state.value.pinEnabled)
        assertFalse(vm.state.value.locked)
        assertFalse(pinManager.hasPin())
    }

    @Test fun `google recovery with wrong account remains locked`() = runTest(main.dispatcher) {
        settings.enableBackup("ali@example.com")
        installPin()
        val vm = newVm()
        advanceUntilIdle()

        vm.recoverWithGoogle(DriveSession("other@example.com", "token"))
        advanceUntilIdle()
        assertTrue(vm.state.value.locked)
        assertFalse(vm.state.value.needsNewPin)
        assertTrue(pinManager.hasPin())
        assertEquals(UiTextKey.WRONG_GOOGLE_ACCOUNT, vm.state.value.error)
    }

    @Test fun `device credential recovery only clears on verified true`() = runTest(main.dispatcher) {
        deviceSecure = true
        installPin()
        val vm = newVm()
        advanceUntilIdle()

        var verifyCalled = false
        vm.recoverWithDevice {
            verifyCalled = true
            false
        }
        advanceUntilIdle()
        assertTrue(verifyCalled)
        assertTrue(vm.state.value.locked)
        assertFalse(vm.state.value.needsNewPin)
        assertTrue(pinManager.hasPin())

        vm.recoverWithDevice { true }
        advanceUntilIdle()
        assertFalse(vm.state.value.locked)
        assertTrue(vm.state.value.needsNewPin)
        assertFalse(pinManager.hasPin())
    }

    @Test fun `lock now locks immediately when pin enabled and is no-op otherwise`() = runTest(main.dispatcher) {
        installPin()
        val vm = newVm()
        advanceUntilIdle()
        vm.unlock("1234".toCharArray(), clock.millis())
        advanceUntilIdle()
        assertFalse(vm.state.value.locked)

        vm.lockNow()
        assertTrue(vm.state.value.locked)

        store.clear()
        val vmWithoutPin = newVm()
        advanceUntilIdle()
        vmWithoutPin.lockNow()
        advanceUntilIdle()
        assertFalse(vmWithoutPin.state.value.locked)
    }

    @Test fun `background grace locks only after sixty seconds when pin enabled`() = runTest(main.dispatcher) {
        installPin()
        val vm = newVm()
        advanceUntilIdle()
        vm.unlock("1234".toCharArray(), clock.millis())
        advanceUntilIdle()

        vm.onAppBackgrounded(1_000_000L)
        vm.onAppForegrounded(1_059_999L)
        advanceUntilIdle()
        assertFalse(vm.state.value.locked)

        vm.onAppBackgrounded(2_000_000L)
        vm.onAppForegrounded(2_060_000L)
        advanceUntilIdle()
        assertTrue(vm.state.value.locked)
    }

    @Test fun `background does not lock when pin is disabled`() = runTest(main.dispatcher) {
        val vm = newVm()
        advanceUntilIdle()
        vm.onAppBackgrounded(1_000_000L)
        vm.onAppForegrounded(1_200_000L)
        advanceUntilIdle()
        assertFalse(vm.state.value.locked)
    }

    @Test fun `refresh recovery method reflects current settings and device security`() = runTest(main.dispatcher) {
        deviceSecure = false
        installPin()
        val vm = newVm()
        advanceUntilIdle()
        assertEquals(RecoveryMethod.None, vm.state.value.recoveryMethod)

        deviceSecure = true
        vm.refreshRecoveryMethod()
        advanceUntilIdle()
        assertEquals(RecoveryMethod.DeviceLock, vm.state.value.recoveryMethod)

        settings.enableBackup("ali@example.com")
        vm.refreshRecoveryMethod()
        advanceUntilIdle()
        assertEquals(RecoveryMethod.Google, vm.state.value.recoveryMethod)
    }

    @Test fun `duplicate unlock taps count a single wrong attempt`() = runTest(main.dispatcher) {
        installPin()
        val vm = newVm()
        advanceUntilIdle()

        vm.unlock("0000".toCharArray(), clock.millis())
        vm.unlock("0000".toCharArray(), clock.millis())
        advanceUntilIdle()

        assertEquals(4, vm.state.value.failedAttemptsLeft)
        assertEquals(1, store.read()!!.failedAttempts)
    }

    @Test fun `consume message clears error and info`() = runTest(main.dispatcher) {
        installPin()
        val vm = newVm()
        advanceUntilIdle()
        vm.unlock("0000".toCharArray(), clock.millis())
        advanceUntilIdle()
        assertEquals(UiTextKey.PIN_WRONG_ATTEMPTS, vm.state.value.error)

        vm.consumeMessage()
        assertNull(vm.state.value.error)
        assertNull(vm.state.value.info)
    }

    @Test fun `refresh pin state follows settings enable and disable`() = runTest(main.dispatcher) {
        val vm = newVm()
        advanceUntilIdle()
        assertFalse(vm.state.value.pinEnabled)

        installPin()
        vm.refreshPinState()
        advanceUntilIdle()
        assertTrue(vm.state.value.pinEnabled)

        pinManager.clearPin()
        vm.refreshPinState()
        advanceUntilIdle()
        assertFalse(vm.state.value.pinEnabled)
        assertFalse(vm.state.value.locked)
    }
}
