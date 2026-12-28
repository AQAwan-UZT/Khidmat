package pk.khidmat.gharkarobar.data.repository

import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import pk.khidmat.gharkarobar.data.local.AppDatabase
import pk.khidmat.gharkarobar.data.local.CategoryEntity
import pk.khidmat.gharkarobar.data.local.DatabaseFactory
import pk.khidmat.gharkarobar.domain.model.AccountKind
import pk.khidmat.gharkarobar.domain.model.BookType
import pk.khidmat.gharkarobar.domain.model.CategoryKind
import pk.khidmat.gharkarobar.domain.model.ItemInUseException
import pk.khidmat.gharkarobar.domain.model.SystemItemException
import pk.khidmat.gharkarobar.domain.money.Money

@RunWith(RobolectricTestRunner::class)
class TaxonomyRepositoryTest {
    private lateinit var db: AppDatabase
    private lateinit var repo: TaxonomyRepository
    private lateinit var ledger: LedgerRepository
    private lateinit var karobar: KarobarRepository

    @Before
    fun setUp() {
        db = DatabaseFactory.createInMemory(ApplicationProvider.getApplicationContext())
        repo = TaxonomyRepository(db)
        ledger = LedgerRepository(db)
        karobar = KarobarRepository(db, ledger)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `defaults are idempotent and custom family member persists`() = runTest {
        repo.ensureDefaults()
        repo.ensureDefaults()

        val food = repo.categories(BookType.GHAR, CategoryKind.EXPENSE).single { it.id == "sys-ghar-food" }
        assertEquals("category.food", food.nameKey)
        assertEquals("food", food.iconKey)
        assertEquals("", food.name)
        assertTrue(food.isSystem)
        assertEquals(
            setOf(
                "sys-ghar-food", "sys-ghar-transport", "sys-ghar-bills", "sys-ghar-health",
                "sys-ghar-education", "sys-ghar-household", "sys-ghar-other",
            ),
            repo.categories(BookType.GHAR, CategoryKind.EXPENSE).map { it.id }.toSet(),
        )
        assertEquals(
            setOf("category.food", "category.transport", "category.bills", "category.health", "category.education", "category.household", "category.other"),
            repo.categories(BookType.GHAR, CategoryKind.EXPENSE).map { it.nameKey }.toSet(),
        )

        val gharIncome = repo.categories(BookType.GHAR, CategoryKind.INCOME).map { it.id }.toSet()
        assertTrue(gharIncome.contains("sys-ghar-income"))
        assertTrue(gharIncome.contains("sys-ghar-other-income"))
        assertEquals("category.other_income", repo.categories(BookType.GHAR, CategoryKind.INCOME).single { it.id == "sys-ghar-other-income" }.nameKey)
        val karobarExpenseIds = repo.categories(BookType.KAROBAR, CategoryKind.BUSINESS_EXPENSE).map { it.id }.toSet()
        assertEquals(
            setOf("sys-karobar-stock", "sys-karobar-transport", "sys-karobar-shop", "sys-karobar-other"),
            karobarExpenseIds,
        )

        val id = repo.createFamilyMember("Ammi")
        assertEquals("Ammi", repo.familyMembers().single { it.id == id }.name)
        assertEquals(1, repo.familyMembers().size)
    }

    @Test
    fun `custom category can be created renamed and archived when unused`() = runTest {
        val id = repo.createCategory(BookType.GHAR, CategoryKind.EXPENSE, "Pets", iconKey = "pet")
        repo.renameCategory(id, "Pets & Birds")
        val renamed = repo.categories(BookType.GHAR, CategoryKind.EXPENSE).single { it.id == id }
        assertEquals("Pets & Birds", renamed.name)

        repo.archiveCategory(id)
        assertTrue(repo.categories(BookType.GHAR, CategoryKind.EXPENSE).none { it.id == id })
        assertTrue(repo.categories(BookType.GHAR, CategoryKind.EXPENSE, includeArchived = true).single { it.id == id }.isArchived)
    }

    @Test
    fun `system category cannot be renamed or archived`() = runTest {
        repo.ensureDefaults()
        try {
            repo.renameCategory("sys-ghar-food", "Khana")
            fail("Expected SystemItemException")
        } catch (_: SystemItemException) {
        }
        try {
            repo.archiveCategory("sys-ghar-food")
            fail("Expected SystemItemException")
        } catch (_: SystemItemException) {
        }
    }

    @Test
    fun `defaults never overwrite or unarchive existing categories`() = runTest {
        val custom = db.categoryDao().getById("sys-ghar-food")
        assertEquals(null, custom)
        repo.createCategory(BookType.GHAR, CategoryKind.EXPENSE, "My food")
        db.categoryDao().insert(
            CategoryEntity(
                id = "sys-ghar-food",
                book = BookType.GHAR,
                kind = CategoryKind.EXPENSE,
                name = "Editable custom",
                iconKey = "custom",
                isSystem = false,
                nameKey = "category.food",
                isArchived = true,
            )
        )
        repo.ensureDefaults()
        val preserved = db.categoryDao().getById("sys-ghar-food")!!
        assertEquals("Editable custom", preserved.name)
        assertTrue(preserved.isArchived)
        assertEquals(1, db.categoryDao().getAll().count { it.id == "sys-ghar-food" })
        assertEquals("category.transport", db.categoryDao().getById("sys-ghar-transport")!!.nameKey)
    }

    @Test
    fun `in use custom category cannot be archived`() = runTest {
        val categoryId = repo.createCategory(BookType.GHAR, CategoryKind.EXPENSE, "Fuel")
        val accountId = ledger.createAccount(BookType.GHAR, "Cash", AccountKind.CASH, Money(10_000))
        ledger.recordExpense(BookType.GHAR, accountId, Money(1_000), categoryId = categoryId, atMillis = 1L)
        try {
            repo.archiveCategory(categoryId)
            fail("Expected ItemInUseException")
        } catch (_: ItemInUseException) {
        }
    }

    @Test
    fun `family member can be renamed and archived`() = runTest {
        val id = repo.createFamilyMember("Ammi", "0300")
        repo.renameContact(id, "Ammi Jaan", "0311")
        val updated = repo.familyMembers().single { it.id == id }
        assertEquals("Ammi Jaan", updated.name)
        assertEquals("0311", updated.phone)

        repo.archiveContact(id)
        assertTrue(repo.familyMembers().isEmpty())
        assertTrue(repo.familyMembers(includeArchived = true).single { it.id == id }.isArchived)
    }

    @Test
    fun `customer archive blocked when udhaar nonzero and allowed at zero`() = runTest {
        val at = 1_800_000_000_000L
        val cash = ledger.createAccount(BookType.KAROBAR, "Cash", AccountKind.CASH, Money(0))
        val ali = karobar.createCustomer("Ali", Money(5_000), atMillis = at)
        try {
            repo.archiveContact(ali)
            fail("Expected ItemInUseException")
        } catch (_: ItemInUseException) {
        }

        karobar.recordPayment(ali, cash, Money(5_000), atMillis = at)
        repo.archiveContact(ali)
        assertTrue(karobar.customers().none { it.customer.id == ali })
        val archived = db.contactDao().getById(ali)!!
        assertTrue(archived.isArchived)
    }
}
