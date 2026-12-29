package pk.khidmat.gharkarobar.ui.ghar

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import pk.khidmat.gharkarobar.data.local.ReserveEntity
import pk.khidmat.gharkarobar.data.repository.BillSnapshot
import pk.khidmat.gharkarobar.domain.model.BookType
import pk.khidmat.gharkarobar.domain.money.Money
import pk.khidmat.gharkarobar.ui.components.MoneyText
import pk.khidmat.gharkarobar.ui.i18n.UiTextKey
import pk.khidmat.gharkarobar.ui.theme.LocalStrings
import pk.khidmat.gharkarobar.ui.theme.ModeTheme

private data class GoalTarget(val id: String, val name: String)

@Composable
fun GharSavingsScreen(
    state: GharUiState,
    onAddBill: () -> Unit,
    onAddGoal: () -> Unit,
    onFundBill: (String, Money) -> Unit,
    onPayBill: (String, String) -> Unit,
    onContributeGoal: (String, Money) -> Unit,
    onWithdrawGoal: (String, Money) -> Unit,
) {
    val strings = LocalStrings.current
    var fundBill by remember { mutableStateOf<BillSnapshot?>(null) }
    var payingBill by remember { mutableStateOf<BillSnapshot?>(null) }
    var contributeGoal by remember { mutableStateOf<GoalTarget?>(null) }
    var withdrawGoal by remember { mutableStateOf<GoalTarget?>(null) }

    ModeTheme(BookType.GHAR) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            val home = state.home
            if (state.loading && home == null) {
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
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(strings[UiTextKey.SAVINGS_GOALS], style = MaterialTheme.typography.titleMedium)
                        TextButton(onClick = onAddGoal) { Text(strings[UiTextKey.NEW_GOAL]) }
                    }
                    if (state.savingsGoals.isEmpty()) {
                        Text(strings[UiTextKey.EMPTY_MESSAGE], style = MaterialTheme.typography.bodyMedium)
                    } else {
                        state.savingsGoals.forEach { goal ->
                            GoalCard(
                                goal = goal,
                                busy = state.busy,
                                onContribute = { contributeGoal = GoalTarget(goal.id, goal.name) },
                                onWithdraw = { withdrawGoal = GoalTarget(goal.id, goal.name) },
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(strings[UiTextKey.BILLS], style = MaterialTheme.typography.titleMedium)
                        TextButton(onClick = onAddBill) { Text(strings[UiTextKey.ADD_BILL]) }
                    }
                    val bills = home?.upcomingBills.orEmpty()
                    if (bills.isEmpty()) {
                        Text(strings[UiTextKey.EMPTY_MESSAGE], style = MaterialTheme.typography.bodyMedium)
                    } else {
                        bills.forEach { bill ->
                            BillCard(
                                bill = bill,
                                busy = state.busy,
                                onMarkPaid = { payingBill = bill },
                                onFund = { fundBill = bill },
                            )
                        }
                    }
                }
            }
        }
    }

    fundBill?.let { bill ->
        AmountDialog(
            title = "${strings[UiTextKey.FUND]} - ${bill.reserve.name}",
            busy = state.busy,
            completionToken = state.formSaveToken,
            errorToken = state.formSaveErrorToken,
            saveError = state.formSaveError,
            onConfirm = { amount ->
                onFundBill(bill.reserve.id, amount)
            },
            onDismiss = { fundBill = null },
        )
    }
    payingBill?.let { bill ->
        BillPayConfirmDialog(
            bill = bill,
            accounts = state.accounts,
            busy = state.busy,
            completionToken = state.payBillCompletionToken,
            onConfirm = { accountId ->
                onPayBill(bill.reserve.id, accountId)
            },
            onDismiss = { payingBill = null },
        )
    }
    contributeGoal?.let { target ->
        AmountDialog(
            title = "${strings[UiTextKey.ADD_TO_SAVINGS]} - ${target.name}",
            busy = state.busy,
            completionToken = state.formSaveToken,
            errorToken = state.formSaveErrorToken,
            saveError = state.formSaveError,
            onConfirm = { amount ->
                onContributeGoal(target.id, amount)
            },
            onDismiss = { contributeGoal = null },
        )
    }
    withdrawGoal?.let { target ->
        AmountDialog(
            title = "${strings[UiTextKey.WITHDRAW_SAVINGS]} - ${target.name}",
            busy = state.busy,
            completionToken = state.formSaveToken,
            errorToken = state.formSaveErrorToken,
            saveError = state.formSaveError,
            onConfirm = { amount ->
                onWithdrawGoal(target.id, amount)
            },
            onDismiss = { withdrawGoal = null },
        )
    }
}

@Composable
private fun GoalCard(
    goal: ReserveEntity,
    busy: Boolean,
    onContribute: () -> Unit,
    onWithdraw: () -> Unit,
) {
    val strings = LocalStrings.current
    val target = goal.targetPaisa ?: 0L
    val fraction = if (target > 0L) {
        (goal.balancePaisa.toFloat() / target.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(goal.name, style = MaterialTheme.typography.titleMedium)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(strings[UiTextKey.SAVED_AMOUNT], style = MaterialTheme.typography.bodyMedium)
                MoneyText(Money(goal.balancePaisa), style = MaterialTheme.typography.bodyMedium)
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(strings[UiTextKey.TARGET_AMOUNT], style = MaterialTheme.typography.bodyMedium)
                MoneyText(Money(target), style = MaterialTheme.typography.bodyMedium)
            }
            LinearProgressIndicator(
                progress = { fraction },
                modifier = Modifier.fillMaxWidth(),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(onClick = onContribute, enabled = !busy, modifier = Modifier.weight(1f)) {
                    Text(strings[UiTextKey.CONTRIBUTE])
                }
                OutlinedButton(onClick = onWithdraw, enabled = !busy, modifier = Modifier.weight(1f)) {
                    Text(strings[UiTextKey.WITHDRAW])
                }
            }
        }
    }
}
