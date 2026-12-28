package pk.khidmat.gharkarobar.ui.more

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import pk.khidmat.gharkarobar.domain.model.AppLanguage
import pk.khidmat.gharkarobar.domain.model.BookType
import pk.khidmat.gharkarobar.domain.model.UserMode
import pk.khidmat.gharkarobar.ui.i18n.UiTextKey
import pk.khidmat.gharkarobar.ui.theme.LocalStrings

@Composable
fun MoreScreen(
    state: MoreUiState,
    availableBooks: List<BookType>,
    onOpenAccounts: () -> Unit,
    onOpenCategories: () -> Unit,
    onOpenFamily: () -> Unit,
    onOpenReports: () -> Unit,
    onOpenPrivacy: () -> Unit,
    onOpenBackup: () -> Unit,
    onSetLanguage: (AppLanguage) -> Unit,
    onSetMode: (UserMode) -> Unit,
    onBack: () -> Unit,
    onOpenAppPin: () -> Unit = {},
    onLockNow: () -> Unit = {},
    pinEnabled: Boolean = false,
    onSetBillRemindersEnabled: (Boolean) -> Unit = {},
    onNotificationPermissionDenied: () -> Unit = {},
) {
    val strings = LocalStrings.current
    val context = LocalContext.current
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            onSetBillRemindersEnabled(true)
        } else {
            onNotificationPermissionDenied()
        }
    }
    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            MoreTopBar(title = strings[UiTextKey.MORE], onBack = onBack)

            MoreSection(title = strings[UiTextKey.LANGUAGE]) {
                ChoiceCard(
                    label = strings[UiTextKey.LANGUAGE_URDU],
                    selected = state.settings.language == AppLanguage.URDU,
                    onClick = { onSetLanguage(AppLanguage.URDU) },
                )
                ChoiceCard(
                    label = strings[UiTextKey.LANGUAGE_ROMAN_URDU],
                    selected = state.settings.language == AppLanguage.ROMAN_URDU,
                    onClick = { onSetLanguage(AppLanguage.ROMAN_URDU) },
                )
                ChoiceCard(
                    label = strings[UiTextKey.LANGUAGE_ENGLISH],
                    selected = state.settings.language == AppLanguage.ENGLISH,
                    onClick = { onSetLanguage(AppLanguage.ENGLISH) },
                )
            }

            MoreSection(title = strings[UiTextKey.MODE]) {
                ChoiceCard(
                    label = strings[UiTextKey.MODE_GHAR],
                    selected = state.settings.mode == UserMode.GHAR,
                    onClick = { onSetMode(UserMode.GHAR) },
                )
                ChoiceCard(
                    label = strings[UiTextKey.MODE_KAROBAR],
                    selected = state.settings.mode == UserMode.KAROBAR,
                    onClick = { onSetMode(UserMode.KAROBAR) },
                )
                ChoiceCard(
                    label = strings[UiTextKey.MODE_BOTH],
                    selected = state.settings.mode == UserMode.BOTH,
                    onClick = { onSetMode(UserMode.BOTH) },
                )
                Text(
                    text = strings[UiTextKey.MODE_DATA_NOTE],
                    style = MaterialTheme.typography.bodyMedium,
                )
            }

            MoreSection(title = strings[UiTextKey.REMINDERS]) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = strings[UiTextKey.BILL_REMINDERS],
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            text = strings[UiTextKey.BILL_REMINDERS_HELP],
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    Switch(
                        checked = state.settings.billRemindersEnabled,
                        onCheckedChange = { enabled ->
                            if (!enabled) {
                                onSetBillRemindersEnabled(false)
                            } else {
                                val notificationsAllowed = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                                    ContextCompat.checkSelfPermission(
                                        context,
                                        Manifest.permission.POST_NOTIFICATIONS,
                                    ) == PackageManager.PERMISSION_GRANTED
                                if (notificationsAllowed) {
                                    onSetBillRemindersEnabled(true)
                                } else {
                                    notificationPermissionLauncher.launch(
                                        Manifest.permission.POST_NOTIFICATIONS,
                                    )
                                }
                            }
                        },
                    )
                }
            }

            MoreSection(title = null) {
                MoreRow(label = strings[UiTextKey.ACCOUNTS], onClick = onOpenAccounts)
                HorizontalDivider()
                MoreRow(label = strings[UiTextKey.CATEGORIES], onClick = onOpenCategories)
                if (BookType.GHAR in availableBooks) {
                    HorizontalDivider()
                    MoreRow(label = strings[UiTextKey.FAMILY_MEMBERS], onClick = onOpenFamily)
                }
                HorizontalDivider()
                MoreRow(label = strings[UiTextKey.REPORTS], onClick = onOpenReports)
                HorizontalDivider()
                MoreRow(label = strings[UiTextKey.PRIVACY_ABOUT], onClick = onOpenPrivacy)
                HorizontalDivider()
                MoreRow(label = strings[UiTextKey.BACKUP], onClick = onOpenBackup)
                HorizontalDivider()
                MoreRow(label = strings[UiTextKey.APP_PIN], onClick = onOpenAppPin)
                if (pinEnabled) {
                    HorizontalDivider()
                    MoreRow(label = strings[UiTextKey.LOCK_NOW], onClick = onLockNow)
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
internal fun MoreTopBar(title: String, onBack: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TextButton(onClick = onBack) {
            Text(LocalStrings.current[UiTextKey.BACK])
        }
        Text(
            text = title,
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.padding(start = 8.dp),
        )
    }
}

@Composable
internal fun MoreSection(title: String?, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (title != null) {
            Text(text = title, style = MaterialTheme.typography.titleMedium)
        }
        content()
    }
}

@Composable
internal fun MoreRow(label: String, onClick: () -> Unit) {
    val strings = LocalStrings.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.weight(1f),
        )
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = strings[UiTextKey.CONTINUE],
        )
    }
}

@Composable
internal fun ChoiceCard(label: String, selected: Boolean, onClick: () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(
            containerColor = if (selected) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surface
            },
        ),
        border = if (selected) {
            BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
        } else {
            BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
        },
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            color = if (selected) {
                MaterialTheme.colorScheme.onPrimaryContainer
            } else {
                MaterialTheme.colorScheme.onSurface
            },
        )
    }
}
