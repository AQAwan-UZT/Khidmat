package pk.khidmat.gharkarobar.domain.karobar

import org.junit.Assert.assertEquals
import org.junit.Test
import pk.khidmat.gharkarobar.domain.money.Money

class KarobarCalculatorTest {
    @Test
    fun `opening udhaar plus credit sale minus payment gives balance`() {
        val balance = KarobarCalculator.customerBalance(
            listOf(
                CustomerEntry(CustomerEntryKind.OPENING_BALANCE, Money(500_000)),
                CustomerEntry(CustomerEntryKind.CREDIT_SALE, Money(300_000)),
                CustomerEntry(CustomerEntryKind.PAYMENT, Money(200_000))
            )
        )
        assertEquals(Money(600_000), balance)
    }

    @Test
    fun `overpayment produces a negative advance`() {
        assertEquals(
            Money(-50_000),
            KarobarCalculator.customerBalance(
                listOf(
                    CustomerEntry(CustomerEntryKind.OPENING_BALANCE, Money(100_000)),
                    CustomerEntry(CustomerEntryKind.PAYMENT, Money(150_000))
                )
            )
        )
    }

    @Test
    fun `sales and cash received follow the karobar rules`() {
        val sales = listOf(SaleRecord(true, Money(300_000)), SaleRecord(false, Money(200_000)))
        assertEquals(Money(500_000), KarobarCalculator.aajKiSale(sales))
        assertEquals(Money(400_000), KarobarCalculator.cashReceived(sales, listOf(Money(100_000))))
    }

    @Test
    fun `udhaar baqi and advances are separated`() {
        val balances = listOf(Money(500_000), Money(-50_000), Money(200_000), Money(0))
        assertEquals(Money(700_000), KarobarCalculator.udhaarBaqi(balances))
        assertEquals(Money(50_000), KarobarCalculator.advances(balances))
    }
}
