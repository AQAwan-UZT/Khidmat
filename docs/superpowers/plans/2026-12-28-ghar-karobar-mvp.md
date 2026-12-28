# Ghar aur Karobar MVP Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Build the Android MVP of Ghar aur Karobar: a local-first, Urdu/Roman Urdu/English app with separate Ghar and Karobar books, safe cross-book transfers, Google Drive auto-backup with a manual fallback, and optional PIN recovery.

**Architecture:** Single-module native Android app. Pure Kotlin calculators hold the money rules; Room/SQLite stores the ledger; thin repositories own transactions; Compose screens render state from ViewModels. Google Drive backup and manual encrypted backup share one archive format. No app-owned backend.

**Tech Stack:** Kotlin 2.0.21, Android Gradle Plugin 8.7.3, Gradle 8.11.1, Jetpack Compose (BOM 2024.12.01), Room 2.6.1, DataStore 1.1.1, WorkManager 2.10.0, Navigation Compose 2.8.5, SQLCipher for Android (`net.zetetic:android-database-sqlcipher:4.5.4`), Google Play Services Auth 21.2.0, Google Drive API v3, kotlinx.serialization JSON 1.7.3, JUnit 4.13.2, Robolectric 4.14.1, Coroutines Test 1.9.0, `androidx.test:core:1.6.1` (for `ApplicationProvider` in unit tests).

**Spec:** `docs/superpowers/specs/2026-12-28-ghar-karobar-app-design.md`

## Global Constraints

- Android only; `minSdk 26`, `compileSdk 35`, `targetSdk 35`, Java 17; package `pk.khidmat.gharkarobar`; single `app` module.
- Money: `Money` wraps integer paisa as `Long`; never use `Double` or `Float` for money.
- Time: business dates use `Asia/Karachi`; week is Monday–Sunday (ISO); store instants as epoch millis and bill due dates as epoch day.
- Ghar home number: `Kharch ke liye bacha = Ghar cash − reserved bills − savings goals`. Spending-envelope balances are not subtracted again.
- Spending envelopes are funded pots inside spendable cash; weekly targets are guidance only, never a cap and never auto-reset.
- Every account belongs to one book. Cross-book transfers are linked pairs and are excluded from income/expense totals.
- Karobar: opening udhaar is not a sale; credit sale counts once in sales; payment received is cash only; overpayment becomes a negative customer balance; no profit number in v1.
- No ads. No analytics, advertising, or crash SDK. No network call until the user enables Google Drive backup. No SMS, contacts, location, or bank-linking permissions.
- Google Drive backup: primary path, latest 3 backups, daily on Wi-Fi + charging, no separate backup password, protected by the user's Google account and not app-level end-to-end encrypted.
- Manual fallback: `.gkbackup` file, minimum 8-character password, AES-256-GCM, salted PBKDF2-HMAC-SHA256, password not recoverable.
- App PIN: optional; never the database encryption key; recovery via linked Google account or Android device credential only.
- UI copy lives in one typed `UiStrings` map with English, Roman Urdu, and Urdu entries; no hard-coded user-facing strings in screens. Urdu is RTL. Use Western digits and `Rs`.
- Every task ends with a commit after its tests pass. Use `.\gradlew.bat` on Windows.

## Review Focus

1. **Cross-book edits/deletes** — editing or deleting one side must update/remove the linked side and never leave an orphan, double-count, or report total leak. Test in **Tasks 4 and 13**.
2. **Backup integrity** — a corrupt, truncated, wrong-password, or wrong-format file must fail cleanly without touching live data; a pre-restore snapshot and atomic replace must hold. Test in **Tasks 15–17**.
3. **Forgot PIN** — a linked Google account or Android device credential can reset the PIN; neither path may allow a bypass when unavailable. Test in **Task 18**.
4. **Recurring bill edges** — Jan 31 → Feb 28/29, leap years, and double-tapping “mark paid” must not double-charge or advance twice. Test in **Tasks 5 and 11**.
5. **Day/week boundaries** — “today”, “aaj ki sale”, and weekly targets must use `Asia/Karachi` Monday–Sunday boundaries, including near midnight. Test in **Tasks 3, 6, 9, and 12**.

---

### Task 1: Project scaffold and app language

**Files:**
- Create: `.gitignore`, `settings.gradle.kts`, `build.gradle.kts`, `gradle.properties`, `gradle/libs.versions.toml`, `app/build.gradle.kts`, `app/src/main/AndroidManifest.xml`
- Create: `app/src/main/java/pk/khidmat/gharkarobar/MainActivity.kt`, `KhidmatApp.kt`, `ui/theme/Theme.kt`, `domain/model/AppLanguage.kt`
- Create: `app/src/main/res/values/strings.xml`, `app/src/main/res/values/themes.xml`
- Test: `app/src/test/java/pk/khidmat/gharkarobar/domain/model/AppLanguageTest.kt`

**Interfaces:**
- Produces: `enum class AppLanguage(val tag: String, val isRtl: Boolean)` with `ENGLISH("en", false)`, `ROMAN_URDU("roman", false)`, `URDU("ur", true)`, and `companion object { fun fromTag(tag: String?): AppLanguage }`.
- Produces: `class KhidmatApp : Application`, `class MainActivity : ComponentActivity`, `@Composable fun KhidmatTheme(content: @Composable () -> Unit)`.

- [ ] **Step 1: Create the Gradle/Android scaffold**

Use the versions in Tech Stack. `app/build.gradle.kts` applies Kotlin Android, Compose compiler, and kotlinx serialization plugins; enables `buildFeatures.compose = true` and `buildFeatures.buildConfig = true`; sets Java/Kotlin target 17; sets `applicationId = "pk.khidmat.gharkarobar"`. Add dependencies for Compose, Navigation, Lifecycle, Room + KSP, DataStore, WorkManager, SQLCipher, Google Auth/Drive, kotlinx serialization, and test libraries. The manifest declares `android:name=".KhidmatApp"`, `android:label="@string/app_name"`, and `android:theme="@style/Theme.Khidmat"`; `strings.xml` contains only the launcher label `Ghar aur Karobar`, and `themes.xml` defines `Theme.Khidmat` with parent `android:Theme.Material.Light.NoActionBar`. Create an empty `MainActivity` that calls `KhidmatTheme { }`. Set `testOptions.unitTests.isIncludeAndroidResources = true` and add `testImplementation("androidx.test:core:1.6.1")` for Robolectric `ApplicationProvider` tests. Generate the Gradle wrapper if needed with `gradle wrapper --gradle-version 8.11.1`.

- [ ] **Step 2: Write the failing language test**

```kotlin
package pk.khidmat.gharkarobar.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppLanguageTest {
    @Test fun `urdu is rtl and english and roman are ltr`() {
        assertTrue(AppLanguage.URDU.isRtl)
        assertFalse(AppLanguage.ENGLISH.isRtl)
        assertFalse(AppLanguage.ROMAN_URDU.isRtl)
    }

    @Test fun `fromTag resolves supported tags and falls back to english`() {
        assertEquals(AppLanguage.URDU, AppLanguage.fromTag("ur"))
        assertEquals(AppLanguage.ROMAN_URDU, AppLanguage.fromTag("roman"))
        assertEquals(AppLanguage.ENGLISH, AppLanguage.fromTag("en"))
        assertEquals(AppLanguage.ENGLISH, AppLanguage.fromTag("unknown"))
        assertEquals(AppLanguage.ENGLISH, AppLanguage.fromTag(null))
    }
}
```

- [ ] **Step 3: Run the test and verify it fails**

Run: `.\gradlew.bat testDebugUnitTest --tests "pk.khidmat.gharkarobar.domain.model.AppLanguageTest"`  
Expected: FAIL — `AppLanguage` is unresolved.

- [ ] **Step 4: Implement `AppLanguage`**

Implement the enum with `fromTag` matching `tag` and falling back to `ENGLISH`. Keep the empty Compose app compiling.

- [ ] **Step 5: Run tests and build, then commit**

Run: `.\gradlew.bat testDebugUnitTest --tests "pk.khidmat.gharkarobar.domain.model.AppLanguageTest"`  
Expected: PASS.  
Run: `.\gradlew.bat assembleDebug`  
Expected: BUILD SUCCESSFUL.

```bash
git init
git add .gitignore settings.gradle.kts build.gradle.kts gradle.properties gradle gradlew gradlew.bat gradle/libs.versions.toml app
git commit -m "scaffold Android app and app language enum"
```

---

### Task 2: Room schema, DAOs, and database factory

**Files:**
- Create: `app/src/main/java/pk/khidmat/gharkarobar/domain/model/LedgerModels.kt`
- Create: `app/src/main/java/pk/khidmat/gharkarobar/data/local/Entities.kt`, `Daos.kt`, `Converters.kt`, `AppDatabase.kt`, `DatabaseFactory.kt`
- Test: `app/src/test/java/pk/khidmat/gharkarobar/data/local/AppDatabaseTest.kt`

**Interfaces:**
- Produces enums: `BookType { GHAR, KAROBAR }`, `AccountKind { CASH, WALLET, BANK }`, `ContactKind { CUSTOMER, FAMILY }`, `CategoryKind { EXPENSE, INCOME, BUSINESS_EXPENSE }`, `TxnKind { EXPENSE, INCOME, SALE_CASH, SALE_CREDIT, PAYMENT_RECEIVED, CUSTOMER_OPENING_BALANCE, TRANSFER_OUT, TRANSFER_IN, CROSS_BOOK_OUT, CROSS_BOOK_IN }`, `ReserveKind { SPENDING_ENVELOPE, BILL, SAVINGS_GOAL }`, `ReserveMovementKind { FUND, RELEASE, SPEND, BILL_PAYMENT, SAVINGS_CONTRIBUTION, SAVINGS_WITHDRAWAL }`, `BillRecurrence { ONE_TIME, MONTHLY }`.
- Produces entities:
  - `AccountEntity(id: String, book: BookType, name: String, kind: AccountKind, openingBalancePaisa: Long, isArchived: Boolean = false)`
  - `ContactEntity(id: String, book: BookType, kind: ContactKind, name: String, phone: String? = null, isArchived: Boolean = false)`
  - `CategoryEntity(id: String, book: BookType, kind: CategoryKind, name: String, iconKey: String, isSystem: Boolean = false, nameKey: String? = null, isArchived: Boolean = false)` — system categories leave `name` empty and use `nameKey` such as `category.food`; custom categories set `name`.
  - `LedgerTransactionEntity(id: String, book: BookType, accountId: String? = null, kind: TxnKind, amountPaisa: Long, categoryId: String? = null, contactId: String? = null, reserveId: String? = null, transferGroupId: String? = null, note: String? = null, occurredAtEpochMillis: Long, receiptPhotoPath: String? = null, dueDateEpochDay: Long? = null)`
  - `ReserveEntity(id: String, book: BookType, kind: ReserveKind, name: String, balancePaisa: Long = 0, targetPaisa: Long? = null, weeklyTargetPaisa: Long? = null, dueDateEpochDay: Long? = null, recurrence: BillRecurrence = BillRecurrence.ONE_TIME, lastPaidAtEpochMillis: Long? = null, isArchived: Boolean = false)`
  - `ReserveMovementEntity(id: String, reserveId: String, kind: ReserveMovementKind, amountPaisa: Long, transactionId: String? = null, occurredAtEpochMillis: Long)`
- Produces DAOs: `AccountDao`, `ContactDao`, `CategoryDao`, `TransactionDao`, `ReserveDao`, `ReserveMovementDao` with suspend `insert`, `getById` where meaningful, `getAll`, `deleteAll`, and Flow observe methods needed by later tasks; `TransactionDao` also gets `getByBook`, `getByTransferGroup`, and `getById`; `ReserveDao` also gets `getByBook`. Later tasks add any extra queries they need.
- Produces: `class AppDatabase : RoomDatabase` with `accountDao()`, `contactDao()`, `categoryDao()`, `transactionDao()`, `reserveDao()`, `reserveMovementDao()`; `object DatabaseFactory { fun create(context: Context, passphrase: CharArray): AppDatabase; fun createInMemory(context: Context): AppDatabase }`.

- [ ] **Step 1: Write the failing database test**

```kotlin
package pk.khidmat.gharkarobar.data.local

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import pk.khidmat.gharkarobar.domain.model.*

@RunWith(RobolectricTestRunner::class)
class AppDatabaseTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test fun `account and transaction survive a Room round trip`() = runTest {
        val db = DatabaseFactory.createInMemory(context)
        val account = AccountEntity("a1", BookType.GHAR, "Cash", AccountKind.CASH, 100_000)
        db.accountDao().insert(account)
        db.transactionDao().insert(
            LedgerTransactionEntity(
                id = "t1", book = BookType.GHAR, accountId = "a1", kind = TxnKind.EXPENSE,
                amountPaisa = 2_500, occurredAtEpochMillis = 1_700_000_000_000
            )
        )
        assertEquals(account, db.accountDao().getById("a1"))
        assertEquals(listOf("t1"), db.transactionDao().getByBook(BookType.GHAR).map { it.id })
        db.close()
    }

    @Test fun `reserve fields round trip`() = runTest {
        val db = DatabaseFactory.createInMemory(context)
        val bill = ReserveEntity(
            id = "b1", book = BookType.GHAR, kind = ReserveKind.BILL, name = "Bijli",
            balancePaisa = 30_000, dueDateEpochDay = 20_000, recurrence = BillRecurrence.MONTHLY
        )
        db.reserveDao().insert(bill)
        assertEquals(bill, db.reserveDao().getById("b1"))
        db.close()
    }
}
```

- [ ] **Step 2: Run the test and verify it fails**

Run: `.\gradlew.bat testDebugUnitTest --tests "pk.khidmat.gharkarobar.data.local.AppDatabaseTest"`  
Expected: FAIL — entities and DAOs are unresolved.

- [ ] **Step 3: Implement entities, enums, converters, DAOs, database, and factory**

Use `@Entity(tableName = "...")` for all entities. Use `@TypeConverters` for all enums. `createInMemory` uses `Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()`. `create(context, passphrase)` calls `net.sqlcipher.database.SQLiteDatabase.loadLibs(context)`, copies the passphrase to UTF-8 bytes for `SupportFactory`, passes it to `Room.databaseBuilder(...).openHelperFactory(...)`, and clears the caller's char array in `finally`. Add `flow` queries only where later tasks need them.

- [ ] **Step 4: Run tests and commit**

Run: `.\gradlew.bat testDebugUnitTest --tests "pk.khidmat.gharkarobar.data.local.AppDatabaseTest"`  
Expected: PASS.

```bash
git add app/src/main/java/pk/khidmat/gharkarobar/domain/model/LedgerModels.kt app/src/main/java/pk/khidmat/gharkarobar/data/local
git add app/src/test/java/pk/khidmat/gharkarobar/data/local/AppDatabaseTest.kt app/build.gradle.kts gradle/libs.versions.toml
git commit -m "add Room ledger schema and database factory"
```

---

### Task 3: Money and pure money calculators

**Files:**
- Create: `app/src/main/java/pk/khidmat/gharkarobar/domain/money/Money.kt`
- Create: `app/src/main/java/pk/khidmat/gharkarobar/domain/ghar/GharCalculator.kt`
- Create: `app/src/main/java/pk/khidmat/gharkarobar/domain/karobar/KarobarCalculator.kt`
- Create: `app/src/main/java/pk/khidmat/gharkarobar/domain/model/DomainErrors.kt`
- Test: `app/src/test/java/pk/khidmat/gharkarobar/domain/money/MoneyTest.kt`
- Test: `app/src/test/java/pk/khidmat/gharkarobar/domain/ghar/GharCalculatorTest.kt`
- Test: `app/src/test/java/pk/khidmat/gharkarobar/domain/karobar/KarobarCalculatorTest.kt`

**Interfaces:**
- Produces: `@JvmInline value class Money(val paisa: Long) : Comparable<Money>` with `operator fun plus`, `operator fun minus`, `operator fun unaryMinus`, `val isNegative: Boolean`, `val isZero: Boolean`, `fun format(): String`, and `companion object { fun parse(input: String): Money }`.
- Produces typed business errors (each extends the standard exception shown so existing `assertFailsWith<IllegalStateException>` tests still pass): `class InvalidAmountException : IllegalArgumentException()`, `class InsufficientAccountBalanceException : IllegalStateException()`, `class InsufficientUnallocatedSpendableException : IllegalStateException()`, `class DuplicateBillPaymentException : IllegalStateException()`, `class LinkedEntryEditException : IllegalStateException()`, `class SystemItemException : IllegalStateException()`, and `class ItemInUseException : IllegalStateException()`.
- Produces: `object GharCalculator`:
  - `fun spendable(gharCash: Money, billReserved: Money, savingsReserved: Money): Money`
  - `fun unallocatedSpendable(spendable: Money, spendingEnvelopeBalances: List<Money>): Money`
  - `fun targetLeft(weeklyTarget: Money, spentThisWeek: Money): Money`
  - `fun nextMonthlyDueDate(dueDate: LocalDate): LocalDate`
- Produces: `enum class CustomerEntryKind { OPENING_BALANCE, CREDIT_SALE, PAYMENT }`, `data class CustomerEntry(val kind: CustomerEntryKind, val amount: Money)`, `data class SaleRecord(val paidInCash: Boolean, val amount: Money)`, and `object KarobarCalculator`:
  - `fun customerBalance(entries: List<CustomerEntry>): Money`
  - `fun aajKiSale(sales: List<SaleRecord>): Money`
  - `fun cashReceived(sales: List<SaleRecord>, payments: List<Money>): Money`
  - `fun udhaarBaqi(customerBalances: List<Money>): Money`
  - `fun advances(customerBalances: List<Money>): Money`

- [ ] **Step 1: Write the failing calculator tests**

```kotlin
class MoneyTest {
    @Test fun `parse and format rupees with optional paisa`() {
        assertEquals(Money(125_050), Money.parse("1,250.50"))
        assertEquals(Money(125_000), Money.parse("1250"))
        assertEquals("Rs 1,250.50", Money(125_050).format())
        assertEquals("Rs 1,250", Money(125_000).format())
    }

    @Test(expected = IllegalArgumentException::class)
    fun `parse rejects blank and non numeric input`() {
        Money.parse("abc")
    }
}

class GharCalculatorTest {
    @Test fun `spendable subtracts reserved bills and savings only`() {
        assertEquals(Money(500_000), GharCalculator.spendable(Money(1_000_000), Money(300_000), Money(200_000)))
    }

    @Test fun `unallocated spendable subtracts positive spending envelopes only`() {
        assertEquals(Money(250_000), GharCalculator.unallocatedSpendable(Money(500_000), listOf(Money(150_000), Money(100_000))))
        // A negative envelope is already reflected in lower spendable cash; do not add it back.
        assertEquals(Money(200_000), GharCalculator.unallocatedSpendable(Money(300_000), listOf(Money(-200_000), Money(100_000))))
    }

    @Test fun `weekly target left can be negative when overspent`() {
        assertEquals(Money(-20_000), GharCalculator.targetLeft(Money(200_000), Money(220_000)))
    }

    @Test fun `monthly due date clamps to the last day`() {
        assertEquals(LocalDate.of(2026, 2, 28), GharCalculator.nextMonthlyDueDate(LocalDate.of(2026, 1, 31)))
        assertEquals(LocalDate.of(2028, 2, 29), GharCalculator.nextMonthlyDueDate(LocalDate.of(2028, 1, 31)))
        assertEquals(LocalDate.of(2026, 12, 31), GharCalculator.nextMonthlyDueDate(LocalDate.of(2026, 11, 30)))
    }
}

class KarobarCalculatorTest {
    @Test fun `opening udhaar plus credit sale minus payment gives balance`() {
        val balance = KarobarCalculator.customerBalance(listOf(
            CustomerEntry(CustomerEntryKind.OPENING_BALANCE, Money(500_000)),
            CustomerEntry(CustomerEntryKind.CREDIT_SALE, Money(300_000)),
            CustomerEntry(CustomerEntryKind.PAYMENT, Money(200_000))
        ))
        assertEquals(Money(600_000), balance)
    }

    @Test fun `overpayment produces a negative advance`() {
        assertEquals(Money(-50_000), KarobarCalculator.customerBalance(listOf(
            CustomerEntry(CustomerEntryKind.OPENING_BALANCE, Money(100_000)),
            CustomerEntry(CustomerEntryKind.PAYMENT, Money(150_000))
        )))
    }

    @Test fun `sales and cash received follow the karobar rules`() {
        val sales = listOf(SaleRecord(true, Money(300_000)), SaleRecord(false, Money(200_000)))
        assertEquals(Money(500_000), KarobarCalculator.aajKiSale(sales))
        assertEquals(Money(400_000), KarobarCalculator.cashReceived(sales, listOf(Money(100_000))))
    }

    @Test fun `udhaar baqi and advances are separated`() {
        val balances = listOf(Money(500_000), Money(-50_000), Money(200_000), Money(0))
        assertEquals(Money(700_000), KarobarCalculator.udhaarBaqi(balances))
        assertEquals(Money(50_000), KarobarCalculator.advances(balances))
    }
}
```

- [ ] **Step 2: Run tests and verify they fail**

Run: `.\gradlew.bat testDebugUnitTest --tests "pk.khidmat.gharkarobar.domain.*"`  
Expected: FAIL — `Money`, `GharCalculator`, and `KarobarCalculator` are unresolved.

- [ ] **Step 3: Implement the money types and calculators**

`Money.parse` strips commas, accepts non-negative whole rupees or two decimal places, and throws `IllegalArgumentException` for invalid input. `format` groups thousands with commas, always prefixes `Rs `, and omits `.00`. `nextMonthlyDueDate` uses `dueDate.plusMonths(1)`; Java time clamps month-end. `cashReceived` includes only cash sales plus payments. `udhaarBaqi` sums positive balances; `advances` sums absolute values of negative balances.

- [ ] **Step 4: Run tests and commit**

Run: `.\gradlew.bat testDebugUnitTest --tests "pk.khidmat.gharkarobar.domain.*"`  
Expected: PASS.

```bash
git add app/src/main/java/pk/khidmat/gharkarobar/domain app/src/test/java/pk/khidmat/gharkarobar/domain
git commit -m "add money and Ghar Karobar calculators"
```

---

### Task 4: Account and cross-book ledger repository

**Files:**
- Create: `app/src/main/java/pk/khidmat/gharkarobar/data/repository/LedgerRepository.kt`
- Modify: `app/src/main/java/pk/khidmat/gharkarobar/data/local/Daos.kt` (add transfer-group query)
- Test: `app/src/test/java/pk/khidmat/gharkarobar/data/repository/LedgerRepositoryTest.kt`

**Interfaces:**
- Produces: `data class AccountBalance(val account: AccountEntity, val balance: Money)` and `data class PeriodTotals(val income: Money, val expenses: Money)`.
- Produces: `class LedgerRepository(private val db: AppDatabase, private val clock: Clock = Clock.system(ZoneId.of("Asia/Karachi")), private val newId: () -> String = { UUID.randomUUID().toString() })` with:
  - `suspend fun createAccount(book: BookType, name: String, kind: AccountKind, openingBalance: Money): String`
  - `suspend fun accountBalances(book: BookType): List<AccountBalance>`
  - `suspend fun recordIncome(book: BookType, accountId: String, amount: Money, categoryId: String? = null, contactId: String? = null, note: String? = null, atMillis: Long = clock.millis()): String`
  - `suspend fun recordExpense(book: BookType, accountId: String, amount: Money, categoryId: String? = null, contactId: String? = null, note: String? = null, receiptPhotoPath: String? = null, atMillis: Long = clock.millis()): String`
  - `suspend fun recordTransfer(book: BookType, fromAccountId: String, toAccountId: String, amount: Money, note: String? = null, atMillis: Long = clock.millis()): String`
  - `suspend fun recordCrossBookTransfer(fromAccountId: String, toAccountId: String, amount: Money, note: String? = null, atMillis: Long = clock.millis()): String`
  - `suspend fun updateTransfer(groupId: String, amount: Money, note: String? = null)`
  - `suspend fun deleteTransfer(groupId: String)`
  - `suspend fun deleteTransaction(id: String)`
  - `suspend fun transactionCount(book: BookType): Int`
  - `suspend fun periodTotals(book: BookType, fromMillis: Long, toMillis: Long): PeriodTotals`
- Account effect: income/cash-sale/payment/cross-in/transfer-in add; expense/cross-out/transfer-out subtract; credit sale, customer opening balance, and null `accountId` have zero account effect. All transfer kinds are excluded from `PeriodTotals`.

- [ ] **Step 1: Write the failing repository tests**

```kotlin
@RunWith(RobolectricTestRunner::class)
class LedgerRepositoryTest {
    private lateinit var db: AppDatabase
    private lateinit var repo: LedgerRepository

    @Before fun setUp() {
        db = DatabaseFactory.createInMemory(ApplicationProvider.getApplicationContext())
        repo = LedgerRepository(db)
    }
    @After fun tearDown() { db.close() }

    @Test fun `cross book transfer is linked and excluded from report totals`() = runTest {
        val ghar = repo.createAccount(BookType.GHAR, "Ghar Cash", AccountKind.CASH, Money(100_000))
        val karobar = repo.createAccount(BookType.KAROBAR, "Karobar Cash", AccountKind.CASH, Money(50_000))
        val at = 1_700_000_000_000L
        repo.recordIncome(BookType.GHAR, ghar, Money(20_000), atMillis = at)
        repo.recordExpense(BookType.GHAR, ghar, Money(5_000), atMillis = at)
        val group = repo.recordCrossBookTransfer(ghar, karobar, Money(20_000), atMillis = at)

        assertEquals(Money(95_000), repo.accountBalances(BookType.GHAR).single().balance)
        assertEquals(Money(70_000), repo.accountBalances(BookType.KAROBAR).single().balance)
        val totals = repo.periodTotals(BookType.GHAR, 0, Long.MAX_VALUE)
        assertEquals(Money(20_000), totals.income)
        assertEquals(Money(5_000), totals.expenses)
        val rows = db.transactionDao().getByTransferGroup(group)
        assertEquals(setOf(TxnKind.CROSS_BOOK_OUT, TxnKind.CROSS_BOOK_IN), rows.map { it.kind }.toSet())
        assertEquals(at, rows.first().occurredAtEpochMillis)
    }

    @Test fun `editing and deleting a transfer updates both sides`() = runTest {
        val ghar = repo.createAccount(BookType.GHAR, "Ghar Cash", AccountKind.CASH, Money(100_000))
        val karobar = repo.createAccount(BookType.KAROBAR, "Karobar Cash", AccountKind.CASH, Money(50_000))
        val group = repo.recordCrossBookTransfer(ghar, karobar, Money(20_000), atMillis = 100L)

        repo.updateTransfer(group, Money(25_000))
        assertEquals(Money(75_000), repo.accountBalances(BookType.GHAR).single().balance)
        assertEquals(Money(75_000), repo.accountBalances(BookType.KAROBAR).single().balance)

        repo.deleteTransfer(group)
        assertEquals(Money(100_000), repo.accountBalances(BookType.GHAR).single().balance)
        assertEquals(Money(50_000), repo.accountBalances(BookType.KAROBAR).single().balance)
        assertTrue(db.transactionDao().getByTransferGroup(group).isEmpty())
    }

    @Test fun `deleting an ordinary expense restores the account balance`() = runTest {
        val ghar = repo.createAccount(BookType.GHAR, "Cash", AccountKind.CASH, Money(100_000))
        val id = repo.recordExpense(BookType.GHAR, ghar, Money(12_000), atMillis = 100L)
        assertEquals(Money(88_000), repo.accountBalances(BookType.GHAR).single().balance)
        repo.deleteTransaction(id)
        assertEquals(Money(100_000), repo.accountBalances(BookType.GHAR).single().balance)
    }
}
```

- [ ] **Step 2: Run the tests and verify they fail**

Run: `.\gradlew.bat testDebugUnitTest --tests "pk.khidmat.gharkarobar.data.repository.LedgerRepositoryTest"`  
Expected: FAIL — `LedgerRepository` is unresolved.

- [ ] **Step 3: Implement `LedgerRepository`**

Use `db.withTransaction { ... }` for every multi-row write. Linked transfers share one `transferGroupId`; `updateTransfer` updates both rows; `deleteTransfer` deletes both. Enforce `amount.paisa > 0` with `InvalidAmountException`; reject transfers to the same account or same book. For `recordTransfer`, `recordCrossBookTransfer`, and `updateTransfer`, compute the source account's current balance first and reject an amount greater than that balance with `InsufficientAccountBalanceException` (this check applies to the new amount, so replacing an existing transfer is allowed when the post-replacement balance is non-negative). Add `TransactionDao.getByTransferGroup(groupId)`.

- [ ] **Step 4: Run tests and commit**

Run: `.\gradlew.bat testDebugUnitTest --tests "pk.khidmat.gharkarobar.data.repository.LedgerRepositoryTest"`  
Expected: PASS.

```bash
git add app/src/main/java/pk/khidmat/gharkarobar/data local 2>/dev/null
git add app/src/main/java/pk/khidmat/gharkarobar/data/repository/LedgerRepository.kt app/src/main/java/pk/khidmat/gharkarobar/data/local/Daos.kt
git add app/src/test/java/pk/khidmat/gharkarobar/data/repository/LedgerRepositoryTest.kt
git commit -m "add ledger repository and linked cross-book transfers"
```

---

### Task 5: Ghar repository and home snapshot

**Files:**
- Create: `app/src/main/java/pk/khidmat/gharkarobar/data/repository/GharRepository.kt`
- Modify: `app/src/main/java/pk/khidmat/gharkarobar/data/local/Daos.kt` (reserve and transaction queries)
- Test: `app/src/test/java/pk/khidmat/gharkarobar/data/repository/GharRepositoryTest.kt`

**Interfaces:**
- Produces: `data class EnvelopeSnapshot(val reserve: ReserveEntity, val spentThisWeek: Money, val targetLeft: Money?)`, `data class BillSnapshot(val reserve: ReserveEntity, val amount: Money, val dueDate: LocalDate?)`, `data class GharHomeSnapshot(val gharCash: Money, val billReserved: Money, val savingsReserved: Money, val spendable: Money, val unallocatedSpendable: Money, val envelopes: List<EnvelopeSnapshot>, val upcomingBills: List<BillSnapshot>)`.
- Produces: `class GharRepository(private val db: AppDatabase, private val ledger: LedgerRepository, private val clock: Clock = Clock.system(ZoneId.of("Asia/Karachi")), private val newId: () -> String = { UUID.randomUUID().toString() })` with:
  - `suspend fun createEnvelope(name: String, weeklyTarget: Money? = null): String`
  - `suspend fun fundEnvelope(envelopeId: String, amount: Money, atMillis: Long = clock.millis())`
  - `suspend fun releaseEnvelope(envelopeId: String, amount: Money, atMillis: Long = clock.millis())`
  - `suspend fun recordExpense(accountId: String, amount: Money, categoryId: String? = null, contactId: String? = null, envelopeId: String? = null, note: String? = null, receiptPhotoPath: String? = null, atMillis: Long = clock.millis()): String`
  - `suspend fun recordIncome(accountId: String, amount: Money, categoryId: String? = null, contactId: String? = null, note: String? = null, atMillis: Long = clock.millis()): String`
  - `suspend fun createBill(name: String, amount: Money, dueDate: LocalDate, recurrence: BillRecurrence): String`
  - `suspend fun fundBill(billId: String, amount: Money, atMillis: Long = clock.millis())`
  - `suspend fun markBillPaid(billId: String, accountId: String, categoryId: String? = null, atMillis: Long = clock.millis()): String`
  - `suspend fun createSavingsGoal(name: String, target: Money): String`
  - `suspend fun contributeSavings(goalId: String, amount: Money, atMillis: Long = clock.millis())`
  - `suspend fun withdrawSavings(goalId: String, amount: Money, atMillis: Long = clock.millis())`
  - `suspend fun homeSnapshot(atMillis: Long = clock.millis()): GharHomeSnapshot`

- [ ] **Step 1: Write the failing Ghar repository tests**

```kotlin
@RunWith(RobolectricTestRunner::class)
class GharRepositoryTest {
    private lateinit var db: AppDatabase
    private lateinit var ledger: LedgerRepository
    private lateinit var repo: GharRepository
    private val now = 1_800_000_000_000L

    @Before fun setUp() {
        db = DatabaseFactory.createInMemory(ApplicationProvider.getApplicationContext())
        ledger = LedgerRepository(db)
        repo = GharRepository(db, ledger)
    }
    @After fun tearDown() { db.close() }

    @Test fun `home snapshot uses the reserved formula`() = runTest {
        ledger.createAccount(BookType.GHAR, "Cash", AccountKind.CASH, Money(1_000_000))
        val bill = repo.createBill("Bijli", Money(300_000), LocalDate.of(2026, 12, 30), BillRecurrence.ONE_TIME)
        repo.fundBill(bill, Money(300_000), now)
        val goal = repo.createSavingsGoal("Eid", Money(200_000))
        repo.contributeSavings(goal, Money(200_000), now)
        val env = repo.createEnvelope("Rasoi", Money(100_000))
        repo.fundEnvelope(env, Money(150_000), now)

        val snap = repo.homeSnapshot(now)
        assertEquals(Money(500_000), snap.spendable)
        assertEquals(Money(350_000), snap.unallocatedSpendable)
        assertEquals(Money(300_000), snap.billReserved)
        assertEquals(Money(200_000), snap.savingsReserved)
        assertEquals(Money(150_000), Money(snap.envelopes.single().reserve.balancePaisa))
    }

    @Test fun `recurring bill pays once releases reserve and advances month end`() = runTest {
        val cash = ledger.createAccount(BookType.GHAR, "Cash", AccountKind.CASH, Money(500_000))
        val bill = repo.createBill("Rent", Money(100_000), LocalDate.of(2026, 1, 31), BillRecurrence.MONTHLY)
        repo.fundBill(bill, Money(40_000), now)
        repo.markBillPaid(bill, cash, atMillis = now)

        val updated = db.reserveDao().getById(bill)!!
        assertEquals(LocalDate.of(2026, 2, 28).toEpochDay(), updated.dueDateEpochDay)
        assertEquals(0L, updated.balancePaisa)
        assertEquals(Money(400_000), ledger.accountBalances(BookType.GHAR).single().balance)
        assertEquals(Money(400_000), repo.homeSnapshot(now).spendable)
        assertFailsWith<IllegalStateException> { repo.markBillPaid(bill, cash, atMillis = now) }
    }

    @Test fun `weekly envelope spend uses the Karachi Monday to Sunday week`() = runTest {
        ledger.createAccount(BookType.GHAR, "Cash", AccountKind.CASH, Money(1_000_000))
        val env = repo.createEnvelope("Rasoi", Money(80_000))
        repo.fundEnvelope(env, Money(100_000), now)
        repo.recordExpense(ledger.accountBalances(BookType.GHAR).single().account.id, Money(20_000), envelopeId = env, atMillis = Instant.parse("2026-12-27T18:50:00Z").toEpochMilli())
        repo.recordExpense(ledger.accountBalances(BookType.GHAR).single().account.id, Money(30_000), envelopeId = env, atMillis = Instant.parse("2026-12-27T19:10:00Z").toEpochMilli())

        val snap = repo.homeSnapshot(Instant.parse("2026-12-28T10:00:00Z").toEpochMilli())
        assertEquals(Money(30_000), snap.envelopes.single().spentThisWeek)
        assertEquals(Money(50_000), snap.envelopes.single().targetLeft)
        assertEquals(Money(50_000), Money(snap.envelopes.single().reserve.balancePaisa))
    }
}
```

- [ ] **Step 2: Run the tests and verify they fail**

Run: `.\gradlew.bat testDebugUnitTest --tests "pk.khidmat.gharkarobar.data.repository.GharRepositoryTest"`  
Expected: FAIL — `GharRepository` is unresolved.

- [ ] **Step 3: Implement `GharRepository`**

Use `GharCalculator` for the formula. Funding an envelope, bill, or savings goal requires `amount <= unallocatedSpendable`; otherwise throw `InsufficientUnallocatedSpendableException`. `releaseEnvelope` moves a spending-envelope balance back to unallocated. `recordExpense` with `envelopeId` writes the ledger expense with `reserveId = envelopeId` and a negative `SPEND` movement on that spending envelope; if the envelope goes negative, keep the negative balance and show overspend. `markBillPaid` creates an `EXPENSE` with `reserveId = billId` for the full bill amount, subtracts `min(bill.balance, amount)` from the bill reserve, archives one-time bills, and for monthly bills resets the reserve and advances the due date with `GharCalculator.nextMonthlyDueDate`. Setting `reserveId` is what makes `LedgerRepository.deleteTransaction` refuse these rows so they can only be changed through their owning reserve flow. Reject a second payment when `atMillis - lastPaidAtEpochMillis < 60_000` with `DuplicateBillPaymentException`. Use `Asia/Karachi` ISO week for `spentThisWeek`.

- [ ] **Step 4: Run tests and commit**

Run: `.\gradlew.bat testDebugUnitTest --tests "pk.khidmat.gharkarobar.data.repository.GharRepositoryTest"`  
Expected: PASS.

```bash
git add app/src/main/java/pk/khidmat/gharkarobar/data/repository/GharRepository.kt app/src/main/java/pk/khidmat/gharkarobar/data/local/Daos.kt
git add app/src/test/java/pk/khidmat/gharkarobar/data/repository/GharRepositoryTest.kt
git commit -m "add Ghar envelopes bills savings and home snapshot"
```

---

### Task 6: Karobar repository and daily summary

**Files:**
- Create: `app/src/main/java/pk/khidmat/gharkarobar/data/repository/KarobarRepository.kt`
- Modify: `app/src/main/java/pk/khidmat/gharkarobar/data/local/Daos.kt` (customer ledger and date-range queries)
- Test: `app/src/test/java/pk/khidmat/gharkarobar/data/repository/KarobarRepositoryTest.kt`

**Interfaces:**
- Produces: `data class CustomerBalance(val customer: ContactEntity, val balance: Money)`, `data class KarobarSummary(val todaySales: Money, val cashReceived: Money, val todayExpenses: Money, val outstandingUdhaar: Money, val advances: Money)`.
- Produces: `class KarobarRepository(private val db: AppDatabase, private val ledger: LedgerRepository, private val clock: Clock = Clock.system(ZoneId.of("Asia/Karachi")), private val newId: () -> String = { UUID.randomUUID().toString() })` with:
  - `suspend fun createCustomer(name: String, openingUdhaar: Money, phone: String? = null, atMillis: Long = clock.millis()): String`
  - `suspend fun recordCreditSale(customerId: String, amount: Money, categoryId: String? = null, note: String? = null, dueDate: LocalDate? = null, atMillis: Long = clock.millis()): String`
  - `suspend fun recordCashSale(accountId: String, amount: Money, categoryId: String? = null, note: String? = null, atMillis: Long = clock.millis()): String`
  - `suspend fun recordPayment(customerId: String, accountId: String, amount: Money, note: String? = null, atMillis: Long = clock.millis()): String`
  - `suspend fun recordBusinessExpense(accountId: String, amount: Money, categoryId: String? = null, note: String? = null, receiptPhotoPath: String? = null, atMillis: Long = clock.millis()): String`
  - `suspend fun customers(): List<CustomerBalance>`
  - `suspend fun customerLedger(customerId: String): List<LedgerTransactionEntity>`
  - `suspend fun summary(atMillis: Long = clock.millis()): KarobarSummary`

- [ ] **Step 1: Write the failing Karobar repository tests**

```kotlin
@RunWith(RobolectricTestRunner::class)
class KarobarRepositoryTest {
    private lateinit var db: AppDatabase
    private lateinit var ledger: LedgerRepository
    private lateinit var repo: KarobarRepository
    private val at = 1_800_000_000_000L

    @Before fun setUp() {
        db = DatabaseFactory.createInMemory(ApplicationProvider.getApplicationContext())
        ledger = LedgerRepository(db)
        repo = KarobarRepository(db, ledger)
    }
    @After fun tearDown() { db.close() }

    @Test fun `opening udhaar is not a sale and payments are not sales`() = runTest {
        val cash = ledger.createAccount(BookType.KAROBAR, "Cash", AccountKind.CASH, Money(0))
        val ali = repo.createCustomer("Ali", Money(500_000), atMillis = at)
        repo.recordCreditSale(ali, Money(300_000), atMillis = at)
        var summary = repo.summary(at)
        assertEquals(Money(300_000), summary.todaySales)
        assertEquals(Money(0), summary.cashReceived)
        assertEquals(Money(800_000), summary.outstandingUdhaar)

        repo.recordPayment(ali, cash, Money(200_000), atMillis = at)
        summary = repo.summary(at)
        assertEquals(Money(300_000), summary.todaySales)
        assertEquals(Money(200_000), summary.cashReceived)
        assertEquals(Money(600_000), summary.outstandingUdhaar)
        assertEquals(Money(200_000), ledger.accountBalances(BookType.KAROBAR).single().balance)
    }

    @Test fun `overpayment becomes an advance and cash sale counts once`() = runTest {
        val cash = ledger.createAccount(BookType.KAROBAR, "Cash", AccountKind.CASH, Money(0))
        val ali = repo.createCustomer("Ali", Money(100_000), atMillis = at)
        repo.recordPayment(ali, cash, Money(150_000), atMillis = at)
        repo.recordCashSale(cash, Money(400_000), atMillis = at)
        repo.recordBusinessExpense(cash, Money(50_000), atMillis = at)

        val summary = repo.summary(at)
        assertEquals(Money(400_000), summary.todaySales)
        assertEquals(Money(550_000), summary.cashReceived) // cash sale 400k + payment 150k; expenses are separate
        assertEquals(Money(0), summary.outstandingUdhaar)
        assertEquals(Money(50_000), summary.advances)
        assertEquals(Money(500_000), ledger.accountBalances(BookType.KAROBAR).single().balance)
    }

    @Test fun `daily summary uses Karachi day boundaries`() = runTest {
        val cash = ledger.createAccount(BookType.KAROBAR, "Cash", AccountKind.CASH, Money(0))
        val ali = repo.createCustomer("Ali", Money(0), atMillis = 1L)
        val before = Instant.parse("2026-12-27T18:50:00Z").toEpochMilli() // 23:50 PKT Dec 27
        val after = Instant.parse("2026-12-27T19:10:00Z").toEpochMilli()  // 00:10 PKT Dec 28
        repo.recordCreditSale(ali, Money(70_000), atMillis = before)
        repo.recordCreditSale(ali, Money(30_000), atMillis = after)
        repo.recordCashSale(cash, Money(10_000), atMillis = after)

        val summary = repo.summary(Instant.parse("2026-12-28T10:00:00Z").toEpochMilli())
        assertEquals(Money(40_000), summary.todaySales)
        assertEquals(Money(10_000), summary.cashReceived)
    }
}
```

- [ ] **Step 2: Run the tests and verify they fail**

Run: `.\gradlew.bat testDebugUnitTest --tests "pk.khidmat.gharkarobar.data.repository.KarobarRepositoryTest"`  
Expected: FAIL — `KarobarRepository` is unresolved.

- [ ] **Step 3: Implement `KarobarRepository`**

`createCustomer` inserts a `CUSTOMER` contact and, only when opening udhaar is positive, a `CUSTOMER_OPENING_BALANCE` transaction with `accountId = null`, `contactId = customerId`. Credit sale uses `SALE_CREDIT` and no account; cash sale uses `SALE_CASH` with the account; payment uses `PAYMENT_RECEIVED` with the account and contact; expense uses `EXPENSE` and stores any receipt photo path. Compute customer balances with the ledger entries and `KarobarCalculator`. Summary filters `SALE_CASH` and `SALE_CREDIT` by `[startOfDay, nextStartOfDay)` in `Asia/Karachi`; cash received filters `SALE_CASH` and `PAYMENT_RECEIVED`; today's expenses filter `EXPENSE`; outstanding and advances are all-time customer balances. `customers()` sorts descending by balance.

- [ ] **Step 4: Run tests and commit**

Run: `.\gradlew.bat testDebugUnitTest --tests "pk.khidmat.gharkarobar.data.repository.KarobarRepositoryTest"`  
Expected: PASS.

```bash
git add app/src/main/java/pk/khidmat/gharkarobar/data/repository/KarobarRepository.kt app/src/main/java/pk/khidmat/gharkarobar/data/local/Daos.kt
git add app/src/test/java/pk/khidmat/gharkarobar/data/repository/KarobarRepositoryTest.kt
git commit -m "add Karobar customer ledger and daily summary"
```

---

### Task 7: Localization, theme, and shared UI components

**Files:**
- Create: `app/src/main/java/pk/khidmat/gharkarobar/ui/i18n/UiStrings.kt`
- Create: `app/src/main/java/pk/khidmat/gharkarobar/ui/theme/Color.kt`, `Type.kt`
- Modify: `app/src/main/java/pk/khidmat/gharkarobar/ui/theme/Theme.kt`
- Create: `app/src/main/java/pk/khidmat/gharkarobar/ui/components/MoneyText.kt`, `FormComponents.kt`, `Feedback.kt`
- Create: `app/src/main/res/font/noto_naskh_arabic_regular.ttf`, `app/src/main/res/font/noto_naskh_arabic_bold.ttf`
- Create: `app/src/main/assets/licenses/NotoNaskhArabic-OFL.txt`
- Test: `app/src/test/java/pk/khidmat/gharkarobar/ui/i18n/UiStringsTest.kt`

**Interfaces:**
- Produces: `enum class UiTextKey` covering every visible label, button, error, empty state, dialog, and notification. Add keys as screens are built; never reuse a key for a different meaning.
- Produces: `class UiStrings(val language: AppLanguage)` with `operator fun get(key: UiTextKey): String`. Missing entries throw `MissingStringException`; there is no silent English fallback.
- Produces: `val LocalStrings = staticCompositionLocalOf<UiStrings> { error("UiStrings not provided") }` and `@Composable fun KhidmatTheme(language: AppLanguage = AppLanguage.ENGLISH, content: @Composable () -> Unit)`. The default keeps Task 1's empty `MainActivity` compiling until Task 14 wires the saved language through.
- Produces: `data class ModeColors(val primary: Color, val onPrimary: Color, val container: Color, val onContainer: Color)`, `val GharColors`, `val KarobarColors`, and `@Composable fun ModeTheme(book: BookType, content: @Composable () -> Unit)`.
- Produces composables: `MoneyText(value: Money, modifier, style, color)`, `AmountField(value: String, onValueChange: (String) -> Unit, label: String, error: String?)`, `PrimaryButton(text, onClick, enabled = true, modifier)`, `SecondaryButton(...)`, `ConfirmDialog(title, message, confirmText, dismissText, onConfirm, onDismiss)`, `EmptyState(title, message, actionText, onAction)`, and `ErrorBanner(message, onRetry)`.
- `MoneyText` always renders `Money.format()` and `TextDirection.Ltr` so `Rs` stays on the left in Urdu. `AmountField` accepts only digits, one decimal point, and at most two decimal places.

**Exact trust copy (must match):**

| Key | English | Roman Urdu | Urdu |
|---|---|---|---|
| `app_name` | Ghar aur Karobar | Ghar aur Karobar | گھر اور کاروبار |
| `ghar` | Ghar | Ghar | گھر |
| `karobar` | Karobar | Karobar | کاروبار |
| `kharch_ke_liye_bacha` | Left to spend | Kharch ke liye bacha | خرچ کے لیے بچا |
| `today_sales` | Today's sales | Aaj ki sale | آج کی فروخت |
| `cash_received` | Cash received | Cash received | نقد موصول |
| `udhaar_remaining` | Udhaar remaining | Udhaar baqi | ادھار باقی |
| `enable_drive_backup` | Back up with Google Drive | Google Drive se backup karein | گوگل ڈرائیو سے بیک اپ کریں |
| `drive_privacy_disclosure` | Google Drive backup is protected by your Google account. It is not end-to-end encrypted by this app. | Google Drive backup aap ke Google account se mehfooz hota hai. Ye app ise end-to-end encrypt nahi karti. | گوگل ڈرائیو بیک اپ آپ کے گوگل اکاؤنٹ سے محفوظ ہوتا ہے۔ یہ ایپ اسے اینڈ ٹو اینڈ انکرپٹ نہیں کرتی۔ |
| `manual_backup_warning` | If you forget this backup password, the backup file cannot be opened. | Agar ye backup password bhool gaye to backup file khul nahi sakegi. | اگر یہ بیک اپ پاس ورڈ بھول گئے تو بیک اپ فائل نہیں کھل سکے گی۔ |

Write all other copy plainly in the same style: short sentences, no jargon, no blame. Use `Rs` and Western digits in all languages.

- [ ] **Step 1: Write the failing localization test**

```kotlin
class UiStringsTest {
    @Test fun `every key exists and is non blank in all three languages`() {
        for (key in UiTextKey.entries) {
            for (language in AppLanguage.entries) {
                assertTrue("$language missing $key", UiStrings(language)[key].isNotBlank())
            }
        }
    }

    @Test fun `missing key throws instead of falling back to english`() {
        val incomplete = UiStrings(AppLanguage.ENGLISH, mapOf(UiTextKey.APP_NAME to "x"))
        assertThrows(MissingStringException::class.java) { incomplete[UiTextKey.GHAR] }
    }

    @Test fun `urdu drive disclosure says it is not end to end encrypted`() {
        assertTrue(UiStrings(AppLanguage.URDU)[UiTextKey.DRIVE_PRIVACY_DISCLOSURE].contains("اینڈ ٹو اینڈ انکرپٹ نہیں"))
    }

    @Test fun `money output uses western digits and rs`() {
        assertEquals("Rs 1,250.50", Money(125_050).format())
        assertFalse(Money(125_050).format().any { it in '٠'..'٩' || it in '۰'..'۹' })
    }
}
```

- [ ] **Step 2: Run the test and verify it fails**

Run: `.\gradlew.bat testDebugUnitTest --tests "pk.khidmat.gharkarobar.ui.i18n.UiStringsTest"`  
Expected: FAIL — `UiTextKey` and `UiStrings` are unresolved.

- [ ] **Step 3: Implement localization, design tokens, and shared components**

Bundle the Noto Naskh Arabic Regular/Bold font files and the OFL license. Use deep teal `#00695C` for Ghar, indigo `#283593` and amber `#F9A825` accents for Karobar, and warm neutral surfaces. Use Noto Naskh Arabic for Urdu and system sans for English/Roman Urdu. Make every touch target at least `48.dp`, primary buttons at least `56.dp` tall, and screens readable at `1.3x` font scale. `KhidmatTheme` sets `LocalLayoutDirection` to `Rtl` only for Urdu, provides `LocalStrings`, and wraps Material 3 `MaterialTheme`. No screen may contain a literal user-facing string.

- [ ] **Step 4: Run tests and build, then commit**

Run: `.\gradlew.bat testDebugUnitTest --tests "pk.khidmat.gharkarobar.ui.i18n.UiStringsTest"`  
Expected: PASS.  
Run: `.\gradlew.bat assembleDebug`  
Expected: BUILD SUCCESSFUL.

```bash
git add app/src/main/java/pk/khidmat/gharkarobar/ui app/src/main/res/font app/src/main/assets/licenses app/src/test/java/pk/khidmat/gharkarobar/ui
git commit -m "add tri-lingual strings, mode theme, and shared UI components"
```

---

### Task 8: Settings, DataStore, and Keystore-backed local key

**Files:**
- Create: `app/src/main/java/pk/khidmat/gharkarobar/domain/model/AppSettings.kt`
- Create: `app/src/main/java/pk/khidmat/gharkarobar/data/prefs/SettingsRepository.kt`
- Create: `app/src/main/java/pk/khidmat/gharkarobar/data/security/AesGcmBox.kt`
- Create: `app/src/main/java/pk/khidmat/gharkarobar/data/security/SecretStore.kt`
- Test: `app/src/test/java/pk/khidmat/gharkarobar/data/prefs/SettingsRepositoryTest.kt`
- Test: `app/src/test/java/pk/khidmat/gharkarobar/data/security/AesGcmBoxTest.kt`
- Instrumented test: `app/src/androidTest/java/pk/khidmat/gharkarobar/data/security/KeystoreSecretStoreTest.kt`

**Interfaces:**
- Produces: `enum class UserMode { GHAR, KAROBAR, BOTH }`.
- Produces: `data class AppSettings(val language: AppLanguage = AppLanguage.ENGLISH, val mode: UserMode? = null, val onboardingComplete: Boolean = false, val backupEnabled: Boolean = false, val backupAccountEmail: String? = null, val lastBackupAtEpochMillis: Long? = null, val lastBackupAttemptAtEpochMillis: Long? = null, val lastBackupReminderAtEpochMillis: Long? = null, val billRemindersEnabled: Boolean = false)`.
- Produces: `class SettingsRepository(dataStore: DataStore<Preferences>)` with `val settings: Flow<AppSettings>` and suspend methods `completeOnboarding(language, mode)`, `setLanguage(language)`, `setMode(mode)`, `restoreUserPreferences(language: AppLanguage, mode: UserMode?)` (used by successful backup restore; sets language, sets mode when non-null, and marks onboarding complete, but never changes backup linkage or last-backup times), `enableBackup(accountEmail)`, `disableBackup()`, `recordBackupSuccess(atMillis)`, `recordBackupFailure(atMillis)`, `recordBackupReminder(atMillis)`, `setBillRemindersEnabled(enabled)`. Companion `fun create(context: Context): SettingsRepository`.
- Produces: `object AesGcmBox` with `fun encrypt(key: SecretKey, plaintext: ByteArray, aad: ByteArray? = null): ByteArray` and `fun decrypt(key: SecretKey, ciphertext: ByteArray, aad: ByteArray? = null): ByteArray`. Output is `12-byte IV || ciphertext || 16-byte tag`. Wrong key, wrong AAD, or tampering throws `AEADBadTagException`.
- Produces: `interface SecretStore { fun databasePassphrase(): CharArray; fun encryptLocal(plaintext: ByteArray): ByteArray; fun decryptLocal(ciphertext: ByteArray): ByteArray }` and `class KeystoreSecretStore(context: Context) : SecretStore`, plus `class LocalKeyUnavailableException(cause: Throwable) : Exception(cause)`.
- Keystore rules: one non-exportable AES-256-GCM key under alias `khidmat.local.v1`; generate a random 32-byte database passphrase once, Base64-encode it, encrypt with that key, and store only the ciphertext in app-private `SharedPreferences("khidmat_secrets")`. Never store the plaintext passphrase. If the key is missing/invalidated and the encrypted passphrase exists, throw `LocalKeyUnavailableException`; never generate a new passphrase over existing data.

- [ ] **Step 1: Write the failing settings and crypto tests**

```kotlin
@RunWith(RobolectricTestRunner::class)
class SettingsRepositoryTest {
    @get:Rule val tempFolder = TemporaryFolder()
    private lateinit var repo: SettingsRepository

    @Before fun setUp() {
        val store = PreferenceDataStoreFactory.create(
            scope = CoroutineScope(UnconfinedTestDispatcher() + SupervisorJob()),
            produceFile = { tempFolder.newFile("settings.preferences_pb") }
        )
        repo = SettingsRepository(store)
    }

    @Test fun `onboarding stores language and mode`() = runTest {
        repo.completeOnboarding(AppLanguage.ROMAN_URDU, UserMode.BOTH)
        val settings = repo.settings.first()
        assertEquals(AppLanguage.ROMAN_URDU, settings.language)
        assertEquals(UserMode.BOTH, settings.mode)
        assertTrue(settings.onboardingComplete)
    }

    @Test fun `failed backup keeps the previous successful backup time`() = runTest {
        repo.enableBackup("ali@example.com")
        repo.recordBackupSuccess(1_000L)
        repo.recordBackupFailure(2_000L)
        val settings = repo.settings.first()
        assertEquals(1_000L, settings.lastBackupAtEpochMillis)
        assertEquals(2_000L, settings.lastBackupAttemptAtEpochMillis)
    }

    @Test fun `disabling backup clears account and stops auto backup`() = runTest {
        repo.enableBackup("ali@example.com")
        repo.disableBackup()
        val settings = repo.settings.first()
        assertFalse(settings.backupEnabled)
        assertNull(settings.backupAccountEmail)
    }
}

class AesGcmBoxTest {
    private val key = SecretKeySpec(ByteArray(32) { it.toByte() }, "AES")

    @Test fun `encrypt then decrypt round trips`() {
        val plain = "kharch ke liye bacha".toByteArray()
        assertEquals("kharch ke liye bacha", AesGcmBox.decrypt(key, AesGcmBox.encrypt(key, plain)).decodeToString())
    }

    @Test(expected = AEADBadTagException::class)
    fun `tampered ciphertext is rejected`() {
        val encrypted = AesGcmBox.encrypt(key, byteArrayOf(1, 2, 3))
        encrypted[encrypted.lastIndex] = (encrypted.last() + 1).toByte()
        AesGcmBox.decrypt(key, encrypted)
    }

    @Test(expected = AEADBadTagException::class)
    fun `wrong aad is rejected`() {
        val encrypted = AesGcmBox.encrypt(key, byteArrayOf(1), aad = "gkbackup-v1".toByteArray())
        AesGcmBox.decrypt(key, encrypted, aad = "other".toByteArray())
    }
}
```

- [ ] **Step 2: Run the tests and verify they fail**

Run: `.\gradlew.bat testDebugUnitTest --tests "pk.khidmat.gharkarobar.data.prefs.SettingsRepositoryTest" --tests "pk.khidmat.gharkarobar.data.security.AesGcmBoxTest"`  
Expected: FAIL — `SettingsRepository`, `AppSettings`, and `AesGcmBox` are unresolved.

- [ ] **Step 3: Implement settings, AES-GCM box, and Keystore store**

Use Preferences DataStore. `settings` maps absent keys to defaults. Write all updates with `dataStore.edit`. `AesGcmBox` uses `AES/GCM/NoPadding`, `GCMParameterSpec(128, iv)`, a fresh 12-byte `SecureRandom` IV on every encrypt, and passes AAD when non-null. `KeystoreSecretStore` loads or creates the key with `KeyGenParameterSpec.Builder(alias, PURPOSE_ENCRYPT or PURPOSE_DECRYPT).setBlockModes(GCM).setEncryptionPaddings(NONE).setKeySize(256).build()`. Store secret blobs as Base64 with a one-byte format version. `databasePassphrase()` returns a fresh char array each call.

- [ ] **Step 4: Run unit tests and the Keystore instrumented test**

Run: `.\gradlew.bat testDebugUnitTest --tests "pk.khidmat.gharkarobar.data.prefs.SettingsRepositoryTest" --tests "pk.khidmat.gharkarobar.data.security.AesGcmBoxTest"`  
Expected: PASS.  
On a connected device/emulator run: `.\gradlew.bat connectedDebugAndroidTest --tests "pk.khidmat.gharkarobar.data.security.KeystoreSecretStoreTest"`  
The instrumented test must prove: passphrase survives a second `KeystoreSecretStore` instance, `encryptLocal` round-trips, and ciphertext differs across two encryptions of the same bytes.

```bash
git add app/src/main/java/pk/khidmat/gharkarobar/domain/model/AppSettings.kt app/src/main/java/pk/khidmat/gharkarobar/data/prefs app/src/main/java/pk/khidmat/gharkarobar/data/security
git add app/src/test/java/pk/khidmat/gharkarobar/data/prefs app/src/test/java/pk/khidmat/gharkarobar/data/security app/src/androidTest/java/pk/khidmat/gharkarobar/data/security
git commit -m "add settings repository and Keystore-backed secret store"
```

---

### Task 9: Categories, family tags, transaction search, and reports

**Files:**
- Create: `app/src/main/java/pk/khidmat/gharkarobar/data/repository/TaxonomyRepository.kt`
- Create: `app/src/main/java/pk/khidmat/gharkarobar/data/repository/ReportRepository.kt`
- Create: `app/src/main/java/pk/khidmat/gharkarobar/domain/time/DateRanges.kt`
- Modify: `app/src/main/java/pk/khidmat/gharkarobar/data/repository/LedgerRepository.kt`, `data/local/Daos.kt`
- Test: `app/src/test/java/pk/khidmat/gharkarobar/data/repository/TaxonomyRepositoryTest.kt`
- Test: `app/src/test/java/pk/khidmat/gharkarobar/data/repository/ReportRepositoryTest.kt`
- Test: `app/src/test/java/pk/khidmat/gharkarobar/domain/time/DateRangesTest.kt`

**Interfaces:**
- Produces: `data class MillisRange(val fromInclusive: Long, val toExclusive: Long)` and `object DateRanges` with `fun day(atMillis: Long, zone: ZoneId = KARACHI): MillisRange`, `fun week(atMillis: Long, zone: ZoneId = KARACHI): MillisRange`, and `fun month(yearMonth: YearMonth, zone: ZoneId = KARACHI): MillisRange`, where `val KARACHI: ZoneId = ZoneId.of("Asia/Karachi")`. Weeks start Monday.
- Produces: `class TaxonomyRepository(db: AppDatabase, newId: () -> String = { UUID.randomUUID().toString() })` with `suspend fun ensureDefaults()`, `suspend fun categories(book: BookType, kind: CategoryKind? = null, includeArchived: Boolean = false): List<CategoryEntity>`, `suspend fun createCategory(book, kind, name, iconKey = "other"): String`, `suspend fun renameCategory(id, name)`, `suspend fun archiveCategory(id)`, `suspend fun familyMembers(includeArchived: Boolean = false): List<ContactEntity>`, `suspend fun createFamilyMember(name: String, phone: String? = null): String`, `suspend fun renameContact(id, name, phone)`, `suspend fun archiveContact(id)`.
- System categories seeded by `ensureDefaults()`: Ghar expense keys `category.food`, `category.transport`, `category.bills`, `category.health`, `category.education`, `category.household`, `category.other`; Ghar income keys `category.income`, `category.other_income`; Karobar expense keys `category.stock`, `category.transport`, `category.shop`, `category.other`. Stable IDs are `sys-ghar-...` and `sys-karobar-...`; `name` is empty and `nameKey` is set. `ensureDefaults()` is idempotent.
- `archiveCategory` throws `SystemItemException` for system categories and `ItemInUseException` for categories referenced by a transaction. `archiveContact` throws `ItemInUseException` for customers with a non-zero balance; family members can always be archived. Archived rows stay in history.
- Adds to `LedgerRepository`:
  - `suspend fun transaction(id: String): LedgerTransactionEntity?`
  - `suspend fun transactions(book: BookType, fromMillis: Long? = null, toMillis: Long? = null, search: String? = null, categoryId: String? = null, contactId: String? = null, kind: TxnKind? = null): List<LedgerTransactionEntity>` newest first; `search` matches note, category name, and contact name case-insensitively.
  - `suspend fun updateOrdinaryTransaction(id, amount: Money, categoryId: String?, contactId: String?, note: String?, atMillis: Long)`; refuses non-`INCOME`/`EXPENSE` rows or rows with `reserveId != null`/`transferGroupId != null` with `LinkedEntryEditException`.
  - Tighten `deleteTransaction(id)`: it refuses entries with `reserveId != null`, `transferGroupId != null`, or kinds `SALE_CASH`, `SALE_CREDIT`, `PAYMENT_RECEIVED`, `CUSTOMER_OPENING_BALANCE` with `LinkedEntryEditException`; those are changed only through their owning flow.
- Produces report models: `data class CategoryTotal(val categoryId: String?, val nameKey: String?, val customName: String?, val total: Money)`, `data class GharReport(val range: MillisRange, val income: Money, val expenses: Money, val expensesByCategory: List<CategoryTotal>)`, and `data class KarobarReport(val range: MillisRange, val sales: Money, val cashReceived: Money, val expenses: Money, val outstandingUdhaar: Money)`.
- Produces: `class ReportRepository(db: AppDatabase, karobar: KarobarRepository)` with `suspend fun gharMonth(yearMonth: YearMonth): GharReport` and `suspend fun karobarMonth(yearMonth: YearMonth): KarobarReport`. Ghar report counts only `INCOME` and `EXPENSE`; Karobar sales are `SALE_CASH + SALE_CREDIT`; cash received is `SALE_CASH + PAYMENT_RECEIVED`; expenses are `EXPENSE`; outstanding udhaar is all-time from `KarobarRepository.customers()`. Transfers and customer ledger rows never enter income or expense totals.

- [ ] **Step 1: Write the failing range and report tests**

```kotlin
class DateRangesTest {
    @Test fun `karachi day boundary is 19 00 UTC in winter`() {
        val range = DateRanges.day(Instant.parse("2026-12-27T19:10:00Z").toEpochMilli())
        assertEquals(Instant.parse("2026-12-27T19:00:00Z").toEpochMilli(), range.fromInclusive)
        assertEquals(Instant.parse("2026-12-28T19:00:00Z").toEpochMilli(), range.toExclusive)
    }

    @Test fun `week starts monday in karachi`() {
        val range = DateRanges.week(Instant.parse("2026-12-27T19:10:00Z").toEpochMilli()) // Mon 00:10 PKT
        assertEquals(Instant.parse("2026-12-27T19:00:00Z").toEpochMilli(), range.fromInclusive)
        assertEquals(Instant.parse("2027-01-03T19:00:00Z").toEpochMilli(), range.toExclusive)
    }

    @Test fun `month range covers the whole karachi month`() {
        val range = DateRanges.month(YearMonth.of(2026, 2))
        assertEquals(Instant.parse("2026-01-31T19:00:00Z").toEpochMilli(), range.fromInclusive)
        assertEquals(Instant.parse("2026-02-28T19:00:00Z").toEpochMilli(), range.toExclusive)
    }
}

@RunWith(RobolectricTestRunner::class)
class ReportRepositoryTest {
    private lateinit var db: AppDatabase
    private lateinit var ledger: LedgerRepository
    private lateinit var ghar: GharRepository
    private lateinit var karobar: KarobarRepository
    private lateinit var reports: ReportRepository
    private val dec = Instant.parse("2026-12-10T10:00:00Z").toEpochMilli()

    @Before fun setUp() {
        db = DatabaseFactory.createInMemory(ApplicationProvider.getApplicationContext())
        ledger = LedgerRepository(db)
        ghar = GharRepository(db, ledger)
        karobar = KarobarRepository(db, ledger)
        reports = ReportRepository(db, karobar)
    }
    @After fun tearDown() { db.close() }

    @Test fun `ghar report excludes cross book transfers`() = runTest {
        val g = ledger.createAccount(BookType.GHAR, "Ghar Cash", AccountKind.CASH, Money(100_000))
        val k = ledger.createAccount(BookType.KAROBAR, "Karobar Cash", AccountKind.CASH, Money(0))
        ghar.recordIncome(g, Money(20_000), atMillis = dec)
        ghar.recordExpense(g, Money(5_000), atMillis = dec)
        ledger.recordCrossBookTransfer(g, k, Money(10_000), atMillis = dec)

        val report = reports.gharMonth(YearMonth.of(2026, 12))
        assertEquals(Money(20_000), report.income)
        assertEquals(Money(5_000), report.expenses)
    }

    @Test fun `karobar report counts sales cash and udhaar by the ledger rules`() = runTest {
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
}
```

- [ ] **Step 2: Write the failing taxonomy test**

```kotlin
@RunWith(RobolectricTestRunner::class)
class TaxonomyRepositoryTest {
    @Test fun `defaults are idempotent and custom family member persists`() = runTest {
        val db = DatabaseFactory.createInMemory(ApplicationProvider.getApplicationContext())
        val repo = TaxonomyRepository(db)
        repo.ensureDefaults()
        repo.ensureDefaults()
        assertEquals(1, repo.categories(BookType.GHAR, CategoryKind.EXPENSE).count { it.id == "sys-ghar-food" })
        assertEquals("category.food", repo.categories(BookType.GHAR, CategoryKind.EXPENSE).first { it.id == "sys-ghar-food" }.nameKey)

        val id = repo.createFamilyMember("Ammi")
        assertEquals("Ammi", repo.familyMembers().single { it.id == id }.name)
        db.close()
    }
}
```

- [ ] **Step 3: Run the tests and verify they fail**

Run: `.\gradlew.bat testDebugUnitTest --tests "pk.khidmat.gharkarobar.domain.time.DateRangesTest" --tests "pk.khidmat.gharkarobar.data.repository.ReportRepositoryTest" --tests "pk.khidmat.gharkarobar.data.repository.TaxonomyRepositoryTest"`  
Expected: FAIL — the new classes and methods are unresolved.

- [ ] **Step 4: Implement ranges, taxonomy, filtered queries, and reports**

Compute ranges with `atMillis` converted using `Instant.ofEpochMilli(atMillis).atZone(zone)`; convert back with `toInstant().toEpochMilli()`. Implement SQL filtering with `LEFT JOIN` to category and contact where needed, or load the book's transactions and filter in Kotlin if the query stays readable; correctness and tests matter more than micro-optimization at MVP data size. Use one `db.withTransaction` for `ensureDefaults()`. When resolving a category for display, use `nameKey` for system categories and `name` for custom ones.

- [ ] **Step 5: Run tests and commit**

Run: `.\gradlew.bat testDebugUnitTest --tests "pk.khidmat.gharkarobar.domain.time.DateRangesTest" --tests "pk.khidmat.gharkarobar.data.repository.ReportRepositoryTest" --tests "pk.khidmat.gharkarobar.data.repository.TaxonomyRepositoryTest"`  
Expected: PASS.

```bash
git add app/src/main/java/pk/khidmat/gharkarobar/domain/time app/src/main/java/pk/khidmat/gharkarobar/data/repository app/src/main/java/pk/khidmat/gharkarobar/data/local/Daos.kt
git add app/src/test/java/pk/khidmat/gharkarobar/domain/time app/src/test/java/pk/khidmat/gharkarobar/data/repository
git commit -m "add taxonomy, Karachi date ranges, search, and monthly reports"
```

---

### Task 10: App container, onboarding, and the two-book shell

**Files:**
- Create: `app/src/main/java/pk/khidmat/gharkarobar/AppContainer.kt`
- Modify: `app/src/main/java/pk/khidmat/gharkarobar/KhidmatApp.kt`, `MainActivity.kt`
- Create: `app/src/main/java/pk/khidmat/gharkarobar/domain/usecase/CompleteOnboarding.kt`
- Create: `app/src/main/java/pk/khidmat/gharkarobar/ui/onboarding/OnboardingScreen.kt`, `OnboardingViewModel.kt`
- Create: `app/src/main/java/pk/khidmat/gharkarobar/ui/shell/MainShell.kt`, `ShellConfig.kt`, `PlaceholderScreens.kt`
- Test: `app/src/test/java/pk/khidmat/gharkarobar/domain/usecase/CompleteOnboardingTest.kt`, `ui/shell/ShellConfigTest.kt`

**Interfaces:**
- Produces: `class AppContainer(context: Context)` exposing `settings`, `secretStore`, `db`, `ledger`, `ghar`, `karobar`, `taxonomy`, `reports`. `KhidmatApp` owns one lazy instance. `MainActivity` reads it and provides it through `LocalAppContainer`. If `LocalKeyUnavailableException` occurs, show `LocalKeyErrorScreen`; never delete or recreate the database automatically.
- Produces: `data class OnboardingDraft(val language: AppLanguage, val mode: UserMode, val gharOpeningCash: Money?, val karobarOpeningCash: Money?, val firstGoalName: String?, val firstGoalTarget: Money?)`.
- Produces: `class CompleteOnboarding(settings, ledger, ghar)` with `suspend operator fun invoke(draft: OnboardingDraft)`. It is idempotent: it ensures one default cash account in each selected book (`Ghar Cash` / `Karobar Cash`), opens it with the entered amount or zero, creates the savings goal only when Ghar is selected and name + positive target are both present, then marks onboarding complete. A repeated call must not duplicate accounts or goals.
- Produces: `data class ShellConfig(val books: List<BookType>, val startBook: BookType, val showModeSwitch: Boolean)` and `fun shellConfig(mode: UserMode): ShellConfig`: `GHAR` → Ghar only, switch hidden; `KAROBAR` → Karobar only, switch hidden; `BOTH` → Ghar then Karobar, switch shown.
- Produces: `OnboardingViewModel` state with `step` (language → usage → opening cash → first goal), current draft, `canContinue`, `canSkip`, and actions. Step 4 (first goal) is skipped entirely when Karobar only is selected.
- Shell behavior:
  - When both books are enabled, the top segmented switch changes book, accent color, bottom navigation, and wording. Selection is remembered for the session.
  - Ghar tabs: Home, Hisaab, center `+`, Bachat, More. Karobar tabs: Home, Customers, center `+`, Hisaab, More.
  - The center `+` opens a bottom sheet. Ghar actions: Kharcha, Aamdani, Bill, Bachat. Karobar actions: Cash sale, Credit sale, Payment mila, Business expense, Naya customer. In `BOTH`, each book's sheet also offers the matching cross-book transfer action.
  - All screens and sheets use `UiTextKey`; no literal user-facing strings.
  - `PlaceholderScreens` exists only so this task compiles; Tasks 11–13 replace each placeholder with its real screen.

- [ ] **Step 1: Write the failing onboarding and shell tests**

```kotlin
@RunWith(RobolectricTestRunner::class)
class CompleteOnboardingTest {
    @get:Rule val tempFolder = TemporaryFolder()
    private lateinit var db: AppDatabase
    private lateinit var settings: SettingsRepository
    private lateinit var ledger: LedgerRepository
    private lateinit var ghar: GharRepository
    private lateinit var complete: CompleteOnboarding

    @Before fun setUp() {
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
    @After fun tearDown() { db.close() }

    @Test fun `both mode creates separate balances and optional goal`() = runTest {
        complete(OnboardingDraft(
            AppLanguage.ROMAN_URDU, UserMode.BOTH,
            gharOpeningCash = Money(100_000), karobarOpeningCash = Money(50_000),
            firstGoalName = "Eid", firstGoalTarget = Money(20_000)
        ))
        val saved = settings.settings.first()
        assertTrue(saved.onboardingComplete)
        assertEquals(Money(100_000), ledger.accountBalances(BookType.GHAR).single().balance)
        assertEquals(Money(50_000), ledger.accountBalances(BookType.KAROBAR).single().balance)
        val goals = db.reserveDao().getByBook(BookType.GHAR).filter { it.kind == ReserveKind.SAVINGS_GOAL }
        assertEquals(listOf("Eid"), goals.map { it.name })
        assertEquals(20_000L, goals.single().targetPaisa)
    }

    @Test fun `repeated completion does not duplicate default accounts`() = runTest {
        val draft = OnboardingDraft(AppLanguage.ENGLISH, UserMode.GHAR, Money(10_000), null, null, null)
        complete(draft)
        complete(draft)
        assertEquals(1, ledger.accountBalances(BookType.GHAR).size)
        assertEquals(0, ledger.accountBalances(BookType.KAROBAR).size)
        assertTrue(db.reserveDao().getByBook(BookType.GHAR).none { it.kind == ReserveKind.SAVINGS_GOAL })
    }

    @Test fun `skipping optional money still creates a zero balance cash account`() = runTest {
        complete(OnboardingDraft(AppLanguage.URDU, UserMode.KAROBAR, null, null, null, null))
        assertEquals(Money(0), ledger.accountBalances(BookType.KAROBAR).single().balance)
        assertTrue(ledger.accountBalances(BookType.GHAR).isEmpty())
        assertTrue(db.reserveDao().getByBook(BookType.KAROBAR).none { it.kind == ReserveKind.SAVINGS_GOAL })
    }
}

class ShellConfigTest {
    @Test fun `single mode hides the switch and both mode starts on ghar`() {
        assertFalse(shellConfig(UserMode.GHAR).showModeSwitch)
        assertFalse(shellConfig(UserMode.KAROBAR).showModeSwitch)
        assertEquals(listOf(BookType.GHAR, BookType.KAROBAR), shellConfig(UserMode.BOTH).books)
        assertEquals(BookType.GHAR, shellConfig(UserMode.BOTH).startBook)
    }
}
```

- [ ] **Step 2: Run the tests and verify they fail**

Run: `.\gradlew.bat testDebugUnitTest --tests "pk.khidmat.gharkarobar.domain.usecase.CompleteOnboardingTest" --tests "pk.khidmat.gharkarobar.ui.shell.ShellConfigTest"`  
Expected: FAIL — `CompleteOnboarding`, `OnboardingDraft`, and `shellConfig` are unresolved.

- [ ] **Step 3: Implement onboarding, shell, and container**

Build onboarding as four lightweight Compose steps with a progress label, large choice cards, a numeric amount field, and a visible Skip action on optional steps. Never ask for phone, email, bank details, OTP, or permissions. On Finish call `CompleteOnboarding`, then let the settings flow open `MainShell`.

Build `MainShell` around a `Scaffold` with the optional top mode switch and a bottom bar whose center item is the raised `+`. Use a Compose `NavHost` whose route starts with `ghar/` or `karobar/`; switching books navigates to that book's home route. The top switch uses `GharColors` for Ghar and `KarobarColors` for Karobar so the active book is unmistakable. Handle system back so it stays inside the active book until its home, then follows normal Activity back.

`AppContainer` calls `secretStore.databasePassphrase()` once, passes it to `DatabaseFactory.create`, and zeroes the returned array after the database opens. It creates all repositories in dependency order, then schedules `taxonomy.ensureDefaults()` in an application scope. It makes no network call.

- [ ] **Step 4: Run tests and build, then commit**

Run: `.\gradlew.bat testDebugUnitTest --tests "pk.khidmat.gharkarobar.domain.usecase.CompleteOnboardingTest" --tests "pk.khidmat.gharkarobar.ui.shell.ShellConfigTest"`  
Expected: PASS.  
Run: `.\gradlew.bat assembleDebug`  
Expected: BUILD SUCCESSFUL.

```bash
git add app/src/main/java/pk/khidmat/gharkarobar/AppContainer.kt app/src/main/java/pk/khidmat/gharkarobar/KhidmatApp.kt app/src/main/java/pk/khidmat/gharkarobar/MainActivity.kt
git add app/src/main/java/pk/khidmat/gharkarobar/domain/usecase app/src/main/java/pk/khidmat/gharkarobar/ui/onboarding app/src/main/java/pk/khidmat/gharkarobar/ui/shell
git add app/src/test/java/pk/khidmat/gharkarobar/domain/usecase app/src/test/java/pk/khidmat/gharkarobar/ui/shell
git commit -m "add app container, onboarding, and two-book shell"
```

---

### Task 11: Ghar workspace screens

**Files:**
- Create: `app/src/main/java/pk/khidmat/gharkarobar/ui/ghar/GharViewModel.kt`, `GharHomeScreen.kt`, `GharLedgerScreen.kt`, `GharSavingsScreen.kt`, `GharForms.kt`
- Create: `app/src/main/java/pk/khidmat/gharkarobar/ui/components/ReceiptPhoto.kt`
- Modify: `app/src/main/java/pk/khidmat/gharkarobar/ui/shell/MainShell.kt`, `PlaceholderScreens.kt`
- Modify: `app/src/main/AndroidManifest.xml`, create `app/src/main/res/xml/file_paths.xml`
- Create: `app/src/test/java/pk/khidmat/gharkarobar/testing/MainDispatcherRule.kt`
- Test: `app/src/test/java/pk/khidmat/gharkarobar/ui/ghar/GharViewModelTest.kt`

**Interfaces:**
- Produces: `data class GharUiState(val loading: Boolean = true, val home: GharHomeSnapshot? = null, val accounts: List<AccountBalance> = emptyList(), val expenseCategories: List<CategoryEntity> = emptyList(), val incomeCategories: List<CategoryEntity> = emptyList(), val familyMembers: List<ContactEntity> = emptyList(), val transactions: List<LedgerTransactionEntity> = emptyList(), val search: String = "", val error: UiTextKey? = null, val info: UiTextKey? = null, val undoId: String? = null, val offerIncomeAllocation: Boolean = false)`.
- Produces: `sealed interface AllocationTarget { data class Envelope(val id: String); data class Bill(val id: String); data class Goal(val id: String) }`.
- Produces: `class GharViewModel(ledger: LedgerRepository, ghar: GharRepository, taxonomy: TaxonomyRepository, clock: Clock = Clock.system(KARACHI)) : ViewModel()` with `val state: StateFlow<GharUiState>`, `fun start()`, and:
  - `fun refresh()`, `fun setSearch(query: String)`
  - `fun addExpense(accountId, amount, categoryId, contactId, envelopeId, note, receiptPhotoPath, atMillis = clock.millis())`
  - `fun addIncome(accountId, amount, categoryId, contactId, note, atMillis = clock.millis())`
  - `fun createEnvelope(name, weeklyTarget: Money?)`, `fun fundEnvelope(id, amount)`, `fun releaseEnvelope(id, amount)`
  - `fun createBill(name, amount, dueDate: LocalDate, recurrence: BillRecurrence)`, `fun fundBill(id, amount)`, `fun payBill(id, accountId)`
  - `fun createGoal(name, target)`, `fun contributeGoal(id, amount)`, `fun withdrawGoal(id, amount)`
  - `fun deleteOrdinary(id)`, `fun updateOrdinary(id, amount, categoryId, contactId, note, atMillis)`
  - `fun undoLastAdd()`, `fun allocateIncome(target: AllocationTarget, amount: Money)`, `fun dismissIncomeAllocation()`
  - `fun consumeMessage()`
- Error mapping: `InvalidAmountException → INVALID_AMOUNT`, `InsufficientUnallocatedSpendableException → NOT_ENOUGH_SPENDABLE`, `DuplicateBillPaymentException → BILL_ALREADY_PAID`, `LinkedEntryEditException → ENTRY_CANNOT_BE_EDITED`, anything else → `SOMETHING_WENT_WRONG`. Never show raw exception text to the user.
- Undo and income allocation rules:
  - After `addExpense` succeeds with `envelopeId == null`, set `undoId` to the new transaction id; when `envelopeId != null`, leave `undoId` null (envelope spends are removed from the Hisaab edit/delete flow, not the quick Undo). After `addIncome` succeeds, set `undoId` and `offerIncomeAllocation = true`.
  - `undoLastAdd()` calls `ledger.deleteTransaction(undoId)`, clears `undoId` and any open allocation prompt, refreshes the home snapshot, and publishes `UNDONE`. It must not act on a linked, reserve, customer-ledger, or bill-payment entry. `consumeMessage()` clears `info`, `error`, and `undoId` after the snackbar is dismissed.
  - `allocateIncome(target, amount)` calls `fundEnvelope`, `fundBill`, or `contributeSavings` depending on the target, then clears `offerIncomeAllocation` and `undoId` on success and publishes `INCOME_ALLOCATED`. `InsufficientUnallocatedSpendableException → NOT_ENOUGH_SPENDABLE`, `InvalidAmountException → INVALID_AMOUNT`; a failed allocation keeps the prompt open. `dismissIncomeAllocation()` clears the prompt without writing money.
  - UI: after a Ghar expense or income save, show a snackbar with a localized Undo action when `undoId != null`; the Undo action calls `undoLastAdd()`. When `offerIncomeAllocation` is true, show a bottom sheet titled “Kya is paise ko bills aur rasoi ke liye alag karein?” listing funded-pot options (active envelopes, unpaid bills, savings goals), an amount field, a Save action, and “Abhi nahi”. Choosing an option calls `allocateIncome`; dismiss calls `dismissIncomeAllocation()`.
- Home screen: large “Kharch ke liye bacha” card with the formula breakdown; quick Kharcha/Aamdani actions; spending-envelope cards with balance and optional weekly target progress; “Naya envelope”; upcoming bills with reserved amount, due date, and Mark paid. If the weekly target is exceeded, show “target se zyada” in a neutral amber style, never a red failure state.
- Envelope rule in UI: funding uses unallocated spendable and cannot exceed it; spending from an envelope may take its balance negative. Show overspend plainly and let the user fund it or leave it; do not block the expense.
- Hisaab screen: search field and newest-first rows showing title, family member, note, date `dd/MM/yyyy`, time `HH:mm`, and signed amount. Ordinary income/expense rows open an edit dialog with Save and Delete; reserve-linked, customer-ledger, and transfer rows have no edit or delete control here.
- Bachat screen: savings goals with progress toward target and contribute/withdraw dialogs; bills section with Add bill, Fund, and Mark paid. The Mark paid confirmation states the bill amount and that any unreserved shortfall will reduce spendable cash. Disable the pay button while the call runs; the repository guard still rejects a double payment.
- Forms: expense (amount, account, category, optional envelope, optional family member, note, optional receipt photo, date); income (amount, account, category, optional family member, note, date); envelope (name, optional weekly target); bill (name, amount, due date, one-time/monthly); goal (name, target); fund/release/contribute/withdraw amount dialogs. Use large amount input, account/category chips, and Save disabled while the amount is invalid or a request is running.
- Receipt photo: use `ActivityResultContracts.TakePicture` with a `FileProvider` URI under `filesDir/receipts/`; no `CAMERA` permission. Declare the `androidx.core.content.FileProvider` in the manifest with authority `${applicationId}.fileprovider`, `grantUriPermissions = true`, and a `files-path` name `receipts` pointing at `receipts/` in `res/xml/file_paths.xml`; Task 17 adds the `manual-backups` cache path to the same provider. Store the absolute path in `receiptPhotoPath`. If the user cancels, save nothing. Show the photo thumbnail in the expense edit dialog when present.
- Dates and times use `Asia/Karachi`; date pickers adjust the calendar date while keeping the chosen time-of-day in Karachi. All copy comes from `LocalStrings`.

- [ ] **Step 1: Write the failing ViewModel tests**

```kotlin
@OptIn(ExperimentalCoroutinesApi::class)
class MainDispatcherRule(
    val dispatcher: TestDispatcher = StandardTestDispatcher()
) : TestWatcher() {
    override fun starting(description: Description) { Dispatchers.setMain(dispatcher) }
    override fun finished(description: Description) { Dispatchers.resetMain() }
}

@RunWith(RobolectricTestRunner::class)
class GharViewModelTest {
    @get:Rule val main = MainDispatcherRule()
    private lateinit var db: AppDatabase
    private lateinit var ledger: LedgerRepository
    private lateinit var ghar: GharRepository
    private lateinit var taxonomy: TaxonomyRepository
    private lateinit var vm: GharViewModel
    private lateinit var accountId: String
    private val fixedClock = Clock.fixed(Instant.parse("2026-12-28T10:00:00Z"), KARACHI)

    @Before fun setUp() {
        db = DatabaseFactory.createInMemory(ApplicationProvider.getApplicationContext())
        ledger = LedgerRepository(db, clock = fixedClock)
        ghar = GharRepository(db, ledger, clock = fixedClock)
        taxonomy = TaxonomyRepository(db)
        runBlocking {
            taxonomy.ensureDefaults()
            accountId = ledger.createAccount(BookType.GHAR, "Ghar Cash", AccountKind.CASH, Money(100_000))
        }
        vm = GharViewModel(ledger, ghar, taxonomy, fixedClock)
    }
    @After fun tearDown() { db.close() }

    @Test fun `expense lowers kharch and appears in hisaab`() = runTest(main.dispatcher) {
        vm.start(); advanceUntilIdle()
        vm.addExpense(
            accountId = accountId, amount = Money(10_000), categoryId = "sys-ghar-food",
            contactId = null, envelopeId = null, note = "Chai", receiptPhotoPath = null
        )
        advanceUntilIdle()
        assertEquals(Money(90_000), vm.state.value.home?.spendable)
        assertEquals("Chai", vm.state.value.transactions.single().note)
        assertNull(vm.state.value.error)
    }

    @Test fun `zero amount is rejected without writing a transaction`() = runTest(main.dispatcher) {
        vm.start(); advanceUntilIdle()
        vm.addExpense(accountId, Money(0), null, null, null, null, null)
        advanceUntilIdle()
        assertEquals(UiTextKey.INVALID_AMOUNT, vm.state.value.error)
        assertTrue(ledger.transactions(BookType.GHAR).isEmpty())
    }

    @Test fun `paying a fully funded monthly bill keeps kharch unchanged and clamps the next date`() = runTest(main.dispatcher) {
        vm.start(); advanceUntilIdle()
        vm.createBill("Rent", Money(100_000), LocalDate.of(2026, 1, 31), BillRecurrence.MONTHLY)
        advanceUntilIdle()
        val billId = vm.state.value.home!!.upcomingBills.single().reserve.id
        vm.fundBill(billId, Money(100_000))
        advanceUntilIdle()
        assertEquals(Money(0), vm.state.value.home?.spendable)

        vm.payBill(billId, accountId)
        advanceUntilIdle()
        assertEquals(Money(0), vm.state.value.home?.spendable)
        assertEquals(LocalDate.of(2026, 2, 28).toEpochDay(), db.reserveDao().getById(billId)!!.dueDateEpochDay)
        assertNull(vm.state.value.error)
    }

    @Test fun `undo removes the just added ordinary expense and restores kharch`() = runTest(main.dispatcher) {
        vm.start(); advanceUntilIdle()
        vm.addExpense(accountId, Money(10_000), null, null, null, null, null)
        advanceUntilIdle()
        assertEquals(Money(90_000), vm.state.value.home?.spendable)
        assertTrue(vm.state.value.undoId != null)

        vm.undoLastAdd(); advanceUntilIdle()
        assertEquals(Money(100_000), vm.state.value.home?.spendable)
        assertTrue(vm.state.value.transactions.isEmpty())
        assertNull(vm.state.value.undoId)
        assertEquals(UiTextKey.UNDONE, vm.state.value.info)
    }

    @Test fun `income offers optional allocation and funds the chosen envelope`() = runTest(main.dispatcher) {
        vm.start(); advanceUntilIdle()
        vm.createEnvelope("Rasoi", null); advanceUntilIdle()
        val envelopeId = vm.state.value.home!!.envelopes.single().reserve.id
        vm.addIncome(accountId, Money(20_000), null, null, null)
        advanceUntilIdle()
        assertTrue(vm.state.value.offerIncomeAllocation)

        vm.allocateIncome(AllocationTarget.Envelope(envelopeId), Money(5_000)); advanceUntilIdle()
        val snap = vm.state.value.home!!
        assertEquals(Money(115_000), snap.unallocatedSpendable)
        assertEquals(Money(5_000), Money(snap.envelopes.single().reserve.balancePaisa))
        assertFalse(vm.state.value.offerIncomeAllocation)
        assertEquals(UiTextKey.INCOME_ALLOCATED, vm.state.value.info)
    }

    @Test fun `envelope expense is saved without a quick undo id`() = runTest(main.dispatcher) {
        vm.start(); advanceUntilIdle()
        vm.createEnvelope("Rasoi", null); advanceUntilIdle()
        val envelopeId = vm.state.value.home!!.envelopes.single().reserve.id
        vm.fundEnvelope(envelopeId, Money(10_000)); advanceUntilIdle()
        vm.addExpense(accountId, Money(5_000), null, null, envelopeId, null, null); advanceUntilIdle()
        assertEquals(Money(5_000), Money(vm.state.value.home!!.envelopes.single().reserve.balancePaisa))
        assertNull(vm.state.value.undoId)
        assertNull(vm.state.value.error)
    }
}
```

- [ ] **Step 2: Run the tests and verify they fail**

Run: `.\gradlew.bat testDebugUnitTest --tests "pk.khidmat.gharkarobar.ui.ghar.GharViewModelTest"`  
Expected: FAIL — `GharViewModel` is unresolved.

- [ ] **Step 3: Implement GharViewModel and Ghar screens**

Launch each write in `viewModelScope`, set `error`/`info` from the typed mapping, call `refresh()` after success, and never mutate `StateFlow` from a background thread. `refresh()` loads `homeSnapshot`, account balances, categories, family members, and filtered transactions, all on `Dispatchers.IO`, then updates state on Main. On `start()`, load once and collect nothing else; every write explicitly refreshes so the snapshot and list cannot drift apart.

Implement the screens described above and replace the Ghar placeholders in `MainShell`. Home and Bachat screens may be vertically scrollable; keep the big number visible near the top. Use `ModeTheme(BookType.GHAR)`. For category labels, resolve `nameKey` through `LocalStrings`; for contacts, use the stored name. Use the existing `MoneyText` and `AmountField` components in every form.

- [ ] **Step 4: Run tests and build, then commit**

Run: `.\gradlew.bat testDebugUnitTest --tests "pk.khidmat.gharkarobar.ui.ghar.GharViewModelTest"`  
Expected: PASS.  
Run: `.\gradlew.bat assembleDebug`  
Expected: BUILD SUCCESSFUL.

```bash
git add app/src/main/java/pk/khidmat/gharkarobar/ui/ghar app/src/main/java/pk/khidmat/gharkarobar/ui/components/ReceiptPhoto.kt app/src/main/java/pk/khidmat/gharkarobar/ui/shell app/src/main/AndroidManifest.xml app/src/main/res/xml/file_paths.xml
git add app/src/test/java/pk/khidmat/gharkarobar/testing app/src/test/java/pk/khidmat/gharkarobar/ui/ghar
git commit -m "add Ghar home, envelopes, bills, savings, and expense forms"
```

---

### Task 12: Karobar workspace screens

**Files:**
- Create: `app/src/main/java/pk/khidmat/gharkarobar/ui/karobar/KarobarViewModel.kt`, `KarobarHomeScreen.kt`, `KarobarCustomersScreen.kt`, `KarobarLedgerScreen.kt`, `KarobarForms.kt`, `ReminderMessage.kt`
- Modify: `app/src/main/java/pk/khidmat/gharkarobar/ui/shell/MainShell.kt`, `PlaceholderScreens.kt`
- Test: `app/src/test/java/pk/khidmat/gharkarobar/ui/karobar/KarobarViewModelTest.kt`, `ReminderMessageTest.kt`

**Interfaces:**
- Produces: `data class KarobarUiState(val loading: Boolean = true, val summary: KarobarSummary? = null, val customers: List<CustomerBalance> = emptyList(), val accounts: List<AccountBalance> = emptyList(), val expenseCategories: List<CategoryEntity> = emptyList(), val transactions: List<LedgerTransactionEntity> = emptyList(), val search: String = "", val selectedCustomer: CustomerBalance? = null, val selectedCustomerLedger: List<LedgerTransactionEntity> = emptyList(), val error: UiTextKey? = null, val info: UiTextKey? = null)`.
- Produces: `class KarobarViewModel(ledger: LedgerRepository, karobar: KarobarRepository, taxonomy: TaxonomyRepository, clock: Clock = Clock.system(KARACHI)) : ViewModel()` with `state: StateFlow<KarobarUiState>`, `fun start()`, `fun refresh()`, `fun setSearch(query)`, `fun selectCustomer(id)`, `fun clearCustomer()`, and:
  - `fun createCustomer(name, openingUdhaar, phone: String? = null)`
  - `fun recordCashSale(accountId, amount, note, atMillis = clock.millis())`
  - `fun recordCreditSale(customerId, amount, note, dueDate: LocalDate? = null, atMillis = clock.millis())`
  - `fun recordPayment(customerId, accountId, amount, note, atMillis = clock.millis())`
  - `fun recordBusinessExpense(accountId, amount, categoryId, note, receiptPhotoPath: String? = null, atMillis = clock.millis())`
  - `fun updateBusinessExpense(id, amount, categoryId, note, atMillis = clock.millis())`
  - `fun deleteBusinessExpense(id)`
  - `fun consumeMessage()`; map errors using the same typed mapping as Task 11.
- Produces: `object ReminderMessageBuilder { fun build(customerName: String, balance: Money, language: AppLanguage): String }`. Exact messages:
  - English: `Assalam-o-Alaikum {name}, kindly clear your remaining udhaar of {Rs amount}. Thank you.`
  - Roman Urdu: `Assalam-o-Alaikum {name}, aap ka baqi udhaar {Rs amount} hai. Meharbani farma kar clear kar dein. Shukriya.`
  - Urdu: `السلام علیکم {name}، آپ کا باقی ادھار {Rs amount} ہے۔ مہربانی فرما کر ادا کر دیں۔ شکریہ۔`
- Home screen: cards for Aaj ki sale, Cash received, Aaj ka kharcha, and Udhaar baqi; show advances separately when positive. Quick actions for cash sale, credit sale, payment, business expense, and new customer. Never show a profit label.
- Customers screen: searchable list, highest positive udhaar first; balance label is “Udhaar baqi” when positive and “Advance” when negative. Customer detail shows the customer ledger oldest-to-newest or newest-first consistently, plus a WhatsApp reminder button only when balance is positive. The button opens the Android share sheet with `ACTION_SEND`, `text/plain`, and the prepared message; it never sends automatically, never reads contacts, and requests no SMS permission.
- Customer form: name, optional phone typed manually, optional opening udhaar (default zero). Opening udhaar is not shown as a sale.
- Cash sale form: amount, account, note, date. Credit sale form: customer, amount, note, optional due date, date. Payment form: customer, current balance, account, amount, note, date; if the amount exceeds the balance, preview that the difference will become an advance. Business expense form: amount, account, category, note, date, and optional receipt photo using the shared `ReceiptPhoto` component.
- Hisaab screen: searchable newest-first list of sales, payments, and expenses with signed amounts and date/time. Business expense rows open the same edit/delete pattern as Ghar ordinary expenses, calling `updateBusinessExpense` and `deleteBusinessExpense`. There is no delete or edit control for customer-ledger rows (sales, payments, opening balance); the repository also refuses those edits with `LinkedEntryEditException` → `ENTRY_CANNOT_BE_EDITED`.
- Overpayment is never blocked. After payment, the customer card shows the negative balance as an advance.
- All copy comes from `LocalStrings`; dates and times use the same `Asia/Karachi` format as Ghar. Use `ModeTheme(BookType.KAROBAR)`.

- [ ] **Step 1: Write the failing Karobar ViewModel and reminder tests**

```kotlin
@RunWith(RobolectricTestRunner::class)
class KarobarViewModelTest {
    @get:Rule val main = MainDispatcherRule()
    private lateinit var db: AppDatabase
    private lateinit var ledger: LedgerRepository
    private lateinit var karobar: KarobarRepository
    private lateinit var vm: KarobarViewModel
    private lateinit var cashId: String
    private val fixedClock = Clock.fixed(Instant.parse("2026-12-28T10:00:00Z"), KARACHI)

    @Before fun setUp() {
        db = DatabaseFactory.createInMemory(ApplicationProvider.getApplicationContext())
        ledger = LedgerRepository(db, clock = fixedClock)
        karobar = KarobarRepository(db, ledger, clock = fixedClock)
        runBlocking { cashId = ledger.createAccount(BookType.KAROBAR, "Karobar Cash", AccountKind.CASH, Money(0)) }
        vm = KarobarViewModel(ledger, karobar, TaxonomyRepository(db), fixedClock)
    }
    @After fun tearDown() { db.close() }

    @Test fun `credit sale counts once and payment is cash not another sale`() = runTest(main.dispatcher) {
        vm.start(); advanceUntilIdle()
        vm.createCustomer("Ali", Money(50_000)); advanceUntilIdle()
        val ali = vm.state.value.customers.single().customer.id
        vm.recordCreditSale(ali, Money(20_000), note = "Kapre"); advanceUntilIdle()
        assertEquals(Money(20_000), vm.state.value.summary?.todaySales)
        assertEquals(Money(70_000), vm.state.value.summary?.outstandingUdhaar)

        vm.recordPayment(ali, cashId, Money(10_000), note = "Jama"); advanceUntilIdle()
        assertEquals(Money(20_000), vm.state.value.summary?.todaySales)
        assertEquals(Money(10_000), vm.state.value.summary?.cashReceived)
        assertEquals(Money(60_000), vm.state.value.summary?.outstandingUdhaar)
        assertEquals(Money(10_000), ledger.accountBalances(BookType.KAROBAR).single().balance)
    }

    @Test fun `overpayment becomes an advance and cash sale plus expense are summarised`() = runTest(main.dispatcher) {
        vm.start(); advanceUntilIdle()
        vm.createCustomer("Sara", Money(5_000)); advanceUntilIdle()
        val sara = vm.state.value.customers.single().customer.id
        vm.recordPayment(sara, cashId, Money(10_000), note = null); advanceUntilIdle()
        vm.recordCashSale(cashId, Money(30_000), note = "Cash sale"); advanceUntilIdle()
        vm.recordBusinessExpense(cashId, Money(4_000), categoryId = "sys-karobar-stock", note = "Stock"); advanceUntilIdle()

        val summary = vm.state.value.summary!!
        assertEquals(Money(30_000), summary.todaySales)
        assertEquals(Money(40_000), summary.cashReceived)
        assertEquals(Money(4_000), summary.todayExpenses)
        assertEquals(Money(5_000), summary.advances)
        assertEquals(Money(0), summary.outstandingUdhaar)
        assertEquals(Money(36_000), ledger.accountBalances(BookType.KAROBAR).single().balance)
    }

    @Test fun `opening udhaar is not a sale and zero payment is rejected`() = runTest(main.dispatcher) {
        vm.start(); advanceUntilIdle()
        vm.createCustomer("Bilal", Money(15_000)); advanceUntilIdle()
        assertEquals(Money(0), vm.state.value.summary?.todaySales)
        assertEquals(Money(15_000), vm.state.value.summary?.outstandingUdhaar)
        val bilal = vm.state.value.customers.single().customer.id
        vm.recordPayment(bilal, cashId, Money(0), note = null); advanceUntilIdle()
        assertEquals(UiTextKey.INVALID_AMOUNT, vm.state.value.error)
    }

    @Test fun `business expense can be edited and deleted but customer ledger rows stay locked`() = runTest(main.dispatcher) {
        vm.start(); advanceUntilIdle()
        vm.recordBusinessExpense(cashId, Money(4_000), categoryId = "sys-karobar-stock", note = "Stock"); advanceUntilIdle()
        val expenseId = vm.state.value.transactions.single().id
        vm.updateBusinessExpense(expenseId, Money(4_500), "sys-karobar-stock", "Stock updated"); advanceUntilIdle()
        assertEquals(Money(4_500), vm.state.value.summary?.todayExpenses)

        vm.deleteBusinessExpense(expenseId); advanceUntilIdle()
        assertEquals(Money(0), vm.state.value.summary?.todayExpenses)

        vm.createCustomer("Ali", Money(0)); advanceUntilIdle()
        val ali = vm.state.value.customers.single().customer.id
        vm.recordCreditSale(ali, Money(2_000), note = "Kapre"); advanceUntilIdle()
        val saleId = vm.state.value.transactions.first { it.kind == TxnKind.SALE_CREDIT }.id
        vm.deleteBusinessExpense(saleId); advanceUntilIdle()
        assertEquals(UiTextKey.ENTRY_CANNOT_BE_EDITED, vm.state.value.error)
        assertTrue(vm.state.value.transactions.any { it.id == saleId })
    }
}

class ReminderMessageTest {
    @Test fun `roman urdu reminder includes name and formatted balance`() {
        val text = ReminderMessageBuilder.build("Ali", Money(50_000), AppLanguage.ROMAN_URDU)
        assertEquals("Assalam-o-Alaikum Ali, aap ka baqi udhaar Rs 500 hai. Meharbani farma kar clear kar dein. Shukriya.", text)
    }
}
```

- [ ] **Step 2: Run the tests and verify they fail**

Run: `.\gradlew.bat testDebugUnitTest --tests "pk.khidmat.gharkarobar.ui.karobar.KarobarViewModelTest" --tests "pk.khidmat.gharkarobar.ui.karobar.ReminderMessageTest"`  
Expected: FAIL — `KarobarViewModel` and `ReminderMessageBuilder` are unresolved.

- [ ] **Step 3: Implement KarobarViewModel, reminder builder, and screens**

`refresh()` loads today's summary, customers, accounts, expense categories, and filtered transactions. `selectCustomer` loads that customer's ledger from `KarobarRepository.customerLedger`; clear it when the sheet closes. After every write call `refresh()`; if a customer is selected, reload their balance and ledger too.

Implement the screens and forms described above and replace the Karobar placeholders in `MainShell`. Do not render an "expenses" line as profit or loss. In the customer card, positive and negative balances must be visually distinct and labeled in words, not only by sign or color. The WhatsApp button is a share-sheet action; do not add a WhatsApp SDK, contact picker, or SMS/phone permission.

- [ ] **Step 4: Run tests and build, then commit**

Run: `.\gradlew.bat testDebugUnitTest --tests "pk.khidmat.gharkarobar.ui.karobar.KarobarViewModelTest" --tests "pk.khidmat.gharkarobar.ui.karobar.ReminderMessageTest"`  
Expected: PASS.  
Run: `.\gradlew.bat assembleDebug`  
Expected: BUILD SUCCESSFUL.

```bash
git add app/src/main/java/pk/khidmat/gharkarobar/ui/karobar app/src/main/java/pk/khidmat/gharkarobar/ui/shell
git add app/src/test/java/pk/khidmat/gharkarobar/ui/karobar
git commit -m "add Karobar customers, udhaar ledger, payments, and reminder sharing"
```

---

### Task 13: Cross-book transfer UI and monthly reports

**Files:**
- Create: `app/src/main/java/pk/khidmat/gharkarobar/ui/transfer/CrossBookTransferViewModel.kt`, `TransferSheet.kt`
- Create: `app/src/main/java/pk/khidmat/gharkarobar/ui/reports/ReportsViewModel.kt`, `ReportsScreen.kt`
- Modify: `app/src/main/java/pk/khidmat/gharkarobar/ui/shell/MainShell.kt`, `GharHomeScreen.kt`, `KarobarHomeScreen.kt`, their ViewModels if a refresh hook is needed
- Test: `app/src/test/java/pk/khidmat/gharkarobar/ui/transfer/CrossBookTransferViewModelTest.kt`, `ui/reports/ReportsViewModelTest.kt`

**Interfaces:**
- Produces: `enum class TransferDirection { KAROBAR_TO_GHAR, GHAR_TO_KAROBAR }`.
- Produces: `data class TransferEditor(val groupId: String, val direction: TransferDirection, val amount: Money, val note: String?)`.
- Produces: `data class CrossBookTransferUiState(val loading: Boolean = true, val gharAccounts: List<AccountBalance> = emptyList(), val karobarAccounts: List<AccountBalance> = emptyList(), val editing: TransferEditor? = null, val error: UiTextKey? = null, val info: UiTextKey? = null)`.
- Produces: `class CrossBookTransferViewModel(ledger: LedgerRepository, clock: Clock = Clock.system(KARACHI)) : ViewModel()` with `state`, `fun load()`, `fun transfer(direction, fromAccountId, toAccountId, amount, note, atMillis = clock.millis())`, `fun beginEdit(editor: TransferEditor)`, `fun updateEditing(amount, note)`, `fun deleteEditing()`, `fun cancelEdit()`, `fun consumeMessage()`. The ViewModel validates direction against the accounts' books, calls `ledger.recordCrossBookTransfer`, reloads account balances on success, and maps `InsufficientAccountBalanceException → NOT_ENOUGH_IN_ACCOUNT` and `InvalidAmountException → INVALID_AMOUNT`. `updateEditing` calls `ledger.updateTransfer(groupId, amount, note)` and `deleteEditing` calls `ledger.deleteTransfer(groupId)`; both reload balances, clear `editing` on success, and never write a one-sided change.
- `TransferSheet`:
  - Direction choices use the product labels **“Karobar se ghar ke liye nikala”** (Karobar → Ghar) and **“Ghar se karobar mein lagaya”** (Ghar → Karobar), plus a short line saying this is a transfer, not income or expense.
  - Direction is available only when both books are enabled.
  - From-account list contains only accounts in the source book; to-account list only accounts in the destination book. Show the chosen source account's current balance and the resulting balance after the amount. Block Save when amount is zero, exceeds the source balance, or an account is not chosen; the repository repeats the checks.
  - On success show a confirmation and call `onTransferSaved`. `MainShell` must refresh both the Ghar and Karobar ViewModels after a saved, edited, or deleted transfer and whenever the user switches book or returns to a book's Home, so cached snapshots are never stale.
  - Hisaab rows whose `transferGroupId` is non-null expose Edit and Delete when a cross-book transfer is shown in either book. Edit opens the same sheet in edit mode prefilled with amount and note, plus a confirm Delete action. One call updates/deletes both linked rows through `CrossBookTransferViewModel`; the UI never edits a single side.
  - No profit, income, or expense label appears on either side of a transfer.
- Produces: `data class ReportsUiState(val book: BookType = BookType.GHAR, val month: YearMonth = YearMonth.now(KARACHI), val ghar: GharReport? = null, val karobar: KarobarReport? = null, val loading: Boolean = true, val error: UiTextKey? = null)`.
- Produces: `class ReportsViewModel(reports: ReportRepository, clock: Clock = Clock.system(KARACHI)) : ViewModel()` with `state`, `fun load(book: BookType, month: YearMonth = YearMonth.now(clock))`, `fun selectBook(book)`, `fun previousMonth()`, `fun nextMonth()`.
- Reports screen:
  - Month header with Previous/Next. Ghar tab shows Aamdani, Kharcha, and expense totals by category with category labels resolved from `nameKey`/custom name. Karobar tab shows Sales, Cash received, Expenses, and Udhaar baqi. These are the only totals; do not show a profit or “net profit” number.
  - Entry points: the Hisaab screens and More screens open reports for their current book. The shell route remembers which book opened reports.
  - Empty months show zeros and a calm “no entries this month” message, never a blank screen.

- [ ] **Step 1: Write the failing transfer tests**

```kotlin
@RunWith(RobolectricTestRunner::class)
class CrossBookTransferViewModelTest {
    @get:Rule val main = MainDispatcherRule()
    private lateinit var db: AppDatabase
    private lateinit var ledger: LedgerRepository
    private lateinit var reports: ReportRepository
    private lateinit var vm: CrossBookTransferViewModel
    private lateinit var gharAccount: String
    private lateinit var karobarAccount: String
    private val fixedClock = Clock.fixed(Instant.parse("2026-12-28T10:00:00Z"), KARACHI)

    @Before fun setUp() {
        db = DatabaseFactory.createInMemory(ApplicationProvider.getApplicationContext())
        ledger = LedgerRepository(db, clock = fixedClock)
        reports = ReportRepository(db, KarobarRepository(db, ledger, clock = fixedClock))
        runBlocking {
            gharAccount = ledger.createAccount(BookType.GHAR, "Ghar Cash", AccountKind.CASH, Money(100_000))
            karobarAccount = ledger.createAccount(BookType.KAROBAR, "Karobar Cash", AccountKind.CASH, Money(50_000))
        }
        vm = CrossBookTransferViewModel(ledger, fixedClock)
    }
    @After fun tearDown() { db.close() }

    @Test fun `karobar to ghar changes both balances but creates no income or expense`() = runTest(main.dispatcher) {
        vm.load(); advanceUntilIdle()
        vm.transfer(TransferDirection.KAROBAR_TO_GHAR, karobarAccount, gharAccount, Money(20_000), "Ghar ke liye")
        advanceUntilIdle()

        assertEquals(Money(120_000), ledger.accountBalances(BookType.GHAR).single().balance)
        assertEquals(Money(30_000), ledger.accountBalances(BookType.KAROBAR).single().balance)
        assertEquals(Money(0), reports.gharMonth(YearMonth.of(2026, 12)).income)
        assertEquals(Money(0), reports.gharMonth(YearMonth.of(2026, 12)).expenses)
        val rows = ledger.transactions(BookType.GHAR) + ledger.transactions(BookType.KAROBAR)
        assertEquals(2, rows.size)
        assertEquals(1, rows.mapNotNull { it.transferGroupId }.distinct().size)
        assertNull(vm.state.value.error)
    }

    @Test fun `transfer above source balance is rejected without partial writes`() = runTest(main.dispatcher) {
        vm.load(); advanceUntilIdle()
        vm.transfer(TransferDirection.GHAR_TO_KAROBAR, gharAccount, karobarAccount, Money(100_001), null)
        advanceUntilIdle()

        assertEquals(UiTextKey.NOT_ENOUGH_IN_ACCOUNT, vm.state.value.error)
        assertEquals(Money(100_000), ledger.accountBalances(BookType.GHAR).single().balance)
        assertEquals(Money(50_000), ledger.accountBalances(BookType.KAROBAR).single().balance)
        assertTrue(ledger.transactions(BookType.GHAR).isEmpty())
        assertTrue(ledger.transactions(BookType.KAROBAR).isEmpty())
    }

    @Test fun `editing and deleting a transfer changes both linked rows`() = runTest(main.dispatcher) {
        vm.load(); advanceUntilIdle()
        vm.transfer(TransferDirection.KAROBAR_TO_GHAR, karobarAccount, gharAccount, Money(20_000), "Ghar ke liye")
        advanceUntilIdle()
        val groupId = ledger.transactions(BookType.GHAR).single().transferGroupId!!
        vm.beginEdit(TransferEditor(groupId, TransferDirection.KAROBAR_TO_GHAR, Money(20_000), "Ghar ke liye"))
        vm.updateEditing(Money(25_000), "Updated")
        advanceUntilIdle()
        assertEquals(Money(125_000), ledger.accountBalances(BookType.GHAR).single().balance)
        assertEquals(Money(25_000), ledger.accountBalances(BookType.KAROBAR).single().balance)
        assertEquals(setOf(25_000L), (ledger.transactions(BookType.GHAR) + ledger.transactions(BookType.KAROBAR)).map { it.amountPaisa }.toSet())

        vm.beginEdit(TransferEditor(groupId, TransferDirection.KAROBAR_TO_GHAR, Money(25_000), "Updated"))
        vm.deleteEditing()
        advanceUntilIdle()
        assertEquals(Money(100_000), ledger.accountBalances(BookType.GHAR).single().balance)
        assertEquals(Money(50_000), ledger.accountBalances(BookType.KAROBAR).single().balance)
        assertTrue(ledger.transactions(BookType.GHAR).isEmpty())
        assertTrue(ledger.transactions(BookType.KAROBAR).isEmpty())
        assertNull(vm.state.value.error)
    }
}
```

- [ ] **Step 2: Write the failing reports ViewModel test**

```kotlin
@RunWith(RobolectricTestRunner::class)
class ReportsViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    @Test fun `loads the current month and moves to the previous month`() = runTest(main.dispatcher) {
        val db = DatabaseFactory.createInMemory(ApplicationProvider.getApplicationContext())
        val fixed = Clock.fixed(Instant.parse("2026-12-28T10:00:00Z"), KARACHI)
        val ledger = LedgerRepository(db, clock = fixed)
        val ghar = GharRepository(db, ledger, clock = fixed)
        val karobar = KarobarRepository(db, ledger, clock = fixed)
        val cash = ledger.createAccount(BookType.GHAR, "Cash", AccountKind.CASH, Money(0))
        ghar.recordIncome(cash, Money(25_000), atMillis = fixed.millis())
        val vm = ReportsViewModel(ReportRepository(db, karobar), fixed)

        vm.load(BookType.GHAR); advanceUntilIdle()
        assertEquals(YearMonth.of(2026, 12), vm.state.value.month)
        assertEquals(Money(25_000), vm.state.value.ghar?.income)

        vm.previousMonth(); advanceUntilIdle()
        assertEquals(YearMonth.of(2026, 11), vm.state.value.month)
        assertEquals(Money(0), vm.state.value.ghar?.income)
        db.close()
    }
}
```

- [ ] **Step 3: Run the tests and verify they fail**

Run: `.\gradlew.bat testDebugUnitTest --tests "pk.khidmat.gharkarobar.ui.transfer.CrossBookTransferViewModelTest" --tests "pk.khidmat.gharkarobar.ui.reports.ReportsViewModelTest"`  
Expected: FAIL — the ViewModels and transfer sheet are unresolved.

- [ ] **Step 4: Implement the transfer sheet, reports, and shell refresh wiring**

Build `CrossBookTransferViewModel` using the same launch/refresh/typed-error pattern as Tasks 11–12. Build `TransferSheet` as a modal bottom sheet opened from the `+` action in both books when `mode == BOTH`. After a successful transfer, clear the form, show success, and call the shell callback that refreshes both workspace ViewModels.

Implement `ReportsViewModel` with `YearMonth.minusMonths(1)` / `plusMonths(1)` and reload from `ReportRepository` on each change. Do not allow the next button past the current Karachi month. Build `ReportsScreen` with a segmented Ghar/Karobar selector only when both books exist; when opened from a single-book app, show only that book's report.

Wire `MainShell` so it owns or shares the Ghar, Karobar, transfer, and reports ViewModels through the `AppContainer`; pass a refresh callback to all three workspace screens. When a book tab regains focus, call `refresh()` once.

- [ ] **Step 5: Run tests and build, then commit**

Run: `.\gradlew.bat testDebugUnitTest --tests "pk.khidmat.gharkarobar.ui.transfer.CrossBookTransferViewModelTest" --tests "pk.khidmat.gharkarobar.ui.reports.ReportsViewModelTest"`  
Expected: PASS.  
Run: `.\gradlew.bat assembleDebug`  
Expected: BUILD SUCCESSFUL.

```bash
git add app/src/main/java/pk/khidmat/gharkarobar/ui/transfer app/src/main/java/pk/khidmat/gharkarobar/ui/reports app/src/main/java/pk/khidmat/gharkarobar/ui/shell app/src/main/java/pk/khidmat/gharkarobar/ui/ghar app/src/main/java/pk/khidmat/gharkarobar/ui/karobar
git add app/src/test/java/pk/khidmat/gharkarobar/ui/transfer app/src/test/java/pk/khidmat/gharkarobar/ui/reports
git commit -m "add cross-book transfer flow and monthly reports"
```

---

### Task 14: More screens — language, mode, categories, family, and privacy

**Files:**
- Create: `app/src/main/java/pk/khidmat/gharkarobar/ui/more/MoreViewModel.kt`, `MoreScreen.kt`, `AccountsScreen.kt`, `CategoriesScreen.kt`, `FamilyScreen.kt`, `PrivacyScreen.kt`
- Modify: `app/src/main/java/pk/khidmat/gharkarobar/ui/shell/MainShell.kt`, `KhidmatApp.kt`, `MainActivity.kt`, `OnboardingScreen.kt` so the chosen language immediately changes the root theme and strings
- Test: `app/src/test/java/pk/khidmat/gharkarobar/ui/more/MoreViewModelTest.kt`

**Interfaces:**
- Produces: `data class MoreUiState(val settings: AppSettings = AppSettings(), val gharAccounts: List<AccountBalance> = emptyList(), val karobarAccounts: List<AccountBalance> = emptyList(), val gharExpenseCategories: List<CategoryEntity> = emptyList(), val gharIncomeCategories: List<CategoryEntity> = emptyList(), val karobarExpenseCategories: List<CategoryEntity> = emptyList(), val familyMembers: List<ContactEntity> = emptyList(), val error: UiTextKey? = null, val info: UiTextKey? = null)`.
- Produces: `class MoreViewModel(settings: SettingsRepository, taxonomy: TaxonomyRepository, ledger: LedgerRepository) : ViewModel()` with `state`, `fun start()`, `fun refreshTaxonomy()`, `fun refreshAccounts()`, `fun setLanguage(language)`, `fun setMode(mode)`, `fun addAccount(book, name, kind, openingBalance)`, `fun addCategory(book, kind, name, iconKey = "other")`, `fun renameCategory(id, name)`, `fun archiveCategory(id)`, `fun addFamilyMember(name)`, `fun renameContact(id, name, phone)`, `fun archiveContact(id)`, `fun consumeMessage()`.
- Validation/mapping: blank names → `NAME_REQUIRED`; negative opening balance → `INVALID_AMOUNT`; `SystemItemException` → `SYSTEM_ITEM_LOCKED`; `ItemInUseException` → `ITEM_IN_USE`; any other failure → `SOMETHING_WENT_WRONG`. Custom category/system category display follows Task 9. Only custom categories and active family members show edit/archive controls in the UI; system category rows are read-only. `addAccount` creates an account in the chosen book with its opening balance and refreshes both account lists; accounts are never deleted.
- More screen for both books contains:
  - Language: Urdu / Roman Urdu / English. Changing language updates settings and the whole app immediately without restart; the current screen stays open.
  - Mode: Ghar / Karobar / Dono. Changing mode never deletes data. Show a plain note that the hidden book's data stays on the phone and returns when the mode is changed back. If the active book is hidden, the shell moves to the remaining book's home.
  - Accounts: opens the Accounts screen for the current mode's books.
  - Categories and, for Ghar, Family members.
  - Privacy & About.
  - The Backup and App PIN rows are added by Tasks 17 and 18; leave clear insertion points now, not dead buttons.
- Accounts screen: lists accounts grouped by book (only the books available in the current mode), showing name, kind label (Cash / Wallet / Bank), and current balance. “Naya account” opens a form with book (Ghar/Karobar; fixed when single mode), name, kind chips, and opening balance (default `Rs 0`), then calls `addAccount`. Accounts start with the typed opening balance and cannot be deleted. No bank, wallet, OTP, or SMS integration is added; a wallet account is only a typed label.
- Categories screen: add custom category with a short name and an icon chip; rename/archive custom categories; archive is blocked while any transaction uses it (show localized explanation). For Ghar show Expenses and Income sections; for Karobar show Business expenses.
- Family screen (Ghar only): add a name, edit name/optional phone, archive. No contacts permission is requested; text is typed manually. Archived members disappear from pickers but remain on old entries.
- Privacy screen must state these facts plainly in all three languages, with no legal jargon:
  1. Your data stays on this phone unless you turn on Google Drive backup.
  2. No ads, no sale of data, no bank/wallet linking, no OTP, and no SMS, contacts, or location access.
  3. The app contains no analytics, advertising, or crash-reporting SDK.
  4. No network call is made until Google Drive backup is enabled.
  5. Google Drive backup is protected by your Google account; it is not end-to-end encrypted by this app.
  6. A forgotten manual backup password cannot be recovered.
- Add `BuildConfig.VERSION_NAME` and a simple human-readable version row on Privacy & About. No license or attribution text is required beyond the bundled font OFL file in assets.

- [ ] **Step 1: Write the failing MoreViewModel tests**

```kotlin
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
                produceFile = { tempFolder.newFile("settings.preferences_pb") }
            )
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
}
```

- [ ] **Step 2: Run the test and verify it fails**

Run: `.\gradlew.bat testDebugUnitTest --tests "pk.khidmat.gharkarobar.ui.more.MoreViewModelTest"`  
Expected: FAIL — `MoreViewModel` is unresolved.

- [ ] **Step 3: Implement MoreViewModel and screens**

`start()` collects `settings.settings` into state and loads taxonomy. Category/family writes launch in `viewModelScope`, call the repository, reload taxonomy, and publish typed messages. `setMode` only writes settings. Do not delete or archive anything when mode changes.

`MainActivity` and `KhidmatApp` must derive the root `AppLanguage` from `SettingsRepository.settings` (after the container exists) and wrap the whole navigation tree in `KhidmatTheme(language)`. `OnboardingScreen` previews its draft language by wrapping itself in `KhidmatTheme(draft.language)` while onboarding is incomplete.

Implement the screens using `LocalStrings`. Use a simple two-step confirm dialog for archive actions. On the privacy screen use one short paragraph per numbered fact, not a wall of text. Do not add any permission or SDK.

- [ ] **Step 4: Run tests and build, then commit**

Run: `.\gradlew.bat testDebugUnitTest --tests "pk.khidmat.gharkarobar.ui.more.MoreViewModelTest"`  
Expected: PASS.  
Run: `.\gradlew.bat assembleDebug`  
Expected: BUILD SUCCESSFUL.

```bash
git add app/src/main/java/pk/khidmat/gharkarobar/ui/more app/src/main/java/pk/khidmat/gharkarobar/ui/shell app/src/main/java/pk/khidmat/gharkarobar/ui/onboarding app/src/main/java/pk/khidmat/gharkarobar/KhidmatApp.kt app/src/main/java/pk/khidmat/gharkarobar/MainActivity.kt
git add app/src/test/java/pk/khidmat/gharkarobar/ui/more
git commit -m "add language, mode, category, family, and privacy screens"
```

---

### Task 15: Backup archive, manual encryption, and atomic restore

**Files:**
- Create: `app/src/main/java/pk/khidmat/gharkarobar/data/backup/BackupModels.kt`, `BackupCodec.kt`, `BackupErrors.kt`, `ManualBackupCipher.kt`, `BackupRepository.kt`
- Modify: `app/src/main/java/pk/khidmat/gharkarobar/data/local/Daos.kt` (add `getAll()` / `deleteAll()` methods), `app/src/main/java/pk/khidmat/gharkarobar/AppContainer.kt` (expose `backup`)
- Test: `app/src/test/java/pk/khidmat/gharkarobar/data/backup/ManualBackupCipherTest.kt`, `BackupCodecTest.kt`, `BackupRepositoryTest.kt`

**Interfaces:**
- Produces serializable models in `data/backup/BackupModels.kt`:
  - `@Serializable data class BackupPayload(val schemaVersion: Int = 1, val accounts: List<AccountBackup>, val contacts: List<ContactBackup>, val categories: List<CategoryBackup>, val transactions: List<TransactionBackup>, val reserves: List<ReserveBackup>, val reserveMovements: List<ReserveMovementBackup>, val preferences: BackupPreferences)`.
  - Each `*Backup` mirrors the Room entity fields one-for-one, except `TransactionBackup` stores `receiptPhotoName: String?` instead of an absolute path and all enums are stored by name.
  - `@Serializable data class BackupPreferences(val languageTag: String, val mode: String?)`.
  - `@Serializable data class BackupPhotoMeta(val name: String, val sha256: String, val sizeBytes: Long)`.
  - `@Serializable data class BackupManifest(val schemaVersion: Int, val exportedAtEpochMillis: Long, val dataSha256: String, val photos: List<BackupPhotoMeta>)`.
  - `data class BackupSnapshot(val payload: BackupPayload, val photos: Map<String, ByteArray>)`.
- Produces exceptions in `BackupErrors.kt`: `open class BackupException(cause: Throwable? = null) : Exception(cause)`, `class InvalidBackupException`, `class UnsupportedBackupVersionException`, `class BackupAuthenticationException`, `class WeakBackupPasswordException`.
- Produces: `object BackupCodec` with `fun encode(snapshot: BackupSnapshot): ByteArray` and `fun decode(bytes: ByteArray): BackupSnapshot`.
  - ZIP entries are exactly `manifest.json`, `data.json`, and `photos/<name>`.
  - `data.json` is UTF-8 JSON of `BackupPayload`; `manifest.json` is UTF-8 JSON of `BackupManifest`. `dataSha256` is lowercase hex SHA-256 of the exact `data.json` bytes; each photo's SHA-256 covers its exact bytes.
  - Only schema version 1 is accepted. ZIP entries must be exactly `manifest.json`, `data.json`, or `photos/<photoName>`. Reject missing/duplicate entries, photo names containing `/`, `\`, or `..`, photos larger than 20 MB, archives larger than 200 MB uncompressed, photo count mismatch, size/hash mismatch, unsupported versions, malformed JSON, or a payload referencing a photo that is not listed. Every rejection throws a `BackupException`; never return a partially decoded snapshot.
  - `encode` uses `ZipOutputStream` with deterministic entry order (manifest, data, photos sorted by name); `decode` reads fully into memory and validates before returning.
- Produces: `object ManualBackupCipher` with `fun encrypt(archive: ByteArray, password: CharArray): ByteArray` and `fun decrypt(file: ByteArray, password: CharArray): ByteArray`.
  - Password must be at least 8 characters, else `WeakBackupPasswordException`.
  - File layout: magic bytes `GKBK`, one version byte `1`, 4-byte big-endian PBKDF2 iteration count, 16-byte random salt, then `AesGcmBox.encrypt(key, archive, aad = header)` where header is the preceding bytes and key is PBKDF2-HMAC-SHA256(password, salt, iterations, 256 bits).
  - Use 210,000 iterations for new files; on decrypt accept only 100,000–1,000,000. Wrong password or tampering throws `BackupAuthenticationException`; bad magic/version/length throws `InvalidBackupException`. Both methods clear the caller's password array in a `finally` block.
- Produces: `class BackupRepository(db: AppDatabase, settings: SettingsRepository, secretStore: SecretStore, filesDir: File, newId: () -> String = { UUID.randomUUID().toString() }, clock: Clock = Clock.system(KARACHI))` with:
  - `suspend fun exportSnapshot(): BackupSnapshot` — reads all six tables, maps `receiptPhotoPath` to `receiptPhotoName`, embeds existing photo bytes, rejects missing referenced photo files with `InvalidBackupException` so a backup is never silently incomplete, and reads current language/mode.
  - `suspend fun exportArchive(): ByteArray` — `BackupCodec.encode(exportSnapshot())`.
  - `suspend fun exportEncrypted(password: CharArray): ByteArray` — `ManualBackupCipher.encrypt(exportArchive(), password)`.
  - `suspend fun restoreArchive(bytes: ByteArray)` — decode and validate first; write an encrypted pre-restore safety snapshot; stage photos; replace all tables in one `db.withTransaction` and commit; then apply only restored language/mode with `settings.restoreUserPreferences`. If applying preferences fails after the DB commit, keep the restored ledger and report the failure.
  - `suspend fun restoreEncrypted(file: ByteArray, password: CharArray)` — decrypt/validate first, then `restoreArchive`.
  - `fun safetySnapshotFiles(): List<File>` — newest first from `filesDir/safety/pre-restore-*.gksafety`. Keep the newest 3.
- Restore atomicity rules:
  - A decrypt/decode/validation error must leave the live database, live photos, and safety snapshots untouched.
  - Before touching live data, export the current state to `filesDir/safety/pre-restore-<epochMillis>.gksafety` using `BackupCodec.encode` and `secretStore.encryptLocal`. If that snapshot cannot be written, abort.
  - Stage restored photos under `filesDir/receipts/restored-<newId>/<photoName>` before the DB transaction and remap transaction photo paths to those staged files. If staging fails, delete the staged directory and abort.
  - In one Room transaction delete children before parents (`reserve_movements`, `transactions`, `reserves`, `categories`, `contacts`, `accounts`) and insert parents before children. Any exception rolls back Room, deletes staged files, and rethrows.
  - Do not restore backup linkage, last-backup timestamps, or any PIN data: those are not in the archive.
  - Receipt photos in the archive are trusted bytes only after hash/size validation; file names come from the validated manifest, never from a transaction-supplied path.

- [ ] **Step 1: Write the failing manual cipher tests**

```kotlin
class ManualBackupCipherTest {
    private val archive = "fake archive bytes".toByteArray()

    @Test fun `round trip works and clears the caller password`() {
        val password = "correct horse".toCharArray()
        val encrypted = ManualBackupCipher.encrypt(archive, password)
        assertTrue(password.all { it == '\u0000' })
        assertArrayEquals(archive, ManualBackupCipher.decrypt(encrypted, "correct horse".toCharArray()))
    }

    @Test fun `short password is rejected`() {
        assertThrows(WeakBackupPasswordException::class.java) {
            ManualBackupCipher.encrypt(archive, "short".toCharArray())
        }
    }

    @Test fun `wrong password fails cleanly`() {
        val encrypted = ManualBackupCipher.encrypt(archive, "correct horse".toCharArray())
        assertThrows(BackupAuthenticationException::class.java) {
            ManualBackupCipher.decrypt(encrypted, "wrong horse".toCharArray())
        }
    }

    @Test fun `tampered ciphertext and header are rejected`() {
        val encrypted = ManualBackupCipher.encrypt(archive, "correct horse".toCharArray())
        val tampered = encrypted.copyOf().also { it[it.lastIndex] = (it.last() + 1).toByte() }
        assertThrows(BackupAuthenticationException::class.java) {
            ManualBackupCipher.decrypt(tampered, "correct horse".toCharArray())
        }
        val badMagic = encrypted.copyOf().also { it[0] = 'X'.code.toByte() }
        assertThrows(InvalidBackupException::class.java) {
            ManualBackupCipher.decrypt(badMagic, "correct horse".toCharArray())
        }
    }
}
```

- [ ] **Step 2: Write the failing codec and repository tests**

`BackupCodecTest` must prove:
- decoding an encoded snapshot preserves every payload field and every photo's bytes (compare the `BackupPayload` directly and photo bytes with `assertArrayEquals`; do not rely on data-class `Map<String, ByteArray>` equality) for a payload with one account, one transaction with a photo name, preferences, and a photo.
- flipping a byte inside `data.json` while leaving the ZIP readable or using a zip with a mismatched `dataSha256` throws `InvalidBackupException`.
- truncated bytes, a manifest listing an extra photo, a photo whose bytes do not match its hash, and a `../evil` name all throw `BackupException`.

`BackupRepositoryTest` must use in-memory Room plus a `TestSecretStore` implemented with `AesGcmBox` and a fixed `SecretKeySpec`. It must prove:
- Exporting, then restoring into a fresh in-memory DB and a fresh `TemporaryFolder` files root, restores accounts, transactions, reserves, contacts, categories, language, and mode; the transaction's receipt photo exists at its new path with identical bytes.
- Restoring writes exactly one `pre-restore-*.gksafety` file into the target files root; decrypting it with `secretStore.decryptLocal` yields a valid archive of the old state.
- A valid backup with one ciphertext byte flipped throws `BackupAuthenticationException`; the target DB's account balances and transaction count are unchanged, and `safetySnapshotFiles()` is still empty.
- A valid restore replaces all previous rows: an account that existed only in the target DB is gone afterward.
- Exporting when a referenced photo file is missing throws `InvalidBackupException` instead of producing an incomplete backup.

- [ ] **Step 3: Run the tests and verify they fail**

Run: `.\gradlew.bat testDebugUnitTest --tests "pk.khidmat.gharkarobar.data.backup.*"`  
Expected: FAIL — the backup classes are unresolved.

- [ ] **Step 4: Implement the backup models, codec, cipher, and repository**

Implement in this order: models and errors, codec, cipher, repository. Use `java.util.zip.ZipOutputStream`/`ZipInputStream` or `ZipFile` over a byte array; for deterministic encode set each entry's time to a constant. Compute hashes with `MessageDigest.getInstance("SHA-256")` and compare with `MessageDigest.isEqual` on decoded hex bytes. For PBKDF2 use `SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")` and `PBEKeySpec`. Clear temporary password/key material where practical. All filesystem writes use `filesDir` subdirectories created with `mkdirs()`; validate every photo name before constructing a `File`.

Use `db.withTransaction { ... }` and the new DAO `getAll()`/`deleteAll()` methods. Restore must delete in child-before-parent order and insert in parent-before-child order. If `settings.restoreUserPreferences` throws after the DB commit, do not delete the restored data; report the failure but the restored ledger remains valid. Add `val backup: BackupRepository` to `AppContainer`, built from the container's `db`, `settings`, `secretStore`, and `context.filesDir`; Task 16 and Task 17 reuse this same instance.

- [ ] **Step 5: Run tests and commit**

Run: `.\gradlew.bat testDebugUnitTest --tests "pk.khidmat.gharkarobar.data.backup.*"`  
Expected: PASS.

```bash
git add app/src/main/java/pk/khidmat/gharkarobar/data/backup app/src/main/java/pk/khidmat/gharkarobar/data/local/Daos.kt app/src/main/java/pk/khidmat/gharkarobar/AppContainer.kt
git add app/src/test/java/pk/khidmat/gharkarobar/data/backup
git commit -m "add validated backup archive, manual encryption, and atomic restore"
```

---

### Task 16: Google Drive backup core and daily auto-backup

**Files:**
- Create: `app/src/main/java/pk/khidmat/gharkarobar/data/drive/DriveModels.kt`, `GoogleDriveAuth.kt`, `GoogleDriveApiStore.kt`, `DriveBackupRepository.kt`, `DriveAutoBackupCoordinator.kt`, `DriveBackupWorker.kt`, `BackupScheduler.kt`
- Modify: `app/src/main/java/pk/khidmat/gharkarobar/AppContainer.kt`, `KhidmatApp.kt`, `app/src/main/AndroidManifest.xml`
- Test: `app/src/test/java/pk/khidmat/gharkarobar/data/drive/DriveBackupRepositoryTest.kt`, `DriveAutoBackupCoordinatorTest.kt`
- Test helpers: `app/src/test/java/pk/khidmat/gharkarobar/testing/TestSecretStore.kt`, `MutableClock.kt`, `FakeDriveStore.kt`

**Interfaces:**
- Produces: `data class DriveSession(val email: String, val accessToken: String)`.
- Produces: `interface GoogleDriveAuth` with `suspend fun silent(email: String): DriveSession`, `fun authorizationRequest(context: Context): IntentSenderRequest`, and `suspend fun completeAuthorization(resultIntent: Intent?): DriveSession?`.
  - `authorizationRequest` requests only `https://www.googleapis.com/auth/drive.appdata` and `https://www.googleapis.com/auth/userinfo.email` through `AuthorizationClient` from Google Play Services Auth.
  - `completeAuthorization` reads `AuthorizationResult.fromIntent(resultIntent)`. If there is no token or an error, return null. Otherwise fetch the email once from `https://www.googleapis.com/oauth2/v3/userinfo` with the bearer token and return `DriveSession(email, token)`; this is the only userinfo call and happens only after consent.
  - `silent(email)` uses the **account-name String overload** of `GoogleAuthUtil.getToken` with `"oauth2:<both scopes>"` and the stored email. It must not enumerate device accounts and the app must not declare `GET_ACCOUNTS`. Catch `UserRecoverableAuthException` and other `GoogleAuthException` as `DriveAuthRequiredException`; network failures as `IOException`.
  - No code path calls `authorizationRequest`, `completeAuthorization`, or `silent` before the user explicitly turns on Drive backup or taps a Drive restore/backup action. No eager token fetch in `AppContainer`.
- Produces exceptions: `open class DriveBackupException(cause: Throwable? = null) : Exception(cause)`, `class DriveAuthRequiredException`, `class WrongGoogleAccountException`.
- Produces: `data class DriveBackupFile(val id: String, val name: String, val createdAtEpochMillis: Long, val sizeBytes: Long, val appProperties: Map<String, String>)` and `interface DriveBackupStore` with `suspend fun list(accessToken: String): List<DriveBackupFile>`, `suspend fun upload(accessToken: String, name: String, bytes: ByteArray, appProperties: Map<String, String>): DriveBackupFile`, `suspend fun download(accessToken: String, fileId: String): ByteArray`, `suspend fun delete(accessToken: String, fileId: String)`.
  - `GoogleDriveApiStore` implements this with the Drive v3 REST client inside `appDataFolder`: list only files with `'appDataFolder' in parents and trashed = false`, paging until `nextPageToken` is null; upload sets parents `appDataFolder` and app properties `schemaVersion=1`, `entryCount`, `exportedAtEpochMillis`; download returns bytes; delete removes the file. All calls run on `Dispatchers.IO`. It must never use any folder outside `appDataFolder`.
- Produces: `data class DriveBackupInfo(val fileId: String, val name: String, val epochMillis: Long, val sizeBytes: Long, val entryCount: Int)`.
- Produces: `class DriveBackupRepository(settings: SettingsRepository, backup: BackupRepository, store: DriveBackupStore, clock: Clock = Clock.system(KARACHI))` with:
  - `constant BACKUP_PREFIX = "khidmat-backup-"`, `BACKUP_SUFFIX = ".gkar"`, `MAX_BACKUPS = 3`.
  - `suspend fun link(session: DriveSession)` — verifies the token by listing app-data files, then `settings.enableBackup(session.email)`. **Does not upload.**
  - `suspend fun unlink()` — `settings.disableBackup()`. Remote files are left untouched.
  - `suspend fun backupNow(session: DriveSession): DriveBackupInfo` — requires `settings.backupEnabled && backupAccountEmail == session.email`, otherwise throws `WrongGoogleAccountException` before any store call. Takes `backup.exportSnapshot()`, encodes it with `BackupCodec.encode`, uploads as `khidmat-backup-<clock.millis()>.gkar` with app properties (`schemaVersion`, `entryCount` = accounts + contacts + categories + transactions + reserves + movements + photos, `exportedAtEpochMillis`), records success with `settings.recordBackupSuccess(uploadTimestamp)`, then lists own files and deletes all but the 3 newest by parsed filename timestamp. A prune failure after a successful upload must not mark that upload failed; the next backup lists and prunes again. An upload/export failure records `recordBackupFailure(clock.millis())` and rethrows.
  - `suspend fun backups(session: DriveSession): List<DriveBackupInfo>` — requires a linked matching session; returns only names matching the prefix/suffix, newest first, parsing the epoch from the filename and `entryCount` from app properties (default 0 if absent).
  - `suspend fun restore(session: DriveSession, fileId: String)` — requires linked matching session; downloads bytes and calls `backup.restoreArchive(bytes)`. It must not call `link` or `backupNow` first.
  - `suspend fun deleteAllBackups(session: DriveSession): Int` — requires linked matching session; lists own files matching the prefix/suffix and deletes each, returning the count deleted. Leaves `backupEnabled`, the email, and last-backup timestamps untouched. Unrelated files are never deleted. A delete failure rethrows after earlier deletes; the next call lists again and deletes what remains.
- Produces: `sealed interface AutoBackupOutcome { data object Disabled; data object Success; data object AuthRequired; data object RetryLater; data object Failed }` and `class DriveAutoBackupCoordinator(settings, drive: DriveBackupRepository, auth: GoogleDriveAuth, clock)` with `suspend fun run(): AutoBackupOutcome`.
  - `run()` reads settings first. If backup is disabled or no email is stored, return `Disabled` without calling auth or Drive.
  - On `auth.silent(email)` success, call `drive.backupNow(session)` and return `Success`; `IOException` while obtaining a token or uploading → `RetryLater`; `DriveAuthRequiredException` → record backup failure and return `AuthRequired`; any other failure → record failure if not already recorded and return `Failed`.
- Produces: `interface BackupScheduler { fun schedule(); fun cancel() }` and `class WorkManagerBackupScheduler(context: Context) : BackupScheduler`. It enqueues unique periodic work named `"drive-backup"` for `DriveBackupWorker` every 24 hours with constraints `UNMETERED` + `requiresCharging = true`, backoff `EXPONENTIAL` 30 minutes, and `ExistingPeriodicWorkPolicy.UPDATE`. `cancel()` removes that unique work.
- Produces: `class DriveBackupWorker(appContext, params) : CoroutineWorker` that obtains `KhidmatApp.container.autoBackup`, calls `run()`, and returns `success` for `Disabled`/`Success`, `failure` for `AuthRequired`/`Failed`, and `retry` for `RetryLater`. It performs no work when disabled.
- `AppContainer` exposes `googleDriveAuth`, `googleDriveStore`, `driveBackup`, `autoBackup`, and `backupScheduler`, constructed without network or auth calls. Manifest adds only `android.permission.INTERNET` for these features; do not add `GET_ACCOUNTS`, `USE_CREDENTIALS`, contacts, SMS, or location permissions. Scheduling occurs only when the user turns backup on; if the app starts with backup already enabled, schedule the existing unique work again idempotently.

- [ ] **Step 1: Create the deterministic test helpers**

`MutableClock` extends `java.time.Clock` with a mutable `nowMillis`. `TestSecretStore` implements `SecretStore` using `AesGcmBox` and a fixed 32-byte `SecretKeySpec`. `testSettingsRepository(tempFolder)` builds a `SettingsRepository` over a temporary file with an `UnconfinedTestDispatcher` scope. `FakeDriveStore` keeps an in-memory list of file metadata plus bytes, parses the epoch from the filename for `createdAtEpochMillis`, and records `uploadCount`; it can be told to throw `IOException` on upload/download/delete and can seed files. All Drive tests use these helpers; no test touches real Google services.

- [ ] **Step 2: Write the failing Drive repository and coordinator tests**

`DriveBackupRepositoryTest` must prove:
- `link` lists files but does not upload; settings become enabled with the session email.
- Four timed `backupNow` calls result in exactly three files remaining, with the oldest deleted; returned info has the parsed epoch and non-zero entry count; last successful backup time equals the newest upload time.
- `backupNow` with a different email throws `WrongGoogleAccountException` and causes no store calls.
- After one success, an upload failure records the failure attempt while leaving the previous `lastBackupAtEpochMillis` intact.
- `backups` ignores unrelated files and sorts newest first.
- `restore` downloads the chosen archive and replaces the DB; it does not call upload, and the restored DB contains the archived account while backup linkage remains enabled.
- `deleteAllBackups` removes all matching remote files and leaves backup linked, enabled, and scheduled; unrelated files remain.

```kotlin
@RunWith(RobolectricTestRunner::class)
class DriveBackupRepositoryTest {
    @get:Rule val tempFolder = TemporaryFolder()

    @Test fun `four backups keep the newest three and linked account stays`() = runTest {
        val db = DatabaseFactory.createInMemory(ApplicationProvider.getApplicationContext())
        val settings = testSettingsRepository(tempFolder)
        settings.completeOnboarding(AppLanguage.ENGLISH, UserMode.BOTH)
        val clock = MutableClock(1_800_000_000_000L)
        val ledger = LedgerRepository(db, clock = clock)
        ledger.createAccount(BookType.GHAR, "Cash", AccountKind.CASH, Money(10_000))
        val backup = BackupRepository(db, settings, TestSecretStore(), tempFolder.newFolder("files"), clock = clock)
        val store = FakeDriveStore()
        val repo = DriveBackupRepository(settings, backup, store, clock)
        val session = DriveSession("ali@example.com", "token")

        repo.link(session)
        assertEquals(0, store.uploadCount)
        assertTrue(settings.settings.first().backupEnabled)

        repeat(4) {
            clock.nowMillis += 1_000
            repo.backupNow(session)
        }

        assertEquals(3, store.files.size)
        assertEquals(listOf("ali@example.com"), listOf(settings.settings.first().backupAccountEmail))
        assertEquals(clock.nowMillis, settings.settings.first().lastBackupAtEpochMillis)
        assertEquals(3, repo.backups(session).size)
        assertEquals(clock.nowMillis, repo.backups(session).first().epochMillis)
        assertTrue(repo.backups(session).first().entryCount > 0)

        val wrong = DriveSession("other@example.com", "token")
        assertThrows(WrongGoogleAccountException::class.java) { runBlocking { repo.backupNow(wrong) } }
        assertEquals(3, store.files.size)

        assertEquals(3, repo.deleteAllBackups(session))
        assertTrue(store.files.isEmpty())
        assertTrue(settings.settings.first().backupEnabled)
        assertEquals("ali@example.com", settings.settings.first().backupAccountEmail)
        db.close()
    }
}
```

`DriveAutoBackupCoordinatorTest` must prove:
- Disabled settings → `Disabled`, with zero auth and store calls.
- `DriveAuthRequiredException` from silent auth → `AuthRequired`, attempt time recorded, upload not called.
- Linked enabled settings + successful silent auth → `Success`, one upload, and latest work remains.
- `IOException` from upload → `RetryLater`.

- [ ] **Step 3: Run the tests and verify they fail**

Run: `.\gradlew.bat testDebugUnitTest --tests "pk.khidmat.gharkarobar.data.drive.*"`  
Expected: FAIL — the Drive classes are unresolved.

- [ ] **Step 4: Implement auth, Drive store, repository, coordinator, worker, and scheduler**

Use `AuthorizationClient`/`AuthorizationResult` and the Drive v3 Java client with `AndroidHttp.newCompatibleTransport()`, `GsonFactory.getDefaultInstance()`, and a per-call `GoogleCredential().setAccessToken(accessToken)`. Build the Drive client only inside store methods after an access token exists. Handle paging on list. Treat HTTP 401 as `DriveAuthRequiredException` (so the UI can prompt and the worker can ask the user to open the app); other `IOException`s propagate.

Implement the repository and coordinator exactly as specified. Keep upload timestamps in filenames and sort by parsed epoch; never trust `createdTime` alone for ordering because server clocks can differ. After every successful upload, attempt pruning; swallow only prune failures and leave the success recorded. Register `DriveBackupWorker` in the manifest as a normal WorkManager worker (no exported receiver). Add only `INTERNET` to the manifest; verify the merged manifest in Task 20.

- [ ] **Step 5: Run tests and commit**

Run: `.\gradlew.bat testDebugUnitTest --tests "pk.khidmat.gharkarobar.data.drive.*"`  
Expected: PASS.

```bash
git add app/src/main/java/pk/khidmat/gharkarobar/data/drive app/src/main/java/pk/khidmat/gharkarobar/AppContainer.kt app/src/main/java/pk/khidmat/gharkarobar/KhidmatApp.kt app/src/main/AndroidManifest.xml
git add app/src/test/java/pk/khidmat/gharkarobar/testing app/src/test/java/pk/khidmat/gharkarobar/data/drive
git commit -m "add Google Drive backup core and daily auto-backup worker"
```

---

### Task 17: Backup settings, manual file sharing, and restore UI

**Files:**
- Create: `app/src/main/java/pk/khidmat/gharkarobar/ui/backup/BackupViewModel.kt`, `BackupScreen.kt`, `ManualBackupSection.kt`, `DriveBackupSection.kt`, `BackupNudgeViewModel.kt`, `BackupNudgeCard.kt`, `BackupNudgePolicy.kt`
- Modify: `app/src/main/java/pk/khidmat/gharkarobar/ui/more/MoreScreen.kt`, `app/src/main/java/pk/khidmat/gharkarobar/ui/shell/MainShell.kt`, `app/src/main/java/pk/khidmat/gharkarobar/ui/onboarding/OnboardingScreen.kt`, `app/src/main/java/pk/khidmat/gharkarobar/MainActivity.kt`, `app/src/main/res/xml/file_paths.xml`
- Test: `app/src/test/java/pk/khidmat/gharkarobar/ui/backup/BackupViewModelTest.kt`, `BackupNudgePolicyTest.kt`

**Interfaces:**
- Produces: `enum class BackupAuthAction { ENABLE_AND_BACKUP, BACKUP_NOW, LIST_FOR_RESTORE, DELETE_BACKUPS }`.
- Produces: `data class BackupUiState(val settings: AppSettings = AppSettings(), val backups: List<DriveBackupInfo> = emptyList(), val busy: Boolean = false, val error: UiTextKey? = null, val info: UiTextKey? = null, val needsGoogleAuth: BackupAuthAction? = null, val manualShareFile: File? = null, val dataReplaced: Boolean = false)`.
- Produces: `class BackupViewModel(settings, drive: DriveBackupRepository, backup: BackupRepository, auth: GoogleDriveAuth, scheduler: BackupScheduler, shareDir: File, clock: Clock = Clock.system(KARACHI), ioDispatcher: CoroutineDispatcher = Dispatchers.IO) : ViewModel()` with `state`, `fun start()`, `fun beginEnable()`, `fun beginRestoreFromDrive()`, `fun onAuthorized(session: DriveSession, action: BackupAuthAction)`, `fun onGoogleAuthLaunched()`, `fun onGoogleAuthCancelled()`, `fun requestBackupNow()`, `fun restoreBackup(fileId: String)`, `fun unlink()`, `fun deleteAllBackups()`, `fun exportManual(password: CharArray, confirm: CharArray)`, `fun restoreManual(fileBytes: ByteArray, password: CharArray)`, `fun consumeMessages()`, `fun consumeShareFile()`.
- ViewModel rules:
  - `start()` collects `settings.settings` into state. It never calls auth, Drive, or the network.
  - `beginEnable()` only sets `needsGoogleAuth = ENABLE_AND_BACKUP`. `beginRestoreFromDrive()` only sets `needsGoogleAuth = LIST_FOR_RESTORE`.
  - `onAuthorized`:
    - `ENABLE_AND_BACKUP`: `drive.link(session)` (no upload inside link), then `drive.backupNow(session)`, then `scheduler.schedule()`, then reload backups.
    - `BACKUP_NOW`: `drive.backupNow(session)`, then reload backups.
    - `LIST_FOR_RESTORE`: if backup is already enabled, require `session.email == backupAccountEmail` (else `WrongGoogleAccountException`); if disabled, call `drive.link(session)` without uploading. Keep `session` only in memory, reload backups, and do not schedule until a restore succeeds.
    - `DELETE_BACKUPS`: if backup is already enabled, require `session.email == backupAccountEmail`; if disabled, call `drive.link(session)` without uploading first. Then call `drive.deleteAllBackups(session)`, reload backups (now empty), and publish `BACKUPS_DELETED`. Backup stays enabled and scheduled when it was enabled; remote deletion never disables backup or changes last-backup times.
  - `requestBackupNow()` uses the in-memory session when present; otherwise tries `auth.silent(storedEmail)`. `DriveAuthRequiredException` sets `needsGoogleAuth = BACKUP_NOW`; `IOException` maps to `BACKUP_FAILED`.
  - `deleteAllBackups()` uses the in-memory session when present; otherwise tries `auth.silent(storedEmail)`. `DriveAuthRequiredException` sets `needsGoogleAuth = DELETE_BACKUPS`; `IOException` maps to `BACKUP_FAILED`. The UI must ask for a destructive confirmation before calling this method.
  - `restoreBackup(fileId)` uses the in-memory session, calls `drive.restore(session, fileId)`, and on success sets `dataReplaced = true`, schedules auto-backup when backup is enabled, and publishes `RESTORE_COMPLETE`. If no session is in memory, set `needsGoogleAuth = LIST_FOR_RESTORE` instead of guessing a token.
  - `unlink()` calls `drive.unlink()`, `scheduler.cancel()`, and clears the backup list and in-memory session. Remote files are not deleted; deleting them is the separate `deleteAllBackups()` action.
  - `exportManual`: require at least 8 characters and matching confirmation. Error keys: `PASSWORD_TOO_SHORT`, `PASSWORD_MISMATCH`, `BACKUP_FAILED`. On success write bytes to `shareDir/khidmat-backup-<clock.millis()>.gkbackup`, set `manualShareFile`, and publish `MANUAL_BACKUP_READY`. Always zero the confirmation array; the cipher zeroes the password array.
  - `restoreManual`: reject files over 250 MB with `BACKUP_FILE_TOO_LARGE`; call `backup.restoreEncrypted(fileBytes, password)`. Map `WeakBackupPasswordException → PASSWORD_TOO_SHORT`, `BackupAuthenticationException → WRONG_PASSWORD_OR_DAMAGED_FILE`, `InvalidBackupException/UnsupportedBackupVersionException → DAMAGED_BACKUP_FILE`, any other failure → `BACKUP_FAILED`. On success set `dataReplaced = true` and publish `RESTORE_COMPLETE`.
  - Map `WrongGoogleAccountException → WRONG_GOOGLE_ACCOUNT`, `DriveAuthRequiredException → GOOGLE_SIGN_IN_NEEDED`, `IOException`/`BackupException` → operation-specific failure keys. Never show raw exception text.
- Drive auth UI helper: a composable in `BackupScreen.kt` observes `state.needsGoogleAuth`, launches `ActivityResultContracts.StartIntentSenderForResult` with `auth.authorizationRequest(context)`, calls `onGoogleAuthLaunched()` before launching, remembers the action, and on result calls `auth.completeAuthorization(data)` then `onAuthorized(session, action)`. Null/cancel/error calls `onGoogleAuthCancelled()`. Launch only in response to a non-null `needsGoogleAuth`.
- Produces: `enum class BackupNudgeKind { FIRST_BACKUP, REMINDER }` and `object BackupNudgePolicy` with:
  - `const val FIRST_PROMPT_ENTRIES = 3`, `REMINDER_AFTER_MILLIS = 7 days`, `REMINDER_COOLDOWN_MILLIS = 24 hours`.
  - `fun kind(settings: AppSettings, nowMillis: Long, totalEntries: Int): BackupNudgeKind?` — `FIRST_BACKUP` when backup is disabled, `totalEntries >= 3`, and `lastBackupReminderAtEpochMillis == null`; otherwise `REMINDER` when backup is enabled with a stored email, the last success is missing/older than 7 days, or the last attempt is newer than the last success, and the last reminder is null or at least 24 hours ago; otherwise null.
  - Dismissing `FIRST_BACKUP` calls `recordBackupReminder(nowMillis)` as a one-time marker so the first prompt does not return. Dismissing `REMINDER` also records the reminder time, so the card appears at most once per day.
- Produces: `object BackupAgeText { fun labelKey(lastBackupAtMillis: Long?, nowMillis: Long): UiTextKey; fun daysAgo(lastBackupAtMillis: Long?, nowMillis: Long): Long }` — `labelKey` returns `BACKUP_NEVER` when null, `BACKUP_LAST_TODAY` on the same `Asia/Karachi` calendar day, otherwise `BACKUP_LAST_DAYS_AGO`; `daysAgo` returns the whole `Asia/Karachi` calendar-day difference (0 on the same day). The UI shows the returned count with the `BACKUP_LAST_DAYS_AGO` template, so the age helper is used by the backup screen and reminder card.
- Produces: `class BackupNudgeViewModel(settings, ledger, clock) : ViewModel()` with `state: StateFlow<BackupNudgeKind?>`, `fun start()`, `fun refresh()`, `fun dismiss()`. `start()` collects settings and refreshes on each settings change; `refresh()` counts `ledger.transactionCount(GHAR) + ledger.transactionCount(KAROBAR)` and recomputes the kind off the main thread; `dismiss()` calls `settings.recordBackupReminder(clock.millis())` and clears state.
- Produces: `@Composable fun BackupNudgeCard(kind: BackupNudgeKind, lastBackupAtEpochMillis: Long?, nowMillis: Long, onOpenBackup, onDismiss)`.
  - `FIRST_BACKUP`: title “Apna hisaab mehfooz karein”, body “Phone kho jaye to bhi wapas mile.”, primary “Google Drive se backup karein” (opens the Backup screen; it does not start Google auth itself), secondary “Abhi nahi”.
  - `REMINDER`: title “Backup ki yaad”, body shows the relative last backup or a failed-backup line when the last attempt is newer than the last success; primary “Abhi backup karein” (opens the Backup screen), secondary “Baad mein”.
  - `MainShell` owns one `BackupNudgeViewModel`, starts it, refreshes it when either book ViewModel's state changes, and shows the card at the top of both book Home screens only (never on forms, bottom sheets, or in money-entry flows). It makes no network call and requests no permission.
- Backup screen sections:
  - Drive: disabled state shows explanation, the non-E2EE disclosure, and “Google Drive se backup karein”. Enabling shows the disclosure confirmation first. Enabled state shows account email, last backup as “Aakhri backup: aaj / 3 din pehle” (or never), “Abhi backup karein”, the backup list (date/time, entry count, human-readable KB/MB size, Restore), “Backup band karein” with confirmation, and a separate “Drive se saare backup delete karein” action with destructive confirmation that calls `deleteAllBackups()` and leaves backup enabled. Restore confirmation says it will replace all data on this phone and that a pre-restore safety copy will be saved first.
  - Manual: warning that forgotten password is unrecoverable; password + confirm fields (minimum 8 characters); “Password wali backup file banayein”; “File se restore karein” with a system document picker (`OpenDocument`, `*/*`); after picking a file ask for the password, show a confirm warning, then call `restoreManual`. Export triggers the Android share sheet via `FileProvider` with MIME `application/octet-stream`, read permission flag, and chooser; no storage permission. After sharing call `consumeShareFile()`.
  - When `state.dataReplaced` becomes true, call the shell's `onDataReplaced` callback after showing a brief localized “Restore mukammal” state, then call `activity.recreate()`. This recreates the shell and loads fresh ViewModel state, language, mode, and reminder schedules from the restored data; the container's database instance stays open.
- Entry points: add the Backup row to More (Task 14 insertion point) and a restore-only button on the first onboarding screen labeled “Purana hisaab wapas laayein?”. The onboarding restore screen offers both “Google Drive se wapas laayein” and the manual `.gkbackup` file restore, reusing the same BackupViewModel and restore sections; after a successful restore `restoreUserPreferences` has already set onboarding complete, and the recreated Activity opens the main shell with the restored language/mode. Restore from Drive on a fresh install calls `link` only to keep the backup enabled, never `backupNow`, until the user taps a backup action.
- FileProvider: add a `cache-path` named `manual-backups` pointing at `backups/` for exported `.gkbackup` files. Export files live only in `cacheDir/backups/`.

- [ ] **Step 1: Write the failing BackupViewModel tests**

Use the Task 16 helpers plus `FakeBackupScheduler` (records schedule/cancel) and `FakeGoogleAuth` (its `silent` throws `DriveAuthRequiredException` unless configured). Pass `ioDispatcher = main.dispatcher`.

`BackupNudgePolicyTest` must prove: fewer than 3 entries → null; 3 entries with backup off and no reminder marker → `FIRST_BACKUP`; after `recordBackupReminder` → null; backup on with last success 6 days old → null; 8 days old → `REMINDER`; a failed attempt newer than the last success → `REMINDER`; reminder recorded less than 24 hours ago → null. Also prove `BackupAgeText.labelKey` returns `BACKUP_LAST_TODAY` on the same Karachi day and `BACKUP_LAST_DAYS_AGO` across a day boundary, and `BackupAgeText.daysAgo` returns the right whole-day count.

```kotlin
@RunWith(RobolectricTestRunner::class)
class BackupViewModelTest {
    @get:Rule val main = MainDispatcherRule()
    @get:Rule val tempFolder = TemporaryFolder()
    private lateinit var db: AppDatabase
    private lateinit var settings: SettingsRepository
    private lateinit var backup: BackupRepository
    private lateinit var drive: DriveBackupRepository
    private lateinit var store: FakeDriveStore
    private lateinit var scheduler: FakeBackupScheduler
    private lateinit var vm: BackupViewModel
    private val clock = MutableClock(1_800_000_000_000L)

    @Before fun setUp() = runBlocking {
        db = DatabaseFactory.createInMemory(ApplicationProvider.getApplicationContext())
        settings = testSettingsRepository(tempFolder)
        settings.completeOnboarding(AppLanguage.ENGLISH, UserMode.BOTH)
        LedgerRepository(db, clock = clock).createAccount(BookType.GHAR, "Cash", AccountKind.CASH, Money(10_000))
        backup = BackupRepository(db, settings, TestSecretStore(), tempFolder.newFolder("files"), clock = clock)
        store = FakeDriveStore()
        drive = DriveBackupRepository(settings, backup, store, clock)
        scheduler = FakeBackupScheduler()
        vm = BackupViewModel(settings, drive, backup, FakeGoogleAuth(), scheduler, tempFolder.newFolder("share"), clock, main.dispatcher)
    }
    @After fun tearDown() { db.close() }

    @Test fun `enabling drive links schedules and uploads the first backup`() = runTest(main.dispatcher) {
        vm.start(); advanceUntilIdle()
        vm.beginEnable()
        assertEquals(BackupAuthAction.ENABLE_AND_BACKUP, vm.state.value.needsGoogleAuth)
        assertEquals(0, store.uploadCount)

        vm.onAuthorized(DriveSession("ali@example.com", "token"), BackupAuthAction.ENABLE_AND_BACKUP)
        advanceUntilIdle()

        assertTrue(settings.settings.first().backupEnabled)
        assertTrue(scheduler.scheduled)
        assertEquals(1, store.uploadCount)
        assertEquals(1, vm.state.value.backups.size)
        assertNull(vm.state.value.needsGoogleAuth)
    }

    @Test fun `manual export validates length and writes a shareable gkbackup file`() = runTest(main.dispatcher) {
        vm.start(); advanceUntilIdle()
        vm.exportManual("short".toCharArray(), "short".toCharArray())
        advanceUntilIdle()
        assertEquals(UiTextKey.PASSWORD_TOO_SHORT, vm.state.value.error)
        assertNull(vm.state.value.manualShareFile)

        vm.consumeMessages()
        vm.exportManual("correct horse".toCharArray(), "correct horse".toCharArray())
        advanceUntilIdle()
        val file = vm.state.value.manualShareFile
        assertTrue(file != null && file.name.endsWith(".gkbackup"))
        assertEquals("GKBK", file!!.readBytes().take(4).toByteArray().decodeToString())
        assertEquals(UiTextKey.MANUAL_BACKUP_READY, vm.state.value.info)
    }

    @Test fun `delete all backups clears drive copies but keeps backup enabled`() = runTest(main.dispatcher) {
        vm.start(); advanceUntilIdle()
        vm.onAuthorized(DriveSession("ali@example.com", "token"), BackupAuthAction.ENABLE_AND_BACKUP)
        advanceUntilIdle()
        assertEquals(1, store.files.size)
        assertTrue(scheduler.scheduled)

        vm.deleteAllBackups(); advanceUntilIdle()
        assertTrue(store.files.isEmpty())
        assertTrue(settings.settings.first().backupEnabled)
        assertTrue(scheduler.scheduled)
        assertTrue(vm.state.value.backups.isEmpty())
        assertEquals(UiTextKey.BACKUPS_DELETED, vm.state.value.info)
    }
}
```

- [ ] **Step 2: Run the tests and verify they fail**

Run: `.\gradlew.bat testDebugUnitTest --tests "pk.khidmat.gharkarobar.ui.backup.*"`  
Expected: FAIL — `BackupViewModel`, `BackupAuthAction`, nudge policy classes, and helpers are unresolved.

- [ ] **Step 3: Implement BackupViewModel and backup UI**

Follow the state/validation rules above. Use `viewModelScope.launch { withContext(ioDispatcher) { ... } }` for file, crypto, archive, and Drive work; update state on Main. Set `busy` around each operation and clear `needsGoogleAuth` in `onGoogleAuthLaunched`. Guard against duplicate taps by returning immediately while `busy`.

Implement the screen sections as described. Use `rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument())` for manual restore and `StartIntentSenderForResult` for Google auth. Read the picked document on `ioDispatcher`, check its size using the `OpenableColumns.SIZE` query when available and after reading enforce the 250 MB cap, then show the password dialog. Use `LocalStrings` for every label. Add the Backup row in More, the restore-only entry (Drive and manual file) in onboarding, and the `BackupNudgeCard` on both Home screens through `MainShell`. The nudge policy is pure Kotlin and must never call Drive, auth, or permission APIs.

- [ ] **Step 4: Run tests and build, then commit**

Run: `.\gradlew.bat testDebugUnitTest --tests "pk.khidmat.gharkarobar.ui.backup.*"`  
Expected: PASS.  
Run: `.\gradlew.bat assembleDebug`  
Expected: BUILD SUCCESSFUL.

```bash
git add app/src/main/java/pk/khidmat/gharkarobar/ui/backup app/src/main/java/pk/khidmat/gharkarobar/ui/more app/src/main/java/pk/khidmat/gharkarobar/ui/shell app/src/main/java/pk/khidmat/gharkarobar/ui/onboarding app/src/main/java/pk/khidmat/gharkarobar/MainActivity.kt app/src/main/res/xml/file_paths.xml
git add app/src/test/java/pk/khidmat/gharkarobar/ui/backup
git commit -m "add Drive backup settings, manual encrypted backup sharing, and restore UI"
```

---

### Task 18: Optional app PIN, biometric unlock, and recovery

**Files:**
- Create: `app/src/main/java/pk/khidmat/gharkarobar/data/security/PinModels.kt`, `PinStore.kt`, `PinManager.kt`, `PinRecoveryManager.kt`
- Create: `app/src/main/java/pk/khidmat/gharkarobar/ui/lock/AppLockViewModel.kt`, `PinGateScreen.kt`, `PinSettingsScreen.kt`, `PinRecoveryScreen.kt`, `AppLockPolicy.kt`, `DeviceCredential.kt`
- Modify: `app/src/main/java/pk/khidmat/gharkarobar/AppContainer.kt`, `MainActivity.kt`, `ui/more/MoreScreen.kt`, `ui/shell/MainShell.kt`, `app/build.gradle.kts` (add `androidx.biometric:biometric:1.1.0` and `androidx.fragment:fragment-ktx:1.8.5`)
- Test: `app/src/test/java/pk/khidmat/gharkarobar/data/security/PinManagerTest.kt`, `PinRecoveryManagerTest.kt`, `PinStoreTest.kt`
- Test: `app/src/test/java/pk/khidmat/gharkarobar/ui/lock/AppLockPolicyTest.kt`

**Interfaces:**
- Produces in `PinModels.kt`: `data class PinRecord(val salt: ByteArray, val hash: ByteArray, val iterations: Int, val failedAttempts: Int = 0, val lockedUntilEpochMillis: Long = 0)`, `sealed interface PinVerificationResult { data object Success; data object NotSet; data class Wrong(val attemptsLeft: Int); data class Locked(val untilEpochMillis: Long) }`, `class InvalidPinException : IllegalArgumentException()`, `sealed interface RecoveryMethod { data object Google; data object DeviceLock; data object None }`.
- Produces: `interface PinStore { fun read(): PinRecord?; fun write(record: PinRecord); fun clear() }`, `class InMemoryPinStore : PinStore` in test sources, and `class EncryptedPinStore(prefs: SharedPreferences, secretStore: SecretStore) : PinStore` with companion `create(context, secretStore)`.
  - `EncryptedPinStore` stores one Base64 value under key `"pin_record"` in `SharedPreferences("khidmat_pin")`. The plaintext is a compact versioned string containing iterations, failed attempts, locked-until, Base64 salt, Base64 hash; the stored value is `secretStore.encryptLocal(plaintext)` Base64-encoded. No PIN, hash, or salt is stored unencrypted. If decryption fails, throw `LocalKeyUnavailableException`; never treat it as “no PIN”.
- Produces: `class PinManager(store: PinStore, clock: Clock = Clock.system(KARACHI), iterations: Int = 210_000, ioDispatcher: CoroutineDispatcher = Dispatchers.Default)`:
  - PIN is 4–6 ASCII digits. `suspend fun setPin(pin: CharArray)` validates, generates a fresh 16-byte `SecureRandom` salt, derives a 256-bit key with PBKDF2-HMAC-SHA256 and the given iterations, writes a fresh `PinRecord` (attempt counters reset), and clears the caller's `pin` array in `finally`. Invalid PIN throws `InvalidPinException` and clears the array.
  - `suspend fun verify(pin: CharArray, nowMillis: Long = clock.millis()): PinVerificationResult` clears the caller's array in `finally`. No record → `NotSet`. If `nowMillis < lockedUntilEpochMillis` → `Locked(until)`. Otherwise derive with the stored salt/iterations and compare with `MessageDigest.isEqual`. Match → write the record with attempts 0 and lock 0, return `Success`. Mismatch → increment attempts; on the 5th consecutive failure write attempts 0 and `lockedUntil = nowMillis + 30_000` and return `Locked`; otherwise write the incremented attempts and return `Wrong(5 - attempts)`. Return `Wrong` or `Locked` for invalid-format PINs without running PBKDF2.
  - `suspend fun hasPin(): Boolean`, `suspend fun clearPin()` (store only; never touches Room/DB).
  - `PinManager` never uses the PIN as a database key or backup password.
- Produces: `fun interface DeviceLockChecker { fun isDeviceSecure(): Boolean }` and `class PinRecoveryManager(pinManager: PinManager, settings: SettingsRepository, deviceLock: DeviceLockChecker)` with:
  - `suspend fun availableMethod(): RecoveryMethod` — `Google` when `backupEnabled && backupAccountEmail != null`; otherwise `DeviceLock` when the device is secure; otherwise `None`. If Google is linked, `DeviceLock` is never returned.
  - `suspend fun recoverWithGoogleSession(session: DriveSession): Boolean` — return false unless backup is enabled, an email is stored, and `session.email.equals(storedEmail, ignoreCase = true)`. On match call `pinManager.clearPin()` and return true. No other condition clears a PIN.
  - `suspend fun recoverWithDeviceCredential(verify: suspend () -> Boolean): Boolean` — return false if Google backup is enabled with a stored email or if `deviceLock.isDeviceSecure()` is false. Call `verify()`; only on true call `pinManager.clearPin()` and return true. The production UI passes a lambda that launches `KeyguardManager.createConfirmDeviceCredentialIntent(null, null)` and completes true only for `RESULT_OK`; cancellation or any other result is false. Tests pass fake lambdas.
  - No security questions, hints, recovery codes, or alternate PIN.
- Produces: `object AppLockPolicy { fun shouldLockAfterBackground(nowMillis: Long, backgroundedAtMillis: Long?, graceMillis: Long = 60_000): Boolean }` — true only when `backgroundedAtMillis != null` and elapsed ≥ grace. A 60-second grace keeps external Google auth, document picker, and device-credential screens from immediately relocking.
- Produces: `data class AppLockUiState(val loading: Boolean = true, val pinEnabled: Boolean = false, val locked: Boolean = false, val failedAttemptsLeft: Int? = null, val lockedUntilEpochMillis: Long? = null, val needsNewPin: Boolean = false, val recoveryMethod: RecoveryMethod = RecoveryMethod.None, val error: UiTextKey? = null, val info: UiTextKey? = null)`.
- Produces: `class AppLockViewModel(pinManager, recoveryManager, settings, clock)` with `state`, `fun start()`, `fun unlock(pin: CharArray, nowMillis = clock.millis())`, `fun onBiometricUnlocked()`, `fun onAppBackgrounded(nowMillis)`, `fun onAppForegrounded(nowMillis)`, `fun lockNow()`, `fun refreshRecoveryMethod()`, `fun recoverWithGoogle(session)`, `fun recoverWithDevice(verify)`, `fun setNewPinAfterRecovery(pin, confirm)`, `fun skipNewPinAfterRecovery()`, `fun consumeMessage()`.
  - `start()` checks `hasPin`; if false → unlocked, loading false; if true → locked and refresh recovery method. `unlock` maps results; on `Success` → unlocked; `Wrong` → locked with attempts left; `Locked` → locked with until; `NotSet` → unlocked.
  - On successful recovery: PIN is cleared, state unlocks, `needsNewPin = true`, and the UI shows the new-PIN setup. `setNewPinAfterRecovery` validates both entries match and calls `setPin`, then clears `needsNewPin`; `skipNewPinAfterRecovery` leaves PIN disabled.
  - `onBiometricUnlocked()` is legal only when `pinEnabled` is true and the app is locked; it just unlocks. The biometric prompt itself must be a fresh successful `BiometricPrompt` authentication; PIN is still required as fallback.
  - Never expose a method that clears the PIN without one of the two recovery checks.
- Lock behavior:
  - On cold start with a PIN set, the app shows `PinGateScreen` before any book screen. Without a PIN, no gate appears.
  - `MainActivity` observes lifecycle: onStop records background time; onStart calls `onAppForegrounded(now)`. It locks only when `AppLockPolicy` says so and a PIN is enabled. A “Lock now” action in More locks immediately.
  - `PinGateScreen` has a large numeric keypad, 4–6 PIN dots, Backspace, OK, “Use fingerprint/face” when `BiometricManager.canAuthenticate(BIOMETRIC_STRONG or BIOMETRIC_WEAK) == SUCCESS`, and “Forgot PIN”. While locked out, keypad/OK/biometric are disabled and a countdown shows the remaining seconds. Wrong attempts show attempts left; no shaming language.
  - Normal biometric unlock uses `androidx.biometric.BiometricPrompt` (requires `FragmentActivity`; `MainActivity` extends it) with allowed `BIOMETRIC_STRONG or BIOMETRIC_WEAK` and a negative “Use PIN” button. Do not allow `DEVICE_CREDENTIAL` for normal unlock; device credential is only the forgot-PIN recovery path.
- PIN settings (`More → App PIN`):
  - When off: explain it is only an app lock, not the backup password; new PIN + confirm fields; enabling calls `PinManager.setPin` (through a small settings ViewModel or `AppLockViewModel` method) and shows biometric availability.
  - When on: show Change PIN and Turn off PIN. Both first require the current PIN and verify it through `PinManager.verify`; a wrong PIN leaves the setting unchanged. Change then takes new + confirm; Turn off calls `clearPin`. No recovery from this screen other than the gate's Forgot PIN flow.
  - Never reuse or display the manual backup password here.
- `AppContainer` exposes `pinStore`, `pinManager`, `pinRecoveryManager`, and `appLock` dependencies without calling Android auth. `MainActivity` uses `AppLockViewModel` to gate the root content; `MainShell`'s `onDataReplaced` recreate also re-runs the gate (if PIN enabled, the recreated Activity starts locked).

- [ ] **Step 1: Write the failing PIN manager tests**

```kotlin
class PinManagerTest {
    private val clock = Clock.fixed(Instant.parse("2026-12-28T10:00:00Z"), KARACHI)
    private val at = clock.millis()

    private fun manager(store: PinStore) = PinManager(
        store, clock, iterations = 1_000, ioDispatcher = UnconfinedTestDispatcher()
    )

    @Test fun `correct pin succeeds and clearPin removes it without touching a database`() = runTest {
        val store = InMemoryPinStore()
        val manager = manager(store)
        manager.setPin("1234".toCharArray())
        assertEquals(PinVerificationResult.Success, manager.verify("1234".toCharArray(), at))
        manager.clearPin()
        assertEquals(PinVerificationResult.NotSet, manager.verify("1234".toCharArray(), at))
    }

    @Test fun `five wrong attempts lock for thirty seconds then correct pin works`() = runTest {
        val manager = manager(InMemoryPinStore())
        manager.setPin("1234".toCharArray())
        repeat(4) { i ->
            val wrong = manager.verify("0000".toCharArray(), at + i)
            assertTrue(wrong is PinVerificationResult.Wrong)
        }
        val fifth = manager.verify("0000".toCharArray(), at + 4)
        assertEquals(PinVerificationResult.Locked(at + 34_000), fifth)
        assertEquals(PinVerificationResult.Locked(at + 34_000), manager.verify("1234".toCharArray(), at + 33_999))
        assertEquals(PinVerificationResult.Success, manager.verify("1234".toCharArray(), at + 34_000))
    }

    @Test fun `invalid pin format is rejected and two hashes of the same pin differ`() = runTest {
        val store = InMemoryPinStore()
        val manager = manager(store)
        assertThrows(InvalidPinException::class.java) { runBlocking { manager.setPin("12ab".toCharArray()) } }
        manager.setPin("1234".toCharArray())
        val first = store.read()!!
        manager.setPin("1234".toCharArray())
        val second = store.read()!!
        assertFalse(first.salt.contentEquals(second.salt))
        assertFalse(first.hash.contentEquals(second.hash))
    }
}
```

Also add `PinStoreTest` proving `EncryptedPinStore` round-trips through a Robolectric `SharedPreferences`, and that the raw preferences string does not contain the Base64 salt/hash or a plaintext PIN.

- [ ] **Step 2: Write the failing recovery and policy tests**

`PinRecoveryManagerTest` (Robolectric + temporary `SettingsRepository` + `InMemoryPinStore`):
- Google linked + matching `DriveSession` clears the PIN and returns true.
- Google linked + different email returns false and PIN remains.
- Google linked + `recoverWithDeviceCredential { true }` returns false and the lambda is never called.
- No Google + device secure + verify false → false, PIN remains; verify true → true, PIN cleared.
- No Google + device not secure → false and lambda not called.
- `availableMethod()` returns `Google`, `DeviceLock`, or `None` in those states.

`AppLockPolicyTest`: not backgrounded → false; elapsed 59,999 ms → false; elapsed 60,000 ms → true.

- [ ] **Step 3: Run the tests and verify they fail**

Run: `.\gradlew.bat testDebugUnitTest --tests "pk.khidmat.gharkarobar.data.security.Pin*" --tests "pk.khidmat.gharkarobar.ui.lock.AppLockPolicyTest"`  
Expected: FAIL — the PIN classes are unresolved.

- [ ] **Step 4: Implement PIN storage, managers, lock UI, and settings UI**

Use PBKDF2WithHmacSHA256, 256-bit key, `SecureRandom`, and `MessageDigest.isEqual`. Keep all blocking KDF/keystore work on `ioDispatcher`. `EncryptedPinStore` must let `LocalKeyUnavailableException` propagate. Add `androidx.biometric:biometric:1.1.0` and `androidx.fragment:fragment-ktx:1.8.5`; make `MainActivity` extend `FragmentActivity`. Use `KeyguardManager.isDeviceSecure` for `DeviceLockChecker` and `createConfirmDeviceCredentialIntent(null, null)` for device verification.

Build `AppLockViewModel` and the Compose screens. Reuse the Google authorization launcher pattern from Task 17 in `PinRecoveryScreen`: complete a `DriveSession` via `GoogleDriveAuth`, then call `recoverWithGoogle(session)`. The Forgot PIN sheet shows only the currently available method:
- Google linked: “Google account verify karein” plus a note that it must be the same account used for Drive backup.
- No Google + device secure: “Phone lock se verify karein”.
- Neither: plain guidance that the PIN cannot be reset in the app, local data cannot be recovered without reinstalling, and a Drive backup can be restored after reinstall if one exists.
Never show security questions, hints, or a recovery code. Cancel from the recovery sheet returns to the gate with the PIN unchanged.

- [ ] **Step 5: Run tests and build, then commit**

Run: `.\gradlew.bat testDebugUnitTest --tests "pk.khidmat.gharkarobar.data.security.Pin*" --tests "pk.khidmat.gharkarobar.ui.lock.AppLockPolicyTest"`  
Expected: PASS.  
Run: `.\gradlew.bat assembleDebug`  
Expected: BUILD SUCCESSFUL.

```bash
git add app/src/main/java/pk/khidmat/gharkarobar/data/security app/src/main/java/pk/khidmat/gharkarobar/ui/lock app/src/main/java/pk/khidmat/gharkarobar/AppContainer.kt app/src/main/java/pk/khidmat/gharkarobar/MainActivity.kt app/src/main/java/pk/khidmat/gharkarobar/ui/more app/src/main/java/pk/khidmat/gharkarobar/ui/shell app/build.gradle.kts
git add app/src/test/java/pk/khidmat/gharkarobar/data/security app/src/test/java/pk/khidmat/gharkarobar/ui/lock
git commit -m "add optional app PIN, biometric unlock, and Google/device recovery"
```

---

### Task 19: Local bill reminders and notification permission

**Files:**
- Create: `app/src/main/java/pk/khidmat/gharkarobar/data/reminders/BillReminderTimes.kt`, `BillReminderText.kt`, `BillReminderScheduler.kt`, `BillReminderWorker.kt`
- Create: `app/src/main/res/drawable/ic_notification.xml`
- Modify: `app/src/main/java/pk/khidmat/gharkarobar/AppContainer.kt`, `MainActivity.kt`, `ui/ghar/GharViewModel.kt`, `ui/more/MoreViewModel.kt`, `ui/more/MoreScreen.kt`, `app/src/main/AndroidManifest.xml`
- Test: `app/src/test/java/pk/khidmat/gharkarobar/data/reminders/BillReminderTimesTest.kt`, `BillReminderTextTest.kt`
- Test: add a reminder case to `app/src/test/java/pk/khidmat/gharkarobar/ui/more/MoreViewModelTest.kt`

**Interfaces:**
- Produces: `object BillReminderTimes { fun reminderAt(dueDateEpochDay: Long, nowMillis: Long, zone: ZoneId = KARACHI): Long }`. The reminder time is 09:00 on the due date in `Asia/Karachi`. If that instant is already at or before `nowMillis` (overdue or today after 09:00), return `nowMillis + 60_000`, so an overdue bill still produces one prompt soon. Never schedule a negative delay.
- Produces: `data class NotificationCopy(val title: String, val text: String)` and `object BillReminderText { fun build(billName: String, amount: Money, dueDateEpochDay: Long, strings: UiStrings): NotificationCopy }`. Text includes the bill name, formatted `Rs` amount, and `dd/MM/yyyy` due date. Exact templates:
  - English: title `Bill reminder`; text `%1$s — %2$s due on %3$s`.
  - Roman Urdu: title `Bill ki yaad`; text `%1$s — %2$s ki due date %3$s hai`.
  - Urdu: title `بل کا یاد دہانی`; text `%1$s — %2$s کی آخری تاریخ %3$s ہے`۔
- Produces: `interface BillReminderScheduler { suspend fun rescheduleAll() }` and `class WorkManagerBillReminderScheduler(context: Context, settings: SettingsRepository, db: AppDatabase, clock: Clock = Clock.system(KARACHI)) : BillReminderScheduler`.
  - `rescheduleAll()` first reads settings. It cancels all existing work tagged `"bill-reminder"` (including when reminders are off or no bills remain) so paid/archived/removed bills never fire. If `billRemindersEnabled` is false, it stops there.
  - If enabled, query Ghar reserves of kind `BILL` that are not archived and have a non-null `dueDateEpochDay`; enqueue one unique `OneTimeWorkRequest` per bill, named `bill-reminder-<billId>`, with `ExistingWorkPolicy.REPLACE`, tag `"bill-reminder"`, input `billId`, and initial delay `max(0, reminderAt(dueDate, now) - now)` in milliseconds. Use `WorkManager` one-time work; do not use exact-alarm permissions.
- Produces: `class BillReminderWorker(appContext, params) : CoroutineWorker`:
  - Read `billId` from input data. Read settings; if reminders are off, return success without notifying. Load the reserve; if missing, not a `BILL`, archived, or due date missing, return success.
  - On Android 13+ check `POST_NOTIFICATIONS`; if not granted, return success without throwing. If granted, create/ensure notification channel `"bill_reminders"` (name from `UiStrings`, importance default), build `NotificationCopy`, and post one notification with a stable id derived from `billId.hashCode()`. Tapping it opens `MainActivity` with an immutable `PendingIntent`. Use `NotificationCompat` and the bundled vector `ic_notification`.
  - The worker is local-only: no network, no exact alarms, no SMS.
- `AppSettings.billRemindersEnabled` and `SettingsRepository.setBillRemindersEnabled(enabled)` are added in Task 8. Default is **false** so the app never asks for notification permission unprompted.
- `More` screen gets a Reminders section with a “Bill reminders” switch:
  - Turn on: on Android 13+ first launch `ActivityResultContracts.RequestPermission()` for `POST_NOTIFICATIONS`. Only if granted call `MoreViewModel.setBillRemindersEnabled(true)`. If denied, leave it off and show `NOTIFICATION_PERMISSION_NEEDED`. On older Android call the setter directly. Turning off calls the setter with false.
  - `MoreViewModel(settings, taxonomy, ledger, reminders: BillReminderScheduler? = null)` gets `fun setBillRemindersEnabled(enabled)` that persists the setting and then calls `reminders?.rescheduleAll()` whether enabling or disabling.
- Trigger points that call `rescheduleAll()`:
  - `MainActivity.onCreate` after the container is ready, launched in `lifecycleScope`; this runs on every Activity creation and therefore after a backup restore's `recreate()`.
  - `GharViewModel` gets an optional constructor parameter `reminders: BillReminderScheduler? = null` and calls `reminders?.rescheduleAll()` after a successful bill creation and after a successful Mark paid. Existing tests passing no scheduler keep working.
  - `MoreViewModel.setBillRemindersEnabled` as above.
  - `AppContainer` creates one `WorkManagerBillReminderScheduler` and passes it to `GharViewModel` where the shell builds it and to `MoreViewModel`.
- Manifest adds `android.permission.POST_NOTIFICATIONS` only. If notification permission is denied, every core feature still works and reminders simply stay off.

- [ ] **Step 1: Write the failing reminder time and copy tests**

```kotlin
class BillReminderTimesTest {
    private val dueDay = LocalDate.of(2026, 12, 30).toEpochDay()

    @Test fun `reminds at 9 am karachi on the due date`() {
        val now = Instant.parse("2026-12-28T10:00:00Z").toEpochMilli()
        assertEquals(
            Instant.parse("2026-12-30T04:00:00Z").toEpochMilli(),
            BillReminderTimes.reminderAt(dueDay, now)
        )
    }

    @Test fun `overdue or same day after 9 am schedules one minute from now`() {
        val afterNine = Instant.parse("2026-12-30T04:00:01Z").toEpochMilli()
        assertEquals(afterNine + 60_000, BillReminderTimes.reminderAt(dueDay, afterNine))
        val overdue = Instant.parse("2027-01-02T10:00:00Z").toEpochMilli()
        assertEquals(overdue + 60_000, BillReminderTimes.reminderAt(dueDay, overdue))
    }
}

class BillReminderTextTest {
    @Test fun `roman urdu copy carries name amount and date`() {
        val copy = BillReminderText.build("Bijli", Money(125_050), LocalDate.of(2026, 12, 30).toEpochDay(), UiStrings(AppLanguage.ROMAN_URDU))
        assertEquals("Bill ki yaad", copy.title)
        assertTrue(copy.text.contains("Bijli"))
        assertTrue(copy.text.contains("Rs 1,250.50"))
        assertTrue(copy.text.contains("30/12/2026"))
    }
}
```

- [ ] **Step 2: Add the failing MoreViewModel reminder test**

With `FakeBillReminderScheduler` counting `rescheduleAll()` calls, extend `MoreViewModelTest`:
```kotlin
@Test fun `enabling bill reminders persists and reschedules`() = runTest(main.dispatcher) {
    val scheduler = FakeBillReminderScheduler()
    val vm = MoreViewModel(settings, taxonomy, LedgerRepository(db), scheduler)
    vm.start(); advanceUntilIdle()
    vm.setBillRemindersEnabled(true); advanceUntilIdle()
    assertTrue(settings.settings.first().billRemindersEnabled)
    assertEquals(1, scheduler.calls)
}
```

- [ ] **Step 3: Run the tests and verify they fail**

Run: `.\gradlew.bat testDebugUnitTest --tests "pk.khidmat.gharkarobar.data.reminders.*" --tests "pk.khidmat.gharkarobar.ui.more.MoreViewModelTest"`  
Expected: FAIL — reminder classes and setter are unresolved.

- [ ] **Step 4: Implement reminder time/copy, scheduler, worker, permission UI, and trigger wiring**

Implement `BillReminderTimes` with `LocalDate.ofEpochDay(dueDateEpochDay).atTime(9, 0).atZone(zone)`. Implement `BillReminderText` with `Money.format()` and `DateTimeFormatter.ofPattern("dd/MM/yyyy")`. Add the three localized template entries to `UiTextKey`/`UiStrings`.

Implement `WorkManagerBillReminderScheduler.rescheduleAll()`: collect existing tagged work IDs via `workManager.getWorkInfosByTag(TAG).get()` on `Dispatchers.IO`, cancel each by id, then if enabled enqueue the active bills. Use `workDataOf(KEY_BILL_ID to bill.id)`. `BillReminderWorker` uses `KhidmatApp.container` for settings, DAO, and clock; it reads the current DB state rather than trusting a snapshot in input data. Build a `NotificationChannel` on API 26+, check `POST_NOTIFICATIONS` on API 33+, and post with `NotificationManagerCompat`. Add a vector small icon. Do not use `AlarmManager` or exact alarms.

Wire the trigger points, add `reminders` as an optional `GharViewModel` constructor argument (default null), and update the shell's construction to pass `container.billReminderScheduler`. Add the notification-permission launcher and Reminders section in More. Add `POST_NOTIFICATIONS` to the manifest.

- [ ] **Step 5: Run tests and build, then commit**

Run: `.\gradlew.bat testDebugUnitTest --tests "pk.khidmat.gharkarobar.data.reminders.*" --tests "pk.khidmat.gharkarobar.ui.more.MoreViewModelTest"`  
Expected: PASS.  
Run: `.\gradlew.bat assembleDebug`  
Expected: BUILD SUCCESSFUL.

```bash
git add app/src/main/java/pk/khidmat/gharkarobar/data/reminders app/src/main/res/drawable/ic_notification.xml app/src/main/java/pk/khidmat/gharkarobar/AppContainer.kt app/src/main/java/pk/khidmat/gharkarobar/MainActivity.kt app/src/main/java/pk/khidmat/gharkarobar/ui/ghar/GharViewModel.kt app/src/main/java/pk/khidmat/gharkarobar/ui/more app/src/main/AndroidManifest.xml
git add app/src/test/java/pk/khidmat/gharkarobar/data/reminders app/src/test/java/pk/khidmat/gharkarobar/ui/more
git commit -m "add opt-in local bill reminders and notification permission flow"
```

---

### Task 20: Pilot acceptance tests, privacy audit, and release readiness

**Files:**
- Create: `app/src/androidTest/java/pk/khidmat/gharkarobar/AppSmokeTest.kt`
- Create: `docs/qa/2026-12-28-pilot-acceptance.md`
- Create: `README.md`
- Create: `app/src/main/res/mipmap-anydpi-v26/ic_launcher.xml`, `app/src/main/res/drawable/ic_launcher_foreground.xml`, `app/src/main/res/values/colors.xml`
- Modify: `app/build.gradle.kts`, `app/src/main/AndroidManifest.xml`, key Compose controls for test tags
- Test: `app/src/androidTest/java/pk/khidmat/gharkarobar/AppSmokeTest.kt`

**Interfaces:**
- Add instrumented test dependencies: `androidx.test:runner:1.6.2`, `androidx.test.ext:junit:1.2.1`, `androidx.test:orchestrator:1.5.1`, `androidx.compose.ui:ui-test-junit4`, and `debugImplementation androidx.compose.ui:ui-test-manifest`. Configure `testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"`, `testInstrumentationRunnerArguments["clearPackageData"] = "true"`, and `testOptions.execution = "ANDROIDX_TEST_ORCHESTRATOR"` so each instrumented test starts from fresh app data.
- Add stable test tags to the controls the smoke test uses: `onboarding_language_roman`, `onboarding_mode_both`, `onboarding_skip`, `onboarding_finish`, `ghar_spendable`, `mode_switch_karobar`, `karobar_udhaar`, and `more_button`. Tags are test-only and do not replace accessibility content descriptions.
- `AppSmokeTest` uses `createAndroidComposeRule<MainActivity>()` and proves the fresh-install path:
  1. Onboarding appears with no phone, email, bank, or permission field.
  2. Select Roman Urdu, then Both.
  3. Skip opening cash and skip the first goal.
  4. Ghar home shows the “Kharch ke liye bacha” card with `Rs 0` and the Ghar accent.
  5. Switch to Karobar; the top switch and Karobar home with `Rs 0` appear.
  6. No screen text contains “profit” or “munafa”.
- Add a simple adaptive launcher icon: teal/indigo background, white ledger/book foreground; no text or final brand claim.
- `docs/qa/2026-12-28-pilot-acceptance.md` is a manual checklist with these sections and a pass/fail box per line:
  1. **Offline first:** airplane mode on; onboarding, all core Ghar/Karobar actions, reports, manual backup, and restore work; no network prompt unless Drive backup is tapped.
  2. **Ghar math:** `Kharch ke liye bacha = Ghar cash − reserved bills − savings goals`; funding a bill or goal lowers it; paying a fully funded bill leaves it unchanged; an envelope spend lowers it; envelope balance can go negative without blocking the expense; weekly target is guidance and resets Monday in `Asia/Karachi`; envelope balance carries forward. A quick expense snackbar Undo restores the balance; saving income shows the optional “Bills/rasoi ke liye alag karein?” prompt, and allocating lowers unallocated spendable without changing Ghar cash. Adding a wallet or bank account with an opening balance includes it in that book's cash and never shows it in the other book.
  3. **Bills:** Jan 31 monthly bill advances to Feb 28/29; marking paid twice quickly creates one expense only; paying an unfunded bill lowers spendable by the shortfall.
  4. **Karobar:** opening udhaar is not a sale; credit sale counts once in sales and not cash; payment counts as cash and not a sale; overpayment shows as an advance; no profit number appears; WhatsApp reminder opens the share sheet and does not send by itself.
  5. **Cross-book:** both directions work; both account balances and Ghar home update; reports do not change; editing and deleting from either book updates both rows; a transfer above the source balance is blocked.
  6. **Manual backup:** 8+ character password creates a `.gkbackup` and opens the share sheet; wrong password, truncated file, and tampered file fail cleanly; live data is unchanged after a failed restore; a valid restore replaces all data and creates a pre-restore safety file; forgetting the password is unrecoverable; on first launch the restore screen offers both Drive and a `.gkbackup` file.
  7. **Google Drive backup:** disclosure appears before account access; no Google/network activity before opt-in; first backup uploads; three timed backups leave exactly three remote files; wrong Google account is refused; disconnect and reconnect; Wi-Fi + charging constraint is visible in WorkManager inspection; restore on a fresh install replaces data, sets onboarding complete, and reschedules reminders. After the third entry the “Apna hisaab mehfooz karein” card appears once and stays gone after “Abhi nahi”; with backup on, a backup older than 7 days or a failed attempt shows “Backup ki yaad” at most once a day without blocking entry; “Drive se saare backup delete karein” removes only app backup files and leaves backup enabled. Test on a real device with a test Google account. Verify the app’s private app-data folder contains only `khidmat-backup-*.gkar`.
  8. **PIN:** enable, cold-start gate, wrong attempts, 5-attempt lockout, correct PIN, biometric unlock, background > 60 seconds locks, Change/Turn off require current PIN. Google recovery clears PIN only for the linked account; device lock recovery appears only when no Google backup is linked; cancelling either leaves the PIN set. After recovery the new-PIN screen appears and skipping leaves PIN off.
  9. **Notifications:** enabling asks permission only when the switch is turned on; a bill due today or overdue produces one local notification; paid/archived bills do not notify; denying permission leaves reminders off and the app otherwise fully usable.
  10. **Low-end device:** install on an Android 8–10 device with 2 GB RAM or equivalent emulator; onboarding-to-first-expense takes under 60 seconds; 1.3x font scale does not clip primary buttons; Urdu layout is RTL, amounts keep `Rs` and Western digits.
- `README.md` contains: prerequisites (JDK 17, Android SDK 35), commands for unit tests, connected tests, debug build, and release build; where the design, plan, and QA docs live; and the no-secrets rule (never commit keystores, Google client secrets, or real user backups).
- Privacy/permission audit step (must pass before release):
  - Build debug, locate the merged manifest under `app/build/intermediates/merged_manifests`, and confirm none of these permissions appear: `READ_CONTACTS`, `WRITE_CONTACTS`, `GET_ACCOUNTS`, `ACCESS_FINE_LOCATION`, `ACCESS_COARSE_LOCATION`, `RECEIVE_SMS`, `READ_SMS`, `SEND_SMS`, `CAMERA`, `READ_EXTERNAL_STORAGE`, `WRITE_EXTERNAL_STORAGE`. If a library merges one in, remove it with a `tools:node="remove"` entry in the app manifest and re-run the relevant tests/manual checks. WorkManager's normal scheduling permissions (`WAKE_LOCK`, `ACCESS_NETWORK_STATE`, `RECEIVE_BOOT_COMPLETED`) are acceptable.
  - Confirm `INTERNET` and `POST_NOTIFICATIONS` are the only app-added permissions.
  - Search the source and dependency list for analytics, ads, or crash-reporting SDKs; none may be present.
  - Confirm no code calls `GoogleDriveAuth` or any Google/Drive API before the explicit backup/restore actions; no eager token call in `Application`, `Activity`, or `AppContainer`.
- Release build: `.\gradlew.bat assembleRelease` must succeed and produce an unsigned release APK; do not add signing secrets to the repo. Note in README that pilot signing must be configured outside version control.

- [ ] **Step 1: Add the test dependencies, orchestrator config, and smoke test**

Add the dependencies and `testOptions`. Write `AppSmokeTest` with the flow above and add the required `testTag`s. Run it once to see it fail before the final tags/launcher adjustments if applicable.

- [ ] **Step 2: Run all unit tests**

Run: `.\gradlew.bat testDebugUnitTest`  
Expected: PASS for every test from Tasks 1–19. If a test fails, fix the code or test before continuing; do not delete a failing regression test.

- [ ] **Step 3: Run connected tests on a device or emulator**

Run: `.\gradlew.bat connectedDebugAndroidTest`  
Expected: PASS, including `AppSmokeTest` and the Keystore instrumented test. If no device is available, record this explicitly as pending in `docs/qa/2026-12-28-pilot-acceptance.md`; do not mark the task complete.

- [ ] **Step 4: Run the manifest and permission audit**

Build debug, inspect the merged manifest, and run a text search for each forbidden permission and for analytics/ad/crash SDK names in `app/build.gradle.kts` and `gradle/libs.versions.toml`. Paste the resulting permission list into the QA checklist file (or state “audit passed; forbidden permissions absent” with the command used).

- [ ] **Step 5: Write the QA checklist and README**

Create both files as specified. Keep the QA checklist plain and actionable. Include a one-line sign-off area with date, device model, Android version, and tester initials.

- [ ] **Step 6: Build debug and release, then commit**

Run: `.\gradlew.bat assembleDebug`  
Expected: BUILD SUCCESSFUL.  
Run: `.\gradlew.bat assembleRelease`  
Expected: BUILD SUCCESSFUL, unsigned release APK.

```bash
git add app/src/androidTest app/src/main/res/mipmap-anydpi-v26 app/src/main/res/drawable/ic_launcher_foreground.xml app/src/main/res/values/colors.xml app/src/main/AndroidManifest.xml app/build.gradle.kts docs/qa README.md
git add app/src/main/java
git commit -m "add pilot smoke test, QA checklist, privacy audit, and release readiness"
```

---

## Plan Self-Review Checklist

- [ ] Every spec section maps to at least one task: onboarding, Ghar, Karobar, transfers, reports, backup/restore, manual fallback, PIN/recovery, reminders, privacy, low-end/RTL.
- [ ] Every task starts from a failing test or an explicit instrumented/manual acceptance step, then passes before commit.
- [ ] All money is integer paisa through `Money`; no floating point in money paths.
- [ ] All business dates use `Asia/Karachi`; weeks are Monday–Sunday; monthly bills clamp to month end.
- [ ] Cross-book transfers are linked, editable/deletable from either side, excluded from income/expense, and guarded against overdraft.
- [ ] Karobar never displays a profit number.
- [ ] Backup decode/decrypt happens before any live change; pre-restore snapshot and atomic DB replace are tested.
- [ ] Backup nudges (first prompt after 3 entries, 7-day/failed reminder) and “delete Drive backups” work without triggering auth or network until the user acts; quick-add Undo and the optional income-allocation prompt are covered.
- [ ] PIN is optional, separate from backup and DB keys, rate-limited, and cleared only by linked Google account or Android device lock; neither path bypasses when unavailable.
- [ ] No forbidden permission, no ads, no analytics/crash SDK, no network call before Google Drive backup is enabled.
- [ ] Every task ends with a commit and the repo contains no secrets, keystores, or real backups.

