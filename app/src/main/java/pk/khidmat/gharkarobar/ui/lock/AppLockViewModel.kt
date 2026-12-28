package pk.khidmat.gharkarobar.ui.lock

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import java.time.Clock
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import pk.khidmat.gharkarobar.data.drive.DriveSession
import pk.khidmat.gharkarobar.data.prefs.SettingsRepository
import pk.khidmat.gharkarobar.data.security.InvalidPinException
import pk.khidmat.gharkarobar.data.security.LocalKeyUnavailableException
import pk.khidmat.gharkarobar.data.security.PinManager
import pk.khidmat.gharkarobar.data.security.PinRecoveryManager
import pk.khidmat.gharkarobar.data.security.PinVerificationResult
import pk.khidmat.gharkarobar.data.security.RecoveryMethod
import pk.khidmat.gharkarobar.domain.time.DateRanges
import pk.khidmat.gharkarobar.ui.i18n.UiTextKey

data class AppLockUiState(
    val loading: Boolean = true,
    val pinEnabled: Boolean = false,
    val locked: Boolean = false,
    val failedAttemptsLeft: Int? = null,
    val lockedUntilEpochMillis: Long? = null,
    val needsNewPin: Boolean = false,
    val recoveryMethod: RecoveryMethod = RecoveryMethod.None,
    val error: UiTextKey? = null,
    val info: UiTextKey? = null,
)

class AppLockViewModel(
    private val pinManager: PinManager,
    private val recoveryManager: PinRecoveryManager,
    private val settings: SettingsRepository,
    private val clock: Clock = Clock.system(DateRanges.KARACHI),
) : ViewModel() {

    private val _state = MutableStateFlow(AppLockUiState())
    val state: StateFlow<AppLockUiState> = _state.asStateFlow()

    private val actionInFlight = AtomicBoolean(false)
    private var started = false
    private var backgroundedAtMillis: Long? = null

    fun start() {
        if (started) return
        started = true
        viewModelScope.launch {
            try {
                val hasPin = pinManager.hasPin()
                if (hasPin) {
                    val method = loadRecoveryMethod()
                    _state.update {
                        it.copy(
                            loading = false,
                            pinEnabled = true,
                            locked = true,
                            recoveryMethod = method,
                        )
                    }
                } else {
                    _state.update {
                        it.copy(
                            loading = false,
                            pinEnabled = false,
                            locked = false,
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: LocalKeyUnavailableException) {
                _state.update {
                    it.copy(
                        loading = false,
                        pinEnabled = true,
                        locked = true,
                        error = UiTextKey.LOCAL_DATA_ERROR_TITLE,
                    )
                }
            } catch (_: Exception) {
                _state.update {
                    it.copy(
                        loading = false,
                        error = UiTextKey.SOMETHING_WENT_WRONG,
                    )
                }
            }
        }
    }

    /** Re-reads whether a PIN exists after the user changes it in PIN settings. */
    fun refreshPinState() {
        viewModelScope.launch {
            try {
                val hasPin = pinManager.hasPin()
                if (hasPin) {
                    _state.update { it.copy(loading = false, pinEnabled = true) }
                } else {
                    backgroundedAtMillis = null
                    _state.update {
                        it.copy(
                            loading = false,
                            pinEnabled = false,
                            locked = false,
                            failedAttemptsLeft = null,
                            lockedUntilEpochMillis = null,
                            needsNewPin = false,
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _state.update { it.copy(error = UiTextKey.LOCAL_DATA_ERROR_TITLE) }
            }
        }
    }

    fun unlock(pin: CharArray, nowMillis: Long = clock.millis()) {
        val current = _state.value
        if (!current.pinEnabled || !current.locked || current.needsNewPin) {
            pin.fill('\u0000')
            return
        }
        if (!actionInFlight.compareAndSet(false, true)) {
            pin.fill('\u0000')
            return
        }
        viewModelScope.launch {
            try {
                val result = try {
                    pinManager.verify(pin, nowMillis)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: LocalKeyUnavailableException) {
                    _state.update {
                        it.copy(locked = true, error = UiTextKey.LOCAL_DATA_ERROR_TITLE, info = null)
                    }
                    return@launch
                } catch (_: Exception) {
                    _state.update {
                        it.copy(locked = true, error = UiTextKey.SOMETHING_WENT_WRONG, info = null)
                    }
                    return@launch
                }
                when (result) {
                    is PinVerificationResult.Success -> _state.update {
                        it.copy(
                            locked = false,
                            failedAttemptsLeft = null,
                            lockedUntilEpochMillis = null,
                            error = null,
                            info = null,
                        )
                    }
                    is PinVerificationResult.Wrong -> _state.update {
                        it.copy(
                            locked = true,
                            failedAttemptsLeft = result.attemptsLeft,
                            lockedUntilEpochMillis = null,
                            error = UiTextKey.PIN_WRONG_ATTEMPTS,
                            info = null,
                        )
                    }
                    is PinVerificationResult.Locked -> _state.update {
                        it.copy(
                            locked = true,
                            failedAttemptsLeft = null,
                            lockedUntilEpochMillis = result.untilEpochMillis,
                            error = UiTextKey.PIN_LOCKED_COUNTDOWN,
                            info = null,
                        )
                    }
                    is PinVerificationResult.NotSet -> _state.update {
                        it.copy(
                            locked = false,
                            pinEnabled = false,
                            failedAttemptsLeft = null,
                            lockedUntilEpochMillis = null,
                            error = null,
                            info = null,
                        )
                    }
                }
            } finally {
                pin.fill('\u0000')
                actionInFlight.set(false)
            }
        }
    }

    fun onBiometricUnlocked() {
        val current = _state.value
        if (!current.pinEnabled || !current.locked) return
        val until = current.lockedUntilEpochMillis
        if (until != null && clock.millis() < until) return
        _state.update {
            it.copy(
                locked = false,
                failedAttemptsLeft = null,
                lockedUntilEpochMillis = null,
                error = null,
                info = null,
            )
        }
    }

    fun onAppBackgrounded(nowMillis: Long) {
        backgroundedAtMillis = if (_state.value.pinEnabled) nowMillis else null
    }

    fun onAppForegrounded(nowMillis: Long) {
        val backgroundedAt = backgroundedAtMillis
        backgroundedAtMillis = null
        val current = _state.value
        if (!current.pinEnabled || current.needsNewPin) return
        if (!AppLockPolicy.shouldLockAfterBackground(nowMillis, backgroundedAt)) return
        _state.update {
            it.copy(
                locked = true,
                failedAttemptsLeft = null,
                lockedUntilEpochMillis = null,
                error = null,
                info = null,
            )
        }
        refreshRecoveryMethod()
    }

    fun lockNow() {
        val current = _state.value
        if (!current.pinEnabled) return
        backgroundedAtMillis = null
        _state.update {
            it.copy(
                locked = true,
                failedAttemptsLeft = null,
                lockedUntilEpochMillis = null,
                error = null,
                info = null,
            )
        }
        refreshRecoveryMethod()
    }

    fun refreshRecoveryMethod() {
        viewModelScope.launch {
            val method = loadRecoveryMethod()
            _state.update { it.copy(recoveryMethod = method) }
        }
    }

    fun recoverWithGoogle(session: DriveSession) {
        if (!actionInFlight.compareAndSet(false, true)) return
        viewModelScope.launch {
            try {
                val ok = try {
                    recoveryManager.recoverWithGoogleSession(session)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    false
                }
                if (ok) {
                    applyRecoverySuccess()
                } else {
                    _state.update {
                        it.copy(
                            error = UiTextKey.WRONG_GOOGLE_ACCOUNT,
                            info = null,
                        )
                    }
                }
            } finally {
                actionInFlight.set(false)
            }
        }
    }

    fun recoverWithDevice(verify: suspend () -> Boolean) {
        if (!actionInFlight.compareAndSet(false, true)) return
        viewModelScope.launch {
            try {
                var verified = false
                val ok = try {
                    recoveryManager.recoverWithDeviceCredential {
                        val result = verify()
                        verified = result
                        result
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    false
                }
                if (ok) {
                    applyRecoverySuccess()
                } else if (verified) {
                    _state.update {
                        it.copy(error = UiTextKey.PIN_RECOVERY_FAILED, info = null)
                    }
                }
            } finally {
                actionInFlight.set(false)
            }
        }
    }

    fun setNewPinAfterRecovery(pin: CharArray, confirm: CharArray) {
        if (!_state.value.needsNewPin) {
            pin.fill('\u0000')
            confirm.fill('\u0000')
            return
        }
        if (!actionInFlight.compareAndSet(false, true)) {
            pin.fill('\u0000')
            confirm.fill('\u0000')
            return
        }
        viewModelScope.launch {
            try {
                if (!PinManager.isValidPin(pin) || !PinManager.isValidPin(confirm)) {
                    _state.update {
                        it.copy(error = UiTextKey.PIN_INVALID_FORMAT, info = null)
                    }
                    return@launch
                }
                if (!pin.contentEquals(confirm)) {
                    _state.update {
                        it.copy(error = UiTextKey.PIN_MISMATCH, info = null)
                    }
                    return@launch
                }
                try {
                    pinManager.setPin(pin)
                    _state.update {
                        it.copy(
                            needsNewPin = false,
                            pinEnabled = true,
                            locked = false,
                            failedAttemptsLeft = null,
                            lockedUntilEpochMillis = null,
                            error = null,
                            info = UiTextKey.PIN_SAVED,
                        )
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: InvalidPinException) {
                    _state.update {
                        it.copy(error = UiTextKey.PIN_INVALID_FORMAT, info = null)
                    }
                } catch (_: LocalKeyUnavailableException) {
                    _state.update {
                        it.copy(error = UiTextKey.LOCAL_DATA_ERROR_TITLE, info = null)
                    }
                } catch (_: Exception) {
                    _state.update {
                        it.copy(error = UiTextKey.SOMETHING_WENT_WRONG, info = null)
                    }
                }
            } finally {
                pin.fill('\u0000')
                confirm.fill('\u0000')
                actionInFlight.set(false)
            }
        }
    }

    fun skipNewPinAfterRecovery() {
        if (!_state.value.needsNewPin) return
        _state.update {
            it.copy(
                needsNewPin = false,
                pinEnabled = false,
                locked = false,
                failedAttemptsLeft = null,
                lockedUntilEpochMillis = null,
                error = null,
                info = UiTextKey.PIN_TURNED_OFF,
            )
        }
    }

    fun consumeMessage() {
        _state.update { it.copy(error = null, info = null) }
    }

    private suspend fun applyRecoverySuccess() {
        val method = loadRecoveryMethod()
        backgroundedAtMillis = null
        _state.update {
            it.copy(
                locked = false,
                pinEnabled = false,
                needsNewPin = true,
                failedAttemptsLeft = null,
                lockedUntilEpochMillis = null,
                recoveryMethod = method,
                error = null,
                info = UiTextKey.PIN_RECOVERY_CLEARED,
            )
        }
    }

    private suspend fun loadRecoveryMethod(): RecoveryMethod = try {
        recoveryManager.availableMethod()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        RecoveryMethod.None
    }
}
