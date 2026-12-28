package pk.khidmat.gharkarobar.domain.ghar

import pk.khidmat.gharkarobar.domain.money.Money
import java.time.LocalDate

object GharCalculator {

    fun spendable(gharCash: Money, billReserved: Money, savingsReserved: Money): Money {
        return gharCash - billReserved - savingsReserved
    }

    fun unallocatedSpendable(spendable: Money, spendingEnvelopeBalances: List<Money>): Money {
        val allocatedPositive = spendingEnvelopeBalances.fold(Money(0)) { acc, m ->
            if (m.paisa > 0) acc + m else acc
        }
        return spendable - allocatedPositive
    }

    fun targetLeft(weeklyTarget: Money, spentThisWeek: Money): Money {
        return weeklyTarget - spentThisWeek
    }

    fun nextMonthlyDueDate(dueDate: LocalDate): LocalDate {
        val next = dueDate.plusMonths(1)
        return if (dueDate.dayOfMonth == dueDate.lengthOfMonth()) {
            next.withDayOfMonth(next.lengthOfMonth())
        } else {
            next
        }
    }
}
