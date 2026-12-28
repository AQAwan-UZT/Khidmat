package pk.khidmat.gharkarobar.data.reminders

import java.time.Instant
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class BillReminderTimesTest {
    private val dueDay = LocalDate.of(2026, 12, 30).toEpochDay()

    @Test fun `reminds at 9 am karachi on the due date`() {
        val now = Instant.parse("2026-12-28T10:00:00Z").toEpochMilli()
        assertEquals(
            Instant.parse("2026-12-30T04:00:00Z").toEpochMilli(),
            BillReminderTimes.reminderAt(dueDay, now)
        )
    }

    @Test fun `overdue or same day after 9 am schedules one minute from now`() {
        val afterNine = Instant.parse("2026-12-30T04:00:01Z").toEpochMilli()
        assertEquals(afterNine + 60_000, BillReminderTimes.reminderAt(dueDay, afterNine))
        val overdue = Instant.parse("2027-01-02T10:00:00Z").toEpochMilli()
        assertEquals(overdue + 60_000, BillReminderTimes.reminderAt(dueDay, overdue))
    }
}
