package pk.khidmat.gharkarobar.data.reminders

import java.time.LocalDate
import java.time.ZoneId
import pk.khidmat.gharkarobar.domain.time.DateRanges.KARACHI

object BillReminderTimes {
    fun reminderAt(dueDateEpochDay: Long, nowMillis: Long, zone: ZoneId = KARACHI): Long {
        val dueAtNine = LocalDate.ofEpochDay(dueDateEpochDay)
            .atTime(9, 0)
            .atZone(zone)
            .toInstant()
            .toEpochMilli()
        return if (dueAtNine <= nowMillis) nowMillis + 60_000 else dueAtNine
    }
}
