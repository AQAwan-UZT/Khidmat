package pk.khidmat.gharkarobar.ui.reports

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import java.time.YearMonth
import pk.khidmat.gharkarobar.data.repository.CategoryTotal
import pk.khidmat.gharkarobar.data.repository.GharReport
import pk.khidmat.gharkarobar.data.repository.KarobarReport
import pk.khidmat.gharkarobar.domain.model.BookType
import pk.khidmat.gharkarobar.domain.money.Money
import pk.khidmat.gharkarobar.domain.time.DateRanges
import pk.khidmat.gharkarobar.ui.components.MoneyText
import pk.khidmat.gharkarobar.ui.i18n.UiTextKey
import pk.khidmat.gharkarobar.ui.theme.LocalStrings
import pk.khidmat.gharkarobar.ui.theme.ModeTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReportsScreen(
    state: ReportsUiState,
    showBookSelector: Boolean,
    latestMonth: YearMonth = YearMonth.now(DateRanges.KARACHI),
    onSelectBook: (BookType) -> Unit,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onBack: () -> Unit,
) {
    val strings = LocalStrings.current

    ModeTheme(book = state.book) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(onClick = onBack) {
                        Text(strings[UiTextKey.BACK])
                    }
                    Text(
                        text = strings[UiTextKey.REPORTS],
                        style = MaterialTheme.typography.headlineSmall,
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedButton(onClick = onPreviousMonth) {
                        Text(strings[UiTextKey.PREVIOUS_MONTH])
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = strings[UiTextKey.MONTH],
                            style = MaterialTheme.typography.labelMedium,
                        )
                        Text(
                            text = state.month.toString(),
                            style = MaterialTheme.typography.titleMedium,
                        )
                    }
                    OutlinedButton(
                        onClick = onNextMonth,
                        enabled = state.month < latestMonth,
                    ) {
                        Text(strings[UiTextKey.NEXT_MONTH])
                    }
                }

                if (showBookSelector) {
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        BookType.entries.forEachIndexed { index, book ->
                            SegmentedButton(
                                selected = state.book == book,
                                onClick = { onSelectBook(book) },
                                shape = SegmentedButtonDefaults.itemShape(
                                    index = index,
                                    count = BookType.entries.size,
                                ),
                            ) {
                                Text(
                                    strings[
                                        if (book == BookType.GHAR) {
                                            UiTextKey.GHAR
                                        } else {
                                            UiTextKey.KAROBAR
                                        }
                                    ],
                                )
                            }
                        }
                    }
                }

                if (state.loading) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
                val error = state.error
                if (error != null) {
                    Text(strings[error], color = MaterialTheme.colorScheme.error)
                }

                when (state.book) {
                    BookType.GHAR -> GharReportContent(
                        report = state.ghar,
                        loading = state.loading,
                        error = state.error,
                    )

                    BookType.KAROBAR -> KarobarReportContent(
                        report = state.karobar,
                        loading = state.loading,
                        error = state.error,
                    )
                }
            }
        }
    }
}

@Composable
private fun GharReportContent(
    report: GharReport?,
    loading: Boolean,
    error: UiTextKey?,
) {
    val strings = LocalStrings.current
    val income = report?.income ?: Money(0)
    val expenses = report?.expenses ?: Money(0)
    val empty = report == null || (income.paisa == 0L && expenses.paisa == 0L)

    ReportCard {
        ReportRow(label = strings[UiTextKey.AAMDANI], amount = income)
        ReportRow(label = strings[UiTextKey.KHARCHA], amount = expenses)
    }

    if (!loading && error == null && empty) {
        Text(
            text = strings[UiTextKey.NO_ENTRIES_THIS_MONTH],
            style = MaterialTheme.typography.bodyMedium,
        )
    }

    val categories = report?.expensesByCategory.orEmpty()
    if (categories.isNotEmpty()) {
        Text(
            text = strings[UiTextKey.EXPENSES_BY_CATEGORY],
            style = MaterialTheme.typography.titleMedium,
        )
        ReportCard {
            categories.forEach { total ->
                ReportRow(
                    label = categoryTotalLabel(total, strings),
                    amount = total.total,
                )
            }
        }
    }
}

@Composable
private fun KarobarReportContent(
    report: KarobarReport?,
    loading: Boolean,
    error: UiTextKey?,
) {
    val strings = LocalStrings.current
    val sales = report?.sales ?: Money(0)
    val cashReceived = report?.cashReceived ?: Money(0)
    val expenses = report?.expenses ?: Money(0)
    val outstandingUdhaar = report?.outstandingUdhaar ?: Money(0)
    val empty = report == null ||
        (sales.paisa == 0L && cashReceived.paisa == 0L && expenses.paisa == 0L)

    ReportCard {
        ReportRow(label = strings[UiTextKey.SALES], amount = sales)
        ReportRow(label = strings[UiTextKey.CASH_RECEIVED], amount = cashReceived)
        ReportRow(label = strings[UiTextKey.EXPENSES], amount = expenses)
        ReportRow(label = strings[UiTextKey.UDHAAR_BAQI], amount = outstandingUdhaar)
    }

    if (!loading && error == null && empty) {
        Text(
            text = strings[UiTextKey.NO_ENTRIES_THIS_MONTH],
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

@Composable
private fun ReportCard(content: @Composable () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            content()
        }
    }
}

@Composable
private fun ReportRow(label: String, amount: Money) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        MoneyText(amount, style = MaterialTheme.typography.titleMedium)
    }
}

private fun categoryTotalLabel(total: CategoryTotal, strings: pk.khidmat.gharkarobar.ui.i18n.UiStrings): String {
    val nameKey = total.nameKey?.let { key ->
        when (key) {
            "category.food" -> UiTextKey.CATEGORY_FOOD
            "category.transport" -> UiTextKey.CATEGORY_TRANSPORT
            "category.bills" -> UiTextKey.CATEGORY_BILLS
            "category.health" -> UiTextKey.CATEGORY_HEALTH
            "category.education" -> UiTextKey.CATEGORY_EDUCATION
            "category.household" -> UiTextKey.CATEGORY_HOUSEHOLD
            "category.other" -> UiTextKey.CATEGORY_OTHER
            "category.income" -> UiTextKey.CATEGORY_INCOME
            "category.other_income" -> UiTextKey.CATEGORY_OTHER_INCOME
            "category.stock" -> UiTextKey.CATEGORY_STOCK
            "category.shop" -> UiTextKey.CATEGORY_SHOP
            else -> null
        }
    }
    if (nameKey != null) return strings[nameKey]
    val customName = total.customName?.trim().orEmpty()
    if (customName.isNotEmpty()) return customName
    val systemKey = when (total.categoryId) {
        "sys-ghar-food" -> UiTextKey.CATEGORY_FOOD
        "sys-ghar-transport" -> UiTextKey.CATEGORY_TRANSPORT
        "sys-ghar-bills" -> UiTextKey.CATEGORY_BILLS
        "sys-ghar-health" -> UiTextKey.CATEGORY_HEALTH
        "sys-ghar-education" -> UiTextKey.CATEGORY_EDUCATION
        "sys-ghar-household" -> UiTextKey.CATEGORY_HOUSEHOLD
        "sys-ghar-other" -> UiTextKey.CATEGORY_OTHER
        "sys-ghar-income" -> UiTextKey.CATEGORY_INCOME
        "sys-ghar-other-income" -> UiTextKey.CATEGORY_OTHER_INCOME
        "sys-karobar-stock" -> UiTextKey.CATEGORY_STOCK
        "sys-karobar-transport" -> UiTextKey.CATEGORY_TRANSPORT
        "sys-karobar-shop" -> UiTextKey.CATEGORY_SHOP
        "sys-karobar-other" -> UiTextKey.CATEGORY_OTHER
        else -> null
    }
    return systemKey?.let { strings[it] } ?: strings[UiTextKey.CATEGORY_OTHER]
}
