package pk.khidmat.gharkarobar

import android.os.Bundle
import android.util.Log
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import pk.khidmat.gharkarobar.data.security.LocalKeyUnavailableException
import pk.khidmat.gharkarobar.domain.model.UserMode
import pk.khidmat.gharkarobar.ui.i18n.UiTextKey
import pk.khidmat.gharkarobar.ui.lock.AppLockViewModel
import pk.khidmat.gharkarobar.ui.lock.PinGateScreen
import pk.khidmat.gharkarobar.ui.onboarding.OnboardingScreen
import pk.khidmat.gharkarobar.ui.shell.MainShell
import pk.khidmat.gharkarobar.ui.shell.shellConfig
import pk.khidmat.gharkarobar.ui.theme.KhidmatTheme
import pk.khidmat.gharkarobar.ui.theme.LocalStrings

class MainActivity : FragmentActivity() {
    private var containerReady = false

    private val appLockViewModel: AppLockViewModel by viewModels {
        val container = (application as KhidmatApp).container
        viewModelFactory {
            initializer {
                AppLockViewModel(
                    pinManager = container.pinManager,
                    recoveryManager = container.pinRecoveryManager,
                    settings = container.settings,
                )
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = application as KhidmatApp
        val containerResult = runCatching { app.container }
        containerReady = containerResult.isSuccess
        containerResult.getOrNull()?.let { container ->
            lifecycleScope.launch {
                try {
                    container.billReminderScheduler.rescheduleAll()
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Exception) {
                    Log.w(TAG, "Bill reminder reschedule failed", error)
                }
            }
        }

        setContent {
            val container = containerResult.getOrNull()
            val keyError = containerResult.exceptionOrNull() as? LocalKeyUnavailableException
                ?: (containerResult.exceptionOrNull()?.cause as? LocalKeyUnavailableException)

            if (container == null) {
                KhidmatTheme {
                    LocalKeyErrorScreen()
                }
                return@setContent
            }

            if (keyError != null) {
                KhidmatTheme {
                    LocalKeyErrorScreen()
                }
                return@setContent
            }

            val lockViewModel = appLockViewModel
            val lockState by lockViewModel.state.collectAsState()
            LaunchedEffect(lockViewModel) { lockViewModel.start() }

            val settings by container.settings.settings.collectAsState(initial = null)
            val current = settings
            val language = current?.language ?: pk.khidmat.gharkarobar.domain.model.AppLanguage.ENGLISH
            var onboardingRestoreOpen by remember { mutableStateOf(false) }

            CompositionLocalProvider(LocalAppContainer provides container) {
                KhidmatTheme(language = language) {
                    when {
                        current == null -> LoadingScreen()
                        lockState.loading -> LoadingScreen()
                        lockState.locked || lockState.needsNewPin -> PinGateScreen(lockViewModel)
                        !current.onboardingComplete || onboardingRestoreOpen -> OnboardingScreen(
                            onRestoreFlowChanged = { onboardingRestoreOpen = it },
                        )
                        else -> MainShell(
                            config = shellConfig(current.mode ?: UserMode.GHAR),
                            onDataReplaced = {
                                lockViewModel.lockNow()
                                recreate()
                            },
                            pinEnabled = lockState.pinEnabled,
                            onLockNow = lockViewModel::lockNow,
                            onPinChanged = lockViewModel::refreshPinState,
                        )
                    }
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        if (containerReady) {
            appLockViewModel.onAppForegrounded(System.currentTimeMillis())
        }
    }

    override fun onStop() {
        super.onStop()
        if (containerReady) {
            appLockViewModel.onAppBackgrounded(System.currentTimeMillis())
        }
    }

    private companion object {
        const val TAG = "MainActivity"
    }
}

@Composable
private fun LoadingScreen() {
    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {}
}

@Composable
private fun LocalKeyErrorScreen() {
    val strings = LocalStrings.current
    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = strings[UiTextKey.LOCAL_DATA_ERROR_TITLE],
                style = MaterialTheme.typography.headlineSmall,
            )
            Text(
                text = strings[UiTextKey.LOCAL_DATA_ERROR_MESSAGE],
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(top = 12.dp),
            )
        }
    }
}
