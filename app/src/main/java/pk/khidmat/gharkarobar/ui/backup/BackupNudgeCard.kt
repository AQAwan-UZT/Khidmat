package pk.khidmat.gharkarobar.ui.backup

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import pk.khidmat.gharkarobar.ui.i18n.UiTextKey
import pk.khidmat.gharkarobar.ui.theme.LocalStrings

@Composable
fun BackupNudgeCard(
    kind: BackupNudgeKind,
    lastBackupAtEpochMillis: Long?,
    nowMillis: Long,
    onOpenBackup: () -> Unit,
    onDismiss: () -> Unit,
    lastAttemptAtEpochMillis: Long? = null,
) {
    val strings = LocalStrings.current
    val title = when (kind) {
        BackupNudgeKind.FIRST_BACKUP -> UiTextKey.BACKUP_NUDGE_TITLE
        BackupNudgeKind.REMINDER -> UiTextKey.BACKUP_REMINDER_TITLE
    }
    val body: String = when (kind) {
        BackupNudgeKind.FIRST_BACKUP -> strings[UiTextKey.BACKUP_NUDGE_BODY]
        BackupNudgeKind.REMINDER -> {
            val failedAttempt = lastAttemptAtEpochMillis != null &&
                (lastBackupAtEpochMillis == null || lastAttemptAtEpochMillis > lastBackupAtEpochMillis)
            if (failedAttempt) {
                strings[UiTextKey.BACKUP_FAILED_REMINDER]
            } else {
                val labelKey = BackupAgeText.labelKey(lastBackupAtEpochMillis, nowMillis)
                if (labelKey == UiTextKey.BACKUP_LAST_DAYS_AGO) {
                    strings[labelKey].format(BackupAgeText.daysAgo(lastBackupAtEpochMillis, nowMillis))
                } else {
                    strings[labelKey]
                }
            }
        }
    }
    val primary = when (kind) {
        BackupNudgeKind.FIRST_BACKUP -> UiTextKey.ENABLE_DRIVE_BACKUP
        BackupNudgeKind.REMINDER -> UiTextKey.BACKUP_NOW
    }
    val secondary = when (kind) {
        BackupNudgeKind.FIRST_BACKUP -> UiTextKey.NOT_NOW
        BackupNudgeKind.REMINDER -> UiTextKey.BACKUP_LATER
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        ),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(text = strings[title], style = MaterialTheme.typography.titleMedium)
            Text(text = body, style = MaterialTheme.typography.bodyMedium)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(onClick = onOpenBackup, modifier = Modifier.weight(1f)) {
                    Text(strings[primary])
                }
                TextButton(onClick = onDismiss) {
                    Text(strings[secondary])
                }
            }
        }
    }
}
