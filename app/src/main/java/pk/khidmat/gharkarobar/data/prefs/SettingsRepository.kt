package pk.khidmat.gharkarobar.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStoreFile
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import pk.khidmat.gharkarobar.domain.model.AppLanguage
import pk.khidmat.gharkarobar.domain.model.AppSettings
import pk.khidmat.gharkarobar.domain.model.UserMode

class SettingsRepository(
    private val dataStore: DataStore<Preferences>,
) {
    val settings: Flow<AppSettings> = dataStore.data
        .catch { error ->
            if (error is IOException) emit(emptyPreferences()) else throw error
        }
        .map { prefs -> prefs.toAppSettings() }

    suspend fun completeOnboarding(language: AppLanguage, mode: UserMode) {
        dataStore.edit { prefs ->
            prefs[LANGUAGE] = language.tag
            prefs[MODE] = mode.name
            prefs[ONBOARDING_COMPLETE] = true
        }
    }

    suspend fun setLanguage(language: AppLanguage) {
        dataStore.edit { prefs -> prefs[LANGUAGE] = language.tag }
    }

    suspend fun setMode(mode: UserMode) {
        dataStore.edit { prefs -> prefs[MODE] = mode.name }
    }

    suspend fun restoreUserPreferences(language: AppLanguage, mode: UserMode?) {
        dataStore.edit { prefs ->
            prefs[LANGUAGE] = language.tag
            if (mode != null) {
                prefs[MODE] = mode.name
            }
            prefs[ONBOARDING_COMPLETE] = true
            // Intentionally does not touch backupEnabled, backupAccountEmail, or last-backup timestamps.
        }
    }

    suspend fun enableBackup(accountEmail: String) {
        dataStore.edit { prefs ->
            prefs[BACKUP_ENABLED] = true
            prefs[BACKUP_ACCOUNT_EMAIL] = accountEmail
        }
    }

    suspend fun disableBackup() {
        dataStore.edit { prefs ->
            prefs[BACKUP_ENABLED] = false
            prefs.remove(BACKUP_ACCOUNT_EMAIL)
            // Leave backup timestamps intact.
        }
    }

    suspend fun recordBackupSuccess(atMillis: Long) {
        dataStore.edit { prefs ->
            prefs[LAST_BACKUP_AT_EPOCH_MILLIS] = atMillis
            prefs[LAST_BACKUP_ATTEMPT_AT_EPOCH_MILLIS] = atMillis
        }
    }

    suspend fun recordBackupFailure(atMillis: Long) {
        dataStore.edit { prefs ->
            prefs[LAST_BACKUP_ATTEMPT_AT_EPOCH_MILLIS] = atMillis
            // Preserve previous successful LAST_BACKUP_AT_EPOCH_MILLIS.
        }
    }

    suspend fun recordBackupReminder(atMillis: Long) {
        dataStore.edit { prefs ->
            prefs[LAST_BACKUP_REMINDER_AT_EPOCH_MILLIS] = atMillis
        }
    }

    suspend fun setBillRemindersEnabled(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[BILL_REMINDERS_ENABLED] = enabled
        }
    }

    companion object {
        fun create(context: Context): SettingsRepository {
            val dataStore = PreferenceDataStoreFactory.create(
                produceFile = { context.preferencesDataStoreFile("settings") }
            )
            return SettingsRepository(dataStore)
        }

        internal val LANGUAGE = stringPreferencesKey("language")
        internal val MODE = stringPreferencesKey("mode")
        internal val ONBOARDING_COMPLETE = booleanPreferencesKey("onboarding_complete")
        internal val BACKUP_ENABLED = booleanPreferencesKey("backup_enabled")
        internal val BACKUP_ACCOUNT_EMAIL = stringPreferencesKey("backup_account_email")
        internal val LAST_BACKUP_AT_EPOCH_MILLIS = longPreferencesKey("last_backup_at_epoch_millis")
        internal val LAST_BACKUP_ATTEMPT_AT_EPOCH_MILLIS = longPreferencesKey("last_backup_attempt_at_epoch_millis")
        internal val LAST_BACKUP_REMINDER_AT_EPOCH_MILLIS = longPreferencesKey("last_backup_reminder_at_epoch_millis")
        internal val BILL_REMINDERS_ENABLED = booleanPreferencesKey("bill_reminders_enabled")
    }
}

private fun Preferences.toAppSettings(): AppSettings {
    val language = this[SettingsRepository.LANGUAGE]
        ?.let { tag -> AppLanguage.fromTag(tag) }
        ?: AppLanguage.ENGLISH
    val mode = this[SettingsRepository.MODE]?.let { stored ->
        UserMode.entries.firstOrNull { it.name == stored }
    }
    return AppSettings(
        language = language,
        mode = mode,
        onboardingComplete = this[SettingsRepository.ONBOARDING_COMPLETE] ?: false,
        backupEnabled = this[SettingsRepository.BACKUP_ENABLED] ?: false,
        backupAccountEmail = this[SettingsRepository.BACKUP_ACCOUNT_EMAIL],
        lastBackupAtEpochMillis = this[SettingsRepository.LAST_BACKUP_AT_EPOCH_MILLIS],
        lastBackupAttemptAtEpochMillis = this[SettingsRepository.LAST_BACKUP_ATTEMPT_AT_EPOCH_MILLIS],
        lastBackupReminderAtEpochMillis = this[SettingsRepository.LAST_BACKUP_REMINDER_AT_EPOCH_MILLIS],
        billRemindersEnabled = this[SettingsRepository.BILL_REMINDERS_ENABLED] ?: false,
    )
}
