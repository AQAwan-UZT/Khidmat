package pk.khidmat.gharkarobar.ui.backup

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import pk.khidmat.gharkarobar.data.drive.DriveBackupInfo
import pk.khidmat.gharkarobar.ui.i18n.UiStrings
import pk.khidmat.gharkarobar.ui.i18n.UiTextKey
import pk.khidmat.gharkarobar.ui.theme.LocalStrings

@Composable
fun DriveBackupSection(
    state: BackupUiState,
    onEnable: () -> Unit,
    onBackupNow: () -> Unit,
    onRestore: (String) -> Unit,
    onUnlink: () -> Unit,
    onDeleteAll: () -> Unit,
    onBeginRestore: () -> Unit = {},
    restoreOnly: Boolean = false,
) {
    val strings = LocalStrings.current
    var pendingDisclosure by remember { mutableStateOf<DisclosureAction?>(null) }
    var confirmUnlink by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var pendingRestoreId by remember { mutableStateOf<String?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(strings[UiTextKey.BACKUP], style = MaterialTheme.typography.titleLarge)

        if (!state.settings.backupEnabled) {
            Text(
                text = strings[UiTextKey.DRIVE_BACKUP_EXPLANATION],
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(
                text = strings[UiTextKey.DRIVE_PRIVACY_DISCLOSURE],
                style = MaterialTheme.typography.bodyMedium,
            )
            if (restoreOnly) {
                Text(
                    text = strings[UiTextKey.ONBOARDING_RESTORE_HELP],
                    style = MaterialTheme.typography.bodyMedium,
                )
                Button(
                    onClick = { pendingDisclosure = DisclosureAction.RESTORE },
                    enabled = !state.busy && state.needsGoogleAuth == null,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(strings[UiTextKey.RESTORE_FROM_DRIVE])
                }
            } else {
                Button(
                    onClick = { pendingDisclosure = DisclosureAction.ENABLE },
                    enabled = !state.busy && state.needsGoogleAuth == null,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(strings[UiTextKey.ENABLE_DRIVE_BACKUP])
                }
            }
        } else {
            val email = state.settings.backupAccountEmail
            if (!email.isNullOrBlank()) {
                Text(
                    text = strings[UiTextKey.BACKUP_ACCOUNT].format(email),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            val now = remember(state.settings, state.backups) { System.currentTimeMillis() }
            val ageKey = BackupAgeText.labelKey(state.settings.lastBackupAtEpochMillis, now)
            val ageText = if (ageKey == UiTextKey.BACKUP_LAST_DAYS_AGO) {
                strings[ageKey].format(
                    BackupAgeText.daysAgo(state.settings.lastBackupAtEpochMillis, now)
                )
            } else {
                strings[ageKey]
            }
            Text(text = ageText, style = MaterialTheme.typography.bodyMedium)
            Text(
                text = strings[UiTextKey.DRIVE_BACKUP_SCHEDULE_NOTE],
                style = MaterialTheme.typography.bodySmall,
            )
            Text(
                text = strings[UiTextKey.DRIVE_PRIVACY_DISCLOSURE],
                style = MaterialTheme.typography.bodySmall,
            )
            if (!restoreOnly) {
                PrimaryAction(
                    text = strings[UiTextKey.BACKUP_NOW],
                    enabled = !state.busy && state.needsGoogleAuth == null,
                    onClick = onBackupNow,
                )
            }

            Text(
                text = strings[UiTextKey.BACKUP_DRIVE_LIST_TITLE],
                style = MaterialTheme.typography.titleMedium,
            )
            if (state.backupsLoaded && state.backups.isEmpty()) {
                Text(
                    text = strings[UiTextKey.NO_BACKUPS_YET],
                    style = MaterialTheme.typography.bodyMedium,
                )
            } else if (state.backups.isNotEmpty()) {
                state.backups.forEach { info ->
                    BackupRow(
                        info = info,
                        strings = strings,
                        restoreEnabled = !state.busy && state.needsGoogleAuth == null,
                        onRestore = { pendingRestoreId = info.fileId },
                    )
                }
            }
            OutlinedButton(
                onClick = onBeginRestore,
                enabled = !state.busy && state.needsGoogleAuth == null,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(strings[UiTextKey.RESTORE_FROM_DRIVE])
            }

            if (!restoreOnly) {
                OutlinedButton(
                    onClick = { confirmUnlink = true },
                    enabled = !state.busy,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(strings[UiTextKey.BACKUP_DISABLE])
                }
                TextButton(
                    onClick = { confirmDelete = true },
                    enabled = !state.busy,
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(strings[UiTextKey.DELETE_ALL_BACKUPS])
                }
            }
        }
    }

    val disclosure = pendingDisclosure
    if (disclosure != null) {
        ConfirmDialog(
            title = strings[UiTextKey.DRIVE_DISCLOSURE_CONFIRM_TITLE],
            message = strings[UiTextKey.DRIVE_PRIVACY_DISCLOSURE],
            confirmLabel = strings[UiTextKey.CONTINUE],
            onConfirm = {
                pendingDisclosure = null
                when (disclosure) {
                    DisclosureAction.ENABLE -> onEnable()
                    DisclosureAction.RESTORE -> onBeginRestore()
                }
            },
            onDismiss = { pendingDisclosure = null },
        )
    }
    if (confirmUnlink) {
        ConfirmDialog(
            title = strings[UiTextKey.BACKUP_DISABLE_CONFIRM_TITLE],
            message = strings[UiTextKey.BACKUP_DISABLE_CONFIRM_MESSAGE],
            confirmLabel = strings[UiTextKey.BACKUP_DISABLE],
            onConfirm = {
                confirmUnlink = false
                onUnlink()
            },
            onDismiss = { confirmUnlink = false },
        )
    }
    if (confirmDelete) {
        ConfirmDialog(
            title = strings[UiTextKey.DELETE_ALL_BACKUPS_CONFIRM_TITLE],
            message = strings[UiTextKey.DELETE_ALL_BACKUPS_CONFIRM_MESSAGE],
            confirmLabel = strings[UiTextKey.DELETE_ALL_BACKUPS],
            destructive = true,
            onConfirm = {
                confirmDelete = false
                onDeleteAll()
            },
            onDismiss = { confirmDelete = false },
        )
    }
    val restoreId = pendingRestoreId
    if (restoreId != null) {
        ConfirmDialog(
            title = strings[UiTextKey.RESTORE_CONFIRM_TITLE],
            message = strings[UiTextKey.RESTORE_CONFIRM_MESSAGE],
            confirmLabel = strings[UiTextKey.RESTORE],
            onConfirm = {
                pendingRestoreId = null
                onRestore(restoreId)
            },
            onDismiss = { pendingRestoreId = null },
        )
    }
}

private enum class DisclosureAction {
    ENABLE,
    RESTORE,
}

@Composable
private fun PrimaryAction(text: String, enabled: Boolean, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(text)
    }
}

@Composable
private fun BackupRow(
    info: DriveBackupInfo,
    strings: UiStrings,
    restoreEnabled: Boolean,
    onRestore: () -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                val formatter = remember {
                    DateTimeFormatter.ofPattern("d MMM yyyy, h:mm a", Locale.US)
                        .withZone(ZoneId.of("Asia/Karachi"))
                }
                Text(
                    text = formatter.format(Instant.ofEpochMilli(info.epochMillis)),
                    style = MaterialTheme.typography.bodyLarge,
                )
                Text(
                    text = strings[UiTextKey.BACKUP_ENTRY_COUNT].format(info.entryCount) +
                        " · " + formatBackupSize(info.sizeBytes, strings),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            TextButton(onClick = onRestore, enabled = restoreEnabled) {
                Text(strings[UiTextKey.RESTORE])
            }
        }
    }
}

private fun formatBackupSize(sizeBytes: Long, strings: UiStrings): String {
    val safe = sizeBytes.coerceAtLeast(0L)
    return if (safe < 1024L * 1024L) {
        val kb = ((safe + 1023L) / 1024L).coerceAtLeast(1L)
        String.format(Locale.US, strings[UiTextKey.BACKUP_SIZE_KB], kb)
    } else {
        String.format(Locale.US, strings[UiTextKey.BACKUP_SIZE_MB], safe / (1024.0 * 1024.0))
    }
}

@Composable
internal fun ConfirmDialog(
    title: String,
    message: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    destructive: Boolean = false,
) {
    val strings = LocalStrings.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(message) },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                colors = if (destructive) {
                    ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                } else {
                    ButtonDefaults.textButtonColors()
                },
            ) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(strings[UiTextKey.CANCEL])
            }
        },
    )
}
