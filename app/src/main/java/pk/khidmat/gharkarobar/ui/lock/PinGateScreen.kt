package pk.khidmat.gharkarobar.ui.lock

import android.content.Context
import android.content.ContextWrapper
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import kotlinx.coroutines.delay
import pk.khidmat.gharkarobar.ui.components.PrimaryButton
import pk.khidmat.gharkarobar.ui.components.SecondaryButton
import pk.khidmat.gharkarobar.ui.i18n.UiTextKey
import pk.khidmat.gharkarobar.ui.theme.LocalStrings

@Composable
fun PinGateScreen(viewModel: AppLockViewModel) {
    val strings = LocalStrings.current
    val state by viewModel.state.collectAsState()
    val context = LocalContext.current
    LaunchedEffect(viewModel) { viewModel.start() }

    var entered by rememberSaveable { mutableStateOf("") }
    var showRecovery by rememberSaveable { mutableStateOf(false) }
    var biometricMessage by remember { mutableStateOf<UiTextKey?>(null) }

    LaunchedEffect(state.needsNewPin) {
        if (state.needsNewPin) showRecovery = false
    }

    when {
        state.loading -> {
            Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = strings[UiTextKey.LOADING],
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }

        state.needsNewPin -> SetNewPinAfterRecovery(
            state = state,
            onSave = { pin, confirm ->
                viewModel.setNewPinAfterRecovery(pin, confirm)
            },
            onSkip = viewModel::skipNewPinAfterRecovery,
        )

        showRecovery -> PinRecoveryScreen(
            viewModel = viewModel,
            onCancel = {
                biometricMessage = null
                showRecovery = false
            },
        )

        else -> {
            val biometricAvailable = remember(context) { isBiometricAvailable(context) }
            val remainingSeconds = rememberLockoutRemainingSeconds(state.lockedUntilEpochMillis)
            val lockedOut = state.lockedUntilEpochMillis != null && remainingSeconds > 0L
            val messageText = formatPinMessage(
                strings = strings,
                errorKey = state.error,
                attemptsLeft = state.failedAttemptsLeft,
                remainingSeconds = remainingSeconds,
            ) ?: state.info?.let { strings[it] }
                ?: biometricMessage?.let { strings[it] }

            val submit = {
                if (!lockedOut && entered.length in 4..6 && !state.loading) {
                    val pin = entered.toCharArray()
                    entered = ""
                    biometricMessage = null
                    viewModel.unlock(pin, System.currentTimeMillis())
                }
            }

            Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 24.dp, vertical = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = strings[UiTextKey.PIN_ENTER_TITLE],
                        style = MaterialTheme.typography.headlineSmall,
                    )
                    PinDots(entered = entered.length)
                    if (messageText != null) {
                        Text(
                            text = messageText,
                            color = if (state.error != null || biometricMessage != null) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.primary
                            },
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    Keypad(
                        strings = strings,
                        enabled = !lockedOut,
                        okEnabled = !lockedOut && entered.length in 4..6,
                        onDigit = { digit ->
                            if (entered.length < 6) entered += digit
                            biometricMessage = null
                        },
                        onBackspace = {
                            entered = entered.dropLast(1)
                            biometricMessage = null
                        },
                        onOk = submit,
                        onUseBiometric = {
                            biometricMessage = null
                            launchBiometricPrompt(
                                context = context,
                                title = strings[UiTextKey.PIN_BIOMETRIC_TITLE],
                                negativeText = strings[UiTextKey.PIN_USE_PIN],
                                onSuccess = { viewModel.onBiometricUnlocked() },
                                onError = {
                                    biometricMessage = UiTextKey.PIN_BIOMETRIC_FAILED
                                },
                            )
                        },
                        biometricAvailable = biometricAvailable,
                        biometricEnabled = !lockedOut,
                        biometricLabel = strings[UiTextKey.PIN_USE_BIOMETRIC],
                    )
                    TextButton(onClick = { showRecovery = true }) {
                        Text(strings[UiTextKey.PIN_FORGOT])
                    }
                    Spacer(Modifier.height(4.dp))
                }
            }
        }
    }
}

@Composable
private fun PinDots(entered: Int, modifier: Modifier = Modifier) {
    val slots = maxOf(4, entered)
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(slots) { index ->
            val filled = index < entered
            Box(
                modifier = Modifier
                    .size(16.dp)
                    .clip(CircleShape)
                    .background(
                        if (filled) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.surface
                        }
                    )
                    .border(2.dp, MaterialTheme.colorScheme.primary, CircleShape)
            )
        }
    }
}

@Composable
private fun Keypad(
    strings: pk.khidmat.gharkarobar.ui.i18n.UiStrings,
    enabled: Boolean,
    okEnabled: Boolean,
    onDigit: (String) -> Unit,
    onBackspace: () -> Unit,
    onOk: () -> Unit,
    onUseBiometric: () -> Unit,
    biometricAvailable: Boolean,
    biometricEnabled: Boolean,
    biometricLabel: String,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        val rows = listOf(
            listOf("1", "2", "3"),
            listOf("4", "5", "6"),
            listOf("7", "8", "9"),
        )
        rows.forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                row.forEach { digit ->
                    DigitButton(
                        digit = digit,
                        enabled = enabled,
                        onClick = { onDigit(digit) },
                    )
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            OutlinedButton(
                onClick = onBackspace,
                enabled = enabled,
                modifier = Modifier
                    .weight(1f)
                    .height(60.dp),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Backspace,
                    contentDescription = strings[UiTextKey.DELETE],
                )
            }
            DigitButton(
                digit = "0",
                enabled = enabled,
                onClick = { onDigit("0") },
            )
            Button(
                onClick = onOk,
                enabled = okEnabled,
                modifier = Modifier
                    .weight(1f)
                    .height(60.dp),
            ) {
                Text(strings[UiTextKey.OK])
            }
        }
        if (biometricAvailable) {
            SecondaryButton(
                text = biometricLabel,
                onClick = onUseBiometric,
                enabled = biometricEnabled,
            )
        }
    }
}

@Composable
private fun RowScope.DigitButton(
    digit: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier
            .weight(1f)
            .height(60.dp),
    ) {
        Text(
            text = digit,
            style = MaterialTheme.typography.titleLarge,
        )
    }
}

@Composable
private fun SetNewPinAfterRecovery(
    state: AppLockUiState,
    onSave: (CharArray, CharArray) -> Unit,
    onSkip: () -> Unit,
) {
    val strings = LocalStrings.current
    var newPin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }
    val messageText = formatPinMessage(
        strings = strings,
        errorKey = state.error,
        attemptsLeft = state.failedAttemptsLeft,
        remainingSeconds = 0L,
    ) ?: state.info?.let { strings[it] }

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = strings[UiTextKey.PIN_NEW_TITLE],
                style = MaterialTheme.typography.headlineSmall,
            )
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
            Text(
                text = strings[UiTextKey.PIN_HELP],
                style = MaterialTheme.typography.bodySmall,
            )
            OutlinedTextField(
                value = newPin,
                onValueChange = { input ->
                    if (input.length <= 6 && input.all { it in '0'..'9' }) newPin = input
                },
                label = { Text(strings[UiTextKey.PIN_NEW]) },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = confirmPin,
                onValueChange = { input ->
                    if (input.length <= 6 && input.all { it in '0'..'9' }) confirmPin = input
                },
                label = { Text(strings[UiTextKey.PIN_CONFIRM]) },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                modifier = Modifier.fillMaxWidth(),
            )
            PrimaryButton(
                text = strings[UiTextKey.PIN_SAVE_BUTTON],
                enabled = newPin.length in 4..6 && confirmPin.length in 4..6,
                onClick = {
                    val pin = newPin.toCharArray()
                    val confirm = confirmPin.toCharArray()
                    newPin = ""
                    confirmPin = ""
                    onSave(pin, confirm)
                },
            )
            SecondaryButton(
                text = strings[UiTextKey.PIN_SKIP],
                onClick = onSkip,
            )
        }
    }
}

private fun launchBiometricPrompt(
    context: Context,
    title: String,
    negativeText: String,
    onSuccess: () -> Unit,
    onError: () -> Unit,
) {
    val activity = context.findFragmentActivity() ?: return
    val callback = object : BiometricPrompt.AuthenticationCallback() {
        override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
            onSuccess()
        }

        override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
            if (errorCode != BiometricPrompt.ERROR_NEGATIVE_BUTTON &&
                errorCode != BiometricPrompt.ERROR_USER_CANCELED &&
                errorCode != BiometricPrompt.ERROR_CANCELED
            ) {
                onError()
            }
        }
    }
    val prompt = BiometricPrompt(activity, ContextCompat.getMainExecutor(activity), callback)
    val info = BiometricPrompt.PromptInfo.Builder()
        .setTitle(title)
        .setNegativeButtonText(negativeText)
        .setAllowedAuthenticators(
            BiometricManager.Authenticators.BIOMETRIC_STRONG or
                BiometricManager.Authenticators.BIOMETRIC_WEAK
        )
        .setConfirmationRequired(false)
        .build()
    prompt.authenticate(info)
}

private fun Context.findFragmentActivity(): FragmentActivity? {
    var current: Context? = this
    while (current != null) {
        if (current is FragmentActivity) return current
        current = (current as? ContextWrapper)?.baseContext
    }
    return null
}

@Composable
fun rememberLockoutRemainingSeconds(untilMillis: Long?): Long {
    var remaining by remember(untilMillis) {
        mutableLongStateOf(lockoutSecondsRemaining(untilMillis))
    }
    LaunchedEffect(untilMillis) {
        if (untilMillis == null) {
            remaining = 0L
            return@LaunchedEffect
        }
        while (true) {
            remaining = lockoutSecondsRemaining(untilMillis)
            if (remaining <= 0L) break
            delay(250L)
        }
    }
    return remaining
}

private fun lockoutSecondsRemaining(untilMillis: Long?): Long {
    if (untilMillis == null) return 0L
    val delta = untilMillis - System.currentTimeMillis()
    return if (delta <= 0L) 0L else (delta + 999L) / 1000L
}
