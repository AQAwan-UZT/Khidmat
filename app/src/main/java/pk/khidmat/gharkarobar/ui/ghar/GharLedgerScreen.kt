package pk.khidmat.gharkarobar.ui.ghar

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import pk.khidmat.gharkarobar.data.local.LedgerTransactionEntity
import pk.khidmat.gharkarobar.domain.model.BookType
import pk.khidmat.gharkarobar.domain.model.TxnKind
import pk.khidmat.gharkarobar.domain.money.Money
import pk.khidmat.gharkarobar.ui.components.MoneyText
import pk.khidmat.gharkarobar.ui.i18n.UiTextKey
import pk.khidmat.gharkarobar.ui.theme.LocalStrings
import pk.khidmat.gharkarobar.ui.theme.ModeTheme

@Composable
fun GharLedgerScreen(
    state: GharUiState,
    onSearch: (String) -> Unit,
    onUpdate: (String, Money, String?, String?, String?, Long) -> Unit,
    onDelete: (String) -> Unit,
    onOpenReports: () -> Unit,
    onEditTransfer: (LedgerTransactionEntity) -> Unit,
) {
    val strings = LocalStrings.current
    var editing by remember { mutableStateOf<LedgerTransactionEntity?>(null) }
    val allCategories = state.expenseCategories + state.incomeCategories

    ModeTheme(BookType.GHAR) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            if (state.loading && state.home == null) {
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
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = strings[UiTextKey.HISAAB],
                            style = MaterialTheme.typography.titleLarge,
                        )
                        TextButton(onClick = onOpenReports) {
                            Text(strings[UiTextKey.REPORTS])
                        }
                    }
                    OutlinedTextField(
                        value = state.search,
                        onValueChange = onSearch,
                        label = { Text(strings[UiTextKey.SEARCH]) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (state.transactions.isEmpty()) {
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
                            items(state.transactions, key = { it.id }) { txn ->
                                val isTransfer = txn.transferGroupId != null &&
                                    (txn.kind == TxnKind.CROSS_BOOK_OUT || txn.kind == TxnKind.CROSS_BOOK_IN)
                                TransactionRow(
                                    txn = txn,
                                    category = categoryLabel(txn.categoryId, allCategories, strings)
                                        ?: kindLabel(txn.kind, strings),
                                    familyName = state.familyMembers
                                        .firstOrNull { it.id == txn.contactId }
                                        ?.name,
                                    editable = isEditableOrdinary(txn),
                                    isCrossBookTransfer = isTransfer,
                                    onClick = { editing = txn },
                                    onEditTransfer = { onEditTransfer(txn) },
                                    onDeleteTransfer = { onEditTransfer(txn) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    editing?.let { txn ->
        ExpenseEditDialog(
            txn = txn,
            state = state,
            onSave = { amount, categoryId, contactId, note, atMillis ->
                onUpdate(txn.id, amount, categoryId, contactId, note, atMillis)
                editing = null
            },
            onDelete = {
                onDelete(txn.id)
                editing = null
            },
            onDismiss = { editing = null },
        )
    }
}

@Composable
private fun TransactionRow(
    txn: LedgerTransactionEntity,
    category: String,
    familyName: String?,
    editable: Boolean,
    isCrossBookTransfer: Boolean,
    onClick: () -> Unit,
    onEditTransfer: () -> Unit,
    onDeleteTransfer: () -> Unit,
) {
    val strings = LocalStrings.current
    val modifier = if (editable || isCrossBookTransfer) {
        Modifier
            .fillMaxWidth()
            .clickable(onClick = if (isCrossBookTransfer) onEditTransfer else onClick)
    } else {
        Modifier.fillMaxWidth()
    }
    Card(modifier = modifier) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(category, style = MaterialTheme.typography.titleMedium)
                MoneyText(
                    value = signedAmount(txn),
                    style = MaterialTheme.typography.titleMedium,
                )
            }
            if (familyName != null) {
                Text(familyName, style = MaterialTheme.typography.bodySmall)
            }
            val note = txn.note
            if (!note.isNullOrBlank()) {
                Text(note, style = MaterialTheme.typography.bodyMedium)
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(formatMillisDate(txn.occurredAtEpochMillis), style = MaterialTheme.typography.bodySmall)
                Text(formatMillisTime(txn.occurredAtEpochMillis), style = MaterialTheme.typography.bodySmall)
            }
            if (isCrossBookTransfer) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(onClick = onEditTransfer) {
                        Text(strings[UiTextKey.EDIT])
                    }
                    TextButton(onClick = onDeleteTransfer) {
                        Text(strings[UiTextKey.DELETE], color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
    }
}
