package pk.khidmat.gharkarobar.data.drive

import java.io.IOException
import java.time.Clock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import pk.khidmat.gharkarobar.data.prefs.SettingsRepository
import pk.khidmat.gharkarobar.domain.time.DateRanges

sealed interface AutoBackupOutcome {
    data object Disabled : AutoBackupOutcome
    data object Success : AutoBackupOutcome
    data object AuthRequired : AutoBackupOutcome
    data object RetryLater : AutoBackupOutcome
    data object Failed : AutoBackupOutcome
}

class DriveAutoBackupCoordinator(
    private val settings: SettingsRepository,
    private val drive: DriveBackupRepository,
    private val auth: GoogleDriveAuth,
    private val clock: Clock = Clock.system(DateRanges.KARACHI),
) {
    suspend fun run(): AutoBackupOutcome {
        val current = settings.settings.first()
        val email = current.backupAccountEmail
        if (!current.backupEnabled || email.isNullOrBlank()) return AutoBackupOutcome.Disabled

        val session = try {
            auth.silent(email)
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            settings.recordBackupFailure(clock.millis())
            return AutoBackupOutcome.RetryLater
        } catch (e: DriveAuthRequiredException) {
            settings.recordBackupFailure(clock.millis())
            return AutoBackupOutcome.AuthRequired
        } catch (e: Exception) {
            settings.recordBackupFailure(clock.millis())
            return AutoBackupOutcome.Failed
        }

        return try {
            drive.backupNow(session)
            AutoBackupOutcome.Success
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            // backupNow already recorded the failed attempt before rethrowing.
            AutoBackupOutcome.RetryLater
        } catch (e: DriveAuthRequiredException) {
            // backupNow already recorded the failed attempt before rethrowing.
            AutoBackupOutcome.AuthRequired
        } catch (e: WrongGoogleAccountException) {
            // Rejected before export/upload, so backupNow did not record the attempt.
            settings.recordBackupFailure(clock.millis())
            AutoBackupOutcome.Failed
        } catch (e: Exception) {
            // backupNow records export/upload failures; treat anything else as failed.
            AutoBackupOutcome.Failed
        }
    }
}
