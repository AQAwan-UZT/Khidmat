package pk.khidmat.gharkarobar.ui.karobar

import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import pk.khidmat.gharkarobar.data.local.LedgerTransactionEntity
import pk.khidmat.gharkarobar.data.repository.CustomerBalance
import pk.khidmat.gharkarobar.domain.model.BookType
import pk.khidmat.gharkarobar.domain.model.TxnKind
import pk.khidmat.gharkarobar.domain.money.Money
import pk.khidmat.gharkarobar.ui.components.MoneyText
import pk.khidmat.gharkarobar.ui.ghar.formatLocalDate
import pk.khidmat.gharkarobar.ui.ghar.formatMillisDate
import pk.khidmat.gharkarobar.ui.ghar.formatMillisTime
import pk.khidmat.gharkarobar.ui.i18n.UiTextKey
import pk.khidmat.gharkarobar.ui.theme.LocalStrings
import pk.khidmat.gharkarobar.ui.theme.ModeTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KarobarCustomersScreen(
    state: KarobarUiState,
    onSearch: (String) -> Unit,
    onSelectCustomer: (String) -> Unit,
    onClearCustomer: () -> Unit,
) {
    val strings = LocalStrings.current
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val query = state.search.trim()
    val visibleCustomers = if (query.isEmpty()) {
        state.customers
    } else {
        state.customers.filter { item ->
            item.customer.name.contains(query, ignoreCase = true) ||
                item.customer.phone?.contains(query, ignoreCase = true) == true
        }
    }

    ModeTheme(BookType.KAROBAR) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            if (state.loading && state.summary == null) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedTextField(
                        value = state.search,
                        onValueChange = onSearch,
                        label = { Text(strings[UiTextKey.SEARCH]) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (visibleCustomers.isEmpty()) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(strings[UiTextKey.EMPTY_TITLE], style = MaterialTheme.typography.titleMedium)
                                Text(
                                    strings[UiTextKey.EMPTY_MESSAGE],
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.padding(top = 6.dp),
                                )
                            }
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items(visibleCustomers, key = { it.customer.id }) { customer ->
                                CustomerCard(
                                    customer = customer,
                                    onClick = { onSelectCustomer(customer.customer.id) },
                                )
                            }
                        }
                    }
                }
            }
        }

        state.selectedCustomer?.let { selected ->
        ModalBottomSheet(onDismissRequest = onClearCustomer, sheetState = sheetState) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                val customer = selected.customer
                Text(customer.name, style = MaterialTheme.typography.headlineSmall)
                val phone = customer.phone
                if (!phone.isNullOrBlank()) {
                    Text(phone, style = MaterialTheme.typography.bodyMedium)
                }
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = if (selected.balance.paisa < 0L) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    },
                    shape = MaterialTheme.shapes.medium,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = balanceLabel(selected.balance, strings),
                            style = MaterialTheme.typography.titleSmall,
                        )
                        MoneyText(
                            balanceDisplayAmount(selected.balance),
                            style = MaterialTheme.typography.titleMedium,
                        )
                    }
                }
                if (selected.balance.paisa > 0L) {
                    Button(
                        onClick = {
                            val message = ReminderMessageBuilder.build(
                                customerName = customer.name,
                                balance = selected.balance,
                                language = strings.language,
                            )
                            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, message)
                            }
                            context.startActivity(
                                Intent.createChooser(
                                    sendIntent,
                                    strings[UiTextKey.SHARE_REMINDER_TITLE],
                                ),
                            )
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                    ) {
                        Text(strings[UiTextKey.WHATSAPP_REMINDER])
                    }
                }
                Text(
                    text = strings[UiTextKey.CUSTOMER_LEDGER],
                    style = MaterialTheme.typography.titleMedium,
                )
                if (state.selectedCustomerLedger.isEmpty()) {
                    Text(strings[UiTextKey.EMPTY_MESSAGE], style = MaterialTheme.typography.bodyMedium)
                } else {
                    state.selectedCustomerLedger.forEach { txn ->
                        CustomerLedgerRow(txn)
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
        }
    }
}

@Composable
private fun CustomerCard(
    customer: CustomerBalance,
    onClick: () -> Unit,
) {
    val strings = LocalStrings.current
    val balance = customer.balance
    val containerColor = when {
        balance.paisa < 0L -> MaterialTheme.colorScheme.primaryContainer
        balance.paisa > 0L -> MaterialTheme.colorScheme.surfaceVariant
        else -> MaterialTheme.colorScheme.surface
    }
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = containerColor),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(customer.customer.name, style = MaterialTheme.typography.titleMedium)
                val phone = customer.customer.phone
                if (!phone.isNullOrBlank()) {
                    Text(phone, style = MaterialTheme.typography.bodySmall)
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = balanceLabel(balance, strings),
                    style = MaterialTheme.typography.labelMedium,
                )
                MoneyText(
                    balanceDisplayAmount(balance),
                    style = MaterialTheme.typography.titleMedium,
                )
            }
        }
    }
}

@Composable
private fun CustomerLedgerRow(txn: LedgerTransactionEntity) {
    val strings = LocalStrings.current
    val title = when (txn.kind) {
        TxnKind.CUSTOMER_OPENING_BALANCE -> strings[UiTextKey.OPENING_BALANCE]
        TxnKind.SALE_CREDIT -> strings[UiTextKey.CREDIT_SALE]
        TxnKind.PAYMENT_RECEIVED -> strings[UiTextKey.PAYMENT_MILA]
        else -> karobarKindLabel(txn.kind, strings)
    }
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                MoneyText(
                    signedCustomerLedgerAmount(txn),
                    style = MaterialTheme.typography.titleSmall,
                )
            }
            val note = txn.note
            if (!note.isNullOrBlank()) {
                Text(note, style = MaterialTheme.typography.bodyMedium)
            }
            txn.dueDateEpochDay?.let { epochDay ->
                Text(
                    text = "${strings[UiTextKey.DUE_DATE]}: ${formatLocalDate(LocalDate.ofEpochDay(epochDay))}",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(formatMillisDate(txn.occurredAtEpochMillis), style = MaterialTheme.typography.bodySmall)
                Text(formatMillisTime(txn.occurredAtEpochMillis), style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
