package pk.khidmat.gharkarobar.ui.more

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
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import pk.khidmat.gharkarobar.data.repository.AccountBalance
import pk.khidmat.gharkarobar.domain.model.AccountKind
import pk.khidmat.gharkarobar.domain.model.BookType
import pk.khidmat.gharkarobar.domain.model.UserMode
import pk.khidmat.gharkarobar.domain.money.Money
import pk.khidmat.gharkarobar.ui.components.AmountField
import pk.khidmat.gharkarobar.ui.components.MoneyText
import pk.khidmat.gharkarobar.ui.components.PrimaryButton
import pk.khidmat.gharkarobar.ui.components.SecondaryButton
import pk.khidmat.gharkarobar.ui.i18n.UiTextKey
import pk.khidmat.gharkarobar.ui.onboarding.parseAmount
import pk.khidmat.gharkarobar.ui.theme.LocalStrings

internal fun visibleBooks(mode: UserMode?): List<BookType> = when (mode) {
    UserMode.GHAR -> listOf(BookType.GHAR)
    UserMode.KAROBAR -> listOf(BookType.KAROBAR)
    else -> listOf(BookType.GHAR, BookType.KAROBAR)
}

@Composable
fun AccountsScreen(
    state: MoreUiState,
    onAddAccount: (BookType, String, AccountKind, Money) -> Unit,
    onBack: () -> Unit,
) {
    val strings = LocalStrings.current
    val books = visibleBooks(state.settings.mode)
    var showForm by remember { mutableStateOf(false) }
    var formBook by remember { mutableStateOf(books.first()) }
    var name by remember { mutableStateOf("") }
    var kind by remember { mutableStateOf(AccountKind.CASH) }
    var openingBalanceInput by remember { mutableStateOf("0") }

    LaunchedEffect(books) {
        if (formBook !in books) formBook = books.first()
    }
    LaunchedEffect(state.successToken) {
        if (state.successToken > 0L && showForm) {
            showForm = false
            name = ""
            kind = AccountKind.CASH
            openingBalanceInput = "0"
        }
    }

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            MoreTopBar(title = strings[UiTextKey.ACCOUNTS], onBack = onBack)

            books.forEach { book ->
                val accounts = when (book) {
                    BookType.GHAR -> state.gharAccounts
                    BookType.KAROBAR -> state.karobarAccounts
                }
                Text(
                    text = strings[if (book == BookType.GHAR) UiTextKey.GHAR else UiTextKey.KAROBAR],
                    style = MaterialTheme.typography.titleMedium,
                )
                if (accounts.isEmpty()) {
                    Text(
                        text = strings[UiTextKey.EMPTY_MESSAGE],
                        style = MaterialTheme.typography.bodyMedium,
                    )
                } else {
                    accounts.forEach { entry ->
                        AccountRow(entry = entry)
                    }
                }
            }

            Text(
                text = strings[UiTextKey.ACCOUNTS_NO_DELETE],
                style = MaterialTheme.typography.bodyMedium,
            )

            if (showForm) {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = strings[UiTextKey.NAYA_ACCOUNT],
                            style = MaterialTheme.typography.titleMedium,
                        )
                        if (books.size > 1) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                books.forEach { book ->
                                    FilterChip(
                                        selected = formBook == book,
                                        onClick = { formBook = book },
                                        label = {
                                            Text(
                                                strings[
                                                    if (book == BookType.GHAR) {
                                                        UiTextKey.GHAR
                                                    } else {
                                                        UiTextKey.KAROBAR
                                                    },
                                                ],
                                            )
                                        },
                                    )
                                }
                            }
                        }
                        OutlinedTextField(
                            value = name,
                            onValueChange = { name = it },
                            label = { Text(strings[UiTextKey.NAME]) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            AccountKind.entries.forEach { option ->
                                FilterChip(
                                    selected = kind == option,
                                    onClick = { kind = option },
                                    label = { Text(strings[accountKindLabel(option)]) },
                                )
                            }
                        }
                        AmountField(
                            value = openingBalanceInput,
                            onValueChange = { openingBalanceInput = it },
                            label = strings[UiTextKey.OPENING_BALANCE],
                            error = null,
                        )
                        val parsed = parseAmount(openingBalanceInput)
                        if (parsed.isValid) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = strings[UiTextKey.OPENING_BALANCE],
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                                Spacer(Modifier.height(1.dp))
                                MoneyText(
                                    value = parsed.value ?: Money(0),
                                    style = MaterialTheme.typography.titleMedium,
                                    modifier = Modifier.padding(start = 8.dp),
                                )
                            }
                        }
                        PrimaryButton(
                            text = strings[UiTextKey.SAVE],
                            onClick = {
                                onAddAccount(
                                    formBook,
                                    name,
                                    kind,
                                    parsed.value ?: Money(0),
                                )
                            },
                            enabled = parsed.isValid,
                        )
                        SecondaryButton(
                            text = strings[UiTextKey.CANCEL],
                            onClick = { showForm = false },
                        )
                    }
                }
            } else {
                PrimaryButton(
                    text = strings[UiTextKey.NAYA_ACCOUNT],
                    onClick = { showForm = true },
                )
            }
        }
    }
}

@Composable
private fun AccountRow(entry: AccountBalance) {
    val strings = LocalStrings.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(entry.account.name, style = MaterialTheme.typography.titleMedium)
            Text(
                text = strings[accountKindLabel(entry.account.kind)],
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        MoneyText(entry.balance, style = MaterialTheme.typography.titleMedium)
    }
}

private fun accountKindLabel(kind: AccountKind): UiTextKey = when (kind) {
    AccountKind.CASH -> UiTextKey.ACCOUNT_CASH
    AccountKind.WALLET -> UiTextKey.ACCOUNT_WALLET
    AccountKind.BANK -> UiTextKey.ACCOUNT_BANK
}
