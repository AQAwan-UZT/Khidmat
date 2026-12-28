package pk.khidmat.gharkarobar.ui.karobar

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import pk.khidmat.gharkarobar.domain.model.BookType
import pk.khidmat.gharkarobar.domain.money.Money
import pk.khidmat.gharkarobar.ui.components.MoneyText
import pk.khidmat.gharkarobar.ui.i18n.UiTextKey
import pk.khidmat.gharkarobar.ui.theme.LocalStrings
import pk.khidmat.gharkarobar.ui.theme.ModeTheme

@Composable
fun KarobarHomeScreen(
    state: KarobarUiState,
    onCashSale: () -> Unit,
    onCreditSale: () -> Unit,
    onPayment: () -> Unit,
    onBusinessExpense: () -> Unit,
    onNewCustomer: () -> Unit,
    nudge: @Composable () -> Unit = {},
) {
    val strings = LocalStrings.current
    ModeTheme(BookType.KAROBAR) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            val summary = state.summary
            if (state.loading && summary == null) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    nudge()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        SummaryCard(
                            label = strings[UiTextKey.TODAY_SALES],
                            amount = summary?.todaySales ?: Money(0),
                            modifier = Modifier.weight(1f),
                        )
                        SummaryCard(
                            label = strings[UiTextKey.CASH_RECEIVED],
                            amount = summary?.cashReceived ?: Money(0),
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        SummaryCard(
                            label = strings[UiTextKey.TODAY_EXPENSES],
                            amount = summary?.todayExpenses ?: Money(0),
                            modifier = Modifier.weight(1f),
                        )
                        SummaryCard(
                            label = strings[UiTextKey.UDHAAR_REMAINING],
                            amount = summary?.outstandingUdhaar ?: Money(0),
                            modifier = Modifier.weight(1f).testTag("karobar_udhaar"),
                        )
                    }
                    val advances = summary?.advances ?: Money(0)
                    if (advances.paisa > 0L) {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                            ),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = strings[UiTextKey.ADVANCES],
                                    style = MaterialTheme.typography.titleSmall,
                                )
                                MoneyText(advances, style = MaterialTheme.typography.titleMedium)
                            }
                        }
                    }

                    Text(
                        text = strings[UiTextKey.ADD],
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Button(
                            onClick = onCashSale,
                            modifier = Modifier.weight(1f).heightIn(min = 52.dp),
                        ) { Text(strings[UiTextKey.CASH_SALE]) }
                        OutlinedButton(
                            onClick = onCreditSale,
                            modifier = Modifier.weight(1f).heightIn(min = 52.dp),
                        ) { Text(strings[UiTextKey.CREDIT_SALE]) }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        OutlinedButton(
                            onClick = onPayment,
                            modifier = Modifier.weight(1f).heightIn(min = 52.dp),
                        ) { Text(strings[UiTextKey.PAYMENT_MILA]) }
                        OutlinedButton(
                            onClick = onBusinessExpense,
                            modifier = Modifier.weight(1f).heightIn(min = 52.dp),
                        ) { Text(strings[UiTextKey.BUSINESS_EXPENSE]) }
                    }
                    OutlinedButton(
                        onClick = onNewCustomer,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                    ) { Text(strings[UiTextKey.NAYA_CUSTOMER]) }
                }
            }
        }
    }
}

@Composable
private fun SummaryCard(
    label: String,
    amount: Money,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(label, style = MaterialTheme.typography.bodyMedium)
            MoneyText(amount, style = MaterialTheme.typography.titleLarge)
        }
    }
}
