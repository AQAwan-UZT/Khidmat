package pk.khidmat.gharkarobar.data.repository

import java.time.YearMonth
import pk.khidmat.gharkarobar.data.local.AppDatabase
import pk.khidmat.gharkarobar.data.local.LedgerTransactionEntity
import pk.khidmat.gharkarobar.domain.karobar.KarobarCalculator
import pk.khidmat.gharkarobar.domain.model.BookType
import pk.khidmat.gharkarobar.domain.model.TxnKind
import pk.khidmat.gharkarobar.domain.money.Money
import pk.khidmat.gharkarobar.domain.time.DateRanges
import pk.khidmat.gharkarobar.domain.time.MillisRange

data class CategoryTotal(
    val categoryId: String?,
    val nameKey: String?,
    val customName: String?,
    val total: Money,
)

data class GharReport(
    val range: MillisRange,
    val income: Money,
    val expenses: Money,
    val expensesByCategory: List<CategoryTotal>,
)

data class KarobarReport(
    val range: MillisRange,
    val sales: Money,
    val cashReceived: Money,
    val expenses: Money,
    val outstandingUdhaar: Money,
)

class ReportRepository(
    private val db: AppDatabase,
    private val karobar: KarobarRepository,
) {
    suspend fun gharMonth(yearMonth: YearMonth): GharReport {
        val range = DateRanges.month(yearMonth)
        val rows = db.transactionDao().getByBook(BookType.GHAR)
            .filter { it.occurredAtEpochMillis in range.fromInclusive until range.toExclusive }
            .filter { it.kind == TxnKind.INCOME || it.kind == TxnKind.EXPENSE }

        val income = rows.filter { it.kind == TxnKind.INCOME }.sumMoney()
        val expenseRows = rows.filter { it.kind == TxnKind.EXPENSE }
        val expenses = expenseRows.sumMoney()

        val categories = db.categoryDao().getByBook(BookType.GHAR).associateBy { it.id }
        val byCategory = expenseRows
            .groupBy { it.categoryId }
            .map { (categoryId, txns) ->
                val category = categoryId?.let { categories[it] }
                CategoryTotal(
                    categoryId = categoryId,
                    nameKey = category?.nameKey,
                    customName = category?.name,
                    total = txns.sumMoney(),
                )
            }
            .sortedWith(
                compareByDescending<CategoryTotal> { it.total.paisa }
                    .thenBy { it.customName ?: "" }
                    .thenBy { it.nameKey ?: "" }
                    .thenBy { it.categoryId ?: "" },
            )

        return GharReport(
            range = range,
            income = income,
            expenses = expenses,
            expensesByCategory = byCategory,
        )
    }

    suspend fun karobarMonth(yearMonth: YearMonth): KarobarReport {
        val range = DateRanges.month(yearMonth)
        val rows = db.transactionDao().getByBook(BookType.KAROBAR)
            .filter { it.occurredAtEpochMillis in range.fromInclusive until range.toExclusive }

        val sales = rows
            .filter { it.kind == TxnKind.SALE_CASH || it.kind == TxnKind.SALE_CREDIT }
            .sumMoney()
        val cashReceived = rows
            .filter { it.kind == TxnKind.SALE_CASH || it.kind == TxnKind.PAYMENT_RECEIVED }
            .sumMoney()
        val expenses = rows
            .filter { it.kind == TxnKind.EXPENSE }
            .sumMoney()
        val outstandingUdhaar = KarobarCalculator.udhaarBaqi(karobar.customers().map { it.balance })

        return KarobarReport(
            range = range,
            sales = sales,
            cashReceived = cashReceived,
            expenses = expenses,
            outstandingUdhaar = outstandingUdhaar,
        )
    }

    private fun List<LedgerTransactionEntity>.sumMoney(): Money =
        fold(Money(0)) { acc, txn -> acc + Money(txn.amountPaisa) }
}
