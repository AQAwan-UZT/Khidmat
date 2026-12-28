package pk.khidmat.gharkarobar.data.reminders

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import pk.khidmat.gharkarobar.domain.model.AppLanguage
import pk.khidmat.gharkarobar.domain.money.Money
import pk.khidmat.gharkarobar.ui.i18n.UiStrings

class BillReminderTextTest {
    private val dueDay = LocalDate.of(2026, 12, 30).toEpochDay()

    @Test fun `roman urdu copy carries name amount and date`() {
        val copy = BillReminderText.build("Bijli", Money(125_050), dueDay, UiStrings(AppLanguage.ROMAN_URDU))
        assertEquals("Bill ki yaad", copy.title)
        assertTrue(copy.text.contains("Bijli"))
        assertTrue(copy.text.contains("Rs 1,250.50"))
        assertTrue(copy.text.contains("30/12/2026"))
    }

    @Test fun `english and urdu copy use exact templates`() {
        val english = BillReminderText.build("Bijli", Money(125_050), dueDay, UiStrings(AppLanguage.ENGLISH))
        assertEquals("Bill reminder", english.title)
        assertEquals("Bijli — Rs 1,250.50 due on 30/12/2026", english.text)

        val urdu = BillReminderText.build("Bijli", Money(125_050), dueDay, UiStrings(AppLanguage.URDU))
        assertEquals("بل کا یاد دہانی", urdu.title)
        assertEquals("Bijli — Rs 1,250.50 کی آخری تاریخ 30/12/2026 ہے", urdu.text)
    }
}
