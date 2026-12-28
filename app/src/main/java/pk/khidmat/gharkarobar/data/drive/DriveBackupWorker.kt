package pk.khidmat.gharkarobar.data.drive

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import pk.khidmat.gharkarobar.KhidmatApp

class DriveBackupWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val container = (applicationContext as KhidmatApp).container
        return when (container.autoBackup.run()) {
            AutoBackupOutcome.Disabled,
            AutoBackupOutcome.Success,
            -> Result.success()

            AutoBackupOutcome.AuthRequired,
            AutoBackupOutcome.Failed,
            -> Result.failure()

            AutoBackupOutcome.RetryLater -> Result.retry()
        }
    }
}
