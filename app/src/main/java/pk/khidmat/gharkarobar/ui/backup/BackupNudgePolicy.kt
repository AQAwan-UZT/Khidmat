package pk.khidmat.gharkarobar.ui.backup

import java.time.Instant
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import pk.khidmat.gharkarobar.domain.model.AppSettings
import pk.khidmat.gharkarobar.ui.i18n.UiTextKey

enum class BackupNudgeKind {
    FIRST_BACKUP,
    REMINDER,
}

/**
 * Pure backup-nudge rules. This object never touches Drive, auth, or permissions.
 */
object BackupNudgePolicy {
    const val FIRST_PROMPT_ENTRIES = 3
    const val REMINDER_AFTER_MILLIS = 7L * 24L * 60L * 60L * 1000L
    const val REMINDER_COOLDOWN_MILLIS = 24L * 60L * 60L * 1000L

    fun kind(settings: AppSettings, nowMillis: Long, totalEntries: Int): BackupNudgeKind? {
        if (!settings.backupEnabled) {
            return if (
                totalEntries >= FIRST_PROMPT_ENTRIES &&
                settings.lastBackupReminderAtEpochMillis == null
            ) {
                BackupNudgeKind.FIRST_BACKUP
            } else {
                null
            }
        }

        if (settings.backupAccountEmail.isNullOrBlank()) return null

        val lastSuccess = settings.lastBackupAtEpochMillis
        val lastAttempt = settings.lastBackupAttemptAtEpochMillis
        val failedAttemptNewer = lastAttempt != null &&
            (lastSuccess == null || lastAttempt > lastSuccess)
        val staleSuccess = lastSuccess == null ||
            nowMillis - lastSuccess >= REMINDER_AFTER_MILLIS
        if (!failedAttemptNewer && !staleSuccess) return null

        val lastReminder = settings.lastBackupReminderAtEpochMillis
        if (lastReminder != null && nowMillis - lastReminder < REMINDER_COOLDOWN_MILLIS) {
            return null
        }
        return BackupNudgeKind.REMINDER
    }
}

object BackupAgeText {
    private val zone: ZoneId = ZoneId.of("Asia/Karachi")

    fun labelKey(lastBackupAtMillis: Long?, nowMillis: Long): UiTextKey = when {
        lastBackupAtMillis == null -> UiTextKey.BACKUP_NEVER
        daysAgo(lastBackupAtMillis, nowMillis) == 0L -> UiTextKey.BACKUP_LAST_TODAY
        else -> UiTextKey.BACKUP_LAST_DAYS_AGO
    }

    fun daysAgo(lastBackupAtMillis: Long?, nowMillis: Long): Long {
        if (lastBackupAtMillis == null) return 0L
        val lastDate = Instant.ofEpochMilli(lastBackupAtMillis).atZone(zone).toLocalDate()
        val nowDate = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
        return maxOf(0L, ChronoUnit.DAYS.between(lastDate, nowDate))
    }
}
