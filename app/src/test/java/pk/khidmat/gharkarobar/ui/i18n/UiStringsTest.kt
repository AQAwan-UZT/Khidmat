package pk.khidmat.gharkarobar.ui.i18n

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import pk.khidmat.gharkarobar.domain.model.AppLanguage
import pk.khidmat.gharkarobar.domain.money.Money

class UiStringsTest {
    @Test fun `every key exists and is non blank in all three languages`() {
        for (key in UiTextKey.entries) {
            for (language in AppLanguage.entries) {
                assertTrue("$language missing $key", UiStrings(language)[key].isNotBlank())
            }
        }
    }

    @Test fun `missing key throws instead of falling back to english`() {
        val incomplete = UiStrings(AppLanguage.ENGLISH, mapOf(UiTextKey.APP_NAME to "x"))
        assertThrows(MissingStringException::class.java) { incomplete[UiTextKey.GHAR] }
    }

    @Test fun `missing key exception names key and language`() {
        val incomplete = UiStrings(AppLanguage.ROMAN_URDU, emptyMap())
        val error = assertThrows(MissingStringException::class.java) { incomplete[UiTextKey.GHAR] }
        assertTrue(error.message!!.contains("GHAR"))
        assertTrue(error.message!!.contains("roman"))
    }

    @Test fun `existing urdu cash received copy is preserved`() {
        assertEquals("نقد موصول", UiStrings(AppLanguage.URDU)[UiTextKey.CASH_RECEIVED])
    }

    @Test fun `urdu drive disclosure says it is not end to end encrypted`() {
        assertTrue(UiStrings(AppLanguage.URDU)[UiTextKey.DRIVE_PRIVACY_DISCLOSURE].contains("اینڈ ٹو اینڈ انکرپٹ نہیں"))
    }

    @Test fun `money output uses western digits and rs`() {
        assertEquals("Rs 1,250.50", Money(125_050).format())
        assertFalse(Money(125_050).format().any { it in '۰'..'۹' || it in '٠'..'٩' })
    }
}
