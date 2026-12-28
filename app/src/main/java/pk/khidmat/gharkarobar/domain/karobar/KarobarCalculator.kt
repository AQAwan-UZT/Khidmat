package pk.khidmat.gharkarobar.domain.karobar

import pk.khidmat.gharkarobar.domain.money.Money

enum class CustomerEntryKind { OPENING_BALANCE, CREDIT_SALE, PAYMENT }

data class CustomerEntry(val kind: CustomerEntryKind, val amount: Money)

data class SaleRecord(val paidInCash: Boolean, val amount: Money)

object KarobarCalculator {

    fun customerBalance(entries: List<CustomerEntry>): Money {
        return entries.fold(Money(0)) { acc, entry ->
            when (entry.kind) {
                CustomerEntryKind.OPENING_BALANCE -> acc + entry.amount
                CustomerEntryKind.CREDIT_SALE -> acc + entry.amount
                CustomerEntryKind.PAYMENT -> acc - entry.amount
            }
        }
    }

    fun aajKiSale(sales: List<SaleRecord>): Money {
        return sales.fold(Money(0)) { acc, sale -> acc + sale.amount }
    }

    fun cashReceived(sales: List<SaleRecord>, payments: List<Money>): Money {
        val cashSales = sales.filter { it.paidInCash }.fold(Money(0)) { acc, sale -> acc + sale.amount }
        val paymentTotal = payments.fold(Money(0)) { acc, p -> acc + p }
        return cashSales + paymentTotal
    }

    fun udhaarBaqi(customerBalances: List<Money>): Money {
        return customerBalances.fold(Money(0)) { acc, balance ->
            if (balance.paisa > 0) acc + balance else acc
        }
    }

    fun advances(customerBalances: List<Money>): Money {
        return customerBalances.fold(Money(0)) { acc, balance ->
            if (balance.paisa < 0) acc + Money(-balance.paisa) else acc
        }
    }
}
