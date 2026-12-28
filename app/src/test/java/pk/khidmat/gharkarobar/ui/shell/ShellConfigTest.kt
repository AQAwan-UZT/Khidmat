package pk.khidmat.gharkarobar.ui.shell

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import pk.khidmat.gharkarobar.domain.model.BookType
import pk.khidmat.gharkarobar.domain.model.UserMode
import pk.khidmat.gharkarobar.ui.i18n.UiTextKey

class ShellConfigTest {
    @Test
    fun `single mode hides the switch and both mode starts on ghar`() {
        assertFalse(shellConfig(UserMode.GHAR).showModeSwitch)
        assertFalse(shellConfig(UserMode.KAROBAR).showModeSwitch)
        assertEquals(listOf(BookType.GHAR, BookType.KAROBAR), shellConfig(UserMode.BOTH).books)
        assertEquals(BookType.GHAR, shellConfig(UserMode.BOTH).startBook)
    }

    @Test
    fun `single modes expose one book and start on it`() {
        val ghar = shellConfig(UserMode.GHAR)
        assertEquals(listOf(BookType.GHAR), ghar.books)
        assertEquals(BookType.GHAR, ghar.startBook)

        val karobar = shellConfig(UserMode.KAROBAR)
        assertEquals(listOf(BookType.KAROBAR), karobar.books)
        assertEquals(BookType.KAROBAR, karobar.startBook)
    }

    @Test
    fun `every add action maps to a registered shell route`() {
        for (book in listOf(BookType.GHAR, BookType.KAROBAR)) {
            for (bothMode in listOf(false, true)) {
                val actions = actionItems(book, bothMode)
                assertTrue(actions.isNotEmpty())
                actions.forEach { action ->
                    assertTrue(
                        "Action ${action.labelKey} route '${action.route}' is not registered",
                        action.route in registeredRoutes,
                    )
                    assertTrue(action.route.startsWith("${book.name.lowercase()}/add/"))
                }
            }
        }
        assertEquals(registeredRoutes.size, shellDestinations.size)
    }

    @Test
    fun `both mode adds cross book transfer actions to each sheet`() {
        assertTrue(actionItems(BookType.GHAR, bothMode = true).any { it.labelKey == UiTextKey.GHAR_TO_KAROBAR })
        assertTrue(actionItems(BookType.KAROBAR, bothMode = true).any { it.labelKey == UiTextKey.KAROBAR_TO_GHAR })
        assertFalse(actionItems(BookType.GHAR, bothMode = false).any { it.labelKey == UiTextKey.GHAR_TO_KAROBAR })
        assertFalse(actionItems(BookType.KAROBAR, bothMode = false).any { it.labelKey == UiTextKey.KAROBAR_TO_GHAR })
    }

    @Test
    fun `add route includes book and action`() {
        assertEquals("ghar/add/expense", addRoute(BookType.GHAR, "expense"))
        assertEquals("karobar/add/cash_sale", addRoute(BookType.KAROBAR, "cash_sale"))
    }
}
