package pk.khidmat.gharkarobar.domain.ghar

import org.junit.Assert.assertEquals
import org.junit.Test
import pk.khidmat.gharkarobar.domain.money.Money
import java.time.LocalDate

class GharCalculatorTest {
    @Test
    fun `spendable subtracts reserved bills and savings only`() {
        assertEquals(
            Money(500_000),
            GharCalculator.spendable(Money(1_000_000), Money(300_000), Money(200_000))
        )
    }

    @Test
    fun `unallocated spendable subtracts positive spending envelopes only`() {
        assertEquals(
            Money(250_000),
            GharCalculator.unallocatedSpendable(Money(500_000), listOf(Money(150_000), Money(100_000)))
        )
        // A negative envelope is already reflected in lower spendable cash; do not add it back.
        assertEquals(
            Money(200_000),
            GharCalculator.unallocatedSpendable(Money(300_000), listOf(Money(-200_000), Money(100_000)))
        )
    }

    @Test
    fun `weekly target left can be negative when overspent`() {
        assertEquals(Money(-20_000), GharCalculator.targetLeft(Money(200_000), Money(220_000)))
    }

    @Test
    fun `monthly due date clamps to the last day`() {
        assertEquals(LocalDate.of(2026, 2, 28), GharCalculator.nextMonthlyDueDate(LocalDate.of(2026, 1, 31)))
        assertEquals(LocalDate.of(2028, 2, 29), GharCalculator.nextMonthlyDueDate(LocalDate.of(2028, 1, 31)))
        assertEquals(LocalDate.of(2026, 12, 30), GharCalculator.nextMonthlyDueDate(LocalDate.of(2026, 11, 30)))
    }
}
