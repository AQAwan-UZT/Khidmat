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
import androidx.compose.material3.FilterChip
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
import pk.khidmat.gharkarobar.data.local.CategoryEntity
import pk.khidmat.gharkarobar.domain.model.BookType
import pk.khidmat.gharkarobar.domain.model.CategoryKind
import pk.khidmat.gharkarobar.ui.components.ConfirmDialog
import pk.khidmat.gharkarobar.ui.components.PrimaryButton
import pk.khidmat.gharkarobar.ui.components.SecondaryButton
import pk.khidmat.gharkarobar.ui.ghar.categoryDisplayName
import pk.khidmat.gharkarobar.ui.i18n.UiTextKey
import pk.khidmat.gharkarobar.ui.theme.LocalStrings

private data class CategoryTarget(val book: BookType, val kind: CategoryKind)
private data class IconOption(val iconKey: String, val labelKey: UiTextKey)

private val ICON_OPTIONS = listOf(
    IconOption("food", UiTextKey.CATEGORY_FOOD),
    IconOption("transport", UiTextKey.CATEGORY_TRANSPORT),
    IconOption("bills", UiTextKey.CATEGORY_BILLS),
    IconOption("health", UiTextKey.CATEGORY_HEALTH),
    IconOption("education", UiTextKey.CATEGORY_EDUCATION),
    IconOption("household", UiTextKey.CATEGORY_HOUSEHOLD),
    IconOption("stock", UiTextKey.CATEGORY_STOCK),
    IconOption("shop", UiTextKey.CATEGORY_SHOP),
    IconOption("other", UiTextKey.CATEGORY_OTHER),
)

@Composable
fun CategoriesScreen(
    state: MoreUiState,
    onAddCategory: (BookType, CategoryKind, String, String) -> Unit,
    onRenameCategory: (String, String) -> Unit,
    onArchiveCategory: (String) -> Unit,
    onBack: () -> Unit,
) {
    val strings = LocalStrings.current
    val books = visibleBooks(state.settings.mode)
    var addTarget by remember { mutableStateOf<CategoryTarget?>(null) }
    var newName by remember { mutableStateOf("") }
    var newIcon by remember { mutableStateOf("other") }
    var renameTarget by remember { mutableStateOf<CategoryEntity?>(null) }
    var renameInput by remember { mutableStateOf("") }
    var archiveTarget by remember { mutableStateOf<CategoryEntity?>(null) }

    LaunchedEffect(state.info) {
        if (state.info == UiTextKey.SAVED) {
            addTarget = null
            renameTarget = null
            archiveTarget = null
            newName = ""
            newIcon = "other"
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
            MoreTopBar(title = strings[UiTextKey.CATEGORIES], onBack = onBack)

            val error = state.error
            if (error != null) {
                Text(strings[error], color = MaterialTheme.colorScheme.error)
            }

            if (BookType.GHAR in books) {
                MoreSection(title = strings[UiTextKey.GHAR]) {
                    CategorySection(
                        title = strings[UiTextKey.EXPENSE_CATEGORIES],
                        categories = state.gharExpenseCategories,
                        onAdd = {
                            addTarget = CategoryTarget(BookType.GHAR, CategoryKind.EXPENSE)
                            newName = ""
                            newIcon = "other"
                        },
                        onRename = {
                            renameTarget = it
                            renameInput = categoryDisplayName(it, strings)
                        },
                        onArchive = { archiveTarget = it },
                    )
                    CategorySection(
                        title = strings[UiTextKey.INCOME_CATEGORIES],
                        categories = state.gharIncomeCategories,
                        onAdd = {
                            addTarget = CategoryTarget(BookType.GHAR, CategoryKind.INCOME)
                            newName = ""
                            newIcon = "other"
                        },
                        onRename = {
                            renameTarget = it
                            renameInput = categoryDisplayName(it, strings)
                        },
                        onArchive = { archiveTarget = it },
                    )
                }
            }

            if (BookType.KAROBAR in books) {
                MoreSection(title = strings[UiTextKey.KAROBAR]) {
                    CategorySection(
                        title = strings[UiTextKey.BUSINESS_EXPENSE_CATEGORIES],
                        categories = state.karobarExpenseCategories,
                        onAdd = {
                            addTarget = CategoryTarget(BookType.KAROBAR, CategoryKind.BUSINESS_EXPENSE)
                            newName = ""
                            newIcon = "other"
                        },
                        onRename = {
                            renameTarget = it
                            renameInput = categoryDisplayName(it, strings)
                        },
                        onArchive = { archiveTarget = it },
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }

    val target = addTarget
    if (target != null) {
        AlertDialog(
            onDismissRequest = { addTarget = null },
            title = { Text(strings[UiTextKey.NEW_CATEGORY]) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = newName,
                        onValueChange = { newName = it },
                        label = { Text(strings[UiTextKey.CATEGORY_NAME]) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(strings[UiTextKey.ICON], style = MaterialTheme.typography.labelMedium)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ICON_OPTIONS.take(5).forEach { option ->
                            FilterChip(
                                selected = newIcon == option.iconKey,
                                onClick = { newIcon = option.iconKey },
                                label = { Text(strings[option.labelKey]) },
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ICON_OPTIONS.drop(5).forEach { option ->
                            FilterChip(
                                selected = newIcon == option.iconKey,
                                onClick = { newIcon = option.iconKey },
                                label = { Text(strings[option.labelKey]) },
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    onAddCategory(target.book, target.kind, newName, newIcon)
                }) { Text(strings[UiTextKey.SAVE]) }
            },
            dismissButton = {
                TextButton(onClick = { addTarget = null }) { Text(strings[UiTextKey.CANCEL]) }
            },
        )
    }

    val editing = renameTarget
    if (editing != null) {
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text(strings[UiTextKey.EDIT_CATEGORY]) },
            text = {
                OutlinedTextField(
                    value = renameInput,
                    onValueChange = { renameInput = it },
                    label = { Text(strings[UiTextKey.CATEGORY_NAME]) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(onClick = { onRenameCategory(editing.id, renameInput) }) {
                    Text(strings[UiTextKey.SAVE])
                }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) { Text(strings[UiTextKey.CANCEL]) }
            },
        )
    }

    val archiving = archiveTarget
    if (archiving != null) {
        ConfirmDialog(
            title = strings[UiTextKey.ARCHIVE_CATEGORY_TITLE],
            message = strings[UiTextKey.ARCHIVE_CATEGORY_MESSAGE],
            confirmText = strings[UiTextKey.ARCHIVE],
            dismissText = strings[UiTextKey.CANCEL],
            onConfirm = { onArchiveCategory(archiving.id) },
            onDismiss = { archiveTarget = null },
        )
    }
}

@Composable
private fun CategorySection(
    title: String,
    categories: List<CategoryEntity>,
    onAdd: () -> Unit,
    onRename: (CategoryEntity) -> Unit,
    onArchive: (CategoryEntity) -> Unit,
) {
    val strings = LocalStrings.current
    Text(title, style = MaterialTheme.typography.titleMedium)
    if (categories.isEmpty()) {
        Text(strings[UiTextKey.EMPTY_MESSAGE], style = MaterialTheme.typography.bodyMedium)
    }
    categories.forEach { category ->
        Card(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(categoryDisplayName(category, strings), style = MaterialTheme.typography.titleMedium)
                    if (category.isSystem) {
                        Text(strings[UiTextKey.SYSTEM_ITEM], style = MaterialTheme.typography.labelMedium)
                    }
                }
                if (!category.isSystem) {
                    TextButton(onClick = { onRename(category) }) {
                        Text(strings[UiTextKey.EDIT])
                    }
                    TextButton(onClick = { onArchive(category) }) {
                        Text(strings[UiTextKey.ARCHIVE])
                    }
                }
            }
        }
    }
    PrimaryButton(text = strings[UiTextKey.NEW_CATEGORY], onClick = onAdd)
}
