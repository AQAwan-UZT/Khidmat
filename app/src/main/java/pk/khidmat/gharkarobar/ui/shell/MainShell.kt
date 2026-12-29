package pk.khidmat.gharkarobar.ui.shell

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import pk.khidmat.gharkarobar.LocalAppContainer
import pk.khidmat.gharkarobar.data.local.LedgerTransactionEntity
import pk.khidmat.gharkarobar.domain.model.BookType
import pk.khidmat.gharkarobar.domain.money.Money
import pk.khidmat.gharkarobar.ui.ghar.GharBillFormScreen
import pk.khidmat.gharkarobar.ui.ghar.GharExpenseFormScreen
import pk.khidmat.gharkarobar.ui.ghar.GharGoalFormScreen
import pk.khidmat.gharkarobar.ui.ghar.GharHomeScreen
import pk.khidmat.gharkarobar.ui.ghar.GharIncomeFormScreen
import pk.khidmat.gharkarobar.ui.ghar.GharLedgerScreen
import pk.khidmat.gharkarobar.ui.ghar.GharSavingsScreen
import pk.khidmat.gharkarobar.ui.ghar.GharViewModel
import pk.khidmat.gharkarobar.ui.ghar.IncomeAllocationSheet
import pk.khidmat.gharkarobar.ui.backup.BackupNudgeCard
import pk.khidmat.gharkarobar.ui.backup.BackupNudgeViewModel
import pk.khidmat.gharkarobar.ui.backup.BackupScreen
import pk.khidmat.gharkarobar.ui.backup.rememberBackupViewModel
import pk.khidmat.gharkarobar.ui.i18n.UiTextKey
import pk.khidmat.gharkarobar.ui.lock.PinSettingsScreen
import pk.khidmat.gharkarobar.ui.lock.rememberPinSettingsViewModel
import pk.khidmat.gharkarobar.ui.more.AccountsScreen
import pk.khidmat.gharkarobar.ui.more.CategoriesScreen
import pk.khidmat.gharkarobar.ui.more.FamilyScreen
import pk.khidmat.gharkarobar.ui.more.MoreScreen
import pk.khidmat.gharkarobar.ui.more.MoreViewModel
import pk.khidmat.gharkarobar.ui.more.PrivacyScreen
import pk.khidmat.gharkarobar.ui.karobar.KarobarCashSaleFormScreen
import pk.khidmat.gharkarobar.ui.karobar.KarobarCreditSaleFormScreen
import pk.khidmat.gharkarobar.ui.karobar.KarobarCustomerFormScreen
import pk.khidmat.gharkarobar.ui.karobar.KarobarCustomersScreen
import pk.khidmat.gharkarobar.ui.karobar.KarobarExpenseFormScreen
import pk.khidmat.gharkarobar.ui.karobar.KarobarHomeScreen
import pk.khidmat.gharkarobar.ui.karobar.KarobarLedgerScreen
import pk.khidmat.gharkarobar.ui.karobar.KarobarPaymentFormScreen
import pk.khidmat.gharkarobar.ui.karobar.KarobarViewModel
import pk.khidmat.gharkarobar.ui.reports.ReportsScreen
import pk.khidmat.gharkarobar.ui.reports.ReportsViewModel
import pk.khidmat.gharkarobar.ui.theme.GharColors
import pk.khidmat.gharkarobar.ui.theme.KarobarColors
import pk.khidmat.gharkarobar.ui.theme.LocalStrings
import pk.khidmat.gharkarobar.ui.theme.ModeTheme
import pk.khidmat.gharkarobar.ui.transfer.CrossBookTransferViewModel
import pk.khidmat.gharkarobar.ui.transfer.TransferDirection
import pk.khidmat.gharkarobar.ui.transfer.TransferEditor
import pk.khidmat.gharkarobar.ui.transfer.TransferSheet
import pk.khidmat.gharkarobar.ui.transfer.transferDirectionFor

private data class NavItem(val route: String, val labelKey: UiTextKey, val icon: ImageVector)

private fun gharHomeRoute() = ShellRoutes.GHAR_HOME
private fun karobarHomeRoute() = ShellRoutes.KAROBAR_HOME

private fun gharTabs(): List<NavItem> = listOf(
    NavItem(ShellRoutes.GHAR_HOME, UiTextKey.GHAR, Icons.Filled.Home),
    NavItem(ShellRoutes.GHAR_HISAAB, UiTextKey.HISAAB, Icons.Filled.List),
    NavItem(ShellRoutes.GHAR_BACHAT, UiTextKey.SAVINGS_TAB, Icons.Filled.Savings),
    NavItem(ShellRoutes.GHAR_MORE, UiTextKey.MORE, Icons.Filled.MoreHoriz),
)

private fun karobarTabs(): List<NavItem> = listOf(
    NavItem(ShellRoutes.KAROBAR_HOME, UiTextKey.KAROBAR, Icons.Filled.Home),
    NavItem(ShellRoutes.KAROBAR_CUSTOMERS, UiTextKey.CUSTOMERS, Icons.Filled.People),
    NavItem(ShellRoutes.KAROBAR_HISAAB, UiTextKey.HISAAB, Icons.Filled.List),
    NavItem(ShellRoutes.KAROBAR_MORE, UiTextKey.MORE, Icons.Filled.MoreHoriz),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainShell(
    config: ShellConfig,
    onDataReplaced: () -> Unit = {},
    pinEnabled: Boolean = false,
    onLockNow: () -> Unit = {},
    onPinChanged: () -> Unit = {},
) {
    val strings = LocalStrings.current
    val container = LocalAppContainer.current
    val gharViewModel = remember {
        GharViewModel(
            container.ledger,
            container.ghar,
            container.taxonomy,
            reminders = container.billReminderScheduler,
        )
    }
    val gharState by gharViewModel.state.collectAsState()
    val karobarViewModel = remember {
        KarobarViewModel(container.ledger, container.karobar, container.taxonomy)
    }
    val karobarState by karobarViewModel.state.collectAsState()
    val transferViewModel = remember { CrossBookTransferViewModel(container.ledger) }
    val transferState by transferViewModel.state.collectAsState()
    val reportsViewModel = remember { ReportsViewModel(container.reports) }
    val reportsState by reportsViewModel.state.collectAsState()
    val moreViewModel = remember {
        MoreViewModel(
            container.settings,
            container.taxonomy,
            container.ledger,
            container.billReminderScheduler,
        )
    }
    val moreState by moreViewModel.state.collectAsState()
    val backupViewModel = rememberBackupViewModel()
    val nudgeViewModel = remember { BackupNudgeViewModel(container.settings, container.ledger) }
    val nudgeKind by nudgeViewModel.state.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(gharViewModel) { gharViewModel.start() }
    LaunchedEffect(karobarViewModel) { karobarViewModel.start() }
    LaunchedEffect(moreViewModel) { moreViewModel.start() }
    LaunchedEffect(nudgeViewModel) { nudgeViewModel.start() }
    LaunchedEffect(gharState, karobarState) { nudgeViewModel.refresh() }
    var pendingTransferConfirmation by remember { mutableStateOf<UiTextKey?>(null) }
    LaunchedEffect(pendingTransferConfirmation) {
        val messageKey = pendingTransferConfirmation ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(
            message = strings[messageKey],
            duration = SnackbarDuration.Short,
        )
        pendingTransferConfirmation = null
    }
    LaunchedEffect(gharState.error, gharState.info, gharState.undoId) {
        val messageKey = gharState.error
            ?: gharState.info
            ?: if (gharState.undoId != null) UiTextKey.SAVED else null
        if (messageKey != null) {
            val showUndo = gharState.error == null &&
                gharState.info == null &&
                gharState.undoId != null
            val result = snackbarHostState.showSnackbar(
                message = strings[messageKey],
                actionLabel = if (showUndo) strings[UiTextKey.UNDO] else null,
                withDismissAction = showUndo,
                duration = if (showUndo) SnackbarDuration.Long else SnackbarDuration.Short,
            )
            if (result == SnackbarResult.ActionPerformed && showUndo) {
                gharViewModel.undoLastAdd()
            } else {
                gharViewModel.consumeMessage()
            }
        }
    }
    LaunchedEffect(karobarState.error, karobarState.info) {
        val messageKey = karobarState.error ?: karobarState.info
        if (messageKey != null) {
            snackbarHostState.showSnackbar(
                message = strings[messageKey],
                duration = SnackbarDuration.Short,
            )
            karobarViewModel.consumeMessage()
        }
    }
    LaunchedEffect(moreState.error, moreState.info, moreState.successToken) {
        val messageKey = moreState.error ?: moreState.info
        if (messageKey != null) {
            snackbarHostState.showSnackbar(
                message = strings[messageKey],
                duration = SnackbarDuration.Short,
            )
            moreViewModel.consumeMessage()
        }
    }
    // More manages accounts, categories, and family members. Keep both book
    // view models in sync as soon as a mutation succeeds so quick-add forms
    // opened from any route see the new rows.
    LaunchedEffect(moreState.successToken) {
        if (moreState.successToken > 0L) {
            gharViewModel.refresh()
            karobarViewModel.refresh()
        }
    }
    val navController = rememberNavController()
    var selectedBookName by rememberSaveable { mutableStateOf(config.startBook.name) }
    val selectedBook = BookType.valueOf(selectedBookName)
    var showSheet by rememberSaveable { mutableStateOf(false) }
    var showTransferSheet by rememberSaveable { mutableStateOf(false) }
    var transferInitialDirectionName by rememberSaveable {
        mutableStateOf(TransferDirection.GHAR_TO_KAROBAR.name)
    }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val nudgeNowMillis = remember(nudgeKind, gharState, karobarState, moreState.settings) {
        System.currentTimeMillis()
    }
    val nudgeContent: @Composable () -> Unit = {
        val kind = nudgeKind
        if (kind != null) {
            BackupNudgeCard(
                kind = kind,
                lastBackupAtEpochMillis = moreState.settings.lastBackupAtEpochMillis,
                nowMillis = nudgeNowMillis,
                onOpenBackup = {
                    navController.navigate(ShellRoutes.BACKUP) { launchSingleTop = true }
                },
                onDismiss = nudgeViewModel::dismiss,
                lastAttemptAtEpochMillis = moreState.settings.lastBackupAttemptAtEpochMillis,
            )
        }
    }

    val openTransfer: (TransferDirection) -> Unit = { direction ->
        transferViewModel.cancelEdit()
        transferViewModel.consumeMessage()
        transferInitialDirectionName = direction.name
        transferViewModel.load()
        showTransferSheet = true
    }

    val openTransferEdit: (LedgerTransactionEntity) -> Unit = { txn ->
        val groupId = txn.transferGroupId
        val direction = transferDirectionFor(txn)
        if (groupId != null && direction != null) {
            transferViewModel.consumeMessage()
            transferInitialDirectionName = direction.name
            transferViewModel.beginEdit(
                TransferEditor(
                    groupId = groupId,
                    direction = direction,
                    amount = Money(txn.amountPaisa),
                    note = txn.note,
                ),
            )
            transferViewModel.load()
            showTransferSheet = true
        }
    }

    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route
    val currentBook = when {
        currentRoute?.startsWith("karobar/") == true -> BookType.KAROBAR
        currentRoute?.startsWith("ghar/") == true -> BookType.GHAR
        else -> selectedBook
    }

    // Mode changes never delete data; only move off a book that the new mode hides.
    LaunchedEffect(config) {
        val targetBook = if (selectedBook in config.books) selectedBook else config.startBook
        val routeAllowed = currentRoute == null ||
            currentRoute == ShellRoutes.PRIVACY ||
            currentRoute == ShellRoutes.BACKUP ||
            currentRoute == ShellRoutes.APP_PIN ||
            config.books.any { currentRoute.startsWith("${it.name.lowercase()}/") }
        if (targetBook != selectedBook || !routeAllowed) {
            selectedBookName = targetBook.name
            val home = if (targetBook == BookType.GHAR) gharHomeRoute() else karobarHomeRoute()
            navController.navigate(home) {
                popUpTo(navController.graph.findStartDestination().id) { inclusive = true }
                launchSingleTop = true
            }
        }
    }

    LaunchedEffect(currentRoute, selectedBookName) {
        if (currentRoute == gharHomeRoute() || currentRoute == karobarHomeRoute()) {
            gharViewModel.refresh()
            karobarViewModel.refresh()
        }
    }

    BackHandler(enabled = navController.previousBackStackEntry != null || currentBook != config.startBook) {
        val home = if (currentBook == BookType.GHAR) gharHomeRoute() else karobarHomeRoute()
        if (currentRoute != home) {
            navController.popBackStack(home, inclusive = false)
            if (navController.currentDestination?.route == null) {
                navController.navigate(home) { launchSingleTop = true }
            }
        } else if (currentBook != config.startBook) {
            selectedBookName = config.startBook.name
            navController.navigate(if (config.startBook == BookType.GHAR) gharHomeRoute() else karobarHomeRoute()) {
                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
        }
    }

    ModeTheme(book = currentBook) {
        Scaffold(
            topBar = {
                if (config.showModeSwitch) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                    ) {
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            config.books.forEachIndexed { index, book ->
                                val isSelected = book == currentBook
                                val label = if (book == BookType.GHAR) strings[UiTextKey.GHAR] else strings[UiTextKey.KAROBAR]
                                SegmentedButton(
                                    selected = isSelected,
                                    modifier = if (book == BookType.KAROBAR) {
                                        Modifier.testTag("mode_switch_karobar")
                                    } else {
                                        Modifier
                                    },
                                    onClick = {
                                        selectedBookName = book.name
                                        gharViewModel.refresh()
                                        karobarViewModel.refresh()
                                        val target = if (book == BookType.GHAR) gharHomeRoute() else karobarHomeRoute()
                                        navController.navigate(target) {
                                            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    },
                                    shape = SegmentedButtonDefaults.itemShape(index = index, count = config.books.size),
                                    colors = SegmentedButtonDefaults.colors(
                                        activeContainerColor = if (book == BookType.GHAR) GharColors.primary else KarobarColors.primary,
                                        activeContentColor = if (book == BookType.GHAR) GharColors.onPrimary else KarobarColors.onPrimary,
                                    ),
                                    label = { Text(label) },
                                )
                            }
                        }
                    }
                }
            },
            floatingActionButton = {
                FloatingActionButton(
                    onClick = { showSheet = true },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ) {
                    Icon(Icons.Filled.Add, contentDescription = strings[UiTextKey.ADD])
                }
            },
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                val tabs = if (currentBook == BookType.GHAR) gharTabs() else karobarTabs()
                NavigationBar {
                    tabs.forEach { item ->
                        val selected = currentRoute == item.route
                        NavigationBarItem(
                            selected = selected,
                            modifier = if (
                                item.route == ShellRoutes.GHAR_MORE ||
                                item.route == ShellRoutes.KAROBAR_MORE
                            ) {
                                Modifier.testTag("more_button")
                            } else {
                                Modifier
                            },
                            onClick = {
                                navController.navigate(item.route) {
                                    popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(item.icon, contentDescription = strings[item.labelKey]) },
                            label = { Text(strings[item.labelKey]) },
                        )
                    }
                }
            },
        ) { padding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
            ) {
                val gharExpenseRoute = addRoute(BookType.GHAR, "expense")
                val gharIncomeRoute = addRoute(BookType.GHAR, "income")
                val gharBillRoute = addRoute(BookType.GHAR, "bill")
                val gharSavingRoute = addRoute(BookType.GHAR, "saving")
                val implementedGharRoutes = setOf(
                    ShellRoutes.GHAR_HOME,
                    ShellRoutes.GHAR_HISAAB,
                    ShellRoutes.GHAR_BACHAT,
                    ShellRoutes.GHAR_MORE,
                    ShellRoutes.GHAR_REPORTS,
                    ShellRoutes.GHAR_ACCOUNTS,
                    ShellRoutes.GHAR_CATEGORIES,
                    ShellRoutes.GHAR_FAMILY,
                    ShellRoutes.PRIVACY,
                    ShellRoutes.BACKUP,
                    ShellRoutes.APP_PIN,
                    gharExpenseRoute,
                    gharIncomeRoute,
                    gharBillRoute,
                    gharSavingRoute,
                )
                val karobarCashSaleRoute = addRoute(BookType.KAROBAR, "cash_sale")
                val karobarCreditSaleRoute = addRoute(BookType.KAROBAR, "credit_sale")
                val karobarPaymentRoute = addRoute(BookType.KAROBAR, "payment")
                val karobarExpenseRoute = addRoute(BookType.KAROBAR, "expense")
                val karobarCustomerRoute = addRoute(BookType.KAROBAR, "customer")
                val implementedKarobarRoutes = setOf(
                    ShellRoutes.KAROBAR_HOME,
                    ShellRoutes.KAROBAR_CUSTOMERS,
                    ShellRoutes.KAROBAR_HISAAB,
                    ShellRoutes.KAROBAR_MORE,
                    ShellRoutes.KAROBAR_REPORTS,
                    ShellRoutes.KAROBAR_ACCOUNTS,
                    ShellRoutes.KAROBAR_CATEGORIES,
                    ShellRoutes.BACKUP,
                    ShellRoutes.APP_PIN,
                    karobarCashSaleRoute,
                    karobarCreditSaleRoute,
                    karobarPaymentRoute,
                    karobarExpenseRoute,
                    karobarCustomerRoute,
                )
                NavHost(
                    navController = navController,
                    startDestination = if (config.startBook == BookType.GHAR) gharHomeRoute() else karobarHomeRoute(),
                ) {
                    shellDestinations.forEach { (route, titleKey) ->
                        if (route !in implementedGharRoutes && route !in implementedKarobarRoutes) {
                            composable(route) { PlaceholderScreen(title = strings[titleKey]) }
                        }
                    }
                    composable(ShellRoutes.GHAR_HOME) {
                        GharHomeScreen(
                            state = gharState,
                            onAddExpense = {
                                navController.navigate(gharExpenseRoute) { launchSingleTop = true }
                            },
                            onAddIncome = {
                                navController.navigate(gharIncomeRoute) { launchSingleTop = true }
                            },
                            onCreateEnvelope = { name, target ->
                                gharViewModel.createEnvelope(name, target)
                            },
                            onFundEnvelope = { id, amount ->
                                gharViewModel.fundEnvelope(id, amount)
                            },
                            onReleaseEnvelope = { id, amount ->
                                gharViewModel.releaseEnvelope(id, amount)
                            },
                            onPayBill = { id, accountId ->
                                gharViewModel.payBill(id, accountId)
                            },
                            nudge = nudgeContent,
                        )
                    }
                    composable(ShellRoutes.GHAR_HISAAB) {
                        GharLedgerScreen(
                            state = gharState,
                            onSearch = gharViewModel::setSearch,
                            onUpdate = { id, amount, categoryId, contactId, note, atMillis ->
                                gharViewModel.updateOrdinary(
                                    id,
                                    amount,
                                    categoryId,
                                    contactId,
                                    note,
                                    atMillis,
                                )
                            },
                            onDelete = gharViewModel::deleteOrdinary,
                            onOpenReports = {
                                navController.navigate(ShellRoutes.GHAR_REPORTS) { launchSingleTop = true }
                            },
                            onEditTransfer = openTransferEdit,
                        )
                    }
                    composable(ShellRoutes.GHAR_REPORTS) {
                        LaunchedEffect(ShellRoutes.GHAR_REPORTS) {
                            reportsViewModel.load(BookType.GHAR)
                        }
                        ReportsScreen(
                            state = reportsState,
                            showBookSelector = config.showModeSwitch,
                            onSelectBook = reportsViewModel::selectBook,
                            onPreviousMonth = reportsViewModel::previousMonth,
                            onNextMonth = reportsViewModel::nextMonth,
                            onBack = { navController.popBackStack() },
                        )
                    }
                    composable(ShellRoutes.GHAR_BACHAT) {
                        GharSavingsScreen(
                            state = gharState,
                            onAddBill = {
                                navController.navigate(gharBillRoute) { launchSingleTop = true }
                            },
                            onAddGoal = {
                                navController.navigate(gharSavingRoute) { launchSingleTop = true }
                            },
                            onFundBill = { id, amount -> gharViewModel.fundBill(id, amount) },
                            onPayBill = { id, accountId -> gharViewModel.payBill(id, accountId) },
                            onContributeGoal = { id, amount ->
                                gharViewModel.contributeGoal(id, amount)
                            },
                            onWithdrawGoal = { id, amount ->
                                gharViewModel.withdrawGoal(id, amount)
                            },
                        )
                    }
                    composable(gharExpenseRoute) {
                        GharExpenseFormScreen(
                            state = gharState,
                            onSave = { accountId, amount, categoryId, contactId, envelopeId, note, receiptPhotoPath, atMillis ->
                                gharViewModel.addExpense(
                                    accountId = accountId,
                                    amount = amount,
                                    categoryId = categoryId,
                                    contactId = contactId,
                                    envelopeId = envelopeId,
                                    note = note,
                                    receiptPhotoPath = receiptPhotoPath,
                                    atMillis = atMillis,
                                )
                            },
                            onDone = { navController.popBackStack() },
                        )
                    }
                    composable(gharIncomeRoute) {
                        GharIncomeFormScreen(
                            state = gharState,
                            onSave = { accountId, amount, categoryId, contactId, note, atMillis ->
                                gharViewModel.addIncome(
                                    accountId = accountId,
                                    amount = amount,
                                    categoryId = categoryId,
                                    contactId = contactId,
                                    note = note,
                                    atMillis = atMillis,
                                )
                            },
                            onDone = { navController.popBackStack() },
                        )
                    }
                    composable(gharBillRoute) {
                        GharBillFormScreen(
                            state = gharState,
                            onSave = { name, amount, dueDate, recurrence ->
                                gharViewModel.createBill(name, amount, dueDate, recurrence)
                            },
                            onDone = { navController.popBackStack() },
                        )
                    }
                    composable(gharSavingRoute) {
                        GharGoalFormScreen(
                            state = gharState,
                            onSave = { name, target ->
                                gharViewModel.createGoal(name, target)
                            },
                            onDone = { navController.popBackStack() },
                        )
                    }
                    composable(ShellRoutes.GHAR_MORE) {
                        MoreScreen(
                            state = moreState,
                            availableBooks = listOf(BookType.GHAR),
                            onOpenAccounts = {
                                navController.navigate(ShellRoutes.GHAR_ACCOUNTS) { launchSingleTop = true }
                            },
                            onOpenCategories = {
                                navController.navigate(ShellRoutes.GHAR_CATEGORIES) { launchSingleTop = true }
                            },
                            onOpenFamily = {
                                navController.navigate(ShellRoutes.GHAR_FAMILY) { launchSingleTop = true }
                            },
                            onOpenReports = {
                                navController.navigate(ShellRoutes.GHAR_REPORTS) { launchSingleTop = true }
                            },
                            onOpenPrivacy = {
                                navController.navigate(ShellRoutes.PRIVACY) { launchSingleTop = true }
                            },
                            onOpenBackup = {
                                navController.navigate(ShellRoutes.BACKUP) { launchSingleTop = true }
                            },
                            onSetLanguage = moreViewModel::setLanguage,
                            onSetMode = moreViewModel::setMode,
                            onBack = { navController.popBackStack() },
                            onOpenAppPin = {
                                navController.navigate(ShellRoutes.APP_PIN) { launchSingleTop = true }
                            },
                            onLockNow = onLockNow,
                            pinEnabled = pinEnabled,
                            onSetBillRemindersEnabled = moreViewModel::setBillRemindersEnabled,
                            onNotificationPermissionDenied = moreViewModel::showNotificationPermissionNeeded,
                        )
                    }
                    composable(ShellRoutes.GHAR_ACCOUNTS) {
                        AccountsScreen(
                            state = moreState,
                            onAddAccount = moreViewModel::addAccount,
                            onBack = { navController.popBackStack() },
                        )
                    }
                    composable(ShellRoutes.GHAR_CATEGORIES) {
                        CategoriesScreen(
                            state = moreState,
                            onAddCategory = moreViewModel::addCategory,
                            onRenameCategory = moreViewModel::renameCategory,
                            onArchiveCategory = moreViewModel::archiveCategory,
                            onBack = { navController.popBackStack() },
                        )
                    }
                    composable(ShellRoutes.GHAR_FAMILY) {
                        FamilyScreen(
                            state = moreState,
                            onAddFamilyMember = moreViewModel::addFamilyMember,
                            onRenameContact = moreViewModel::renameContact,
                            onArchiveContact = moreViewModel::archiveContact,
                            onBack = { navController.popBackStack() },
                        )
                    }
                    composable(ShellRoutes.KAROBAR_HOME) {
                        KarobarHomeScreen(
                            state = karobarState,
                            onCashSale = {
                                navController.navigate(karobarCashSaleRoute) { launchSingleTop = true }
                            },
                            onCreditSale = {
                                navController.navigate(karobarCreditSaleRoute) { launchSingleTop = true }
                            },
                            onPayment = {
                                navController.navigate(karobarPaymentRoute) { launchSingleTop = true }
                            },
                            onBusinessExpense = {
                                navController.navigate(karobarExpenseRoute) { launchSingleTop = true }
                            },
                            onNewCustomer = {
                                navController.navigate(karobarCustomerRoute) { launchSingleTop = true }
                            },
                            nudge = nudgeContent,
                        )
                    }
                    composable(ShellRoutes.KAROBAR_CUSTOMERS) {
                        KarobarCustomersScreen(
                            state = karobarState,
                            onSearch = karobarViewModel::setSearch,
                            onSelectCustomer = karobarViewModel::selectCustomer,
                            onClearCustomer = karobarViewModel::clearCustomer,
                        )
                    }
                    composable(ShellRoutes.KAROBAR_HISAAB) {
                        KarobarLedgerScreen(
                            state = karobarState,
                            onSearch = karobarViewModel::setSearch,
                            onUpdate = { id, amount, categoryId, note, atMillis ->
                                karobarViewModel.updateBusinessExpense(
                                    id,
                                    amount,
                                    categoryId,
                                    note,
                                    atMillis,
                                )
                            },
                            onDelete = karobarViewModel::deleteBusinessExpense,
                            onOpenReports = {
                                navController.navigate(ShellRoutes.KAROBAR_REPORTS) { launchSingleTop = true }
                            },
                            onEditTransfer = openTransferEdit,
                        )
                    }
                    composable(ShellRoutes.KAROBAR_REPORTS) {
                        LaunchedEffect(ShellRoutes.KAROBAR_REPORTS) {
                            reportsViewModel.load(BookType.KAROBAR)
                        }
                        ReportsScreen(
                            state = reportsState,
                            showBookSelector = config.showModeSwitch,
                            onSelectBook = reportsViewModel::selectBook,
                            onPreviousMonth = reportsViewModel::previousMonth,
                            onNextMonth = reportsViewModel::nextMonth,
                            onBack = { navController.popBackStack() },
                        )
                    }
                    composable(karobarCashSaleRoute) {
                        KarobarCashSaleFormScreen(
                            state = karobarState,
                            onSave = { accountId, amount, note, atMillis ->
                                karobarViewModel.recordCashSale(accountId, amount, note, atMillis)
                            },
                            onDone = { navController.popBackStack() },
                        )
                    }
                    composable(karobarCreditSaleRoute) {
                        KarobarCreditSaleFormScreen(
                            state = karobarState,
                            onSave = { customerId, amount, note, dueDate, atMillis ->
                                karobarViewModel.recordCreditSale(
                                    customerId,
                                    amount,
                                    note,
                                    dueDate,
                                    atMillis,
                                )
                            },
                            onDone = { navController.popBackStack() },
                        )
                    }
                    composable(karobarPaymentRoute) {
                        KarobarPaymentFormScreen(
                            state = karobarState,
                            onSave = { customerId, accountId, amount, note, atMillis ->
                                karobarViewModel.recordPayment(
                                    customerId,
                                    accountId,
                                    amount,
                                    note,
                                    atMillis,
                                )
                            },
                            onDone = { navController.popBackStack() },
                        )
                    }
                    composable(karobarExpenseRoute) {
                        KarobarExpenseFormScreen(
                            state = karobarState,
                            onSave = { accountId, amount, categoryId, note, receiptPhotoPath, atMillis ->
                                karobarViewModel.recordBusinessExpense(
                                    accountId,
                                    amount,
                                    categoryId,
                                    note,
                                    receiptPhotoPath,
                                    atMillis,
                                )
                            },
                            onDone = { navController.popBackStack() },
                        )
                    }
                    composable(karobarCustomerRoute) {
                        KarobarCustomerFormScreen(
                            state = karobarState,
                            onSave = { name, phone, openingUdhaar ->
                                karobarViewModel.createCustomer(name, openingUdhaar, phone)
                            },
                            onDone = { navController.popBackStack() },
                        )
                    }
                    composable(ShellRoutes.KAROBAR_MORE) {
                        MoreScreen(
                            state = moreState,
                            availableBooks = listOf(BookType.KAROBAR),
                            onOpenAccounts = {
                                navController.navigate(ShellRoutes.KAROBAR_ACCOUNTS) { launchSingleTop = true }
                            },
                            onOpenCategories = {
                                navController.navigate(ShellRoutes.KAROBAR_CATEGORIES) { launchSingleTop = true }
                            },
                            onOpenFamily = {},
                            onOpenReports = {
                                navController.navigate(ShellRoutes.KAROBAR_REPORTS) { launchSingleTop = true }
                            },
                            onOpenPrivacy = {
                                navController.navigate(ShellRoutes.PRIVACY) { launchSingleTop = true }
                            },
                            onOpenBackup = {
                                navController.navigate(ShellRoutes.BACKUP) { launchSingleTop = true }
                            },
                            onSetLanguage = moreViewModel::setLanguage,
                            onSetMode = moreViewModel::setMode,
                            onBack = { navController.popBackStack() },
                            onOpenAppPin = {
                                navController.navigate(ShellRoutes.APP_PIN) { launchSingleTop = true }
                            },
                            onLockNow = onLockNow,
                            pinEnabled = pinEnabled,
                            onSetBillRemindersEnabled = moreViewModel::setBillRemindersEnabled,
                            onNotificationPermissionDenied = moreViewModel::showNotificationPermissionNeeded,
                        )
                    }
                    composable(ShellRoutes.KAROBAR_ACCOUNTS) {
                        AccountsScreen(
                            state = moreState,
                            onAddAccount = moreViewModel::addAccount,
                            onBack = { navController.popBackStack() },
                        )
                    }
                    composable(ShellRoutes.KAROBAR_CATEGORIES) {
                        CategoriesScreen(
                            state = moreState,
                            onAddCategory = moreViewModel::addCategory,
                            onRenameCategory = moreViewModel::renameCategory,
                            onArchiveCategory = moreViewModel::archiveCategory,
                            onBack = { navController.popBackStack() },
                        )
                    }
                    composable(ShellRoutes.PRIVACY) {
                        PrivacyScreen(onBack = { navController.popBackStack() })
                    }
                    composable(ShellRoutes.BACKUP) {
                        BackupScreen(
                            viewModel = backupViewModel,
                            auth = container.googleDriveAuth,
                            onBack = { navController.popBackStack() },
                            onDataReplaced = onDataReplaced,
                        )
                    }
                    composable(ShellRoutes.APP_PIN) {
                        PinSettingsScreen(
                            viewModel = rememberPinSettingsViewModel(),
                            onBack = { navController.popBackStack() },
                            onPinStateChanged = onPinChanged,
                        )
                    }
                }
            }
        }

        if (gharState.offerIncomeAllocation) {
            IncomeAllocationSheet(
                state = gharState,
                onAllocate = gharViewModel::allocateIncome,
                onDismiss = gharViewModel::dismissIncomeAllocation,
            )
        }

        if (showSheet) {
            ModalBottomSheet(onDismissRequest = { showSheet = false }, sheetState = sheetState) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = strings[UiTextKey.ADD],
                        style = MaterialTheme.typography.titleMedium,
                    )
                    val actions = actionItems(currentBook, config.showModeSwitch)
                    actions.forEach { action ->
                        Button(
                            onClick = {
                                showSheet = false
                                val isTransferAction = action.route == addRoute(BookType.GHAR, "transfer_to_karobar") ||
                                    action.route == addRoute(BookType.KAROBAR, "transfer_to_ghar")
                                if (isTransferAction && config.showModeSwitch) {
                                    val direction = if (
                                        action.route == addRoute(BookType.GHAR, "transfer_to_karobar")
                                    ) {
                                        TransferDirection.GHAR_TO_KAROBAR
                                    } else {
                                        TransferDirection.KAROBAR_TO_GHAR
                                    }
                                    openTransfer(direction)
                                } else {
                                    navController.navigate(action.route) { launchSingleTop = true }
                                }
                            },
                            modifier = Modifier.fillMaxWidth().height(52.dp),
                        ) {
                            Text(strings[action.labelKey])
                        }
                    }
                    Spacer(Modifier.height(20.dp))
                }
            }
        }

        if (showTransferSheet) {
            TransferSheet(
                state = transferState,
                bothBooksEnabled = config.showModeSwitch,
                initialDirection = runCatching {
                    TransferDirection.valueOf(transferInitialDirectionName)
                }.getOrDefault(TransferDirection.GHAR_TO_KAROBAR),
                onTransfer = { direction, fromAccountId, toAccountId, amount, note ->
                    transferViewModel.transfer(direction, fromAccountId, toAccountId, amount, note)
                },
                onUpdateEditing = { amount, note ->
                    transferViewModel.updateEditing(amount, note)
                },
                onDeleteEditing = transferViewModel::deleteEditing,
                onCancelEdit = transferViewModel::cancelEdit,
                onDismiss = {
                    showTransferSheet = false
                    if (transferState.editing != null) transferViewModel.cancelEdit()
                    transferViewModel.consumeMessage()
                },
                onTransferSaved = {
                    pendingTransferConfirmation = transferState.info ?: UiTextKey.TRANSFER_SAVED
                    transferViewModel.consumeMessage()
                    showTransferSheet = false
                    gharViewModel.refresh()
                    karobarViewModel.refresh()
                },
            )
        }
    }
}

