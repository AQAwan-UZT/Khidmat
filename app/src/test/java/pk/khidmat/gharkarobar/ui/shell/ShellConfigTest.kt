package pk.khidmat.gharkarobar.ui.shell

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import pk.khidmat.gharkarobar.domain.model.BookType
import pk.khidmat.gharkarobar.domain.model.UserMode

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
}
