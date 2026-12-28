package pk.khidmat.gharkarobar.ui.transfer

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import pk.khidmat.gharkarobar.ui.components.AmountField
import pk.khidmat.gharkarobar.ui.components.MoneyText
import pk.khidmat.gharkarobar.ui.components.PrimaryButton
import pk.khidmat.gharkarobar.ui.components.SecondaryButton
import pk.khidmat.gharkarobar.ui.ghar.ChipOptionRow
import pk.khidmat.gharkarobar.ui.ghar.formatInputAmount
import pk.khidmat.gharkarobar.ui.ghar.parsePositiveAmount
import pk.khidmat.gharkarobar.ui.i18n.UiTextKey
import pk.khidmat.gharkarobar.ui.theme.LocalStrings

internal fun transferDirectionFor(txn: LedgerTransactionEntity): TransferDirection? = when (txn.kind) {
    TxnKind.CROSS_BOOK_OUT -> when (txn.book) {
        BookType.GHAR -> TransferDirection.GHAR_TO_KAROBAR
        BookType.KAROBAR -> TransferDirection.KAROBAR_TO_GHAR
    }

    TxnKind.CROSS_BOOK_IN -> when (txn.book) {
        BookType.GHAR -> TransferDirection.KAROBAR_TO_GHAR
        BookType.KAROBAR -> TransferDirection.GHAR_TO_KAROBAR
    }

    else -> null
}

internal fun transferDirectionLabelKey(direction: TransferDirection): UiTextKey = when (direction) {
    TransferDirection.KAROBAR_TO_GHAR -> UiTextKey.TRANSFER_KAROBAR_TO_GHAR_LABEL
    TransferDirection.GHAR_TO_KAROBAR -> UiTextKey.TRANSFER_GHAR_TO_KAROBAR_LABEL
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransferSheet(
    state: CrossBookTransferUiState,
    bothBooksEnabled: Boolean,
    initialDirection: TransferDirection,
    onTransfer: (TransferDirection, String, String, Money, String?) -> Unit,
    onUpdateEditing: (Money, String?) -> Unit,
    onDeleteEditing: () -> Unit,
    onCancelEdit: () -> Unit,
    onDismiss: () -> Unit,
    onTransferSaved: () -> Unit,
) {
    val strings = LocalStrings.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val editor = state.editing

    var direction by remember(initialDirection) { mutableStateOf(initialDirection) }
    var fromAccountId by remember { mutableStateOf<String?>(null) }
    var toAccountId by remember { mutableStateOf<String?>(null) }
    var createAmountInput by remember { mutableStateOf("") }
    var createNote by remember { mutableStateOf("") }

    var editAmountInput by remember(editor?.groupId) {
        mutableStateOf(editor?.let { formatInputAmount(it.amount) }.orEmpty())
    }
    var editNote by remember(editor?.groupId) {
        mutableStateOf(editor?.note.orEmpty())
    }

    LaunchedEffect(state.info) {
        if (state.info != null) {
            createAmountInput = ""
            createNote = ""
            fromAccountId = null
            toAccountId = null
            onTransferSaved()
        }
    }

    ModalBottomSheet(
        onDismissRequest = {
            if (editor != null) onCancelEdit()
            onDismiss()
        },
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = if (editor == null) {
                    strings[UiTextKey.TRANSFER]
                } else {
                    strings[UiTextKey.EDIT_TRANSFER]
                },
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                text = strings[UiTextKey.TRANSFER_EXPLANATION],
                style = MaterialTheme.typography.bodyMedium,
            )

            if (editor != null) {
                Text(
                    text = strings[transferDirectionLabelKey(editor.direction)],
                    style = MaterialTheme.typography.titleSmall,
                )
                val parsed = parsePositiveAmount(editAmountInput)
                AmountField(
                    value = editAmountInput,
                    onValueChange = { editAmountInput = it },
                    label = strings[UiTextKey.AMOUNT],
                    error = if (editAmountInput.isNotEmpty() && parsed == null) {
                        strings[UiTextKey.INVALID_AMOUNT]
                    } else {
                        null
                    },
                )
                OutlinedTextField(
                    value = editNote,
                    onValueChange = { editNote = it },
                    label = { Text(strings[UiTextKey.NOTE]) },
                    modifier = Modifier.fillMaxWidth(),
                )
                val error = state.error
                if (error != null) {
                    Text(strings[error], color = MaterialTheme.colorScheme.error)
                }
                PrimaryButton(
                    text = strings[UiTextKey.SAVE],
                    onClick = {
                        val amount = parsed ?: return@PrimaryButton
                        onUpdateEditing(amount, editNote.trim().ifEmpty { null })
                    },
                    enabled = parsed != null && !state.saving,
                )
                SecondaryButton(
                    text = strings[UiTextKey.CONFIRM_DELETE],
                    onClick = onDeleteEditing,
                    enabled = !state.saving,
                )
                SecondaryButton(
                    text = strings[UiTextKey.CANCEL],
                    onClick = onDismiss,
                )
            } else if (!bothBooksEnabled) {
                Text(
                    text = strings[UiTextKey.TRANSFER_NEEDS_BOTH_BOOKS],
                    style = MaterialTheme.typography.bodyMedium,
                )
                SecondaryButton(
                    text = strings[UiTextKey.CANCEL],
                    onClick = onDismiss,
                )
            } else {
                DirectionChoices(
                    selected = direction,
                    onSelect = { newDirection ->
                        if (newDirection != direction) {
                            direction = newDirection
                            fromAccountId = null
                            toAccountId = null
                        }
                    },
                )

                val sourceAccounts = if (direction.sourceBook() == BookType.GHAR) {
                    state.gharAccounts
                } else {
                    state.karobarAccounts
                }
                val destinationAccounts = if (direction.destinationBook() == BookType.GHAR) {
                    state.gharAccounts
                } else {
                    state.karobarAccounts
                }

                if (state.loading && state.gharAccounts.isEmpty() && state.karobarAccounts.isEmpty()) {
                    Text(
                        text = strings[UiTextKey.LOADING],
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                if (sourceAccounts.isEmpty()) {
                    Text(
                        text = strings[UiTextKey.EMPTY_MESSAGE],
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                ChipOptionRow(
                    label = strings[UiTextKey.FROM_ACCOUNT],
                    options = sourceAccounts.map { it.account.id to it.account.name },
                    selectedId = fromAccountId,
                    onSelect = { fromAccountId = it },
                )
                val source = sourceAccounts.firstOrNull { it.account.id == fromAccountId }
                val parsed = parsePositiveAmount(createAmountInput)
                if (source != null) {
                    TransferBalanceRow(
                        label = strings[UiTextKey.CURRENT_BALANCE],
                        amount = source.balance,
                    )
                    if (parsed != null) {
                        TransferBalanceRow(
                            label = strings[UiTextKey.BALANCE_AFTER_TRANSFER],
                            amount = source.balance - parsed,
                        )
                    }
                }
                ChipOptionRow(
                    label = strings[UiTextKey.TO_ACCOUNT],
                    options = destinationAccounts.map { it.account.id to it.account.name },
                    selectedId = toAccountId,
                    onSelect = { toAccountId = it },
                )
                AmountField(
                    value = createAmountInput,
                    onValueChange = { createAmountInput = it },
                    label = strings[UiTextKey.AMOUNT],
                    error = if (createAmountInput.isNotEmpty() && parsed == null) {
                        strings[UiTextKey.INVALID_AMOUNT]
                    } else {
                        null
                    },
                )
                OutlinedTextField(
                    value = createNote,
                    onValueChange = { createNote = it },
                    label = { Text(strings[UiTextKey.NOTE]) },
                    modifier = Modifier.fillMaxWidth(),
                )
                val error = state.error
                if (error != null) {
                    Text(strings[error], color = MaterialTheme.colorScheme.error)
                }
                val exceedsBalance = parsed != null && source != null && parsed > source.balance
                if (exceedsBalance) {
                    Text(
                        text = strings[UiTextKey.NOT_ENOUGH_IN_ACCOUNT],
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                val canSave = parsed != null &&
                    fromAccountId != null &&
                    toAccountId != null &&
                    source != null &&
                    !exceedsBalance &&
                    !state.saving
                PrimaryButton(
                    text = strings[UiTextKey.SAVE],
                    onClick = {
                        val amount = parsed ?: return@PrimaryButton
                        val from = fromAccountId ?: return@PrimaryButton
                        val to = toAccountId ?: return@PrimaryButton
                        onTransfer(direction, from, to, amount, createNote.trim().ifEmpty { null })
                    },
                    enabled = canSave,
                )
                SecondaryButton(
                    text = strings[UiTextKey.CANCEL],
                    onClick = onDismiss,
                )
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun DirectionChoices(
    selected: TransferDirection,
    onSelect: (TransferDirection) -> Unit,
) {
    val strings = LocalStrings.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        TransferDirection.entries.forEach { direction ->
            val isSelected = selected == direction
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelect(direction) },
                color = if (isSelected) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceVariant
                },
                shape = MaterialTheme.shapes.medium,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    RadioButton(
                        selected = isSelected,
                        onClick = { onSelect(direction) },
                    )
                    Text(
                        text = strings[transferDirectionLabelKey(direction)],
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }
    }
}

@Composable
private fun TransferBalanceRow(label: String, amount: Money) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        MoneyText(amount, style = MaterialTheme.typography.titleMedium)
    }
}
