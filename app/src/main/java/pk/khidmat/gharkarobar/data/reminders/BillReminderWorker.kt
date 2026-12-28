package pk.khidmat.gharkarobar.data.reminders

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import kotlinx.coroutines.flow.first
import pk.khidmat.gharkarobar.KhidmatApp
import pk.khidmat.gharkarobar.MainActivity
import pk.khidmat.gharkarobar.R
import pk.khidmat.gharkarobar.domain.model.BookType
import pk.khidmat.gharkarobar.domain.model.ReserveKind
import pk.khidmat.gharkarobar.domain.money.Money
import pk.khidmat.gharkarobar.ui.i18n.UiStrings
import pk.khidmat.gharkarobar.ui.i18n.UiTextKey

class BillReminderWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val billId = inputData.getString(KEY_BILL_ID) ?: return Result.success()
        val container = (applicationContext as KhidmatApp).container
        val current = container.settings.settings.first()
        if (!current.billRemindersEnabled) return Result.success()

        val bill = container.db.reserveDao().getById(billId) ?: return Result.success()
        if (bill.book != BookType.GHAR || bill.kind != ReserveKind.BILL || bill.isArchived) {
            return Result.success()
        }
        val dueDay = bill.dueDateEpochDay ?: return Result.success()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                applicationContext,
                Manifest.permission.POST_NOTIFICATIONS,
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            return Result.success()
        }

        val strings = UiStrings(current.language)
        ensureChannel(strings)

        val copy = BillReminderText.build(
            billName = bill.name,
            amount = Money(bill.targetPaisa ?: 0L),
            dueDateEpochDay = dueDay,
            strings = strings,
        )
        val notificationId = billId.hashCode()
        val intent = Intent(applicationContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            applicationContext,
            notificationId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(copy.title)
            .setContentText(copy.text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(copy.text))
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
        NotificationManagerCompat.from(applicationContext).notify(notificationId, notification)
        return Result.success()
    }

    private fun ensureChannel(strings: UiStrings) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                strings[UiTextKey.NOTIFICATION_CHANNEL_BILL_REMINDERS],
                NotificationManager.IMPORTANCE_DEFAULT,
            )
            val manager = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(channel)
        }
    }

    companion object {
        const val CHANNEL_ID = "bill_reminders"
        const val KEY_BILL_ID = "billId"
    }
}
