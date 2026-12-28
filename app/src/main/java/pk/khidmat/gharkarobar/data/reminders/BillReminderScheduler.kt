package pk.khidmat.gharkarobar.data.reminders

import android.content.Context
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import java.time.Clock
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import pk.khidmat.gharkarobar.data.local.AppDatabase
import pk.khidmat.gharkarobar.data.prefs.SettingsRepository
import pk.khidmat.gharkarobar.domain.model.BookType
import pk.khidmat.gharkarobar.domain.model.ReserveKind
import pk.khidmat.gharkarobar.domain.time.DateRanges.KARACHI

interface BillReminderScheduler {
    suspend fun rescheduleAll()
}

class WorkManagerBillReminderScheduler(
    context: Context,
    private val settings: SettingsRepository,
    private val db: AppDatabase,
    private val clock: Clock = Clock.system(KARACHI),
) : BillReminderScheduler {
    private val appContext = context.applicationContext

    override suspend fun rescheduleAll() = withContext(Dispatchers.IO) {
        val workManager = WorkManager.getInstance(appContext)
        workManager.getWorkInfosByTag(TAG).get().forEach { info ->
            workManager.cancelWorkById(info.id)
        }
        if (!settings.settings.first().billRemindersEnabled) return@withContext

        val nowMillis = clock.millis()
        val bills = db.reserveDao().getByBook(BookType.GHAR)
            .filter { it.kind == ReserveKind.BILL && !it.isArchived && it.dueDateEpochDay != null }

        bills.forEach { bill ->
            val dueDay = bill.dueDateEpochDay ?: return@forEach
            val delayMillis = maxOf(0L, BillReminderTimes.reminderAt(dueDay, nowMillis) - nowMillis)
            val request = OneTimeWorkRequestBuilder<BillReminderWorker>()
                .setInitialDelay(delayMillis, TimeUnit.MILLISECONDS)
                .setInputData(workDataOf(KEY_BILL_ID to bill.id))
                .addTag(TAG)
                .build()
            workManager.enqueueUniqueWork(
                "$WORK_NAME_PREFIX${bill.id}",
                ExistingWorkPolicy.REPLACE,
                request,
            )
        }
    }

    companion object {
        const val TAG = "bill-reminder"
        const val KEY_BILL_ID = "billId"
        const val WORK_NAME_PREFIX = "bill-reminder-"
    }
}
