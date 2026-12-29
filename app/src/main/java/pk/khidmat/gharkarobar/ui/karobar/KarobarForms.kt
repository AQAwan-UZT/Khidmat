package pk.khidmat.gharkarobar.ui.karobar

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import java.io.File
import java.time.Instant
import java.time.LocalDate
import pk.khidmat.gharkarobar.data.local.CategoryEntity
import pk.khidmat.gharkarobar.data.local.LedgerTransactionEntity
import pk.khidmat.gharkarobar.domain.model.BookType
import pk.khidmat.gharkarobar.domain.model.TxnKind
import pk.khidmat.gharkarobar.domain.money.Money
import pk.khidmat.gharkarobar.ui.components.AmountField
import pk.khidmat.gharkarobar.ui.components.MoneyText
import pk.khidmat.gharkarobar.ui.components.PrimaryButton
import pk.khidmat.gharkarobar.ui.components.ReceiptPhotoThumbnail
import pk.khidmat.gharkarobar.ui.components.SecondaryButton
import pk.khidmat.gharkarobar.ui.components.rememberReceiptPhotoCapture
import pk.khidmat.gharkarobar.ui.ghar.ChipOptionRow
import pk.khidmat.gharkarobar.ui.ghar.DateFieldButton
import pk.khidmat.gharkarobar.ui.ghar.GHAR_ZONE
import pk.khidmat.gharkarobar.ui.ghar.GharDatePickerDialog
import pk.khidmat.gharkarobar.ui.ghar.combineDateAndKarachiTime
import pk.khidmat.gharkarobar.ui.ghar.formSaveErrorFor
import pk.khidmat.gharkarobar.ui.ghar.formatInputAmount
import pk.khidmat.gharkarobar.ui.ghar.formatLocalDate
import pk.khidmat.gharkarobar.ui.ghar.parsePositiveAmount
import pk.khidmat.gharkarobar.ui.ghar.rememberFormSaveController
import pk.khidmat.gharkarobar.ui.ghar.todayInKarachi
import pk.khidmat.gharkarobar.ui.i18n.UiStrings
import pk.khidmat.gharkarobar.ui.i18n.UiTextKey
import pk.khidmat.gharkarobar.ui.theme.LocalStrings

internal fun parseNonNegativeAmount(input: String): Money? =
    runCatching { Money.parse(input) }.getOrNull()

internal fun karobarCategoryDisplayName(category: CategoryEntity, strings: UiStrings): String {
    val key = when (category.nameKey) {
        "category.stock" -> UiTextKey.CATEGORY_STOCK
        "category.transport" -> UiTextKey.CATEGORY_TRANSPORT
        "category.shop" -> UiTextKey.CATEGORY_SHOP
        "category.other" -> UiTextKey.CATEGORY_OTHER
        else -> null
    }
    return key?.let { strings[it] } ?: category.name
}

internal fun karobarCategoryLabel(
    categoryId: String?,
    categories: List<CategoryEntity>,
    strings: UiStrings,
): String? {
    if (categoryId == null) return null
    val loaded = categories.firstOrNull { it.id == categoryId }
    if (loaded != null) return karobarCategoryDisplayName(loaded, strings)
    return when (categoryId) {
        "sys-karobar-stock" -> strings[UiTextKey.CATEGORY_STOCK]
        "sys-karobar-transport" -> strings[UiTextKey.CATEGORY_TRANSPORT]
        "sys-karobar-shop" -> strings[UiTextKey.CATEGORY_SHOP]
        "sys-karobar-other" -> strings[UiTextKey.CATEGORY_OTHER]
        else -> null
    }
}

internal fun karobarKindLabel(kind: TxnKind, strings: UiStrings): String = when (kind) {
    TxnKind.EXPENSE -> strings[UiTextKey.BUSINESS_EXPENSE]
    TxnKind.INCOME -> strings[UiTextKey.AAMDANI]
    TxnKind.SALE_CASH -> strings[UiTextKey.CASH_SALE]
    TxnKind.SALE_CREDIT -> strings[UiTextKey.CREDIT_SALE]
    TxnKind.PAYMENT_RECEIVED -> strings[UiTextKey.PAYMENT_MILA]
    TxnKind.CUSTOMER_OPENING_BALANCE -> strings[UiTextKey.OPENING_BALANCE]
    TxnKind.TRANSFER_OUT, TxnKind.TRANSFER_IN -> strings[UiTextKey.TRANSFER]
    TxnKind.CROSS_BOOK_OUT -> strings[UiTextKey.KAROBAR_TO_GHAR]
    TxnKind.CROSS_BOOK_IN -> strings[UiTextKey.GHAR_TO_KAROBAR]
}

internal fun isEditableBusinessExpense(txn: LedgerTransactionEntity): Boolean =
    txn.book == BookType.KAROBAR &&
        txn.kind == TxnKind.EXPENSE &&
        txn.reserveId == null &&
        txn.transferGroupId == null

internal fun signedKarobarAmount(txn: LedgerTransactionEntity): Money = when (txn.kind) {
    TxnKind.EXPENSE, TxnKind.TRANSFER_OUT, TxnKind.CROSS_BOOK_OUT -> Money(-txn.amountPaisa)
    else -> Money(txn.amountPaisa)
}

internal fun signedCustomerLedgerAmount(txn: LedgerTransactionEntity): Money = when (txn.kind) {
    TxnKind.PAYMENT_RECEIVED -> Money(-txn.amountPaisa)
    else -> Money(txn.amountPaisa)
}

internal fun balanceLabel(balance: Money, strings: UiStrings): String = when {
    balance.paisa > 0L -> strings[UiTextKey.UDHAAR_REMAINING]
    balance.paisa < 0L -> strings[UiTextKey.ADVANCE]
    else -> strings[UiTextKey.BALANCE]
}

internal fun balanceDisplayAmount(balance: Money): Money =
    if (balance.paisa < 0L) Money(-balance.paisa) else balance

@Composable
private fun KarobarFormScaffold(
    title: String,
    onCancel: () -> Unit,
    cancelEnabled: Boolean = true,
    error: UiTextKey? = null,
    content: @Composable () -> Unit,
) {
    val strings = LocalStrings.current
    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(title, style = MaterialTheme.typography.headlineSmall)
            content()
            if (error != null) {
                Text(strings[error], color = MaterialTheme.colorScheme.error)
            }
            Spacer(Modifier.height(4.dp))
            OutlinedButton(
                onClick = onCancel,
                enabled = cancelEnabled,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(strings[UiTextKey.CANCEL])
            }
        }
    }
}

@Composable
internal fun KarobarCustomerFormScreen(
    state: KarobarUiState,
    onSave: (String, String?, Money) -> Unit,
    onDone: () -> Unit,
) {
    val strings = LocalStrings.current
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var openingInput by remember { mutableStateOf("") }
    val openingParsed = if (openingInput.isBlank()) Money(0) else parseNonNegativeAmount(openingInput)
    val openingInvalid = openingInput.isNotBlank() && openingParsed == null
    val save = rememberFormSaveController(state.formSaveToken, state.formSaveErrorToken, onDone)
    val saveError = formSaveErrorFor(state.formSaveErrorToken, state.formSaveError, save)
    val canSave = name.isNotBlank() && !openingInvalid && !state.busy && !save.submitted

    KarobarFormScaffold(
        title = strings[UiTextKey.NAYA_CUSTOMER],
        onCancel = onDone,
        cancelEnabled = !state.busy && !save.submitted,
        error = saveError,
    ) {
        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text(strings[UiTextKey.CUSTOMER_NAME]) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = phone,
            onValueChange = { phone = it },
            label = { Text("${strings[UiTextKey.PHONE]} (${strings[UiTextKey.OPTIONAL]})") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            modifier = Modifier.fillMaxWidth(),
        )
        AmountField(
            value = openingInput,
            onValueChange = { openingInput = it },
            label = "${strings[UiTextKey.OPENING_UDHAAR]} (${strings[UiTextKey.OPTIONAL]})",
            error = if (openingInvalid) strings[UiTextKey.INVALID_AMOUNT] else null,
        )
        Text(
            text = strings[UiTextKey.OPENING_UDHAAR_HELP],
            style = MaterialTheme.typography.bodySmall,
        )
        PrimaryButton(
            text = strings[UiTextKey.SAVE],
            onClick = {
                val opening = openingParsed ?: return@PrimaryButton
                save.submit {
                    onSave(name.trim(), phone.trim().ifEmpty { null }, opening)
                }
            },
            enabled = canSave,
        )
    }
}

@Composable
internal fun KarobarCashSaleFormScreen(
    state: KarobarUiState,
    onSave: (String, Money, String?, Long) -> Unit,
    onDone: () -> Unit,
) {
    val strings = LocalStrings.current
    val nowMillis = remember { System.currentTimeMillis() }
    var amountInput by remember { mutableStateOf("") }
    var accountId by remember { mutableStateOf<String?>(null) }
    val effectiveAccountId = accountId ?: state.accounts.firstOrNull()?.account?.id
    var note by remember { mutableStateOf("") }
    var selectedDate by remember { mutableStateOf(todayInKarachi(nowMillis)) }
    var showDatePicker by remember { mutableStateOf(false) }
    val save = rememberFormSaveController(state.formSaveToken, state.formSaveErrorToken, onDone)
    val saveError = formSaveErrorFor(state.formSaveErrorToken, state.formSaveError, save)
    val parsed = parsePositiveAmount(amountInput)
    val canSave = parsed != null && effectiveAccountId != null && !state.busy && !save.submitted

    KarobarFormScaffold(
        title = strings[UiTextKey.CASH_SALE],
        onCancel = onDone,
        cancelEnabled = !state.busy && !save.submitted,
        error = saveError,
    ) {
        AmountField(
            value = amountInput,
            onValueChange = { amountInput = it },
            label = strings[UiTextKey.AMOUNT],
            error = if (amountInput.isNotEmpty() && parsed == null) strings[UiTextKey.INVALID_AMOUNT] else null,
        )
        ChipOptionRow(
            label = strings[UiTextKey.ACCOUNT],
            options = state.accounts.map { it.account.id to it.account.name },
            selectedId = effectiveAccountId,
            onSelect = { accountId = it },
        )
        OutlinedTextField(
            value = note,
            onValueChange = { note = it },
            label = { Text(strings[UiTextKey.NOTE]) },
            modifier = Modifier.fillMaxWidth(),
        )
        DateFieldButton(selectedDate = selectedDate, onClick = { showDatePicker = true })
        PrimaryButton(
            text = strings[UiTextKey.SAVE],
            onClick = {
                val amount = parsed ?: return@PrimaryButton
                val account = effectiveAccountId ?: return@PrimaryButton
                save.submit {
                    onSave(
                        account,
                        amount,
                        note.trim().ifEmpty { null },
                        combineDateAndKarachiTime(selectedDate, nowMillis),
                    )
                }
            },
            enabled = canSave,
        )
    }
    if (showDatePicker) {
        GharDatePickerDialog(
            initialDate = selectedDate,
            onDateSelected = {
                selectedDate = it
                showDatePicker = false
            },
            onDismiss = { showDatePicker = false },
        )
    }
}

@Composable
internal fun KarobarCreditSaleFormScreen(
    state: KarobarUiState,
    onSave: (String, Money, String?, LocalDate?, Long) -> Unit,
    onDone: () -> Unit,
) {
    val strings = LocalStrings.current
    val nowMillis = remember { System.currentTimeMillis() }
    var customerId by remember { mutableStateOf<String?>(null) }
    val effectiveCustomerId = customerId ?: state.customers.firstOrNull()?.customer?.id
    var amountInput by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var dueDate by remember { mutableStateOf<LocalDate?>(null) }
    var selectedDate by remember { mutableStateOf(todayInKarachi(nowMillis)) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showDueDatePicker by remember { mutableStateOf(false) }
    val save = rememberFormSaveController(state.formSaveToken, state.formSaveErrorToken, onDone)
    val saveError = formSaveErrorFor(state.formSaveErrorToken, state.formSaveError, save)
    val parsed = parsePositiveAmount(amountInput)
    val canSave = parsed != null &&
        effectiveCustomerId != null &&
        !state.busy &&
        !save.submitted

    KarobarFormScaffold(
        title = strings[UiTextKey.CREDIT_SALE],
        onCancel = onDone,
        cancelEnabled = !state.busy && !save.submitted,
        error = saveError,
    ) {
        if (state.customers.isEmpty()) {
            Text(strings[UiTextKey.EMPTY_MESSAGE], style = MaterialTheme.typography.bodyMedium)
        }
        ChipOptionRow(
            label = strings[UiTextKey.CUSTOMER_NAME],
            options = state.customers.map { it.customer.id to it.customer.name },
            selectedId = effectiveCustomerId,
            onSelect = { customerId = it },
        )
        AmountField(
            value = amountInput,
            onValueChange = { amountInput = it },
            label = strings[UiTextKey.AMOUNT],
            error = if (amountInput.isNotEmpty() && parsed == null) strings[UiTextKey.INVALID_AMOUNT] else null,
        )
        OutlinedTextField(
            value = note,
            onValueChange = { note = it },
            label = { Text(strings[UiTextKey.NOTE]) },
            modifier = Modifier.fillMaxWidth(),
        )
        DateFieldButton(selectedDate = selectedDate, onClick = { showDatePicker = true })
        OutlinedButton(
            onClick = { showDueDatePicker = true },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                dueDate?.let { "${strings[UiTextKey.DUE_DATE]}: ${formatLocalDate(it)}" }
                    ?: "${strings[UiTextKey.DUE_DATE]} (${strings[UiTextKey.OPTIONAL]})",
            )
        }
        if (dueDate != null) {
            TextButton(onClick = { dueDate = null }) {
                Text(strings[UiTextKey.NONE])
            }
        }
        PrimaryButton(
            text = strings[UiTextKey.SAVE],
            onClick = {
                val amount = parsed ?: return@PrimaryButton
                val customer = effectiveCustomerId ?: return@PrimaryButton
                save.submit {
                    onSave(
                        customer,
                        amount,
                        note.trim().ifEmpty { null },
                        dueDate,
                        combineDateAndKarachiTime(selectedDate, nowMillis),
                    )
                }
            },
            enabled = canSave,
        )
    }
    if (showDatePicker) {
        GharDatePickerDialog(
            initialDate = selectedDate,
            onDateSelected = {
                selectedDate = it
                showDatePicker = false
            },
            onDismiss = { showDatePicker = false },
        )
    }
    if (showDueDatePicker) {
        GharDatePickerDialog(
            initialDate = dueDate ?: selectedDate,
            onDateSelected = {
                dueDate = it
                showDueDatePicker = false
            },
            onDismiss = { showDueDatePicker = false },
        )
    }
}

@Composable
internal fun KarobarPaymentFormScreen(
    state: KarobarUiState,
    onSave: (String, String, Money, String?, Long) -> Unit,
    onDone: () -> Unit,
) {
    val strings = LocalStrings.current
    val nowMillis = remember { System.currentTimeMillis() }
    var customerId by remember { mutableStateOf<String?>(null) }
    val effectiveCustomerId = customerId ?: state.customers.firstOrNull()?.customer?.id
    val selectedCustomer = state.customers.firstOrNull { it.customer.id == effectiveCustomerId }
    var accountId by remember { mutableStateOf<String?>(null) }
    val effectiveAccountId = accountId ?: state.accounts.firstOrNull()?.account?.id
    var amountInput by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var selectedDate by remember { mutableStateOf(todayInKarachi(nowMillis)) }
    var showDatePicker by remember { mutableStateOf(false) }
    val save = rememberFormSaveController(state.formSaveToken, state.formSaveErrorToken, onDone)
    val saveError = formSaveErrorFor(state.formSaveErrorToken, state.formSaveError, save)
    val parsed = parsePositiveAmount(amountInput)
    val canSave = parsed != null &&
        effectiveCustomerId != null &&
        effectiveAccountId != null &&
        !state.busy &&
        !save.submitted

    KarobarFormScaffold(
        title = strings[UiTextKey.PAYMENT_MILA],
        onCancel = onDone,
        cancelEnabled = !state.busy && !save.submitted,
        error = saveError,
    ) {
        if (state.customers.isEmpty()) {
            Text(strings[UiTextKey.EMPTY_MESSAGE], style = MaterialTheme.typography.bodyMedium)
        }
        ChipOptionRow(
            label = strings[UiTextKey.CUSTOMER_NAME],
            options = state.customers.map { it.customer.id to it.customer.name },
            selectedId = effectiveCustomerId,
            onSelect = { customerId = it },
        )
        if (selectedCustomer != null) {
            BalanceRow(balance = selectedCustomer.balance)
        }
        ChipOptionRow(
            label = strings[UiTextKey.ACCOUNT],
            options = state.accounts.map { it.account.id to it.account.name },
            selectedId = effectiveAccountId,
            onSelect = { accountId = it },
        )
        AmountField(
            value = amountInput,
            onValueChange = { amountInput = it },
            label = strings[UiTextKey.AMOUNT],
            error = if (amountInput.isNotEmpty() && parsed == null) strings[UiTextKey.INVALID_AMOUNT] else null,
        )
        if (parsed != null && selectedCustomer != null) {
            val newBalance = selectedCustomer.balance - parsed
            if (newBalance.isNegative) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = strings[UiTextKey.WILL_BECOME_ADVANCE],
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f),
                    )
                    MoneyText(Money(-newBalance.paisa), style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        OutlinedTextField(
            value = note,
            onValueChange = { note = it },
            label = { Text(strings[UiTextKey.NOTE]) },
            modifier = Modifier.fillMaxWidth(),
        )
        DateFieldButton(selectedDate = selectedDate, onClick = { showDatePicker = true })
        PrimaryButton(
            text = strings[UiTextKey.SAVE],
            onClick = {
                val amount = parsed ?: return@PrimaryButton
                val customer = effectiveCustomerId ?: return@PrimaryButton
                val account = effectiveAccountId ?: return@PrimaryButton
                save.submit {
                    onSave(
                        customer,
                        account,
                        amount,
                        note.trim().ifEmpty { null },
                        combineDateAndKarachiTime(selectedDate, nowMillis),
                    )
                }
            },
            enabled = canSave,
        )
    }
    if (showDatePicker) {
        GharDatePickerDialog(
            initialDate = selectedDate,
            onDateSelected = {
                selectedDate = it
                showDatePicker = false
            },
            onDismiss = { showDatePicker = false },
        )
    }
}

@Composable
internal fun BalanceRow(balance: Money) {
    val strings = LocalStrings.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = balanceLabel(balance, strings),
            style = MaterialTheme.typography.bodyMedium,
        )
        MoneyText(balanceDisplayAmount(balance), style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
internal fun KarobarExpenseFormScreen(
    state: KarobarUiState,
    onSave: (String, Money, String?, String?, String?, Long) -> Unit,
    onDone: () -> Unit,
) {
    val strings = LocalStrings.current
    val nowMillis = remember { System.currentTimeMillis() }
    var amountInput by remember { mutableStateOf("") }
    var accountId by remember { mutableStateOf<String?>(null) }
    val effectiveAccountId = accountId ?: state.accounts.firstOrNull()?.account?.id
    var categoryId by remember { mutableStateOf<String?>(null) }
    val effectiveCategoryId = categoryId ?: state.expenseCategories.firstOrNull()?.id
    var note by remember { mutableStateOf("") }
    var receiptPhotoPath by remember { mutableStateOf<String?>(null) }
    var selectedDate by remember { mutableStateOf(todayInKarachi(nowMillis)) }
    var showDatePicker by remember { mutableStateOf(false) }
    val savedPhotoRef = remember { mutableStateOf(false) }
    val save = rememberFormSaveController(state.formSaveToken, state.formSaveErrorToken) {
        savedPhotoRef.value = true
        onDone()
    }
    val saveError = formSaveErrorFor(state.formSaveErrorToken, state.formSaveError, save)
    val takePhoto = rememberReceiptPhotoCapture { receiptPhotoPath = it }
    val parsed = parsePositiveAmount(amountInput)
    val canSave = parsed != null &&
        effectiveAccountId != null &&
        (state.expenseCategories.isEmpty() || effectiveCategoryId != null) &&
        !state.busy &&
        !save.submitted

    DisposableEffect(receiptPhotoPath) {
        val path = receiptPhotoPath
        onDispose {
            if (path != null && !savedPhotoRef.value) File(path).delete()
        }
    }

    KarobarFormScaffold(
        title = strings[UiTextKey.BUSINESS_EXPENSE],
        onCancel = onDone,
        cancelEnabled = !state.busy && !save.submitted,
        error = saveError,
    ) {
        AmountField(
            value = amountInput,
            onValueChange = { amountInput = it },
            label = strings[UiTextKey.AMOUNT],
            error = if (amountInput.isNotEmpty() && parsed == null) strings[UiTextKey.INVALID_AMOUNT] else null,
        )
        ChipOptionRow(
            label = strings[UiTextKey.ACCOUNT],
            options = state.accounts.map { it.account.id to it.account.name },
            selectedId = effectiveAccountId,
            onSelect = { accountId = it },
        )
        ChipOptionRow(
            label = strings[UiTextKey.CATEGORY],
            options = state.expenseCategories.map { it.id to karobarCategoryDisplayName(it, strings) },
            selectedId = effectiveCategoryId,
            onSelect = { categoryId = it },
        )
        OutlinedTextField(
            value = note,
            onValueChange = { note = it },
            label = { Text(strings[UiTextKey.NOTE]) },
            modifier = Modifier.fillMaxWidth(),
        )
        DateFieldButton(selectedDate = selectedDate, onClick = { showDatePicker = true })
        SecondaryButton(text = strings[UiTextKey.TAKE_RECEIPT_PHOTO], onClick = takePhoto)
        val photo = receiptPhotoPath
        if (photo != null) {
            Text(strings[UiTextKey.RECEIPT_PHOTO], style = MaterialTheme.typography.labelLarge)
            ReceiptPhotoThumbnail(path = photo, contentDescription = strings[UiTextKey.RECEIPT_PHOTO])
        }
        PrimaryButton(
            text = strings[UiTextKey.SAVE],
            onClick = {
                val amount = parsed ?: return@PrimaryButton
                val account = effectiveAccountId ?: return@PrimaryButton
                save.submit {
                    onSave(
                        account,
                        amount,
                        effectiveCategoryId,
                        note.trim().ifEmpty { null },
                        receiptPhotoPath,
                        combineDateAndKarachiTime(selectedDate, nowMillis),
                    )
                }
            },
            enabled = canSave,
        )
    }
    if (showDatePicker) {
        GharDatePickerDialog(
            initialDate = selectedDate,
            onDateSelected = {
                selectedDate = it
                showDatePicker = false
            },
            onDismiss = { showDatePicker = false },
        )
    }
}

@Composable
internal fun BusinessExpenseEditDialog(
    txn: LedgerTransactionEntity,
    state: KarobarUiState,
    onSave: (Money, String?, String?, Long) -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    val strings = LocalStrings.current
    var amountInput by remember(txn.id) { mutableStateOf(formatInputAmount(Money(txn.amountPaisa))) }
    var categoryId by remember(txn.id) { mutableStateOf(txn.categoryId ?: state.expenseCategories.firstOrNull()?.id) }
    var note by remember(txn.id) { mutableStateOf(txn.note.orEmpty()) }
    var selectedDate by remember(txn.id) {
        mutableStateOf(Instant.ofEpochMilli(txn.occurredAtEpochMillis).atZone(GHAR_ZONE).toLocalDate())
    }
    var showDatePicker by remember(txn.id) { mutableStateOf(false) }
    val save = rememberFormSaveController(state.formSaveToken, state.formSaveErrorToken, onDismiss)
    val saveError = formSaveErrorFor(state.formSaveErrorToken, state.formSaveError, save)
    val parsed = parsePositiveAmount(amountInput)

    AlertDialog(
        onDismissRequest = { if (!state.busy && !save.submitted) onDismiss() },
        title = { Text(strings[UiTextKey.EDIT_ENTRY]) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                AmountField(
                    value = amountInput,
                    onValueChange = { amountInput = it },
                    label = strings[UiTextKey.AMOUNT],
                    error = if (amountInput.isNotEmpty() && parsed == null) strings[UiTextKey.INVALID_AMOUNT] else null,
                )
                ChipOptionRow(
                    label = strings[UiTextKey.CATEGORY],
                    options = listOf<Pair<String?, String>>(null to strings[UiTextKey.NONE]) +
                        state.expenseCategories.map { it.id to karobarCategoryDisplayName(it, strings) },
                    selectedId = categoryId,
                    onSelect = { categoryId = it },
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text(strings[UiTextKey.NOTE]) },
                    modifier = Modifier.fillMaxWidth(),
                )
                DateFieldButton(selectedDate = selectedDate, onClick = { showDatePicker = true })
                val photo = txn.receiptPhotoPath
                if (photo != null) {
                    Text(strings[UiTextKey.RECEIPT_PHOTO], style = MaterialTheme.typography.labelLarge)
                    ReceiptPhotoThumbnail(path = photo, contentDescription = strings[UiTextKey.RECEIPT_PHOTO])
                }
                if (saveError != null) {
                    Text(strings[saveError], color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(
                    onClick = { save.submit(onDelete) },
                    enabled = !state.busy && !save.submitted,
                ) {
                    Text(strings[UiTextKey.DELETE], color = MaterialTheme.colorScheme.error)
                }
                Button(
                    onClick = {
                        val amount = parsed ?: return@Button
                        save.submit {
                            onSave(
                                amount,
                                categoryId,
                                note.trim().ifEmpty { null },
                                combineDateAndKarachiTime(selectedDate, txn.occurredAtEpochMillis),
                            )
                        }
                    },
                    enabled = parsed != null && !state.busy && !save.submitted,
                ) { Text(strings[UiTextKey.SAVE]) }
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = onDismiss,
                enabled = !state.busy && !save.submitted,
            ) { Text(strings[UiTextKey.CANCEL]) }
        },
    )
    if (showDatePicker) {
        GharDatePickerDialog(
            initialDate = selectedDate,
            onDateSelected = {
                selectedDate = it
                showDatePicker = false
            },
            onDismiss = { showDatePicker = false },
        )
    }
}
