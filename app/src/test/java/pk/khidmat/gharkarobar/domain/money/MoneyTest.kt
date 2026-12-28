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

    @Test(expected = IllegalArgumentException::class)
    fun `parse rejects blank and non numeric input`() {
        Money.parse("abc")
    }
}
