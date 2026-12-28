package pk.khidmat.gharkarobar.domain.money

import org.junit.Assert.assertEquals
import org.junit.Test

class MoneyTest {
    @Test
    fun `parse and format rupees with optional paisa`() {
        assertEquals(Money(125_050), Money.parse("1,250.50"))
        assertEquals(Money(125_000), Money.parse("1250"))
        assertEquals("Rs 1,250.50", Money(125_050).format())
        assertEquals("Rs 1,250", Money(125_000).format())
    }

    @Test
    fun `parse accepts whole rupees or exactly two decimal places`() {
        assertEquals(Money(1_050), Money.parse("10.50"))
        assertEquals(Money(1_000), Money.parse("10"))
    }

    @Test(expected = IllegalArgumentException::class)
    fun `parse rejects one decimal place`() {
        Money.parse("10.5")
    }

    @Test(expected = IllegalArgumentException::class)
    fun `parse rejects blank and non numeric input`() {
        Money.parse("abc")
    }
}
