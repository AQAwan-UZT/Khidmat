package pk.khidmat.gharkarobar.data.security

import kotlinx.coroutines.flow.first
import pk.khidmat.gharkarobar.data.drive.DriveSession
import pk.khidmat.gharkarobar.data.prefs.SettingsRepository

fun interface DeviceLockChecker {
    fun isDeviceSecure(): Boolean
}

class PinRecoveryManager(
    private val pinManager: PinManager,
    private val settings: SettingsRepository,
    private val deviceLock: DeviceLockChecker,
) {
    suspend fun availableMethod(): RecoveryMethod {
        val current = settings.settings.first()
        return when {
            isGoogleLinked(current.backupEnabled, current.backupAccountEmail) -> RecoveryMethod.Google
            deviceLock.isDeviceSecure() -> RecoveryMethod.DeviceLock
            else -> RecoveryMethod.None
        }
    }

    suspend fun recoverWithGoogleSession(session: DriveSession): Boolean {
        val current = settings.settings.first()
        val storedEmail = current.backupAccountEmail
        if (!isGoogleLinked(current.backupEnabled, storedEmail)) return false
        if (!session.email.equals(storedEmail, ignoreCase = true)) return false
        pinManager.clearPin()
        return true
    }

    suspend fun recoverWithDeviceCredential(verify: suspend () -> Boolean): Boolean {
        val current = settings.settings.first()
        if (isGoogleLinked(current.backupEnabled, current.backupAccountEmail)) return false
        if (!deviceLock.isDeviceSecure()) return false
        if (!verify()) return false
        pinManager.clearPin()
        return true
    }

    private fun isGoogleLinked(backupEnabled: Boolean, email: String?): Boolean =
        backupEnabled && !email.isNullOrBlank()
}
