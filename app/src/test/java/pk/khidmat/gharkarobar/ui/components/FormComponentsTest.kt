package pk.khidmat.gharkarobar.ui.components

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import pk.khidmat.gharkarobar.domain.money.Money

class FormComponentsTest {
    @Test fun `amount input accepts empty and western digits with up to two decimals`() {
        for (input in listOf("", "0", "1250", "12.50", "0.05", "123456")) {
            assertTrue("should accept '$input'", isValidAmountInput(input))
        }
    }

    @Test fun `amount input rejects arabic indic and persian digits`() {
        for (input in listOf("١٢", "۱۲", "12.٥٠", "۱۲.۵۰")) {
            assertFalse("should reject '$input'", isValidAmountInput(input))
        }
    }

    @Test fun `amount input rejects multiple dots letters signs and more than two decimals`() {
        for (input in listOf("12.345", "1.2.3", "12a", "-5", "12,50")) {
            assertFalse("should reject '$input'", isValidAmountInput(input))
        }
    }

    @Test fun `accepted amount input parses as money with ascii digits only`() {
        assertTrue(isValidAmountInput("12.50"))
        assertTrue(Money.parse("12.50").format() == "Rs 12.50")
    }
}
