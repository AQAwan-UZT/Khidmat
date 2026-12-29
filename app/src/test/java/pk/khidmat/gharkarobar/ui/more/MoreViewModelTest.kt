package pk.khidmat.gharkarobar.ui.more

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import pk.khidmat.gharkarobar.data.local.AppDatabase
import pk.khidmat.gharkarobar.data.local.DatabaseFactory
import pk.khidmat.gharkarobar.data.prefs.SettingsRepository
import pk.khidmat.gharkarobar.data.reminders.BillReminderScheduler
import pk.khidmat.gharkarobar.data.repository.LedgerRepository
import pk.khidmat.gharkarobar.data.repository.TaxonomyRepository
import pk.khidmat.gharkarobar.domain.model.AccountKind
import pk.khidmat.gharkarobar.domain.model.AppLanguage
import pk.khidmat.gharkarobar.domain.model.BookType
import pk.khidmat.gharkarobar.domain.model.CategoryKind
import pk.khidmat.gharkarobar.domain.model.UserMode
import pk.khidmat.gharkarobar.domain.money.Money
import pk.khidmat.gharkarobar.testing.MainDispatcherRule
import pk.khidmat.gharkarobar.ui.i18n.UiTextKey

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class MoreViewModelTest {
    @get:Rule val main = MainDispatcherRule()
    @get:Rule val tempFolder = TemporaryFolder()
    private lateinit var db: AppDatabase
    private lateinit var settings: SettingsRepository
    private lateinit var taxonomy: TaxonomyRepository
    private lateinit var ledger: LedgerRepository
    private lateinit var vm: MoreViewModel

    @Before fun setUp() {
        db = DatabaseFactory.createInMemory(ApplicationProvider.getApplicationContext())
        settings = SettingsRepository(
            PreferenceDataStoreFactory.create(
                scope = CoroutineScope(UnconfinedTestDispatcher() + SupervisorJob()),
                produceFile = { tempFolder.newFile("settings.preferences_pb") },
            ),
        )
        taxonomy = TaxonomyRepository(db)
        ledger = LedgerRepository(db)
        runBlocking { taxonomy.ensureDefaults() }
        vm = MoreViewModel(settings, taxonomy, ledger)
    }

    @After fun tearDown() { db.close() }

    @Test fun `changing language persists immediately`() = runTest(main.dispatcher) {
        vm.start(); advanceUntilIdle()
        vm.setLanguage(AppLanguage.URDU); advanceUntilIdle()
        assertEquals(AppLanguage.URDU, settings.settings.first().language)
        assertEquals(AppLanguage.URDU, vm.state.value.settings.language)
    }

    @Test fun `custom category is added but system category archive is refused`() = runTest(main.dispatcher) {
        vm.start(); advanceUntilIdle()
        vm.addCategory(BookType.GHAR, CategoryKind.EXPENSE, "Doodh", "food"); advanceUntilIdle()
        assertTrue(vm.state.value.gharExpenseCategories.any { it.name == "Doodh" })

        vm.archiveCategory("sys-ghar-food"); advanceUntilIdle()
        assertEquals(UiTextKey.SYSTEM_ITEM_LOCKED, vm.state.value.error)
        assertTrue(vm.state.value.gharExpenseCategories.any { it.id == "sys-ghar-food" })
    }

    @Test fun `successful taxonomy and account mutations advance the refresh token`() = runTest(main.dispatcher) {
        vm.start(); advanceUntilIdle()
        val start = vm.state.value.successToken

        vm.addCategory(BookType.GHAR, CategoryKind.EXPENSE, "Doodh", "food"); advanceUntilIdle()
        assertEquals(start + 1, vm.state.value.successToken)

        vm.addAccount(BookType.GHAR, "JazzCash", AccountKind.WALLET, Money(0)); advanceUntilIdle()
        assertEquals(start + 2, vm.state.value.successToken)

        vm.archiveCategory("sys-ghar-food"); advanceUntilIdle()
        assertEquals(UiTextKey.SYSTEM_ITEM_LOCKED, vm.state.value.error)
        assertEquals(start + 2, vm.state.value.successToken)
    }

    @Test fun `changing mode keeps both sets of book data`() = runTest(main.dispatcher) {
        vm.start(); advanceUntilIdle()
        vm.setMode(UserMode.GHAR); advanceUntilIdle()
        vm.setMode(UserMode.BOTH); advanceUntilIdle()
        assertEquals(UserMode.BOTH, settings.settings.first().mode)
        assertTrue(taxonomy.categories(BookType.KAROBAR, CategoryKind.BUSINESS_EXPENSE).isNotEmpty())
    }

    @Test fun `adding a wallet account stores it with its opening balance`() = runTest(main.dispatcher) {
        vm.start(); advanceUntilIdle()
        vm.addAccount(BookType.GHAR, "JazzCash", AccountKind.WALLET, Money(25_000)); advanceUntilIdle()
        assertTrue(vm.state.value.gharAccounts.any { it.account.name == "JazzCash" && it.balance == Money(25_000) })
        assertNull(vm.state.value.error)
    }

    @Test fun `blank names and negative opening balance map to typed errors`() = runTest(main.dispatcher) {
        vm.start(); advanceUntilIdle()

        vm.addAccount(BookType.GHAR, "   ", AccountKind.CASH, Money(0)); advanceUntilIdle()
        assertEquals(UiTextKey.NAME_REQUIRED, vm.state.value.error)
        vm.consumeMessage()
        assertNull(vm.state.value.error)

        vm.addAccount(BookType.GHAR, "Cash", AccountKind.CASH, Money(-1)); advanceUntilIdle()
        assertEquals(UiTextKey.INVALID_AMOUNT, vm.state.value.error)
        assertTrue(vm.state.value.gharAccounts.none { it.account.name == "Cash" })
        vm.consumeMessage()

        vm.addCategory(BookType.GHAR, CategoryKind.EXPENSE, "  "); advanceUntilIdle()
        assertEquals(UiTextKey.NAME_REQUIRED, vm.state.value.error)
        vm.consumeMessage()

        vm.renameCategory("sys-ghar-food", "Khana"); advanceUntilIdle()
        assertEquals(UiTextKey.SYSTEM_ITEM_LOCKED, vm.state.value.error)
        vm.consumeMessage()

        vm.addFamilyMember(" "); advanceUntilIdle()
        assertEquals(UiTextKey.NAME_REQUIRED, vm.state.value.error)
        vm.consumeMessage()

        vm.renameContact("missing", " "); advanceUntilIdle()
        assertEquals(UiTextKey.NAME_REQUIRED, vm.state.value.error)
    }

    @Test fun `custom category rename and archive work and in use archive is refused`() = runTest(main.dispatcher) {
        vm.start(); advanceUntilIdle()
        val id = taxonomy.createCategory(BookType.GHAR, CategoryKind.EXPENSE, "Pets", "pet")
        vm.refreshTaxonomy(); advanceUntilIdle()
        assertTrue(vm.state.value.gharExpenseCategories.any { it.id == id && it.name == "Pets" })

        vm.renameCategory(id, "Birds"); advanceUntilIdle()
        assertTrue(vm.state.value.gharExpenseCategories.any { it.id == id && it.name == "Birds" })
        assertNull(vm.state.value.error)

        val cash = ledger.createAccount(BookType.GHAR, "Cash", AccountKind.CASH, Money(10_000))
        ledger.recordExpense(BookType.GHAR, cash, Money(1_000), categoryId = id, atMillis = 1L)
        vm.archiveCategory(id); advanceUntilIdle()
        assertEquals(UiTextKey.ITEM_IN_USE, vm.state.value.error)
        assertTrue(vm.state.value.gharExpenseCategories.any { it.id == id })
        vm.consumeMessage()

        ledger.deleteTransaction(ledger.transactions(BookType.GHAR).single().id)
        vm.archiveCategory(id); advanceUntilIdle()
        assertNull(vm.state.value.error)
        assertTrue(vm.state.value.gharExpenseCategories.none { it.id == id })
    }

    @Test fun `family member can be added renamed and archived`() = runTest(main.dispatcher) {
        vm.start(); advanceUntilIdle()
        vm.addFamilyMember("Ammi"); advanceUntilIdle()
        val member = vm.state.value.familyMembers.single { it.name == "Ammi" }
        assertNull(vm.state.value.error)

        vm.renameContact(member.id, "Ammi Jaan", "0300"); advanceUntilIdle()
        val updated = vm.state.value.familyMembers.single { it.id == member.id }
        assertEquals("Ammi Jaan", updated.name)
        assertEquals("0300", updated.phone)

        vm.archiveContact(member.id); advanceUntilIdle()
        assertTrue(vm.state.value.familyMembers.none { it.id == member.id })
        assertTrue(taxonomy.familyMembers(includeArchived = true).any { it.id == member.id && it.isArchived })
    }

    @Test fun `refresh accounts reloads both books and mode switch never deletes data`() = runTest(main.dispatcher) {
        vm.start(); advanceUntilIdle()
        vm.addAccount(BookType.GHAR, "Ghar Cash", AccountKind.CASH, Money(5_000)); advanceUntilIdle()
        vm.addAccount(BookType.KAROBAR, "Shop Cash", AccountKind.CASH, Money(8_000)); advanceUntilIdle()
        vm.addFamilyMember("Bhai"); advanceUntilIdle()
        assertEquals(1, vm.state.value.gharAccounts.size)
        assertEquals(1, vm.state.value.karobarAccounts.size)

        vm.setMode(UserMode.GHAR); advanceUntilIdle()
        vm.setMode(UserMode.KAROBAR); advanceUntilIdle()
        vm.setMode(UserMode.BOTH); advanceUntilIdle()
        vm.refreshAccounts(); advanceUntilIdle()
        assertEquals(UserMode.BOTH, vm.state.value.settings.mode)
        assertEquals(1, vm.state.value.gharAccounts.size)
        assertEquals(1, vm.state.value.karobarAccounts.size)
        assertFalse(vm.state.value.familyMembers.isEmpty())
        assertNull(vm.state.value.error)
    }

    @Test fun `success token advances on every successful mutation while info stays SAVED`() = runTest(main.dispatcher) {
        vm.start(); advanceUntilIdle()
        var token = vm.state.value.successToken
        fun assertNextSuccess() {
            advanceUntilIdle()
            assertEquals(UiTextKey.SAVED, vm.state.value.info)
            assertEquals(token + 1L, vm.state.value.successToken)
            token = vm.state.value.successToken
        }

        vm.addAccount(BookType.GHAR, "Cash", AccountKind.CASH, Money(0)); assertNextSuccess()
        vm.addCategory(BookType.GHAR, CategoryKind.EXPENSE, "Pets", "other"); assertNextSuccess()
        val custom = vm.state.value.gharExpenseCategories.single { it.name == "Pets" }
        vm.renameCategory(custom.id, "Birds"); assertNextSuccess()
        vm.addFamilyMember("Ammi"); assertNextSuccess()
        val member = vm.state.value.familyMembers.single { it.name == "Ammi" }
        vm.renameContact(member.id, "Ammi Jaan", "0300"); assertNextSuccess()
        vm.archiveContact(member.id); assertNextSuccess()
        vm.archiveCategory(custom.id); assertNextSuccess()
        assertEquals(7L, token)
    }

    @Test fun `failed mutations do not advance success token`() = runTest(main.dispatcher) {
        vm.start(); advanceUntilIdle()
        val token = vm.state.value.successToken
        vm.addAccount(BookType.GHAR, "  ", AccountKind.CASH, Money(0)); advanceUntilIdle()
        vm.archiveCategory("sys-ghar-food"); advanceUntilIdle()
        vm.addFamilyMember(" "); advanceUntilIdle()
        assertEquals(token, vm.state.value.successToken)
        assertNull(vm.state.value.info)
    }

    @Test fun `enabling bill reminders persists and reschedules`() = runTest(main.dispatcher) {
        val scheduler = FakeBillReminderScheduler()
        val vm = MoreViewModel(settings, taxonomy, LedgerRepository(db), scheduler)
        vm.start(); advanceUntilIdle()
        vm.setBillRemindersEnabled(true); advanceUntilIdle()
        assertTrue(settings.settings.first().billRemindersEnabled)
        assertEquals(1, scheduler.calls)
    }

    @Test fun `rapid repeated account save creates only one account`() = runTest(main.dispatcher) {
        vm.start(); advanceUntilIdle()
        val token = vm.state.value.successToken
        vm.addAccount(BookType.GHAR, "Cash", AccountKind.CASH, Money(100))
        vm.addAccount(BookType.GHAR, "Cash", AccountKind.CASH, Money(100))
        advanceUntilIdle()
        assertEquals(1, vm.state.value.gharAccounts.count { it.account.name == "Cash" })
        assertEquals(token + 1L, vm.state.value.successToken)
    }
}

private class FakeBillReminderScheduler : BillReminderScheduler {
    var calls: Int = 0
        private set

    override suspend fun rescheduleAll() {
        calls++
    }
}
