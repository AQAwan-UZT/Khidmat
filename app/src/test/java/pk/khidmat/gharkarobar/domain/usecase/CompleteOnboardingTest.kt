package pk.khidmat.gharkarobar.domain.usecase

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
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
import pk.khidmat.gharkarobar.data.repository.GharRepository
import pk.khidmat.gharkarobar.data.repository.LedgerRepository
import pk.khidmat.gharkarobar.domain.model.AppLanguage
import pk.khidmat.gharkarobar.domain.model.BookType
import pk.khidmat.gharkarobar.domain.model.ReserveKind
import pk.khidmat.gharkarobar.domain.model.UserMode
import pk.khidmat.gharkarobar.domain.money.Money

@RunWith(RobolectricTestRunner::class)
class CompleteOnboardingTest {
    @get:Rule val tempFolder = TemporaryFolder()
    private lateinit var db: AppDatabase
    private lateinit var settings: SettingsRepository
    private lateinit var ledger: LedgerRepository
    private lateinit var ghar: GharRepository
    private lateinit var complete: CompleteOnboarding

    @OptIn(ExperimentalCoroutinesApi::class)
    @Before
    fun setUp() {
        db = DatabaseFactory.createInMemory(ApplicationProvider.getApplicationContext())
        settings = SettingsRepository(
            PreferenceDataStoreFactory.create(
                scope = CoroutineScope(UnconfinedTestDispatcher() + SupervisorJob()),
                produceFile = { tempFolder.newFile("settings.preferences_pb") }
            )
        )
        ledger = LedgerRepository(db)
        ghar = GharRepository(db, ledger)
        complete = CompleteOnboarding(settings, ledger, ghar)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `both mode creates separate balances and optional goal`() = runTest {
        complete(
            OnboardingDraft(
                AppLanguage.ROMAN_URDU, UserMode.BOTH,
                gharOpeningCash = Money(100_000), karobarOpeningCash = Money(50_000),
                firstGoalName = "Eid", firstGoalTarget = Money(20_000)
            )
        )
        val saved = settings.settings.first()
        assertTrue(saved.onboardingComplete)
        assertEquals(Money(100_000), ledger.accountBalances(BookType.GHAR).single().balance)
        assertEquals(Money(50_000), ledger.accountBalances(BookType.KAROBAR).single().balance)
        val goals = db.reserveDao().getByBook(BookType.GHAR).filter { it.kind == ReserveKind.SAVINGS_GOAL }
        assertEquals(listOf("Eid"), goals.map { it.name })
        assertEquals(20_000L, goals.single().targetPaisa)
    }

    @Test
    fun `repeated completion does not duplicate default accounts`() = runTest {
        val draft = OnboardingDraft(AppLanguage.ENGLISH, UserMode.GHAR, Money(10_000), null, null, null)
        complete(draft)
        complete(draft)
        assertEquals(1, ledger.accountBalances(BookType.GHAR).size)
        assertEquals(0, ledger.accountBalances(BookType.KAROBAR).size)
        assertTrue(db.reserveDao().getByBook(BookType.GHAR).none { it.kind == ReserveKind.SAVINGS_GOAL })
    }

    @Test
    fun `skipping optional money still creates a zero balance cash account`() = runTest {
        complete(OnboardingDraft(AppLanguage.URDU, UserMode.KAROBAR, null, null, null, null))
        assertEquals(Money(0), ledger.accountBalances(BookType.KAROBAR).single().balance)
        assertTrue(ledger.accountBalances(BookType.GHAR).isEmpty())
        assertTrue(db.reserveDao().getByBook(BookType.KAROBAR).none { it.kind == ReserveKind.SAVINGS_GOAL })
    }

    @Test
    fun `karobar mode ignores savings goal even if provided`() = runTest {
        complete(
            OnboardingDraft(
                language = AppLanguage.ENGLISH,
                mode = UserMode.KAROBAR,
                gharOpeningCash = null,
                karobarOpeningCash = Money(5_000),
                firstGoalName = "Should not exist",
                firstGoalTarget = Money(1_000),
            )
        )
        assertTrue(ledger.accountBalances(BookType.GHAR).isEmpty())
        assertTrue(db.reserveDao().getByBook(BookType.GHAR).none { it.kind == ReserveKind.SAVINGS_GOAL })
        assertTrue(db.reserveDao().getByBook(BookType.KAROBAR).none { it.kind == ReserveKind.SAVINGS_GOAL })
        assertEquals(Money(5_000), ledger.accountBalances(BookType.KAROBAR).single().balance)
    }

    @Test
    fun `blank name or non positive target skips goal without failing`() = runTest {
        complete(OnboardingDraft(AppLanguage.ENGLISH, UserMode.GHAR, Money(1_000), null, "   ", Money(10_000)))
        assertTrue(db.reserveDao().getByBook(BookType.GHAR).none { it.kind == ReserveKind.SAVINGS_GOAL })

        // repeat with invalid target should not create goal and should remain idempotent
        complete(OnboardingDraft(AppLanguage.ENGLISH, UserMode.GHAR, Money(1_000), null, "Eid", Money(0)))
        assertEquals(1, ledger.accountBalances(BookType.GHAR).size)
        assertTrue(db.reserveDao().getByBook(BookType.GHAR).none { it.kind == ReserveKind.SAVINGS_GOAL })
    }

    @Test
    fun `repeated completion with same goal does not duplicate goal`() = runTest {
        val draft = OnboardingDraft(
            AppLanguage.ROMAN_URDU,
            UserMode.BOTH,
            Money(1_000),
            Money(2_000),
            "Eid",
            Money(5_000),
        )
        complete(draft)
        complete(draft)
        val goals = db.reserveDao().getByBook(BookType.GHAR).filter { it.kind == ReserveKind.SAVINGS_GOAL }
        assertEquals(1, goals.size)
        assertEquals("Eid", goals.single().name)
        assertEquals(5_000L, goals.single().targetPaisa)
        assertEquals(1, ledger.accountBalances(BookType.GHAR).size)
        assertEquals(1, ledger.accountBalances(BookType.KAROBAR).size)
    }

    @Test
    fun `negative opening cash is treated as zero`() = runTest {
        complete(OnboardingDraft(AppLanguage.ENGLISH, UserMode.BOTH, Money(-100), Money(-1), null, null))
        assertEquals(Money(0), ledger.accountBalances(BookType.GHAR).single().balance)
        assertEquals(Money(0), ledger.accountBalances(BookType.KAROBAR).single().balance)
    }

    @Test
    fun `repeated completion preserves existing ghar and karobar opening balances`() = runTest {
        complete(
            OnboardingDraft(
                AppLanguage.ENGLISH,
                UserMode.BOTH,
                gharOpeningCash = Money(10_000),
                karobarOpeningCash = Money(20_000),
                firstGoalName = null,
                firstGoalTarget = null,
            )
        )
        complete(
            OnboardingDraft(
                AppLanguage.ROMAN_URDU,
                UserMode.BOTH,
                gharOpeningCash = Money(99_000),
                karobarOpeningCash = Money(88_000),
                firstGoalName = "Eid",
                firstGoalTarget = Money(5_000),
            )
        )
        assertEquals(1, ledger.accountBalances(BookType.GHAR).size)
        assertEquals(1, ledger.accountBalances(BookType.KAROBAR).size)
        assertEquals(Money(10_000), ledger.accountBalances(BookType.GHAR).single().balance)
        assertEquals(Money(20_000), ledger.accountBalances(BookType.KAROBAR).single().balance)
    }
}
