package pk.khidmat.gharkarobar.ui.shell

import pk.khidmat.gharkarobar.domain.model.BookType
import pk.khidmat.gharkarobar.domain.model.UserMode
import pk.khidmat.gharkarobar.ui.i18n.UiTextKey

data class ShellConfig(
    val books: List<BookType>,
    val startBook: BookType,
    val showModeSwitch: Boolean,
)

fun shellConfig(mode: UserMode): ShellConfig = when (mode) {
    UserMode.GHAR -> ShellConfig(
        books = listOf(BookType.GHAR),
        startBook = BookType.GHAR,
        showModeSwitch = false,
    )

    UserMode.KAROBAR -> ShellConfig(
        books = listOf(BookType.KAROBAR),
        startBook = BookType.KAROBAR,
        showModeSwitch = false,
    )

    UserMode.BOTH -> ShellConfig(
        books = listOf(BookType.GHAR, BookType.KAROBAR),
        startBook = BookType.GHAR,
        showModeSwitch = true,
    )
}

internal object ShellRoutes {
    const val GHAR_HOME = "ghar/home"
    const val GHAR_HISAAB = "ghar/hisaab"
    const val GHAR_BACHAT = "ghar/bachat"
    const val GHAR_MORE = "ghar/more"
    const val GHAR_REPORTS = "ghar/reports"
    const val GHAR_ACCOUNTS = "ghar/accounts"
    const val GHAR_CATEGORIES = "ghar/categories"
    const val GHAR_FAMILY = "ghar/family"

    const val KAROBAR_HOME = "karobar/home"
    const val KAROBAR_CUSTOMERS = "karobar/customers"
    const val KAROBAR_HISAAB = "karobar/hisaab"
    const val KAROBAR_MORE = "karobar/more"
    const val KAROBAR_REPORTS = "karobar/reports"
    const val KAROBAR_ACCOUNTS = "karobar/accounts"
    const val KAROBAR_CATEGORIES = "karobar/categories"

    const val PRIVACY = "more/privacy"
    const val BACKUP = "more/backup"
    const val APP_PIN = "more/app_pin"

    fun add(book: BookType, action: String): String = "${book.name.lowercase()}/add/$action"
}

internal fun addRoute(book: BookType, action: String): String = ShellRoutes.add(book, action)

internal data class AddAction(val labelKey: UiTextKey, val route: String)

internal fun actionItems(book: BookType, bothMode: Boolean): List<AddAction> {
    return if (book == BookType.GHAR) {
        buildList {
            add(AddAction(UiTextKey.KHARCHA, addRoute(BookType.GHAR, "expense")))
            add(AddAction(UiTextKey.AAMDANI, addRoute(BookType.GHAR, "income")))
            add(AddAction(UiTextKey.BILL, addRoute(BookType.GHAR, "bill")))
            add(AddAction(UiTextKey.SAVING_ACTION, addRoute(BookType.GHAR, "saving")))
            if (bothMode) add(AddAction(UiTextKey.GHAR_TO_KAROBAR, addRoute(BookType.GHAR, "transfer_to_karobar")))
        }
    } else {
        buildList {
            add(AddAction(UiTextKey.CASH_SALE, addRoute(BookType.KAROBAR, "cash_sale")))
            add(AddAction(UiTextKey.CREDIT_SALE, addRoute(BookType.KAROBAR, "credit_sale")))
            add(AddAction(UiTextKey.PAYMENT_MILA, addRoute(BookType.KAROBAR, "payment")))
            add(AddAction(UiTextKey.BUSINESS_EXPENSE, addRoute(BookType.KAROBAR, "expense")))
            add(AddAction(UiTextKey.NAYA_CUSTOMER, addRoute(BookType.KAROBAR, "customer")))
            if (bothMode) add(AddAction(UiTextKey.KAROBAR_TO_GHAR, addRoute(BookType.KAROBAR, "transfer_to_ghar")))
        }
    }
}

internal val shellDestinations: List<Pair<String, UiTextKey>> = listOf(
    ShellRoutes.GHAR_HOME to UiTextKey.GHAR,
    ShellRoutes.GHAR_HISAAB to UiTextKey.HISAAB,
    ShellRoutes.GHAR_BACHAT to UiTextKey.SAVINGS_TAB,
    ShellRoutes.GHAR_MORE to UiTextKey.MORE,
    ShellRoutes.GHAR_REPORTS to UiTextKey.REPORTS,
    ShellRoutes.GHAR_ACCOUNTS to UiTextKey.ACCOUNTS,
    ShellRoutes.GHAR_CATEGORIES to UiTextKey.CATEGORIES,
    ShellRoutes.GHAR_FAMILY to UiTextKey.FAMILY_MEMBERS,

    ShellRoutes.KAROBAR_HOME to UiTextKey.KAROBAR,
    ShellRoutes.KAROBAR_CUSTOMERS to UiTextKey.CUSTOMERS,
    ShellRoutes.KAROBAR_HISAAB to UiTextKey.HISAAB,
    ShellRoutes.KAROBAR_MORE to UiTextKey.MORE,
    ShellRoutes.KAROBAR_REPORTS to UiTextKey.REPORTS,
    ShellRoutes.KAROBAR_ACCOUNTS to UiTextKey.ACCOUNTS,
    ShellRoutes.KAROBAR_CATEGORIES to UiTextKey.CATEGORIES,

    ShellRoutes.PRIVACY to UiTextKey.PRIVACY_ABOUT,
    ShellRoutes.BACKUP to UiTextKey.BACKUP,
    ShellRoutes.APP_PIN to UiTextKey.APP_PIN,

    addRoute(BookType.GHAR, "expense") to UiTextKey.KHARCHA,
    addRoute(BookType.GHAR, "income") to UiTextKey.AAMDANI,
    addRoute(BookType.GHAR, "bill") to UiTextKey.BILL,
    addRoute(BookType.GHAR, "saving") to UiTextKey.SAVING_ACTION,
    addRoute(BookType.GHAR, "transfer_to_karobar") to UiTextKey.GHAR_TO_KAROBAR,

    addRoute(BookType.KAROBAR, "cash_sale") to UiTextKey.CASH_SALE,
    addRoute(BookType.KAROBAR, "credit_sale") to UiTextKey.CREDIT_SALE,
    addRoute(BookType.KAROBAR, "payment") to UiTextKey.PAYMENT_MILA,
    addRoute(BookType.KAROBAR, "expense") to UiTextKey.BUSINESS_EXPENSE,
    addRoute(BookType.KAROBAR, "customer") to UiTextKey.NAYA_CUSTOMER,
    addRoute(BookType.KAROBAR, "transfer_to_ghar") to UiTextKey.KAROBAR_TO_GHAR,
)

internal val registeredRoutes: Set<String> = shellDestinations.map { it.first }.toSet()
