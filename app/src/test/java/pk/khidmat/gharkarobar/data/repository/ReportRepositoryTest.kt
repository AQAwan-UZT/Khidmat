package pk.khidmat.gharkarobar.data.repository

import androidx.test.core.app.ApplicationProvider
import java.time.Instant
import java.time.YearMonth
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import pk.khidmat.gharkarobar.data.local.AppDatabase
import pk.khidmat.gharkarobar.data.local.DatabaseFactory
import pk.khidmat.gharkarobar.domain.model.AccountKind
import pk.khidmat.gharkarobar.domain.model.BookType
import pk.khidmat.gharkarobar.domain.model.CategoryKind
import pk.khidmat.gharkarobar.domain.money.Money

@RunWith(RobolectricTestRunner::class)
class ReportRepositoryTest {
    private lateinit var db: AppDatabase
    private lateinit var ledger: LedgerRepository
    private lateinit var ghar: GharRepository
    private lateinit var karobar: KarobarRepository
    private lateinit var taxonomy: TaxonomyRepository
    private lateinit var reports: ReportRepository
    private val dec = Instant.parse("2026-12-10T10:00:00Z").toEpochMilli()

    @Before
    fun setUp() {
        db = DatabaseFactory.createInMemory(ApplicationProvider.getApplicationContext())
        ledger = LedgerRepository(db)
        ghar = GharRepository(db, ledger)
        karobar = KarobarRepository(db, ledger)
        taxonomy = TaxonomyRepository(db)
        reports = ReportRepository(db, karobar)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `ghar report excludes cross book transfers`() = runTest {
        val g = ledger.createAccount(BookType.GHAR, "Ghar Cash", AccountKind.CASH, Money(100_000))
        val k = ledger.createAccount(BookType.KAROBAR, "Karobar Cash", AccountKind.CASH, Money(0))
        ghar.recordIncome(g, Money(20_000), atMillis = dec)
        ghar.recordExpense(g, Money(5_000), atMillis = dec)
        ledger.recordCrossBookTransfer(g, k, Money(10_000), atMillis = dec)

        val report = reports.gharMonth(YearMonth.of(2026, 12))
        assertEquals(Money(20_000), report.income)
        assertEquals(Money(5_000), report.expenses)
    }

    @Test
    fun `karobar report counts sales cash and udhaar by the ledger rules`() = runTest {
        val cash = ledger.createAccount(BookType.KAROBAR, "Cash", AccountKind.CASH, Money(0))
        val ali = karobar.createCustomer("Ali", Money(30_000), atMillis = dec)
        karobar.recordCreditSale(ali, Money(40_000), atMillis = dec)
        karobar.recordCashSale(cash, Money(10_000), atMillis = dec)
        karobar.recordPayment(ali, cash, Money(25_000), atMillis = dec)
        karobar.recordBusinessExpense(cash, Money(3_000), atMillis = dec)

        val report = reports.karobarMonth(YearMonth.of(2026, 12))
        assertEquals(Money(50_000), report.sales)
        assertEquals(Money(35_000), report.cashReceived)
        assertEquals(Money(3_000), report.expenses)
        assertEquals(Money(45_000), report.outstandingUdhaar)
    }

    @Test
    fun `ghar report groups by category and respects month boundaries`() = runTest {
        taxonomy.ensureDefaults()
        val cash = ledger.createAccount(BookType.GHAR, "Cash", AccountKind.CASH, Money(100_000))
        val custom = taxonomy.createCategory(BookType.GHAR, CategoryKind.EXPENSE, "Pets")
        val food = "sys-ghar-food"

        val monthStart = Instant.parse("2026-01-31T19:00:00Z").toEpochMilli() // Feb 1 00:00 PKT
        val before = monthStart - 1
        val inMonth = monthStart + 10_000
        val nextMonth = Instant.parse("2026-02-28T19:00:00Z").toEpochMilli()

        ghar.recordExpense(cash, Money(1_000), categoryId = food, atMillis = before)
        ghar.recordExpense(cash, Money(2_000), categoryId = food, atMillis = inMonth)
        ghar.recordExpense(cash, Money(3_000), categoryId = custom, atMillis = inMonth)
        ghar.recordExpense(cash, Money(500), categoryId = custom, atMillis = inMonth)
        ghar.recordExpense(cash, Money(9_000), categoryId = food, atMillis = nextMonth)
        ghar.recordIncome(cash, Money(7_000), categoryId = "sys-ghar-income", atMillis = inMonth)

        val report = reports.gharMonth(YearMonth.of(2026, 2))
        assertEquals(Money(7_000), report.income)
        assertEquals(Money(5_500), report.expenses)
        assertEquals(
            listOf(
                CategoryTotal(categoryId = custom, nameKey = null, customName = "Pets", total = Money(3_500)),
                CategoryTotal(categoryId = food, nameKey = "category.food", customName = "", total = Money(2_000)),
            ),
            report.expensesByCategory,
        )
    }

    @Test
    fun `karobar outstanding udhaar is all time and report ignores non month txns`() = runTest {
        val cash = ledger.createAccount(BookType.KAROBAR, "Cash", AccountKind.CASH, Money(0))
        val ali = karobar.createCustomer("Ali", Money(10_000), atMillis = Instant.parse("2025-01-01T00:00:00Z").toEpochMilli())
        val before = Instant.parse("2026-01-31T18:59:59Z").toEpochMilli()
        val inMonth = Instant.parse("2026-02-01T00:00:00Z").toEpochMilli()
        karobar.recordCashSale(cash, Money(5_000), atMillis = before)
        karobar.recordCashSale(cash, Money(2_000), atMillis = inMonth)
        karobar.recordPayment(ali, cash, Money(1_000), atMillis = before)

        val report = reports.karobarMonth(YearMonth.of(2026, 2))
        assertEquals(Money(2_000), report.sales)
        assertEquals(Money(2_000), report.cashReceived)
        assertEquals(Money(0), report.expenses)
        assertEquals(Money(9_000), report.outstandingUdhaar)
    }

    @Test
    fun `report excludes transfer and customer ledger kinds`() = runTest {
        val g1 = ledger.createAccount(BookType.GHAR, "Ghar Cash", AccountKind.CASH, Money(100_000))
        val g2 = ledger.createAccount(BookType.GHAR, "Ghar Bank", AccountKind.BANK, Money(0))
        val k = ledger.createAccount(BookType.KAROBAR, "Karobar Cash", AccountKind.CASH, Money(0))
        val ali = karobar.createCustomer("Ali", Money(2_000), atMillis = dec)
        ledger.recordTransfer(BookType.GHAR, g1, g2, Money(4_000), atMillis = dec)
        ledger.recordCrossBookTransfer(g1, k, Money(6_000), atMillis = dec)
        karobar.recordCreditSale(ali, Money(8_000), atMillis = dec)
        karobar.recordPayment(ali, k, Money(1_000), atMillis = dec)

        val gharReport = reports.gharMonth(YearMonth.of(2026, 12))
        assertEquals(Money(0), gharReport.income)
        assertEquals(Money(0), gharReport.expenses)
        assertEquals(emptyList<CategoryTotal>(), gharReport.expensesByCategory)
        val karobarReport = reports.karobarMonth(YearMonth.of(2026, 12))
        assertEquals(Money(8_000), karobarReport.sales)
        assertEquals(Money(1_000), karobarReport.cashReceived)
        assertEquals(Money(0), karobarReport.expenses)
    }

    @Test fun `empty month returns zeros`() = runTest {
        val report = reports.gharMonth(YearMonth.of(2026, 3))
        assertEquals(Money(0), report.income)
        assertEquals(Money(0), report.expenses)
        assertEquals(emptyList<CategoryTotal>(), report.expensesByCategory)
    }
}
