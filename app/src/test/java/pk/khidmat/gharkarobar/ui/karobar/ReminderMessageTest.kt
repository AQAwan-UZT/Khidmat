package pk.khidmat.gharkarobar.ui.karobar

import org.junit.Assert.assertEquals
import org.junit.Test
import pk.khidmat.gharkarobar.domain.model.AppLanguage
import pk.khidmat.gharkarobar.domain.money.Money

class ReminderMessageTest {
    @Test fun `roman urdu reminder includes name and formatted balance`() {
        val text = ReminderMessageBuilder.build("Ali", Money(50_000), AppLanguage.ROMAN_URDU)
        assertEquals("Assalam-o-Alaikum Ali, aap ka baqi udhaar Rs 500 hai. Meharbani farma kar clear kar dein. Shukriya.", text)
    }

    @Test fun `english reminder includes name and formatted balance`() {
        val text = ReminderMessageBuilder.build("Ali", Money(50_000), AppLanguage.ENGLISH)
        assertEquals("Assalam-o-Alaikum Ali, kindly clear your remaining udhaar of Rs 500. Thank you.", text)
    }

    @Test fun `urdu reminder includes name and formatted balance`() {
        val text = ReminderMessageBuilder.build("Ali", Money(50_000), AppLanguage.URDU)
        assertEquals(
            "السلام علیکم Ali، آپ کا باقی ادھار Rs 500 ہے۔ مہربانی فرما کر ادا کر دیں۔ شکریہ۔",
            text,
        )
    }

    @Test fun `reminder formats paisa and thousands with western digits`() {
        val text = ReminderMessageBuilder.build("Ayesha", Money(125_050), AppLanguage.ENGLISH)
        assertEquals(
            "Assalam-o-Alaikum Ayesha, kindly clear your remaining udhaar of Rs 1,250.50. Thank you.",
            text,
        )
    }
}
