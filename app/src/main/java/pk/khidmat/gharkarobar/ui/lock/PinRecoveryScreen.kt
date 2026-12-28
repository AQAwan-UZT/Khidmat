package pk.khidmat.gharkarobar.ui.lock

import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import pk.khidmat.gharkarobar.LocalAppContainer
import pk.khidmat.gharkarobar.data.drive.GoogleAuthorizationStart
import pk.khidmat.gharkarobar.data.security.RecoveryMethod
import pk.khidmat.gharkarobar.ui.components.PrimaryButton
import pk.khidmat.gharkarobar.ui.components.SecondaryButton
import pk.khidmat.gharkarobar.ui.i18n.UiTextKey
import pk.khidmat.gharkarobar.ui.theme.LocalStrings

@Composable
fun PinRecoveryScreen(
    viewModel: AppLockViewModel,
    onCancel: () -> Unit,
) {
    val strings = LocalStrings.current
    val state by viewModel.state.collectAsState()
    val context = LocalContext.current
    val container = LocalAppContainer.current
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) { viewModel.refreshRecoveryMethod() }

    var busy by remember { mutableStateOf(false) }
    var localError by remember { mutableStateOf(false) }
    var pendingDevice by remember { mutableStateOf<CompletableDeferred<Boolean>?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            pendingDevice?.complete(false)
            pendingDevice = null
        }
    }

    val googleLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            scope.launch {
                val session = try {
                    withContext(Dispatchers.IO) {
                        container.googleDriveAuth.completeAuthorization(result.data)
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    null
                }
                if (session != null) {
                    viewModel.recoverWithGoogle(session)
                } else {
                    localError = true
                }
                busy = false
            }
        } else {
            busy = false
        }
    }

    val deviceLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val deferred = pendingDevice
        pendingDevice = null
        busy = false
        deferred?.complete(result.resultCode == Activity.RESULT_OK)
    }

    val startGoogleRecovery: () -> Unit = {
        if (!busy) {
            busy = true
            localError = false
            scope.launch {
                val start = try {
                    withContext(Dispatchers.IO) {
                        container.googleDriveAuth.beginAuthorization(context)
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    null
                }
                when (start) {
                    is GoogleAuthorizationStart.Session -> {
                        viewModel.recoverWithGoogle(start.session)
                        busy = false
                    }

                    is GoogleAuthorizationStart.Resolution -> {
                        try {
                            googleLauncher.launch(start.request)
                        } catch (_: Exception) {
                            localError = true
                            busy = false
                        }
                    }

                    null -> {
                        localError = true
                        busy = false
                    }
                }
            }
        }
    }

    val startDeviceRecovery: () -> Unit = {
        if (!busy) {
            localError = false
            val intent = deviceCredentialIntent(context)
            if (intent == null) {
                localError = true
            } else {
                busy = true
                val deferred = CompletableDeferred<Boolean>()
                pendingDevice = deferred
                try {
                    deviceLauncher.launch(intent)
                    viewModel.recoverWithDevice { deferred.await() }
                } catch (_: Exception) {
                    pendingDevice = null
                    busy = false
                    localError = true
                    deferred.complete(false)
                }
            }
        }
    }

    val cancel: () -> Unit = {
        viewModel.consumeMessage()
        onCancel()
    }

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(modifier = Modifier.fillMaxWidth()) {
                TextButton(onClick = cancel) {
                    Text(strings[UiTextKey.BACK])
                }
                Text(
                    text = strings[UiTextKey.PIN_FORGOT],
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.padding(start = 8.dp),
                )
            }

            val errorKey = when {
                localError -> UiTextKey.PIN_RECOVERY_FAILED
                else -> state.error
            }
            if (errorKey != null) {
                Text(
                    text = strings[errorKey],
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }

            when (state.recoveryMethod) {
                RecoveryMethod.Google -> {
                    Text(
                        text = strings[UiTextKey.PIN_GOOGLE_NOTE],
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    PrimaryButton(
                        text = strings[UiTextKey.PIN_VERIFY_GOOGLE],
                        onClick = startGoogleRecovery,
                        enabled = !busy,
                    )
                }

                RecoveryMethod.DeviceLock -> {
                    PrimaryButton(
                        text = strings[UiTextKey.PIN_VERIFY_DEVICE],
                        onClick = startDeviceRecovery,
                        enabled = !busy,
                    )
                }

                RecoveryMethod.None -> {
                    Text(
                        text = strings[UiTextKey.PIN_RECOVERY_NONE_GUIDANCE],
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }

            SecondaryButton(
                text = strings[UiTextKey.CANCEL],
                onClick = cancel,
            )
        }
    }
}
