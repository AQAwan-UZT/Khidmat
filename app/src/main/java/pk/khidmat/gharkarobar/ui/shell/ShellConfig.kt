package pk.khidmat.gharkarobar.ui.shell

import pk.khidmat.gharkarobar.domain.model.BookType
import pk.khidmat.gharkarobar.domain.model.UserMode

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
