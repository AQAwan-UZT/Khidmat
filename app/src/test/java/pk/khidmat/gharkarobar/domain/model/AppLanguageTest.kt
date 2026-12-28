package pk.khidmat.gharkarobar.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppLanguageTest {
    @Test fun `urdu is rtl and english and roman are ltr`() {
        assertTrue(AppLanguage.URDU.isRtl)
        assertFalse(AppLanguage.ENGLISH.isRtl)
        assertFalse(AppLanguage.ROMAN_URDU.isRtl)
    }

    @Test fun `fromTag resolves supported tags and falls back to english`() {
        assertEquals(AppLanguage.URDU, AppLanguage.fromTag("ur"))
        assertEquals(AppLanguage.ROMAN_URDU, AppLanguage.fromTag("roman"))
        assertEquals(AppLanguage.ENGLISH, AppLanguage.fromTag("en"))
        assertEquals(AppLanguage.ENGLISH, AppLanguage.fromTag("unknown"))
        assertEquals(AppLanguage.ENGLISH, AppLanguage.fromTag(null))
    }
}
