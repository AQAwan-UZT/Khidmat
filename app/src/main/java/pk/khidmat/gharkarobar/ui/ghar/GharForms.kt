package pk.khidmat.gharkarobar.ui.ghar

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import pk.khidmat.gharkarobar.data.local.CategoryEntity
import pk.khidmat.gharkarobar.data.local.LedgerTransactionEntity
import pk.khidmat.gharkarobar.data.repository.BillSnapshot
import pk.khidmat.gharkarobar.domain.model.BillRecurrence
import pk.khidmat.gharkarobar.domain.model.TxnKind
import pk.khidmat.gharkarobar.domain.money.Money
import pk.khidmat.gharkarobar.ui.components.AmountField
import pk.khidmat.gharkarobar.ui.components.MoneyText
import pk.khidmat.gharkarobar.ui.components.PrimaryButton
import pk.khidmat.gharkarobar.ui.components.ReceiptPhotoThumbnail
import pk.khidmat.gharkarobar.ui.components.SecondaryButton
import pk.khidmat.gharkarobar.ui.components.rememberReceiptPhotoCapture
import pk.khidmat.gharkarobar.ui.i18n.UiStrings
import pk.khidmat.gharkarobar.ui.i18n.UiTextKey
import pk.khidmat.gharkarobar.ui.theme.LocalStrings

internal val GHAR_ZONE: ZoneId = ZoneId.of("Asia/Karachi")
private val DATE_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale.US)
private val TIME_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.US)

internal fun parsePositiveAmount(input: String): Money? =
    runCatching { Money.parse(input) }.getOrNull()?.takeIf { it.paisa > 0L }

internal fun formatInputAmount(money: Money): String {
    val rupees = money.paisa / 100
    val paisa = (money.paisa % 100).toInt()
    return if (paisa == 0) rupees.toString() else String.format(Locale.US, "%d.%02d", rupees, paisa)
}

internal fun formatMillisDate(millis: Long): String =
    Instant.ofEpochMilli(millis).atZone(GHAR_ZONE).format(DATE_FORMATTER)

internal fun formatMillisTime(millis: Long): String =
    Instant.ofEpochMilli(millis).atZone(GHAR_ZONE).format(TIME_FORMATTER)

internal fun formatLocalDate(date: LocalDate): String = date.format(DATE_FORMATTER)

internal fun combineDateAndKarachiTime(date: LocalDate, timeSourceMillis: Long): Long {
    val time = Instant.ofEpochMilli(timeSourceMillis).atZone(GHAR_ZONE).toLocalTime()
    return date.atTime(time).atZone(GHAR_ZONE).toInstant().toEpochMilli()
}

internal fun todayInKarachi(nowMillis: Long = System.currentTimeMillis()): LocalDate =
    Instant.ofEpochMilli(nowMillis).atZone(GHAR_ZONE).toLocalDate()

internal fun categoryDisplayName(category: CategoryEntity, strings: UiStrings): String {
    val fromKey = category.nameKey?.let(::uiKeyForCategoryNameKey)?.let { strings[it] }
    return fromKey ?: category.name
}

internal fun categoryLabel(
    categoryId: String?,
    categories: List<CategoryEntity>,
    strings: UiStrings,
): String? {
    if (categoryId == null) return null
    val loaded = categories.firstOrNull { it.id == categoryId }
    if (loaded != null) return categoryDisplayName(loaded, strings)
    return when (categoryId) {
        "sys-ghar-food" -> strings[UiTextKey.CATEGORY_FOOD]
        "sys-ghar-transport" -> strings[UiTextKey.CATEGORY_TRANSPORT]
        "sys-ghar-bills" -> strings[UiTextKey.CATEGORY_BILLS]
        "sys-ghar-health" -> strings[UiTextKey.CATEGORY_HEALTH]
        "sys-ghar-education" -> strings[UiTextKey.CATEGORY_EDUCATION]
        "sys-ghar-household" -> strings[UiTextKey.CATEGORY_HOUSEHOLD]
        "sys-ghar-other" -> strings[UiTextKey.CATEGORY_OTHER]
        "sys-ghar-income" -> strings[UiTextKey.CATEGORY_INCOME]
        "sys-ghar-other-income" -> strings[UiTextKey.CATEGORY_OTHER_INCOME]
        else -> null
    }
}

private fun uiKeyForCategoryNameKey(nameKey: String): UiTextKey? = when (nameKey) {
    "category.food" -> UiTextKey.CATEGORY_FOOD
    "category.transport" -> UiTextKey.CATEGORY_TRANSPORT
    "category.bills" -> UiTextKey.CATEGORY_BILLS
    "category.health" -> UiTextKey.CATEGORY_HEALTH
    "category.education" -> UiTextKey.CATEGORY_EDUCATION
    "category.household" -> UiTextKey.CATEGORY_HOUSEHOLD
    "category.other" -> UiTextKey.CATEGORY_OTHER
    "category.income" -> UiTextKey.CATEGORY_INCOME
    "category.other_income" -> UiTextKey.CATEGORY_OTHER_INCOME
    else -> null
}

internal fun kindLabel(kind: TxnKind, strings: UiStrings): String = when (kind) {
    TxnKind.EXPENSE -> strings[UiTextKey.KHARCHA]
    TxnKind.INCOME -> strings[UiTextKey.AAMDANI]
    TxnKind.TRANSFER_OUT, TxnKind.CROSS_BOOK_OUT -> strings[UiTextKey.GHAR_TO_KAROBAR]
    TxnKind.TRANSFER_IN, TxnKind.CROSS_BOOK_IN -> strings[UiTextKey.KAROBAR_TO_GHAR]
    else -> strings[UiTextKey.EDIT_ENTRY]
}

internal fun isEditableOrdinary(txn: LedgerTransactionEntity): Boolean =
    (txn.kind == TxnKind.EXPENSE || txn.kind == TxnKind.INCOME) &&
        txn.reserveId == null &&
        txn.transferGroupId == null

internal fun signedAmount(txn: LedgerTransactionEntity): Money = when (txn.kind) {
    TxnKind.EXPENSE, TxnKind.TRANSFER_OUT, TxnKind.CROSS_BOOK_OUT -> Money(-txn.amountPaisa)
    else -> Money(txn.amountPaisa)
}

@Composable
internal fun ChipOptionRow(
    label: String,
    options: List<Pair<String?, String>>,
    selectedId: String?,
    onSelect: (String?) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, style = MaterialTheme.typography.labelLarge)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            options.forEach { (id, text) ->
                FilterChip(
                    selected = selectedId == id,
                    onClick = { onSelect(id) },
                    label = { Text(text) },
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun GharDatePickerDialog(
    initialDate: LocalDate,
    onDateSelected: (LocalDate) -> Unit,
    onDismiss: () -> Unit,
) {
    val strings = LocalStrings.current
    val state = rememberDatePickerState(
        initialSelectedDateMillis = initialDate.toEpochDay() * 86_400_000L,
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    val selected = state.selectedDateMillis
                    if (selected != null) {
                        val date = Instant.ofEpochMilli(selected).atZone(ZoneOffset.UTC).toLocalDate()
                        onDateSelected(date)
                    } else {
                        onDismiss()
                    }
                },
            ) { Text(strings[UiTextKey.OK]) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(strings[UiTextKey.CANCEL]) }
        },
    ) {
        DatePicker(state = state)
    }
}

@Composable
internal fun DateFieldButton(
    selectedDate: LocalDate,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = LocalStrings.current
    OutlinedButton(onClick = onClick, modifier = modifier.fillMaxWidth()) {
        Text("${strings[UiTextKey.DATE]}: ${formatLocalDate(selectedDate)}")
    }
}

@Composable
internal fun AmountDialog(
    title: String,
    busy: Boolean,
    onConfirm: (Money) -> Unit,
    onDismiss: () -> Unit,
) {
    val strings = LocalStrings.current
    var input by remember { mutableStateOf("") }
    val parsed = parsePositiveAmount(input)
    val showError = input.isNotEmpty() && parsed == null
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            AmountField(
                value = input,
                onValueChange = { input = it },
                label = strings[UiTextKey.AMOUNT],
                error = if (showError) strings[UiTextKey.INVALID_AMOUNT] else null,
            )
        },
        confirmButton = {
            Button(
                onClick = { parsed?.let(onConfirm) },
                enabled = parsed != null && !busy,
            ) { Text(strings[UiTextKey.SAVE]) }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) { Text(strings[UiTextKey.CANCEL]) }
        },
    )
}

@Composable
internal fun EnvelopeFormDialog(
    busy: Boolean,
    onSave: (String, Money?) -> Unit,
    onDismiss: () -> Unit,
) {
    val strings = LocalStrings.current
    var name by remember { mutableStateOf("") }
    var targetInput by remember { mutableStateOf("") }
    val targetParsed = if (targetInput.isBlank()) null else parsePositiveAmount(targetInput)
    val targetInvalid = targetInput.isNotBlank() && targetParsed == null
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings[UiTextKey.NEW_ENVELOPE]) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(strings[UiTextKey.ENVELOPE_NAME]) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                AmountField(
                    value = targetInput,
                    onValueChange = { targetInput = it },
                    label = "${strings[UiTextKey.WEEKLY_TARGET]} (${strings[UiTextKey.OPTIONAL]})",
                    error = if (targetInvalid) strings[UiTextKey.INVALID_AMOUNT] else null,
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(name.trim(), targetParsed) },
                enabled = name.isNotBlank() && !targetInvalid && !busy,
            ) { Text(strings[UiTextKey.SAVE]) }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) { Text(strings[UiTextKey.CANCEL]) }
        },
    )
}

@Composable
internal fun BillPayConfirmDialog(
    bill: BillSnapshot,
    accounts: List<pk.khidmat.gharkarobar.data.repository.AccountBalance>,
    busy: Boolean,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val strings = LocalStrings.current
    var accountId by remember {
        mutableStateOf(accounts.firstOrNull()?.account?.id)
    }
    var submitted by remember(bill.reserve.id) { mutableStateOf(false) }
    var sawBusy by remember(bill.reserve.id) { mutableStateOf(false) }
    LaunchedEffect(busy, submitted) {
        if (submitted && busy) sawBusy = true
        if (submitted && sawBusy && !busy) {
            submitted = false
            sawBusy = false
            onDismiss()
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings[UiTextKey.PAY_BILL_CONFIRM_TITLE]) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(bill.reserve.name, style = MaterialTheme.typography.titleMedium)
                Text(strings[UiTextKey.PAY_BILL_CONFIRM])
                MoneyText(bill.amount, style = MaterialTheme.typography.headlineSmall)
                Text(
                    strings[UiTextKey.PAY_BILL_SHORTFALL_NOTE],
                    style = MaterialTheme.typography.bodySmall,
                )
                ChipOptionRow(
                    label = strings[UiTextKey.ACCOUNT],
                    options = accounts.map { it.account.id to it.account.name },
                    selectedId = accountId,
                    onSelect = { accountId = it },
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    submitted = true
                    accountId?.let(onConfirm)
                },
                enabled = !busy && !submitted && accountId != null,
            ) {
                Text(strings[UiTextKey.MARK_PAID])
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss, enabled = !busy) {
                Text(strings[UiTextKey.CANCEL])
            }
        },
    )
}

@Composable
private fun FormScaffold(
    title: String,
    onCancel: () -> Unit,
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
            Spacer(Modifier.height(4.dp))
            OutlinedButton(onClick = onCancel, modifier = Modifier.fillMaxWidth()) {
                Text(strings[UiTextKey.CANCEL])
            }
        }
    }
}

@Composable
internal fun GharExpenseFormScreen(
    state: GharUiState,
    onSave: (String, Money, String?, String?, String?, String?, String?, Long) -> Unit,
    onDone: () -> Unit,
) {
    val strings = LocalStrings.current
    val nowMillis = remember { System.currentTimeMillis() }
    var amountInput by remember { mutableStateOf("") }
    var accountId by remember { mutableStateOf(state.accounts.firstOrNull()?.account?.id) }
    var categoryId by remember { mutableStateOf(state.expenseCategories.firstOrNull()?.id) }
    var envelopeId by remember { mutableStateOf<String?>(null) }
    var contactId by remember { mutableStateOf<String?>(null) }
    var note by remember { mutableStateOf("") }
    var receiptPhotoPath by remember { mutableStateOf<String?>(null) }
    var selectedDate by remember { mutableStateOf(todayInKarachi(nowMillis)) }
    var showDatePicker by remember { mutableStateOf(false) }
    val takePhoto = rememberReceiptPhotoCapture { receiptPhotoPath = it }
    val parsed = parsePositiveAmount(amountInput)
    val canSave = parsed != null && accountId != null &&
        (state.expenseCategories.isEmpty() || categoryId != null) && !state.busy

    FormScaffold(title = strings[UiTextKey.KHARCHA], onCancel = onDone) {
        AmountField(
            value = amountInput,
            onValueChange = { amountInput = it },
            label = strings[UiTextKey.AMOUNT],
            error = if (amountInput.isNotEmpty() && parsed == null) strings[UiTextKey.INVALID_AMOUNT] else null,
        )
        ChipOptionRow(
            label = strings[UiTextKey.ACCOUNT],
            options = state.accounts.map { it.account.id to it.account.name },
            selectedId = accountId,
            onSelect = { accountId = it },
        )
        ChipOptionRow(
            label = strings[UiTextKey.CATEGORY],
            options = state.expenseCategories.map { it.id to categoryDisplayName(it, strings) },
            selectedId = categoryId,
            onSelect = { categoryId = it },
        )
        val envelopes = state.home?.envelopes.orEmpty()
        ChipOptionRow(
            label = "${strings[UiTextKey.ENVELOPES]} (${strings[UiTextKey.OPTIONAL]})",
            options = listOf<Pair<String?, String>>(null to strings[UiTextKey.NONE]) +
                envelopes.map { it.reserve.id to it.reserve.name },
            selectedId = envelopeId,
            onSelect = { envelopeId = it },
        )
        ChipOptionRow(
            label = "${strings[UiTextKey.FAMILY_MEMBER]} (${strings[UiTextKey.OPTIONAL]})",
            options = listOf<Pair<String?, String>>(null to strings[UiTextKey.NONE]) +
                state.familyMembers.map { it.id to it.name },
            selectedId = contactId,
            onSelect = { contactId = it },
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
                val acc = accountId ?: return@PrimaryButton
                onSave(
                    acc,
                    amount,
                    categoryId,
                    contactId,
                    envelopeId,
                    note.trim().ifEmpty { null },
                    receiptPhotoPath,
                    combineDateAndKarachiTime(selectedDate, nowMillis),
                )
                onDone()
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
internal fun GharIncomeFormScreen(
    state: GharUiState,
    onSave: (String, Money, String?, String?, String?, Long) -> Unit,
    onDone: () -> Unit,
) {
    val strings = LocalStrings.current
    val nowMillis = remember { System.currentTimeMillis() }
    var amountInput by remember { mutableStateOf("") }
    var accountId by remember { mutableStateOf(state.accounts.firstOrNull()?.account?.id) }
    var categoryId by remember { mutableStateOf(state.incomeCategories.firstOrNull()?.id) }
    var contactId by remember { mutableStateOf<String?>(null) }
    var note by remember { mutableStateOf("") }
    var selectedDate by remember { mutableStateOf(todayInKarachi(nowMillis)) }
    var showDatePicker by remember { mutableStateOf(false) }
    val parsed = parsePositiveAmount(amountInput)
    val canSave = parsed != null && accountId != null &&
        (state.incomeCategories.isEmpty() || categoryId != null) && !state.busy

    FormScaffold(title = strings[UiTextKey.AAMDANI], onCancel = onDone) {
        AmountField(
            value = amountInput,
            onValueChange = { amountInput = it },
            label = strings[UiTextKey.AMOUNT],
            error = if (amountInput.isNotEmpty() && parsed == null) strings[UiTextKey.INVALID_AMOUNT] else null,
        )
        ChipOptionRow(
            label = strings[UiTextKey.ACCOUNT],
            options = state.accounts.map { it.account.id to it.account.name },
            selectedId = accountId,
            onSelect = { accountId = it },
        )
        ChipOptionRow(
            label = strings[UiTextKey.CATEGORY],
            options = state.incomeCategories.map { it.id to categoryDisplayName(it, strings) },
            selectedId = categoryId,
            onSelect = { categoryId = it },
        )
        ChipOptionRow(
            label = "${strings[UiTextKey.FAMILY_MEMBER]} (${strings[UiTextKey.OPTIONAL]})",
            options = listOf<Pair<String?, String>>(null to strings[UiTextKey.NONE]) +
                state.familyMembers.map { it.id to it.name },
            selectedId = contactId,
            onSelect = { contactId = it },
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
                val acc = accountId ?: return@PrimaryButton
                onSave(
                    acc,
                    amount,
                    categoryId,
                    contactId,
                    note.trim().ifEmpty { null },
                    combineDateAndKarachiTime(selectedDate, nowMillis),
                )
                onDone()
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
internal fun GharBillFormScreen(
    state: GharUiState,
    onSave: (String, Money, LocalDate, BillRecurrence) -> Unit,
    onDone: () -> Unit,
) {
    val strings = LocalStrings.current
    val nowMillis = remember { System.currentTimeMillis() }
    var name by remember { mutableStateOf("") }
    var amountInput by remember { mutableStateOf("") }
    var selectedDate by remember { mutableStateOf(todayInKarachi(nowMillis)) }
    var recurrence by remember { mutableStateOf(BillRecurrence.ONE_TIME) }
    var showDatePicker by remember { mutableStateOf(false) }
    val parsed = parsePositiveAmount(amountInput)
    val canSave = name.isNotBlank() && parsed != null && !state.busy

    FormScaffold(title = strings[UiTextKey.ADD_BILL], onCancel = onDone) {
        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text(strings[UiTextKey.BILL_NAME]) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        AmountField(
            value = amountInput,
            onValueChange = { amountInput = it },
            label = strings[UiTextKey.AMOUNT],
            error = if (amountInput.isNotEmpty() && parsed == null) strings[UiTextKey.INVALID_AMOUNT] else null,
        )
        ChipOptionRow(
            label = strings[UiTextKey.RECURRENCE],
            options = listOf(
                BillRecurrence.ONE_TIME.name to strings[UiTextKey.ONE_TIME],
                BillRecurrence.MONTHLY.name to strings[UiTextKey.MONTHLY],
            ),
            selectedId = recurrence.name,
            onSelect = { id -> id?.let { recurrence = BillRecurrence.valueOf(it) } },
        )
        DateFieldButton(selectedDate = selectedDate, onClick = { showDatePicker = true })
        PrimaryButton(
            text = strings[UiTextKey.SAVE],
            onClick = {
                val amount = parsed ?: return@PrimaryButton
                onSave(name.trim(), amount, selectedDate, recurrence)
                onDone()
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
internal fun GharGoalFormScreen(
    state: GharUiState,
    onSave: (String, Money) -> Unit,
    onDone: () -> Unit,
) {
    val strings = LocalStrings.current
    var name by remember { mutableStateOf("") }
    var targetInput by remember { mutableStateOf("") }
    val parsed = parsePositiveAmount(targetInput)
    val canSave = name.isNotBlank() && parsed != null && !state.busy
    FormScaffold(title = strings[UiTextKey.NEW_GOAL], onCancel = onDone) {
        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text(strings[UiTextKey.GOAL_NAME]) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        AmountField(
            value = targetInput,
            onValueChange = { targetInput = it },
            label = strings[UiTextKey.GOAL_TARGET],
            error = if (targetInput.isNotEmpty() && parsed == null) strings[UiTextKey.INVALID_AMOUNT] else null,
        )
        PrimaryButton(
            text = strings[UiTextKey.SAVE],
            onClick = {
                val target = parsed ?: return@PrimaryButton
                onSave(name.trim(), target)
                onDone()
            },
            enabled = canSave,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ExpenseEditDialog(
    txn: LedgerTransactionEntity,
    state: GharUiState,
    onSave: (Money, String?, String?, String?, Long) -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    val strings = LocalStrings.current
    val isIncome = txn.kind == TxnKind.INCOME
    val categories = if (isIncome) state.incomeCategories else state.expenseCategories
    var amountInput by remember(txn.id) { mutableStateOf(formatInputAmount(Money(txn.amountPaisa))) }
    var categoryId by remember(txn.id) { mutableStateOf(txn.categoryId) }
    var contactId by remember(txn.id) { mutableStateOf(txn.contactId) }
    var note by remember(txn.id) { mutableStateOf(txn.note.orEmpty()) }
    var selectedDate by remember(txn.id) {
        mutableStateOf(Instant.ofEpochMilli(txn.occurredAtEpochMillis).atZone(GHAR_ZONE).toLocalDate())
    }
    var showDatePicker by remember(txn.id) { mutableStateOf(false) }
    val parsed = parsePositiveAmount(amountInput)

    AlertDialog(
        onDismissRequest = onDismiss,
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
                        categories.map { it.id to categoryDisplayName(it, strings) },
                    selectedId = categoryId,
                    onSelect = { categoryId = it },
                )
                ChipOptionRow(
                    label = "${strings[UiTextKey.FAMILY_MEMBER]} (${strings[UiTextKey.OPTIONAL]})",
                    options = listOf<Pair<String?, String>>(null to strings[UiTextKey.NONE]) +
                        state.familyMembers.map { it.id to it.name },
                    selectedId = contactId,
                    onSelect = { contactId = it },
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
            }
        },
        confirmButton = {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = onDelete, enabled = !state.busy) {
                    Text(strings[UiTextKey.DELETE], color = MaterialTheme.colorScheme.error)
                }
                Button(
                    onClick = {
                        val amount = parsed ?: return@Button
                        onSave(
                            amount,
                            categoryId,
                            contactId,
                            note.trim().ifEmpty { null },
                            combineDateAndKarachiTime(selectedDate, txn.occurredAtEpochMillis),
                        )
                    },
                    enabled = parsed != null && !state.busy,
                ) { Text(strings[UiTextKey.SAVE]) }
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) { Text(strings[UiTextKey.CANCEL]) }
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

private data class AllocationOption(
    val target: AllocationTarget,
    val label: String,
    val amount: Money,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun IncomeAllocationSheet(
    state: GharUiState,
    onAllocate: (AllocationTarget, Money) -> Unit,
    onDismiss: () -> Unit,
) {
    val strings = LocalStrings.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selected by remember { mutableStateOf<AllocationTarget?>(null) }
    var amountInput by remember { mutableStateOf("") }
    val parsed = parsePositiveAmount(amountInput)
    val home = state.home
    val options = buildList {
        home?.envelopes?.forEach { env ->
            add(
                AllocationOption(
                    target = AllocationTarget.Envelope(env.reserve.id),
                    label = env.reserve.name,
                    amount = Money(env.reserve.balancePaisa),
                )
            )
        }
        home?.upcomingBills?.forEach { bill ->
            add(
                AllocationOption(
                    target = AllocationTarget.Bill(bill.reserve.id),
                    label = bill.reserve.name,
                    amount = bill.amount,
                )
            )
        }
        state.savingsGoals.forEach { goal ->
            add(
                AllocationOption(
                    target = AllocationTarget.Goal(goal.id),
                    label = goal.name,
                    amount = Money(goal.balancePaisa),
                )
            )
        }
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(strings[UiTextKey.ALLOCATE_INCOME_TITLE], style = MaterialTheme.typography.titleMedium)
            Text(strings[UiTextKey.ALLOCATE_INCOME_HELP], style = MaterialTheme.typography.bodyMedium)
            if (options.isEmpty()) {
                Text(strings[UiTextKey.NO_ALLOCATION_OPTIONS], style = MaterialTheme.typography.bodyMedium)
            } else {
                options.forEach { option ->
                    val isSelected = selected == option.target
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { selected = option.target },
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
                            RadioButton(selected = isSelected, onClick = { selected = option.target })
                            Text(
                                text = option.label,
                                style = MaterialTheme.typography.titleSmall,
                                modifier = Modifier.weight(1f),
                            )
                            MoneyText(option.amount, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
            AmountField(
                value = amountInput,
                onValueChange = { amountInput = it },
                label = strings[UiTextKey.AMOUNT],
                error = if (amountInput.isNotEmpty() && parsed == null) strings[UiTextKey.INVALID_AMOUNT] else null,
            )
            val error = state.error
            if (error != null) {
                Text(strings[error], color = MaterialTheme.colorScheme.error)
            }
            PrimaryButton(
                text = strings[UiTextKey.SAVE],
                onClick = {
                    val target = selected ?: return@PrimaryButton
                    val amount = parsed ?: return@PrimaryButton
                    onAllocate(target, amount)
                },
                enabled = selected != null && parsed != null && !state.busy,
            )
            SecondaryButton(text = strings[UiTextKey.DISMISS], onClick = onDismiss)
            Spacer(Modifier.height(16.dp))
        }
    }
}
