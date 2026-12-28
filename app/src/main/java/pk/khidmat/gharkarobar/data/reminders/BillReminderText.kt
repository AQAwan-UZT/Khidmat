package pk.khidmat.gharkarobar.data.reminders

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import pk.khidmat.gharkarobar.domain.money.Money
import pk.khidmat.gharkarobar.ui.i18n.UiStrings
import pk.khidmat.gharkarobar.ui.i18n.UiTextKey

data class NotificationCopy(val title: String, val text: String)

object BillReminderText {
    private val dueDateFormat = DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale.US)

    fun build(
        billName: String,
        amount: Money,
        dueDateEpochDay: Long,
        strings: UiStrings,
    ): NotificationCopy {
        val dueDate = LocalDate.ofEpochDay(dueDateEpochDay).format(dueDateFormat)
        return NotificationCopy(
            title = strings[UiTextKey.BILL_REMINDER_TITLE],
            text = String.format(
                Locale.US,
                strings[UiTextKey.BILL_REMINDER_TEXT],
                billName,
                amount.format(),
                dueDate,
            ),
        )
    }
}
