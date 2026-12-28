package pk.khidmat.gharkarobar.ui.lock

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import java.time.Clock
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import pk.khidmat.gharkarobar.LocalAppContainer
import pk.khidmat.gharkarobar.data.security.InvalidPinException
import pk.khidmat.gharkarobar.data.security.LocalKeyUnavailableException
import pk.khidmat.gharkarobar.data.security.PinManager
import pk.khidmat.gharkarobar.data.security.PinVerificationResult
import pk.khidmat.gharkarobar.domain.time.DateRanges
import pk.khidmat.gharkarobar.ui.components.PrimaryButton
import pk.khidmat.gharkarobar.ui.components.SecondaryButton
import pk.khidmat.gharkarobar.ui.i18n.UiTextKey
import pk.khidmat.gharkarobar.ui.theme.LocalStrings

enum class PinSettingsStage {
    LOADING,
    OFF,
    ON,
    VERIFY_CHANGE,
    VERIFY_TURN_OFF,
    SET_NEW_PIN,
}

data class PinSettingsUiState(
    val loading: Boolean = true,
    val pinEnabled: Boolean = false,
    val stage: PinSettingsStage = PinSettingsStage.LOADING,
    val biometricAvailable: Boolean = false,
    val busy: Boolean = false,
    val failedAttemptsLeft: Int? = null,
    val lockedUntilEpochMillis: Long? = null,
    val error: UiTextKey? = null,
    val info: UiTextKey? = null,
)

class PinSettingsViewModel(
    private val pinManager: PinManager,
    biometricAvailable: Boolean = false,
    private val clock: Clock = Clock.system(DateRanges.KARACHI),
) : ViewModel() {

    private val _state = MutableStateFlow(PinSettingsUiState(biometricAvailable = biometricAvailable))
    val state: StateFlow<PinSettingsUiState> = _state.asStateFlow()

    private val actionInFlight = AtomicBoolean(false)
    private var started = false

    fun start() {
        if (started) return
        started = true
        viewModelScope.launch {
            try {
                val hasPin = pinManager.hasPin()
                _state.update {
                    it.copy(
                        loading = false,
                        pinEnabled = hasPin,
                        stage = if (hasPin) PinSettingsStage.ON else PinSettingsStage.OFF,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: LocalKeyUnavailableException) {
                _state.update {
                    it.copy(
                        loading = false,
                        pinEnabled = true,
                        stage = PinSettingsStage.ON,
                        error = UiTextKey.LOCAL_DATA_ERROR_TITLE,
                    )
                }
            } catch (_: Exception) {
                _state.update {
                    it.copy(
                        loading = false,
                        stage = PinSettingsStage.OFF,
                        error = UiTextKey.SOMETHING_WENT_WRONG,
                    )
                }
            }
        }
    }

    fun enablePin(pin: CharArray, confirm: CharArray) {
        if (_state.value.stage != PinSettingsStage.OFF || !beginAction()) {
            pin.fill('\u0000')
            confirm.fill('\u0000')
            return
        }
        _state.update {
            it.copy(
                busy = true,
                error = null,
                info = null,
                failedAttemptsLeft = null,
                lockedUntilEpochMillis = null,
            )
        }
        viewModelScope.launch {
            try {
                if (!PinManager.isValidPin(pin) || !PinManager.isValidPin(confirm)) {
                    _state.update { it.copy(error = UiTextKey.PIN_INVALID_FORMAT) }
                    return@launch
                }
                if (!pin.contentEquals(confirm)) {
                    _state.update { it.copy(error = UiTextKey.PIN_MISMATCH) }
                    return@launch
                }
                try {
                    pinManager.setPin(pin)
                    _state.update {
                        it.copy(
                            pinEnabled = true,
                            stage = PinSettingsStage.ON,
                            error = null,
                            info = UiTextKey.PIN_SAVED,
                        )
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: InvalidPinException) {
                    _state.update { it.copy(error = UiTextKey.PIN_INVALID_FORMAT) }
                } catch (_: LocalKeyUnavailableException) {
                    _state.update { it.copy(error = UiTextKey.LOCAL_DATA_ERROR_TITLE) }
                } catch (_: Exception) {
                    _state.update { it.copy(error = UiTextKey.SOMETHING_WENT_WRONG) }
                }
            } finally {
                pin.fill('\u0000')
                confirm.fill('\u0000')
                endAction()
            }
        }
    }

    fun beginChangePin() {
        if (_state.value.busy || !_state.value.pinEnabled) return
        if (_state.value.stage != PinSettingsStage.ON) return
        _state.update {
            it.copy(
                stage = PinSettingsStage.VERIFY_CHANGE,
                error = null,
                info = null,
                failedAttemptsLeft = null,
                lockedUntilEpochMillis = null,
            )
        }
    }

    fun beginTurnOffPin() {
        if (_state.value.busy || !_state.value.pinEnabled) return
        if (_state.value.stage != PinSettingsStage.ON) return
        _state.update {
            it.copy(
                stage = PinSettingsStage.VERIFY_TURN_OFF,
                error = null,
                info = null,
                failedAttemptsLeft = null,
                lockedUntilEpochMillis = null,
            )
        }
    }

    fun submitCurrentPin(pin: CharArray, nowMillis: Long = clock.millis()) {
        val stage = _state.value.stage
        if (stage != PinSettingsStage.VERIFY_CHANGE && stage != PinSettingsStage.VERIFY_TURN_OFF) {
            pin.fill('\u0000')
            return
        }
        if (!beginAction()) {
            pin.fill('\u0000')
            return
        }
        val turnOff = stage == PinSettingsStage.VERIFY_TURN_OFF
        _state.update { it.copy(busy = true, error = null, info = null) }
        viewModelScope.launch {
            try {
                val result = try {
                    pinManager.verify(pin, nowMillis)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: LocalKeyUnavailableException) {
                    _state.update { it.copy(error = UiTextKey.LOCAL_DATA_ERROR_TITLE) }
                    return@launch
                } catch (_: Exception) {
                    _state.update { it.copy(error = UiTextKey.SOMETHING_WENT_WRONG) }
                    return@launch
                }
                when (result) {
                    is PinVerificationResult.Success -> {
                        if (turnOff) {
                            try {
                                pinManager.clearPin()
                                _state.update {
                                    it.copy(
                                        pinEnabled = false,
                                        stage = PinSettingsStage.OFF,
                                        error = null,
                                        failedAttemptsLeft = null,
                                        lockedUntilEpochMillis = null,
                                        info = UiTextKey.PIN_TURNED_OFF,
                                    )
                                }
                            } catch (e: CancellationException) {
                                throw e
                            } catch (_: LocalKeyUnavailableException) {
                                _state.update { it.copy(error = UiTextKey.LOCAL_DATA_ERROR_TITLE) }
                            } catch (_: Exception) {
                                _state.update { it.copy(error = UiTextKey.SOMETHING_WENT_WRONG) }
                            }
                        } else {
                            _state.update {
                                it.copy(
                                    stage = PinSettingsStage.SET_NEW_PIN,
                                    error = null,
                                    failedAttemptsLeft = null,
                                    lockedUntilEpochMillis = null,
                                    info = null,
                                )
                            }
                        }
                    }
                    is PinVerificationResult.Wrong -> _state.update {
                        it.copy(
                            error = UiTextKey.PIN_WRONG_ATTEMPTS,
                            failedAttemptsLeft = result.attemptsLeft,
                            lockedUntilEpochMillis = null,
                            info = null,
                        )
                    }
                    is PinVerificationResult.Locked -> _state.update {
                        it.copy(
                            error = UiTextKey.PIN_LOCKED_COUNTDOWN,
                            failedAttemptsLeft = null,
                            lockedUntilEpochMillis = result.untilEpochMillis,
                            info = null,
                        )
                    }
                    is PinVerificationResult.NotSet -> _state.update {
                        it.copy(
                            pinEnabled = false,
                            stage = PinSettingsStage.OFF,
                            error = null,
                            failedAttemptsLeft = null,
                            lockedUntilEpochMillis = null,
                            info = UiTextKey.PIN_STATUS_OFF,
                        )
                    }
                }
            } finally {
                pin.fill('\u0000')
                endAction()
            }
        }
    }

    fun changePin(newPin: CharArray, confirm: CharArray) {
        if (_state.value.stage != PinSettingsStage.SET_NEW_PIN || !beginAction()) {
            newPin.fill('\u0000')
            confirm.fill('\u0000')
            return
        }
        _state.update { it.copy(busy = true, error = null, info = null) }
        viewModelScope.launch {
            try {
                if (!PinManager.isValidPin(newPin) || !PinManager.isValidPin(confirm)) {
                    _state.update { it.copy(error = UiTextKey.PIN_INVALID_FORMAT) }
                    return@launch
                }
                if (!newPin.contentEquals(confirm)) {
                    _state.update { it.copy(error = UiTextKey.PIN_MISMATCH) }
                    return@launch
                }
                try {
                    pinManager.setPin(newPin)
                    _state.update {
                        it.copy(
                            pinEnabled = true,
                            stage = PinSettingsStage.ON,
                            error = null,
                            failedAttemptsLeft = null,
                            lockedUntilEpochMillis = null,
                            info = UiTextKey.PIN_SAVED,
                        )
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: InvalidPinException) {
                    _state.update { it.copy(error = UiTextKey.PIN_INVALID_FORMAT) }
                } catch (_: LocalKeyUnavailableException) {
                    _state.update { it.copy(error = UiTextKey.LOCAL_DATA_ERROR_TITLE) }
                } catch (_: Exception) {
                    _state.update { it.copy(error = UiTextKey.SOMETHING_WENT_WRONG) }
                }
            } finally {
                newPin.fill('\u0000')
                confirm.fill('\u0000')
                endAction()
            }
        }
    }

    fun cancelVerification() {
        if (_state.value.busy) return
        val state = _state.value
        if (state.stage != PinSettingsStage.VERIFY_CHANGE &&
            state.stage != PinSettingsStage.VERIFY_TURN_OFF &&
            state.stage != PinSettingsStage.SET_NEW_PIN
        ) {
            return
        }
        _state.update {
            it.copy(
                stage = if (it.pinEnabled) PinSettingsStage.ON else PinSettingsStage.OFF,
                error = null,
                info = null,
                failedAttemptsLeft = null,
                lockedUntilEpochMillis = null,
            )
        }
    }

    fun consumeMessage() {
        _state.update { it.copy(error = null, info = null) }
    }

    private fun beginAction(): Boolean = actionInFlight.compareAndSet(false, true)

    private fun endAction() {
        actionInFlight.set(false)
        _state.update { it.copy(busy = false) }
    }
}

@Composable
fun rememberPinSettingsViewModel(): PinSettingsViewModel {
    val container = LocalAppContainer.current
    val context = LocalContext.current
    val factory = remember(container, context) {
        viewModelFactory {
            initializer {
                PinSettingsViewModel(
                    pinManager = container.pinManager,
                    biometricAvailable = isBiometricAvailable(context),
                )
            }
        }
    }
    return viewModel(key = "pin_settings", factory = factory)
}

@Composable
fun PinSettingsScreen(
    viewModel: PinSettingsViewModel,
    onBack: () -> Unit,
    onPinStateChanged: () -> Unit = {},
) {
    val strings = LocalStrings.current
    val state by viewModel.state.collectAsState()
    LaunchedEffect(viewModel) { viewModel.start() }
    LaunchedEffect(state.loading, state.pinEnabled, state.info) {
        if (!state.loading) onPinStateChanged()
    }

    var currentPin by remember { mutableStateOf("") }
    var newPin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }
    LaunchedEffect(state.stage) {
        currentPin = ""
        newPin = ""
        confirmPin = ""
    }

    val remainingSeconds = rememberLockoutRemainingSeconds(state.lockedUntilEpochMillis)
    val lockedOut = state.lockedUntilEpochMillis != null && remainingSeconds > 0L

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(modifier = Modifier.fillMaxWidth()) {
                TextButton(onClick = onBack) {
                    Text(strings[UiTextKey.BACK])
                }
                Text(
                    text = strings[UiTextKey.APP_PIN],
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.padding(start = 8.dp),
                )
            }

            val messageText = formatPinMessage(strings, state.error, state.failedAttemptsLeft, remainingSeconds)
                ?: state.info?.let { strings[it] }
            if (messageText != null) {
                Text(
                    text = messageText,
                    color = if (state.error != null) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.primary
                    },
                    style = MaterialTheme.typography.bodyMedium,
                )
            }

            when (state.stage) {
                PinSettingsStage.LOADING -> Text(
                    text = strings[UiTextKey.LOADING],
                    style = MaterialTheme.typography.bodyMedium,
                )

                PinSettingsStage.OFF -> {
                    Text(
                        text = strings[UiTextKey.PIN_SETTINGS_EXPLANATION],
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        text = strings[
                            if (state.biometricAvailable) {
                                UiTextKey.PIN_BIOMETRIC_AVAILABLE
                            } else {
                                UiTextKey.PIN_BIOMETRIC_UNAVAILABLE
                            }
                        ],
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        text = strings[UiTextKey.PIN_HELP],
                        style = MaterialTheme.typography.bodySmall,
                    )
                    PinField(
                        value = newPin,
                        onValueChange = { newPin = it },
                        label = strings[UiTextKey.PIN_NEW],
                        enabled = !state.busy,
                    )
                    PinField(
                        value = confirmPin,
                        onValueChange = { confirmPin = it },
                        label = strings[UiTextKey.PIN_CONFIRM],
                        enabled = !state.busy,
                    )
                    PrimaryButton(
                        text = strings[UiTextKey.PIN_ENABLE_BUTTON],
                        enabled = !state.busy &&
                            newPin.length in 4..6 &&
                            confirmPin.length in 4..6,
                        onClick = {
                            val pin = newPin.toCharArray()
                            val confirm = confirmPin.toCharArray()
                            newPin = ""
                            confirmPin = ""
                            viewModel.enablePin(pin, confirm)
                        },
                    )
                }

                PinSettingsStage.ON -> {
                    Text(
                        text = strings[UiTextKey.PIN_STATUS_ON],
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        text = strings[
                            if (state.biometricAvailable) {
                                UiTextKey.PIN_BIOMETRIC_AVAILABLE
                            } else {
                                UiTextKey.PIN_BIOMETRIC_UNAVAILABLE
                            }
                        ],
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    PrimaryButton(
                        text = strings[UiTextKey.PIN_CHANGE_BUTTON],
                        enabled = !state.busy,
                        onClick = viewModel::beginChangePin,
                    )
                    SecondaryButton(
                        text = strings[UiTextKey.PIN_TURN_OFF_BUTTON],
                        enabled = !state.busy,
                        onClick = viewModel::beginTurnOffPin,
                    )
                }

                PinSettingsStage.VERIFY_CHANGE,
                PinSettingsStage.VERIFY_TURN_OFF,
                -> {
                    Text(
                        text = strings[
                            if (state.stage == PinSettingsStage.VERIFY_CHANGE) {
                                UiTextKey.PIN_CHANGE_CURRENT_PROMPT
                            } else {
                                UiTextKey.PIN_TURN_OFF_CURRENT_PROMPT
                            }
                        ],
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    PinField(
                        value = currentPin,
                        onValueChange = { currentPin = it },
                        label = strings[UiTextKey.PIN_CURRENT],
                        enabled = !state.busy && !lockedOut,
                    )
                    PrimaryButton(
                        text = strings[UiTextKey.CONTINUE],
                        enabled = !state.busy && !lockedOut && currentPin.length in 4..6,
                        onClick = {
                            val pin = currentPin.toCharArray()
                            currentPin = ""
                            viewModel.submitCurrentPin(pin)
                        },
                    )
                    SecondaryButton(
                        text = strings[UiTextKey.CANCEL],
                        enabled = !state.busy,
                        onClick = viewModel::cancelVerification,
                    )
                }

                PinSettingsStage.SET_NEW_PIN -> {
                    Text(
                        text = strings[UiTextKey.PIN_NEW_TITLE],
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        text = strings[UiTextKey.PIN_HELP],
                        style = MaterialTheme.typography.bodySmall,
                    )
                    PinField(
                        value = newPin,
                        onValueChange = { newPin = it },
                        label = strings[UiTextKey.PIN_NEW],
                        enabled = !state.busy,
                    )
                    PinField(
                        value = confirmPin,
                        onValueChange = { confirmPin = it },
                        label = strings[UiTextKey.PIN_CONFIRM],
                        enabled = !state.busy,
                    )
                    PrimaryButton(
                        text = strings[UiTextKey.PIN_SAVE_BUTTON],
                        enabled = !state.busy &&
                            newPin.length in 4..6 &&
                            confirmPin.length in 4..6,
                        onClick = {
                            val newValue = newPin.toCharArray()
                            val confirmValue = confirmPin.toCharArray()
                            newPin = ""
                            confirmPin = ""
                            viewModel.changePin(newValue, confirmValue)
                        },
                    )
                    SecondaryButton(
                        text = strings[UiTextKey.CANCEL],
                        enabled = !state.busy,
                        onClick = viewModel::cancelVerification,
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun PinField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    enabled: Boolean,
) {
    OutlinedTextField(
        value = value,
        onValueChange = { input ->
            if (input.length <= 6 && input.all { it in '0'..'9' }) onValueChange(input)
        },
        label = { Text(label) },
        singleLine = true,
        enabled = enabled,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
        modifier = Modifier.fillMaxWidth(),
    )
}

internal fun formatPinMessage(
    strings: pk.khidmat.gharkarobar.ui.i18n.UiStrings,
    errorKey: UiTextKey?,
    attemptsLeft: Int?,
    remainingSeconds: Long,
): String? {
    if (errorKey == null) return null
    return when (errorKey) {
        UiTextKey.PIN_WRONG_ATTEMPTS -> attemptsLeft?.let {
            String.format(Locale.US, strings[errorKey], it)
        } ?: strings[errorKey]
        UiTextKey.PIN_LOCKED_COUNTDOWN ->
            if (remainingSeconds > 0L) {
                String.format(Locale.US, strings[errorKey], remainingSeconds)
            } else {
                null
            }
        else -> strings[errorKey]
    }
}
