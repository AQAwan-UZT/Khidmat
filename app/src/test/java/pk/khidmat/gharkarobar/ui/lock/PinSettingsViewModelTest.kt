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
import pk.khidmat.gharkarobar.data.security.InMemoryPinStore
import pk.khidmat.gharkarobar.data.security.PinManager
import pk.khidmat.gharkarobar.data.security.PinVerificationResult
import pk.khidmat.gharkarobar.testing.MainDispatcherRule
import pk.khidmat.gharkarobar.testing.MutableClock
import pk.khidmat.gharkarobar.ui.i18n.UiTextKey

@OptIn(ExperimentalCoroutinesApi::class)
class PinSettingsViewModelTest {
    @get:Rule val main = MainDispatcherRule()
    private val clock = MutableClock(1_800_000_000_000L)
    private lateinit var store: InMemoryPinStore
    private lateinit var manager: PinManager

    @Before fun setUp() {
        store = InMemoryPinStore()
        manager = PinManager(
            store = store,
            clock = clock,
            iterations = 1_000,
            ioDispatcher = UnconfinedTestDispatcher(),
        )
    }

    private fun newVm(biometricAvailable: Boolean = false) =
        PinSettingsViewModel(manager, biometricAvailable, clock).also { it.start() }

    @Test fun `start reports pin off, biometric availability, and empty pin store`() = runTest(main.dispatcher) {
        val vm = newVm(biometricAvailable = true)
        advanceUntilIdle()
        val state = vm.state.value
        assertFalse(state.loading)
        assertFalse(state.pinEnabled)
        assertTrue(state.biometricAvailable)
        assertEquals(PinSettingsStage.OFF, state.stage)
    }

    @Test fun `start reports pin on`() = runTest(main.dispatcher) {
        manager.setPin("1234".toCharArray())
        val vm = newVm(biometricAvailable = false)
        advanceUntilIdle()
        val state = vm.state.value
        assertTrue(state.pinEnabled)
        assertFalse(state.biometricAvailable)
        assertEquals(PinSettingsStage.ON, state.stage)
    }

    @Test fun `enable pin validates match and format then sets pin`() = runTest(main.dispatcher) {
        val vm = newVm()
        advanceUntilIdle()

        vm.enablePin("1234".toCharArray(), "4321".toCharArray())
        advanceUntilIdle()
        assertEquals(UiTextKey.PIN_MISMATCH, vm.state.value.error)
        assertFalse(vm.state.value.pinEnabled)
        assertFalse(manager.hasPin())

        vm.enablePin("12ab".toCharArray(), "12ab".toCharArray())
        advanceUntilIdle()
        assertEquals(UiTextKey.PIN_INVALID_FORMAT, vm.state.value.error)
        assertFalse(manager.hasPin())

        vm.enablePin("1234".toCharArray(), "1234".toCharArray())
        advanceUntilIdle()
        val state = vm.state.value
        assertTrue(state.pinEnabled)
        assertEquals(PinSettingsStage.ON, state.stage)
        assertNull(state.error)
        assertEquals(UiTextKey.PIN_SAVED, state.info)
        assertEquals(
            PinVerificationResult.Success,
            manager.verify("1234".toCharArray(), clock.millis()),
        )
    }

    @Test fun `enable pin is ignored when already on`() = runTest(main.dispatcher) {
        manager.setPin("1234".toCharArray())
        val vm = newVm()
        advanceUntilIdle()

        vm.enablePin("5678".toCharArray(), "5678".toCharArray())
        advanceUntilIdle()
        assertTrue(manager.verify("1234".toCharArray(), clock.millis()) == PinVerificationResult.Success)
        assertEquals(PinSettingsStage.ON, vm.state.value.stage)
    }

    @Test fun `change pin requires current pin before accepting new pin`() = runTest(main.dispatcher) {
        manager.setPin("1234".toCharArray())
        val vm = newVm()
        advanceUntilIdle()

        vm.beginChangePin()
        assertEquals(PinSettingsStage.VERIFY_CHANGE, vm.state.value.stage)

        vm.submitCurrentPin("0000".toCharArray(), clock.millis())
        advanceUntilIdle()
        assertEquals(UiTextKey.PIN_WRONG_ATTEMPTS, vm.state.value.error)
        assertEquals(4, vm.state.value.failedAttemptsLeft)
        assertEquals(PinSettingsStage.VERIFY_CHANGE, vm.state.value.stage)
        assertEquals(
            PinVerificationResult.Success,
            manager.verify("1234".toCharArray(), clock.millis()),
        )

        // Resetting one attempt for the test pin above; try again with the correct current pin.
        vm.submitCurrentPin("1234".toCharArray(), clock.millis())
        advanceUntilIdle()
        assertEquals(PinSettingsStage.SET_NEW_PIN, vm.state.value.stage)

        vm.changePin("5678".toCharArray(), "5679".toCharArray())
        advanceUntilIdle()
        assertEquals(UiTextKey.PIN_MISMATCH, vm.state.value.error)
        assertEquals(PinSettingsStage.SET_NEW_PIN, vm.state.value.stage)
        assertEquals(
            PinVerificationResult.Success,
            manager.verify("1234".toCharArray(), clock.millis()),
        )

        vm.changePin("5678".toCharArray(), "5678".toCharArray())
        advanceUntilIdle()
        assertEquals(PinSettingsStage.ON, vm.state.value.stage)
        assertEquals(UiTextKey.PIN_SAVED, vm.state.value.info)
        assertEquals(
            PinVerificationResult.Success,
            manager.verify("5678".toCharArray(), clock.millis()),
        )
    }

    @Test fun `change and enable cannot bypass current pin or verification stage`() = runTest(main.dispatcher) {
        manager.setPin("1234".toCharArray())
        val vm = newVm()
        advanceUntilIdle()

        vm.changePin("5678".toCharArray(), "5678".toCharArray())
        advanceUntilIdle()
        assertEquals(PinSettingsStage.ON, vm.state.value.stage)
        assertEquals(
            PinVerificationResult.Success,
            manager.verify("1234".toCharArray(), clock.millis()),
        )

        vm.beginChangePin()
        vm.changePin("5678".toCharArray(), "5678".toCharArray())
        advanceUntilIdle()
        assertEquals(PinSettingsStage.VERIFY_CHANGE, vm.state.value.stage)
        assertEquals(
            PinVerificationResult.Success,
            manager.verify("1234".toCharArray(), clock.millis()),
        )
    }

    @Test fun `turn off pin requires current pin then clears pin`() = runTest(main.dispatcher) {
        manager.setPin("1234".toCharArray())
        val vm = newVm()
        advanceUntilIdle()

        vm.beginTurnOffPin()
        assertEquals(PinSettingsStage.VERIFY_TURN_OFF, vm.state.value.stage)

        vm.submitCurrentPin("9999".toCharArray(), clock.millis())
        advanceUntilIdle()
        assertTrue(manager.hasPin())
        assertEquals(PinSettingsStage.VERIFY_TURN_OFF, vm.state.value.stage)
        assertEquals(UiTextKey.PIN_WRONG_ATTEMPTS, vm.state.value.error)

        vm.submitCurrentPin("1234".toCharArray(), clock.millis())
        advanceUntilIdle()
        val state = vm.state.value
        assertFalse(state.pinEnabled)
        assertEquals(PinSettingsStage.OFF, state.stage)
        assertEquals(UiTextKey.PIN_TURNED_OFF, state.info)
        assertFalse(manager.hasPin())
    }

    @Test fun `cancel verification returns to pin on`() = runTest(main.dispatcher) {
        manager.setPin("1234".toCharArray())
        val vm = newVm()
        advanceUntilIdle()
        vm.beginChangePin()
        assertEquals(PinSettingsStage.VERIFY_CHANGE, vm.state.value.stage)

        vm.cancelVerification()
        assertEquals(PinSettingsStage.ON, vm.state.value.stage)
        assertNull(vm.state.value.error)
        assertTrue(manager.hasPin())
    }

    @Test fun `duplicate current pin taps count one wrong attempt`() = runTest(main.dispatcher) {
        manager.setPin("1234".toCharArray())
        val vm = newVm()
        advanceUntilIdle()
        vm.beginTurnOffPin()

        vm.submitCurrentPin("0000".toCharArray(), clock.millis())
        vm.submitCurrentPin("0000".toCharArray(), clock.millis())
        advanceUntilIdle()
        assertEquals(4, vm.state.value.failedAttemptsLeft)
        assertEquals(1, store.read()!!.failedAttempts)
    }

    @Test fun `lockout applies in settings verification too`() = runTest(main.dispatcher) {
        manager.setPin("1234".toCharArray())
        val vm = newVm()
        advanceUntilIdle()
        vm.beginChangePin()
        val start = clock.millis()

        repeat(5) { i ->
            vm.submitCurrentPin("0000".toCharArray(), start + i)
            advanceUntilIdle()
        }
        val lockedUntil = start + 4 + 30_000
        assertEquals(lockedUntil, vm.state.value.lockedUntilEpochMillis)
        assertEquals(UiTextKey.PIN_LOCKED_COUNTDOWN, vm.state.value.error)
        assertEquals(PinSettingsStage.VERIFY_CHANGE, vm.state.value.stage)

        vm.submitCurrentPin("1234".toCharArray(), lockedUntil - 1)
        advanceUntilIdle()
        assertEquals(PinSettingsStage.VERIFY_CHANGE, vm.state.value.stage)
        assertTrue(vm.state.value.lockedUntilEpochMillis == lockedUntil)

        vm.submitCurrentPin("1234".toCharArray(), lockedUntil)
        advanceUntilIdle()
        assertEquals(PinSettingsStage.SET_NEW_PIN, vm.state.value.stage)
    }
}
