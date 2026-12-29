package pk.khidmat.gharkarobar.ui.backup

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import pk.khidmat.gharkarobar.LocalAppContainer
import pk.khidmat.gharkarobar.data.drive.GoogleAuthorizationStart
import pk.khidmat.gharkarobar.data.drive.GoogleDriveAuth
import pk.khidmat.gharkarobar.ui.i18n.UiTextKey
import pk.khidmat.gharkarobar.ui.theme.LocalStrings

@Composable
fun rememberBackupViewModel(key: String = "backup"): BackupViewModel {
    val container = LocalAppContainer.current
    val context = LocalContext.current
    val factory = remember(container, context) {
        viewModelFactory {
            initializer {
                BackupViewModel(
                    settings = container.settings,
                    drive = container.driveBackup,
                    backup = container.backup,
                    auth = container.googleDriveAuth,
                    scheduler = container.backupScheduler,
                    shareDir = File(context.cacheDir, "backups"),
                )
            }
        }
    }
    return viewModel(key = key, factory = factory)
}

@Composable
fun BackupScreen(
    viewModel: BackupViewModel,
    auth: GoogleDriveAuth,
    onBack: () -> Unit,
    onDataReplaced: () -> Unit = {},
    restoreOnly: Boolean = false,
    titleKey: UiTextKey = UiTextKey.BACKUP,
) {
    val strings = LocalStrings.current
    val state by viewModel.state.collectAsState()
    val context = LocalContext.current

    LaunchedEffect(viewModel) { viewModel.start() }
    GoogleAuthLauncher(viewModel = viewModel, auth = auth)

    LaunchedEffect(state.settings.backupEnabled, state.backupsLoaded) {
        if (state.settings.backupEnabled && !state.backupsLoaded) {
            viewModel.loadBackupsOnOpen()
        }
    }

    LaunchedEffect(state.dataReplaced) {
        if (state.dataReplaced) {
            delay(1200)
            if (!restoreOnly) {
                onDataReplaced()
            } else {
                (context as? Activity)?.recreate()
            }
            viewModel.acknowledgeRestoreComplete()
        }
    }

    val handleBack: () -> Unit = {
        viewModel.cleanupPendingRestoreLink()
        onBack()
    }
    BackHandler(onBack = handleBack)

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(modifier = Modifier.fillMaxWidth()) {
                TextButton(onClick = handleBack) {
                    Text(strings[UiTextKey.BACK])
                }
                Text(
                    text = strings[titleKey],
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.padding(start = 8.dp),
                )
            }

            if (state.dataReplaced) {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = strings[UiTextKey.RESTORE_COMPLETE],
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            }

            val messageKey = state.error ?: state.info
            if (messageKey != null && !state.dataReplaced) {
                Text(
                    text = strings[messageKey],
                    color = if (state.error != null) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.primary
                    },
                    style = MaterialTheme.typography.bodyMedium,
                )
            }

            DriveBackupSection(
                state = state,
                onEnable = viewModel::beginEnable,
                onBackupNow = viewModel::requestBackupNow,
                onRestore = viewModel::restoreBackup,
                onUnlink = viewModel::unlink,
                onDeleteAll = viewModel::deleteAllBackups,
                onBeginRestore = viewModel::beginRestoreFromDrive,
                restoreOnly = restoreOnly,
            )

            HorizontalDivider()

            ManualBackupSection(
                state = state,
                onExport = viewModel::exportManual,
                onRestoreManual = viewModel::restoreManual,
                onShareConsumed = viewModel::consumeShareFile,
                restoreOnly = restoreOnly,
            )

            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun GoogleAuthLauncher(
    viewModel: BackupViewModel,
    auth: GoogleDriveAuth,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by viewModel.state.collectAsState()
    var pendingAction by remember { mutableStateOf<BackupAuthAction?>(null) }

    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        val action = pendingAction
        pendingAction = null
        if (result.resultCode == Activity.RESULT_OK && action != null) {
            scope.launch {
                val session = try {
                    auth.completeAuthorization(result.data)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    null
                }
                if (session != null) {
                    viewModel.onAuthorized(session, action)
                } else {
                    viewModel.onGoogleAuthCancelled()
                }
            }
        } else {
            viewModel.onGoogleAuthCancelled()
        }
    }

    val action = state.needsGoogleAuth
    LaunchedEffect(action) {
        if (action == null) return@LaunchedEffect
        pendingAction = action
        val start = try {
            withContext(Dispatchers.IO) { auth.beginAuthorization(context) }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
        when (start) {
            is GoogleAuthorizationStart.Session -> {
                pendingAction = null
                viewModel.onGoogleAuthLaunched()
                viewModel.onAuthorized(start.session, action)
            }

            is GoogleAuthorizationStart.Resolution -> {
                viewModel.onGoogleAuthLaunched()
                launcher.launch(start.request)
            }

            null -> viewModel.onGoogleAuthCancelled()
        }
    }
}
