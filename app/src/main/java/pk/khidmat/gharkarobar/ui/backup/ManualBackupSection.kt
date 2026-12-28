package pk.khidmat.gharkarobar.ui.backup

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import java.io.ByteArrayOutputStream
import java.io.InputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import pk.khidmat.gharkarobar.ui.i18n.UiTextKey
import pk.khidmat.gharkarobar.ui.theme.LocalStrings

@Composable
fun ManualBackupSection(
    state: BackupUiState,
    onExport: (CharArray, CharArray) -> Unit,
    onRestoreManual: (ByteArray, CharArray) -> Unit,
    onShareConsumed: () -> Unit,
    restoreOnly: Boolean = false,
) {
    val strings = LocalStrings.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var password by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var localError by remember { mutableStateOf<UiTextKey?>(null) }
    var readingFile by remember { mutableStateOf(false) }
    var pendingBytes by remember { mutableStateOf<ByteArray?>(null) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        localError = null
        readingFile = true
        scope.launch {
            val outcome = withContext(Dispatchers.IO) { readBackupFile(context, uri) }
            readingFile = false
            when (outcome) {
                is PickedFile.Success -> pendingBytes = outcome.bytes
                is PickedFile.Error -> localError = outcome.error
            }
        }
    }

    val shareFile = state.manualShareFile
    LaunchedEffect(shareFile) {
        if (shareFile != null) {
            runCatching {
                val uri = FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    shareFile,
                )
                val send = Intent(Intent.ACTION_SEND).apply {
                    type = "application/octet-stream"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                val chooser = Intent.createChooser(
                    send,
                    strings[UiTextKey.MANUAL_BACKUP_SHARE_TITLE],
                ).apply {
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(chooser)
            }
            onShareConsumed()
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(strings[UiTextKey.MANUAL_BACKUP_TITLE], style = MaterialTheme.typography.titleLarge)
        Text(
            text = strings[UiTextKey.MANUAL_BACKUP_WARNING],
            style = MaterialTheme.typography.bodyMedium,
        )
        if (!restoreOnly) {
            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text(strings[UiTextKey.BACKUP_PASSWORD]) },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = confirm,
                onValueChange = { confirm = it },
                label = { Text(strings[UiTextKey.BACKUP_PASSWORD_CONFIRM]) },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                text = strings[UiTextKey.BACKUP_PASSWORD_MIN],
                style = MaterialTheme.typography.bodySmall,
            )
            Button(
                onClick = {
                    val passwordChars = password.toCharArray()
                    val confirmChars = confirm.toCharArray()
                    password = ""
                    confirm = ""
                    onExport(passwordChars, confirmChars)
                },
                enabled = !state.busy,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(strings[UiTextKey.CREATE_MANUAL_BACKUP])
            }
        }

        OutlinedButton(
            onClick = { picker.launch(arrayOf("*/*")) },
            enabled = !state.busy && !readingFile,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(strings[UiTextKey.RESTORE_FROM_FILE])
        }
        localError?.let { error ->
            Text(
                text = strings[error],
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }

    val bytes = pendingBytes
    if (bytes != null) {
        RestorePasswordDialog(
            onConfirm = { passwordChars ->
                pendingBytes = null
                onRestoreManual(bytes, passwordChars)
            },
            onDismiss = { pendingBytes = null },
        )
    }
}

@Composable
private fun RestorePasswordDialog(
    onConfirm: (CharArray) -> Unit,
    onDismiss: () -> Unit,
) {
    val strings = LocalStrings.current
    var password by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = {
            password = ""
            onDismiss()
        },
        title = { Text(strings[UiTextKey.RESTORE_PASSWORD_TITLE]) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = strings[UiTextKey.RESTORE_CONFIRM_MESSAGE],
                    style = MaterialTheme.typography.bodyMedium,
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text(strings[UiTextKey.BACKUP_PASSWORD]) },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val chars = password.toCharArray()
                    password = ""
                    onConfirm(chars)
                },
            ) {
                Text(strings[UiTextKey.RESTORE])
            }
        },
        dismissButton = {
            TextButton(
                onClick = {
                    password = ""
                    onDismiss()
                },
            ) {
                Text(strings[UiTextKey.CANCEL])
            }
        },
    )
}

private sealed interface PickedFile {
    data class Success(val bytes: ByteArray) : PickedFile
    data class Error(val error: UiTextKey) : PickedFile
}

private fun readBackupFile(context: Context, uri: Uri): PickedFile {
    return try {
        val declaredSize = querySize(context, uri)
        if (declaredSize != null && declaredSize > BackupViewModel.MAX_MANUAL_BACKUP_BYTES) {
            return PickedFile.Error(UiTextKey.BACKUP_FILE_TOO_LARGE)
        }
        val input = context.contentResolver.openInputStream(uri)
            ?: return PickedFile.Error(UiTextKey.BACKUP_FAILED)
        val bytes = input.use { readCapped(it) }
            ?: return PickedFile.Error(UiTextKey.BACKUP_FILE_TOO_LARGE)
        PickedFile.Success(bytes)
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        PickedFile.Error(UiTextKey.BACKUP_FAILED)
    }
}

private fun readCapped(input: InputStream): ByteArray? {
    val out = ByteArrayOutputStream()
    val buffer = ByteArray(64 * 1024)
    var total = 0L
    while (true) {
        val read = input.read(buffer)
        if (read < 0) break
        total += read
        if (total > BackupViewModel.MAX_MANUAL_BACKUP_BYTES) return null
        out.write(buffer, 0, read)
    }
    return out.toByteArray()
}

private fun querySize(context: Context, uri: Uri): Long? {
    return try {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cursor ->
            if (!cursor.moveToFirst()) return@use null
            val index = cursor.getColumnIndex(OpenableColumns.SIZE)
            if (index < 0 || cursor.isNull(index)) null else cursor.getLong(index)
        }
    } catch (_: Exception) {
        null
    }
}
