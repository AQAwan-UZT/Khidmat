package pk.khidmat.gharkarobar.data.repository

import pk.khidmat.gharkarobar.data.local.AccountEntity
import pk.khidmat.gharkarobar.domain.money.Money

data class AccountBalance(val account: AccountEntity, val balance: Money)

data class PeriodTotals(val income: Money, val expenses: Money)
