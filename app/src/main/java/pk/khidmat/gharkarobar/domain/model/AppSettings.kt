package pk.khidmat.gharkarobar.domain.model

enum class UserMode {
    GHAR,
    KAROBAR,
    BOTH,
}

data class AppSettings(
    val language: AppLanguage = AppLanguage.ENGLISH,
    val mode: UserMode? = null,
    val onboardingComplete: Boolean = false,
    val backupEnabled: Boolean = false,
    val backupAccountEmail: String? = null,
    val lastBackupAtEpochMillis: Long? = null,
    val lastBackupAttemptAtEpochMillis: Long? = null,
    val lastBackupReminderAtEpochMillis: Long? = null,
    val billRemindersEnabled: Boolean = false,
)
