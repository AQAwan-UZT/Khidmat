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
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import pk.khidmat.gharkarobar.domain.model.BookType
import pk.khidmat.gharkarobar.ui.i18n.UiTextKey
import pk.khidmat.gharkarobar.ui.theme.GharColors
import pk.khidmat.gharkarobar.ui.theme.KarobarColors
import pk.khidmat.gharkarobar.ui.theme.LocalStrings
import pk.khidmat.gharkarobar.ui.theme.ModeTheme

private data class NavItem(val route: String, val labelKey: UiTextKey, val icon: ImageVector)

private fun gharHomeRoute() = "ghar/home"
private fun karobarHomeRoute() = "karobar/home"

private fun gharTabs(): List<NavItem> = listOf(
    NavItem("ghar/home", UiTextKey.GHAR, Icons.Filled.Home),
    NavItem("ghar/hisaab", UiTextKey.HISAAB, Icons.Filled.List),
    NavItem("ghar/bachat", UiTextKey.SAVINGS_TAB, Icons.Filled.Savings),
    NavItem("ghar/more", UiTextKey.MORE, Icons.Filled.MoreHoriz),
)

private fun karobarTabs(): List<NavItem> = listOf(
    NavItem("karobar/home", UiTextKey.KAROBAR, Icons.Filled.Home),
    NavItem("karobar/customers", UiTextKey.CUSTOMERS, Icons.Filled.People),
    NavItem("karobar/hisaab", UiTextKey.HISAAB, Icons.Filled.List),
    NavItem("karobar/more", UiTextKey.MORE, Icons.Filled.MoreHoriz),
)

private fun addRoute(book: BookType, action: String) = "/add/"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainShell(config: ShellConfig) {
    val strings = LocalStrings.current
    val navController = rememberNavController()
    var selectedBookName by rememberSaveable { mutableStateOf(config.startBook.name) }
    val selectedBook = BookType.valueOf(selectedBookName)
    var showSheet by rememberSaveable { mutableStateOf(false) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route
    val currentBook = when {
        currentRoute?.startsWith("karobar/") == true -> BookType.KAROBAR
        currentRoute?.startsWith("ghar/") == true -> BookType.GHAR
        else -> selectedBook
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
                                    onClick = {
                                        selectedBookName = book.name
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
            bottomBar = {
                val tabs = if (currentBook == BookType.GHAR) gharTabs() else karobarTabs()
                NavigationBar {
                    tabs.forEach { item ->
                        val selected = currentRoute == item.route
                        NavigationBarItem(
                            selected = selected,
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
                NavHost(
                    navController = navController,
                    startDestination = if (config.startBook == BookType.GHAR) gharHomeRoute() else karobarHomeRoute(),
                ) {
                    composable("ghar/home") { PlaceholderScreen(title = strings[UiTextKey.GHAR]) }
                    composable("ghar/hisaab") { PlaceholderScreen(title = strings[UiTextKey.HISAAB]) }
                    composable("ghar/bachat") { PlaceholderScreen(title = strings[UiTextKey.SAVINGS_TAB]) }
                    composable("ghar/more") { PlaceholderScreen(title = strings[UiTextKey.MORE]) }

                    composable("karobar/home") { PlaceholderScreen(title = strings[UiTextKey.KAROBAR]) }
                    composable("karobar/customers") { PlaceholderScreen(title = strings[UiTextKey.CUSTOMERS]) }
                    composable("karobar/hisaab") { PlaceholderScreen(title = strings[UiTextKey.HISAAB]) }
                    composable("karobar/more") { PlaceholderScreen(title = strings[UiTextKey.MORE]) }

                    composable("ghar/add/expense") { PlaceholderScreen(title = strings[UiTextKey.KHARCHA]) }
                    composable("ghar/add/income") { PlaceholderScreen(title = strings[UiTextKey.AAMDANI]) }
                    composable("ghar/add/bill") { PlaceholderScreen(title = strings[UiTextKey.BILL]) }
                    composable("ghar/add/saving") { PlaceholderScreen(title = strings[UiTextKey.SAVING_ACTION]) }
                    composable("ghar/add/transfer_to_karobar") { PlaceholderScreen(title = strings[UiTextKey.GHAR_TO_KAROBAR]) }

                    composable("karobar/add/cash_sale") { PlaceholderScreen(title = strings[UiTextKey.CASH_SALE]) }
                    composable("karobar/add/credit_sale") { PlaceholderScreen(title = strings[UiTextKey.CREDIT_SALE]) }
                    composable("karobar/add/payment") { PlaceholderScreen(title = strings[UiTextKey.PAYMENT_MILA]) }
                    composable("karobar/add/expense") { PlaceholderScreen(title = strings[UiTextKey.BUSINESS_EXPENSE]) }
                    composable("karobar/add/customer") { PlaceholderScreen(title = strings[UiTextKey.NAYA_CUSTOMER]) }
                    composable("karobar/add/transfer_to_ghar") { PlaceholderScreen(title = strings[UiTextKey.KAROBAR_TO_GHAR]) }
                }
            }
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
                    actions.forEach { (labelKey, route) ->
                        Button(
                            onClick = {
                                showSheet = false
                                navController.navigate(route) { launchSingleTop = true }
                            },
                            modifier = Modifier.fillMaxWidth().height(52.dp),
                        ) {
                            Text(strings[labelKey])
                        }
                    }
                    Spacer(Modifier.height(20.dp))
                }
            }
        }
    }
}

private fun actionItems(book: BookType, bothMode: Boolean): List<Pair<UiTextKey, String>> {
    return if (book == BookType.GHAR) {
        buildList {
            add(UiTextKey.KHARCHA to addRoute(BookType.GHAR, "expense"))
            add(UiTextKey.AAMDANI to addRoute(BookType.GHAR, "income"))
            add(UiTextKey.BILL to addRoute(BookType.GHAR, "bill"))
            add(UiTextKey.SAVING_ACTION to addRoute(BookType.GHAR, "saving"))
            if (bothMode) add(UiTextKey.GHAR_TO_KAROBAR to addRoute(BookType.GHAR, "transfer_to_karobar"))
        }
    } else {
        buildList {
            add(UiTextKey.CASH_SALE to addRoute(BookType.KAROBAR, "cash_sale"))
            add(UiTextKey.CREDIT_SALE to addRoute(BookType.KAROBAR, "credit_sale"))
            add(UiTextKey.PAYMENT_MILA to addRoute(BookType.KAROBAR, "payment"))
            add(UiTextKey.BUSINESS_EXPENSE to addRoute(BookType.KAROBAR, "expense"))
            add(UiTextKey.NAYA_CUSTOMER to addRoute(BookType.KAROBAR, "customer"))
            if (bothMode) add(UiTextKey.KAROBAR_TO_GHAR to addRoute(BookType.KAROBAR, "transfer_to_ghar"))
        }
    }
}
