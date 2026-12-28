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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import pk.khidmat.gharkarobar.data.local.ContactEntity
import pk.khidmat.gharkarobar.ui.components.ConfirmDialog
import pk.khidmat.gharkarobar.ui.components.PrimaryButton
import pk.khidmat.gharkarobar.ui.components.SecondaryButton
import pk.khidmat.gharkarobar.ui.i18n.UiTextKey
import pk.khidmat.gharkarobar.ui.theme.LocalStrings

@Composable
fun FamilyScreen(
    state: MoreUiState,
    onAddFamilyMember: (String) -> Unit,
    onRenameContact: (String, String, String?) -> Unit,
    onArchiveContact: (String) -> Unit,
    onBack: () -> Unit,
) {
    val strings = LocalStrings.current
    var showAdd by remember { mutableStateOf(false) }
    var newName by remember { mutableStateOf("") }
    var editTarget by remember { mutableStateOf<ContactEntity?>(null) }
    var editName by remember { mutableStateOf("") }
    var editPhone by remember { mutableStateOf("") }
    var archiveTarget by remember { mutableStateOf<ContactEntity?>(null) }

    LaunchedEffect(state.successToken) {
        if (state.successToken > 0L) {
            showAdd = false
            editTarget = null
            archiveTarget = null
            newName = ""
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
            MoreTopBar(title = strings[UiTextKey.FAMILY_MEMBERS], onBack = onBack)
            Text(
                text = strings[UiTextKey.FAMILY_MANUAL_NOTE],
                style = MaterialTheme.typography.bodyMedium,
            )

            val error = state.error
            if (error != null) {
                Text(strings[error], color = MaterialTheme.colorScheme.error)
            }

            if (state.familyMembers.isEmpty()) {
                Text(strings[UiTextKey.EMPTY_MESSAGE], style = MaterialTheme.typography.bodyMedium)
            }
            state.familyMembers.forEach { member ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(member.name, style = MaterialTheme.typography.titleMedium)
                            if (!member.phone.isNullOrBlank()) {
                                Text(member.phone, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                        TextButton(onClick = {
                            editTarget = member
                            editName = member.name
                            editPhone = member.phone.orEmpty()
                        }) { Text(strings[UiTextKey.EDIT]) }
                        TextButton(onClick = { archiveTarget = member }) {
                            Text(strings[UiTextKey.ARCHIVE])
                        }
                    }
                }
            }

            if (showAdd) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = newName,
                        onValueChange = { newName = it },
                        label = { Text(strings[UiTextKey.FAMILY_NAME]) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    PrimaryButton(
                        text = strings[UiTextKey.SAVE],
                        onClick = { onAddFamilyMember(newName) },
                    )
                    SecondaryButton(
                        text = strings[UiTextKey.CANCEL],
                        onClick = { showAdd = false },
                    )
                }
            } else {
                PrimaryButton(
                    text = strings[UiTextKey.NEW_FAMILY_MEMBER],
                    onClick = { showAdd = true },
                )
            }
            Spacer(Modifier.height(12.dp))
        }
    }

    val editing = editTarget
    if (editing != null) {
        AlertDialog(
            onDismissRequest = { editTarget = null },
            title = { Text(strings[UiTextKey.EDIT_FAMILY_MEMBER]) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = editName,
                        onValueChange = { editName = it },
                        label = { Text(strings[UiTextKey.FAMILY_NAME]) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = editPhone,
                        onValueChange = { editPhone = it },
                        label = { Text(strings[UiTextKey.FAMILY_PHONE]) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    onRenameContact(editing.id, editName, editPhone.trim().ifEmpty { null })
                }) { Text(strings[UiTextKey.SAVE]) }
            },
            dismissButton = {
                TextButton(onClick = { editTarget = null }) { Text(strings[UiTextKey.CANCEL]) }
            },
        )
    }

    val archiving = archiveTarget
    if (archiving != null) {
        ConfirmDialog(
            title = strings[UiTextKey.ARCHIVE_FAMILY_TITLE],
            message = strings[UiTextKey.ARCHIVE_FAMILY_MESSAGE],
            confirmText = strings[UiTextKey.ARCHIVE],
            dismissText = strings[UiTextKey.CANCEL],
            onConfirm = { onArchiveContact(archiving.id) },
            onDismiss = { archiveTarget = null },
        )
    }
}
