package pk.khidmat.gharkarobar.ui.backup

import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import pk.khidmat.gharkarobar.domain.model.AppSettings
import pk.khidmat.gharkarobar.ui.i18n.UiTextKey

class BackupNudgePolicyTest {
    private val karachi = ZoneId.of("Asia/Karachi")
    private val now = at(2026, 12, 28, 12, 0)

    private fun at(
        year: Int,
        month: Int,
        day: Int,
        hour: Int,
        minute: Int = 0,
    ): Long = ZonedDateTime.of(year, month, day, hour, minute, 0, 0, karachi)
        .toInstant()
        .toEpochMilli()

    private val dayMillis = 24L * 60L * 60L * 1000L
    private val hourMillis = 60L * 60L * 1000L

    private fun enabledSettings(
        lastSuccess: Long? = null,
        lastAttempt: Long? = null,
        lastReminder: Long? = null,
        email: String? = "ali@example.com",
    ) = AppSettings(
        backupEnabled = true,
        backupAccountEmail = email,
        lastBackupAtEpochMillis = lastSuccess,
        lastBackupAttemptAtEpochMillis = lastAttempt,
        lastBackupReminderAtEpochMillis = lastReminder,
    )

    @Test fun `constants match the brief`() {
        assertEquals(3, BackupNudgePolicy.FIRST_PROMPT_ENTRIES)
        assertEquals(7L * dayMillis, BackupNudgePolicy.REMINDER_AFTER_MILLIS)
        assertEquals(24L * hourMillis, BackupNudgePolicy.REMINDER_COOLDOWN_MILLIS)
    }

    @Test fun `fewer than three entries does not prompt for first backup`() {
        assertNull(BackupNudgePolicy.kind(AppSettings(), now, 0))
        assertNull(BackupNudgePolicy.kind(AppSettings(), now, 2))
    }

    @Test fun `three entries with backup off and no reminder marker prompts first backup`() {
        assertEquals(BackupNudgeKind.FIRST_BACKUP, BackupNudgePolicy.kind(AppSettings(), now, 3))
        assertEquals(BackupNudgeKind.FIRST_BACKUP, BackupNudgePolicy.kind(AppSettings(), now, 10))
    }

    @Test fun `recorded reminder marker suppresses the first prompt`() {
        val settings = AppSettings(lastBackupReminderAtEpochMillis = now - hourMillis)
        assertNull(BackupNudgePolicy.kind(settings, now, 5))
    }

    @Test fun `enabled backup with no success prompts a reminder`() {
        assertEquals(BackupNudgeKind.REMINDER, BackupNudgePolicy.kind(enabledSettings(), now, 0))
    }

    @Test fun `enabled backup without a stored email never prompts`() {
        assertNull(BackupNudgePolicy.kind(enabledSettings(email = null), now, 5))
        assertNull(BackupNudgePolicy.kind(enabledSettings(email = ""), now, 5))
    }

    @Test fun `backup on with last success 6 days old is not due`() {
        val sixDaysAgo = now - 6L * dayMillis
        val settings = enabledSettings(lastSuccess = sixDaysAgo, lastAttempt = sixDaysAgo)
        assertNull(BackupNudgePolicy.kind(settings, now, 5))
    }

    @Test fun `backup on with last success 8 days old prompts a reminder`() {
        val eightDaysAgo = now - 8L * dayMillis
        val settings = enabledSettings(lastSuccess = eightDaysAgo, lastAttempt = eightDaysAgo)
        assertEquals(BackupNudgeKind.REMINDER, BackupNudgePolicy.kind(settings, now, 5))
    }

    @Test fun `last success exactly 7 days old prompts a reminder`() {
        val sevenDaysAgo = now - 7L * dayMillis
        val settings = enabledSettings(lastSuccess = sevenDaysAgo, lastAttempt = sevenDaysAgo)
        assertEquals(BackupNudgeKind.REMINDER, BackupNudgePolicy.kind(settings, now, 5))
    }

    @Test fun `failed attempt newer than the last success prompts a reminder`() {
        val recent = now - 2L * hourMillis
        val attempted = now - hourMillis
        val settings = enabledSettings(lastSuccess = recent, lastAttempt = attempted)
        assertEquals(BackupNudgeKind.REMINDER, BackupNudgePolicy.kind(settings, now, 5))
    }

    @Test fun `failed attempt newer than no success prompts a reminder even with recent reminder`() {
        val settings = enabledSettings(
            lastSuccess = null,
            lastAttempt = now - hourMillis,
            lastReminder = now - 2L * hourMillis,
        )
        assertNull(BackupNudgePolicy.kind(settings, now, 5))
    }

    @Test fun `failed attempt older than the last success is not a failure nudge`() {
        val success = now - hourMillis
        val attempt = now - 2L * hourMillis
        val settings = enabledSettings(lastSuccess = success, lastAttempt = attempt)
        assertNull(BackupNudgePolicy.kind(settings, now, 5))
    }

    @Test fun `reminder recorded less than 24 hours ago suppresses the nudge`() {
        val eightDaysAgo = now - 8L * dayMillis
        val settings = enabledSettings(
            lastSuccess = eightDaysAgo,
            lastAttempt = eightDaysAgo,
            lastReminder = now - 23L * hourMillis,
        )
        assertNull(BackupNudgePolicy.kind(settings, now, 5))
    }

    @Test fun `reminder recorded at least 24 hours ago allows the nudge again`() {
        val eightDaysAgo = now - 8L * dayMillis
        val settings = enabledSettings(
            lastSuccess = eightDaysAgo,
            lastAttempt = eightDaysAgo,
            lastReminder = now - 24L * hourMillis,
        )
        assertEquals(BackupNudgeKind.REMINDER, BackupNudgePolicy.kind(settings, now, 5))
    }

    @Test fun `age label is never when there was no backup`() {
        assertEquals(UiTextKey.BACKUP_NEVER, BackupAgeText.labelKey(null, now))
        assertEquals(0L, BackupAgeText.daysAgo(null, now))
    }

    @Test fun `age label is today on the same Karachi day`() {
        val morning = at(2026, 12, 28, 0, 5)
        assertEquals(UiTextKey.BACKUP_LAST_TODAY, BackupAgeText.labelKey(morning, now))
        assertEquals(0L, BackupAgeText.daysAgo(morning, now))
    }

    @Test fun `age label is days ago across a Karachi day boundary`() {
        val lastNight = at(2026, 12, 27, 23, 55)
        assertEquals(UiTextKey.BACKUP_LAST_DAYS_AGO, BackupAgeText.labelKey(lastNight, now))
        assertEquals(1L, BackupAgeText.daysAgo(lastNight, now))
    }

    @Test fun `age counts whole Karachi calendar days not 24 hour spans`() {
        val threeDaysAgoLate = at(2026, 12, 25, 23, 50)
        val earlyMorning = at(2026, 12, 28, 0, 10)
        assertEquals(3L, BackupAgeText.daysAgo(threeDaysAgoLate, earlyMorning))
        assertEquals(UiTextKey.BACKUP_LAST_DAYS_AGO, BackupAgeText.labelKey(threeDaysAgoLate, earlyMorning))
    }

    @Test fun `age handles multi day differences and future timestamps safely`() {
        val tenDaysAgo = at(2026, 12, 18, 9, 0)
        assertEquals(10L, BackupAgeText.daysAgo(tenDaysAgo, now))

        val future = now + 3L * dayMillis
        assertEquals(0L, BackupAgeText.daysAgo(future, now))
        assertEquals(UiTextKey.BACKUP_LAST_TODAY, BackupAgeText.labelKey(future, now))
    }
}
