package pk.khidmat.gharkarobar.ui.ghar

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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import pk.khidmat.gharkarobar.data.repository.BillSnapshot
import pk.khidmat.gharkarobar.data.repository.EnvelopeSnapshot
import pk.khidmat.gharkarobar.domain.model.BookType
import pk.khidmat.gharkarobar.domain.money.Money
import pk.khidmat.gharkarobar.ui.components.MoneyText
import pk.khidmat.gharkarobar.ui.components.PrimaryButton
import pk.khidmat.gharkarobar.ui.i18n.UiTextKey
import pk.khidmat.gharkarobar.ui.theme.LocalStrings
import pk.khidmat.gharkarobar.ui.theme.ModeTheme

private data class EnvelopeTarget(val id: String, val name: String)

@Composable
fun GharHomeScreen(
    state: GharUiState,
    onAddExpense: () -> Unit,
    onAddIncome: () -> Unit,
    onCreateEnvelope: (String, Money?) -> Unit,
    onFundEnvelope: (String, Money) -> Unit,
    onReleaseEnvelope: (String, Money) -> Unit,
    onPayBill: (String, String) -> Unit,
    nudge: @Composable () -> Unit = {},
) {
    val strings = LocalStrings.current
    var showNewEnvelope by remember { mutableStateOf(false) }
    var fundEnvelope by remember { mutableStateOf<EnvelopeTarget?>(null) }
    var releaseEnvelope by remember { mutableStateOf<EnvelopeTarget?>(null) }
    var payingBill by remember { mutableStateOf<BillSnapshot?>(null) }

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
                    nudge()
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ghar_spendable"),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        ),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = strings[UiTextKey.KHARCH_KE_LIYE_BACHA],
                                style = MaterialTheme.typography.titleMedium,
                            )
                            MoneyText(
                                value = home?.spendable ?: Money(0),
                                style = MaterialTheme.typography.headlineMedium,
                            )
                            BreakdownRow(strings[UiTextKey.GHAR_CASH], home?.gharCash ?: Money(0))
                            BreakdownRow(strings[UiTextKey.BILLS_RESERVED], home?.billReserved ?: Money(0))
                            BreakdownRow(strings[UiTextKey.SAVINGS_RESERVED], home?.savingsReserved ?: Money(0))
                            BreakdownRow(
                                strings[UiTextKey.UNALLOCATED_SPENDABLE],
                                home?.unallocatedSpendable ?: Money(0),
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Button(
                            onClick = onAddExpense,
                            modifier = Modifier.weight(1f).heightIn(min = 52.dp),
                        ) { Text(strings[UiTextKey.KHARCHA]) }
                        OutlinedButton(
                            onClick = onAddIncome,
                            modifier = Modifier.weight(1f).heightIn(min = 52.dp),
                        ) { Text(strings[UiTextKey.AAMDANI]) }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(strings[UiTextKey.ENVELOPES], style = MaterialTheme.typography.titleMedium)
                        TextButton(onClick = { showNewEnvelope = true }) {
                            Text(strings[UiTextKey.NEW_ENVELOPE])
                        }
                    }

                    val envelopes = home?.envelopes.orEmpty()
                    if (envelopes.isEmpty()) {
                        Text(
                            text = strings[UiTextKey.EMPTY_MESSAGE],
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    } else {
                        envelopes.forEach { envelope ->
                            EnvelopeCard(
                                envelope = envelope,
                                busy = state.busy,
                                onFund = {
                                    fundEnvelope = EnvelopeTarget(envelope.reserve.id, envelope.reserve.name)
                                },
                                onRelease = {
                                    releaseEnvelope = EnvelopeTarget(envelope.reserve.id, envelope.reserve.name)
                                },
                            )
                        }
                    }

                    Text(strings[UiTextKey.UPCOMING_BILLS], style = MaterialTheme.typography.titleMedium)
                    val bills = home?.upcomingBills.orEmpty()
                    if (bills.isEmpty()) {
                        Text(
                            text = strings[UiTextKey.EMPTY_MESSAGE],
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    } else {
                        bills.forEach { bill ->
                            BillCard(
                                bill = bill,
                                busy = state.busy,
                                onMarkPaid = { payingBill = bill },
                            )
                        }
                    }
                }
            }
        }
    }

    if (showNewEnvelope) {
        EnvelopeFormDialog(
            busy = state.busy,
            completionToken = state.formSaveToken,
            errorToken = state.formSaveErrorToken,
            saveError = state.formSaveError,
            onSave = { name, target ->
                onCreateEnvelope(name, target)
            },
            onDismiss = { showNewEnvelope = false },
        )
    }
    fundEnvelope?.let { target ->
        AmountDialog(
            title = "${strings[UiTextKey.FUND_ENVELOPE]} - ${target.name}",
            busy = state.busy,
            completionToken = state.formSaveToken,
            errorToken = state.formSaveErrorToken,
            saveError = state.formSaveError,
            onConfirm = { amount ->
                onFundEnvelope(target.id, amount)
            },
            onDismiss = { fundEnvelope = null },
        )
    }
    releaseEnvelope?.let { target ->
        AmountDialog(
            title = "${strings[UiTextKey.RELEASE_ENVELOPE]} - ${target.name}",
            busy = state.busy,
            completionToken = state.formSaveToken,
            errorToken = state.formSaveErrorToken,
            saveError = state.formSaveError,
            onConfirm = { amount ->
                onReleaseEnvelope(target.id, amount)
            },
            onDismiss = { releaseEnvelope = null },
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
}

@Composable
private fun BreakdownRow(label: String, amount: Money) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        MoneyText(amount, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun EnvelopeCard(
    envelope: EnvelopeSnapshot,
    busy: Boolean,
    onFund: () -> Unit,
    onRelease: () -> Unit,
) {
    val strings = LocalStrings.current
    val targetLeft = envelope.targetLeft
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(envelope.reserve.name, style = MaterialTheme.typography.titleMedium)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(strings[UiTextKey.BALANCE], style = MaterialTheme.typography.bodyMedium)
                MoneyText(Money(envelope.reserve.balancePaisa), style = MaterialTheme.typography.titleMedium)
            }
            val weeklyTarget = envelope.reserve.weeklyTargetPaisa
            if (weeklyTarget != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(strings[UiTextKey.WEEKLY_TARGET], style = MaterialTheme.typography.bodySmall)
                    MoneyText(Money(weeklyTarget), style = MaterialTheme.typography.bodySmall)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(strings[UiTextKey.SPENT_THIS_WEEK], style = MaterialTheme.typography.bodySmall)
                    MoneyText(envelope.spentThisWeek, style = MaterialTheme.typography.bodySmall)
                }
                val fraction = if (weeklyTarget > 0L) {
                    (envelope.spentThisWeek.paisa.toFloat() / weeklyTarget.toFloat()).coerceIn(0f, 1f)
                } else {
                    0f
                }
                LinearProgressIndicator(
                    progress = { fraction },
                    modifier = Modifier.fillMaxWidth(),
                )
                if (targetLeft != null && targetLeft.isNegative) {
                    Surface(
                        color = Color(0xFFFFF3D6),
                        contentColor = Color(0xFF6B4A00),
                        shape = MaterialTheme.shapes.small,
                    ) {
                        Text(
                            text = strings[UiTextKey.WEEKLY_TARGET_EXCEEDED],
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(onClick = onFund, enabled = !busy, modifier = Modifier.weight(1f)) {
                    Text(strings[UiTextKey.FUND])
                }
                OutlinedButton(onClick = onRelease, enabled = !busy, modifier = Modifier.weight(1f)) {
                    Text(strings[UiTextKey.RELEASE])
                }
            }
        }
    }
}

@Composable
internal fun BillCard(
    bill: BillSnapshot,
    busy: Boolean,
    onMarkPaid: () -> Unit,
    onFund: (() -> Unit)? = null,
) {
    val strings = LocalStrings.current
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(bill.reserve.name, style = MaterialTheme.typography.titleMedium)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(strings[UiTextKey.AMOUNT], style = MaterialTheme.typography.bodyMedium)
                MoneyText(bill.amount, style = MaterialTheme.typography.bodyMedium)
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(strings[UiTextKey.RESERVED], style = MaterialTheme.typography.bodyMedium)
                MoneyText(Money(bill.reserve.balancePaisa), style = MaterialTheme.typography.bodyMedium)
            }
            bill.dueDate?.let { due ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(strings[UiTextKey.DUE_DATE], style = MaterialTheme.typography.bodyMedium)
                    Text(formatLocalDate(due), style = MaterialTheme.typography.bodyMedium)
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (onFund != null) {
                    OutlinedButton(
                        onClick = onFund,
                        enabled = !busy,
                        modifier = Modifier.weight(1f).heightIn(min = 44.dp),
                    ) { Text(strings[UiTextKey.FUND]) }
                }
                Button(
                    onClick = onMarkPaid,
                    enabled = !busy,
                    modifier = Modifier.weight(1f).heightIn(min = 44.dp),
                ) { Text(strings[UiTextKey.MARK_PAID]) }
            }
        }
    }
}
