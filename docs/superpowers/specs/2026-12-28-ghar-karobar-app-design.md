# Ghar aur Karobar — Product Design

**Working title:** Ghar aur Karobar (project: Khidmat)  
**Date:** 2026-12-28  
**Status:** Draft for approval  
**Platform:** Android first

## 1. Intent

Build one free, Urdu-first Android app for Pakistani households that also run a small home business. It combines two jobs in one organized product:

1. **Ghar** — everyday household cash budgeting and saving.
2. **Karobar** — simple customer udhaar/khata and business cash tracking.

The product exists because existing apps split these jobs. Business khata apps are crowded but do not handle household budgeting. Pakistani household-finance apps are either small, stale, or not designed for low-literacy, cash-first users. A home-business household often uses one cash pool for both worlds, so money gets mixed and neither the household budget nor the business picture is trustworthy.

The core product promise is:

> **“Ghar ka hisaab alag, karobar ka hisaab alag — ek hi app mein.”**

The app must feel simpler than a notebook, not like accounting software.

## 2. Target user

### Primary: a home-business household

Examples: a woman selling homemade food or stitched clothes from home; a family running a small home shop or repair service; a home-based tailor or craft seller.

Shared traits:

- Low-to-lower-middle income; cash is the main payment method.
- Income is irregular: daily, weekly, or seasonal.
- Home and business money are mixed in practice.
- Uses an entry-level Android phone, often with limited storage and intermittent data.
- Reads Urdu more comfortably than English; may prefer Roman Urdu.
- Uses WhatsApp daily and may use Easypaisa/JazzCash, but does not link bank accounts to budgeting apps.
- Keeps customer udhaar in a notebook, memory, or WhatsApp messages.
- Has low tolerance for long setup, English jargon, ads, or hidden charges.

### Secondary users

- **Pure household:** uses Ghar only.
- **Small fixed shop:** uses Karobar only.

Both should be able to use the app without seeing or understanding the other mode.

### Explicit non-targets for v1

- Formal retail/wholesale businesses needing inventory, staff roles, or double-entry accounting.
- High-income professionals wanting bank aggregation, investments, or tax.
- Lending, buy-now-pay-later, or credit products.
- iOS-first users.

## 3. Goals, non-goals, and anti-goals

### Goals

- Record a cash expense or income in under 10 seconds.
- Record a customer udhaar and a payment in under 20 seconds.
- Keep Ghar and Karobar books separate without forcing accounting knowledge.
- Show the two numbers that matter most:
  - Ghar: “Kharch ke liye bacha” — how much is available to spend now.
  - Karobar: “Who owes me, and how much cash came in today?”
- Work fully offline; Google Drive backup is optional and only runs after the user turns it on.
- Be usable by someone with limited English and limited formal education.
- Build trust through local-first data, no bank linking, no OTP, no ads in the core flow, optional Google Drive backup, and plain-language privacy.

### Non-goals for v1

- Full inventory or cost-of-goods accounting.
- Bank/wallet integration or automatic SMS parsing.
- Multi-device family sync.
- Invoices, printing, payroll, tax, loans, investments.
- Voice entry, though it is a likely Phase 2 feature for low-literacy users.

### Anti-goals

- Becoming a bank, wallet, lender, or investment app.
- Showing ads inside the budgeting or khata flow.
- Shaming users for overspending or missed days.
- Requiring signup, phone number, contacts access, or SMS access to start.
- Calling a rough cash summary “profit” when stock costs are not tracked.
- Serving both modes so equally that neither feels well designed.

## 4. Chosen approach

Three approaches were considered:

| Approach | Description | Trade-off |
|---|---|---|
| **A. One app, two modes** | Shared money engine; separate Ghar and Karobar workspaces; target home-business households. **Chosen.** | Best fit for mixed household/business money; must fight feature clutter. |
| B. Household-first | Start with Ghar; add simple udhaar later. | Cleaner, but does not serve the chosen home-business user fully. |
| C. Shop-first | Start with khata; add household budgeting later. | Directly fights Easy Khata and DigiKhata. |

The product must be organized as **one shared core + two separate workspaces**, not one combined feature list. The user chooses a mode during onboarding. Both modes are available, but only one is shown at a time.

## 5. Product principles and consumer psychology

### 1. Friction beats intention

The user intends to track money, but will not fight the app. Entry must be one thumb, large numbers, recent categories first, and default to cash.

### 2. Mental accounting, made visible

People already think in envelopes: rasoi, bijli, school fee, dukaan ka stock. Ghar uses envelopes. Karobar uses people: “Ali se Rs 1,500 lena hai.”

### 3. Cash is invisible without a scoreboard

Totals are less useful than “left to spend.” Show a weekly available amount and envelope progress, not a wall of charts.

### 4. Make progress feel safe, not shameful

Language should be neutral and encouraging. Instead of “You overspent,” say “Rasoi mein is hafte Rs 1,200 bachi hai.” If a day is missed, do not break a harsh streak or show red guilt.

### 5. Habit follows a real routine

Ask for a reminder time anchored to an existing habit: after closing the shop, after dinner, or before sleeping. Use local notifications only.

### 6. Trust is the feature

Financial fear is real. Say clearly: no bank details, no OTP, no ads, data stays on the phone by default unless the user turns on optional Google Drive backup. Never request contacts or SMS access. Let users export their data without a subscription.

### 7. Tiny first win

The first transaction should happen within 60 seconds of opening the app. Do not front-load account setup, budgets, or business profiles.

### 8. Variable income needs allocation, not just tracking

When income arrives, offer one optional prompt: “Kya is paise ko bills aur rasoi ke liye alag karein?” This converts a transaction into a plan without forcing a full budgeting setup.

## 6. Information architecture

### Onboarding

1. Language: **اردو / Roman Urdu / English**.
2. “Aap kaise istemal karenge?” → **Ghar / Karobar / Dono**.
3. Optional opening cash balance — skippable.
4. Optional first goal — skippable.
5. Land on the home screen with one big **+** button.

No phone number, email, bank detail, OTP, contacts, or SMS permission.

### Global navigation

- Top mode switch when both modes are enabled: **Ghar | Karobar**.
- The mode switch changes the accent color, bottom navigation, and wording, so the user always knows which book they are in.
- One shared **+** button in the center; its actions change by mode.

### Ghar navigation

- **Home:** “Kharch ke liye bacha,” quick actions, spending envelopes, upcoming bills.
- **Hisaab:** all household transactions, search/filter, monthly summary.
- **+:** kharcha, aamdani, bill, bachat.
- **Bachat:** savings goals and bills in one simple place.
- **More:** categories, family member tags, language, backup, PIN, mode settings.

### Karobar navigation

- **Home:** aaj ki sale, cash received, udhaar baqi, quick actions.
- **Customers:** customer list sorted by balance; “Ali se Rs 1,500 lena hai.”
- **+:** naya udhaar, payment mila, sale, kharcha.
- **Hisaab:** business cash summary, expenses, customer history.
- **More:** settings, items/notes, backup, PIN, mode settings.

### Cross-book actions

Use plain language, not accounting terms:

- **“Karobar se ghar ke liye nikala”** — owner’s drawing.
- **“Ghar se karobar mein lagaya”** — owner’s capital.

Both create a linked transfer in the two books. Show a one-line explanation the first time.

## 7. MVP scope

### Shared core

- Local accounts: cash, JazzCash/Easypaisa/bank as manually named accounts.
- Transactions: expense, income, transfer; category, note, date, optional receipt photo.
- People/contacts used for udhaar and family tags.
- Quick add, edit, delete, and undo.
- Search/filter and simple daily/weekly/monthly reports.
- Three languages: Urdu, Roman Urdu, English.
- Offline-first local data.
- Local reminders for bills and customer dues.
- Optional app PIN with fingerprint/face unlock and forgot-PIN recovery.
- Optional Google Drive auto-backup as the primary backup path; manual encrypted `.gkbackup` file as fallback.
- No ads in the core flow.

### Ghar MVP

- Funded spending envelopes with optional weekly targets; money is allocated from spendable cash.
- Quick expense and income entry.
- One-time and monthly recurring bill reminders; “mark paid” creates an expense. Recurring bills roll to the next month.
- Savings goals as reserved pots; contributions move money out of spendable cash.
- Family member tags on transactions; shared view on one device.
- “Kharch ke liye bacha” home card plus weekly target progress.

### Karobar MVP

- Customer list with outstanding balances, including a “purana udhaar” opening balance that is not counted as a sale.
- Naya udhaar and “payment mila” with partial payments; overpayments become an advance balance.
- Cash sale and credit sale; no inventory line items. Credit sales count once in sales and increase the customer balance.
- Business expenses.
- Customer reminder message prepared in Urdu/Roman Urdu for sharing through WhatsApp; no automated SMS.
- Simple Karobar summary: sales, cash received, expenses, outstanding udhaar. Do not label a rough number as profit.
- No invoices, printing, stock counts, or supplier ledgers in v1.

### Deliberately deferred

- Multi-device family sync.
- App-owned accounts and account-based cloud backup; Google Drive auto-backup is in v1, but there is no app account or sync.
- Supplier/payables ledger.
- Invoices and branded receipts.
- Inventory and cost of goods.
- Dedicated kameti/committee feature.
- Voice entry.
- Bank/wallet linking and SMS parsing.
- iOS.

## 8. Key flows

### First expense

`Home → + → amount → category → save`

Target: three taps or fewer after the amount is typed. Show a snackbar with **Undo**.

### Income with allocation

`Home → + → aamdani → amount → save → optional: “Bills/rasoi ke liye alag karein?” → choose envelope → save`

### Bill reminder

`Ghar → Bachat → Bill → name, amount, due date, repeat monthly? → save`

The user may reserve money for the bill. On the due date, a local notification appears. “Mark paid” creates an expense and clears the reserve. If the bill repeats monthly, the next due date advances one month (clamped to the last day of a shorter month).

### Customer udhaar

`Karobar → + → Naya Udhaar → customer → amount → note (optional) → save`

When adding a customer for the first time, the user can also enter an old “purana udhaar” balance. It is not counted as today’s sale. The customer row shows the balance and a **Payment mila** action. Partial payments reduce the balance; overpayment becomes an advance.

### Cross-book transfer

`Mode switch → “Ghar se karobar” or “Karobar se ghar” → amount → choose source and destination accounts → save`

Both books update together. Deleting or editing one side updates the linked entry. Transfers are excluded from income/expense totals and shown separately.

### Backup and restore

**v1 approach:** Google Drive auto-backup is the primary, simple path. A manual encrypted file is the fallback. The core app stays local-only until the user turns on Google backup.

**First-time setup**

1. After first meaningful use (for example, 3 entries), show a card: “Apna hisaab mehfooz karein — phone kho jaye to bhi wapas mile.”
2. Button: “Google Drive se backup karein”. User picks a Google account in the system account picker. No separate backup password.
3. The app creates the first backup in the app’s private Google Drive app-data folder and shows “Backup ho gaya.”
4. If the user declines, no network call is made. The app keeps working offline, and manual backup remains available under `More → Backup & Restore`.

**What is backed up**

- Both books (if enabled), accounts, transactions, contacts, categories, spending envelopes, bills, savings goals, settings, and receipt photos.
- The app PIN is not included.
- The app keeps the latest 3 backups in the user’s Google Drive app-data folder.

**Automatic backup**

- Once a day when the phone is on Wi-Fi and charging; the user can also tap “Abhi backup karein” any time.
- If the last backup is more than 7 days old or a backup fails, show a gentle “Backup ki yaad” card. Do not interrupt money entry.
- Show “Aakhri backup: aaj / 3 din pehle.”
- No upload happens before the user turns on Google backup.
- Turning backup off in settings stops future uploads; “Delete backups” removes the app’s Drive backup copies.

**Restore**

1. On first launch, show “Purana hisaab wapas laayein?” On an existing install, use `More → Backup & Restore → Restore`.
2. User chooses “Google Drive se wapas laayein” and picks the same Google account if there are several.
3. The app shows the latest backup: backup date, entry count, and size. No backup password.
4. If current data exists, warn that restore will replace it. The app keeps current data untouched until the new backup is fully restored and creates a local pre-restore safety snapshot first. It never partially overwrites the books.
5. Restore replaces all data; there is no merge in v1. Reminders are rescheduled.
6. If Google Drive is unavailable, the user can restore from a manual `.gkbackup` file instead.

**Security and privacy**

- The Drive backup lives in the user’s own Google Drive app-data folder and is protected by the user’s Google account. It is not end-to-end encrypted by the app; Google’s terms apply. This must be disclosed in plain language before the user turns it on.
- The app team does not store backup data on its own servers.
- The manual fallback `.gkbackup` file uses a user-chosen password and AES-256-GCM encryption; the password is not recoverable. Use it only when the user does not want Google Drive backup or has no Google account.

**Fallback manual backup**

1. `More → Backup & Restore → Manual backup`
2. User sets a backup password (minimum 8 characters, show/hide, confirm).
3. The app creates one `.gkbackup` file and opens the Android share sheet. The user can send it to Google Drive, WhatsApp, or Files.
4. Restore works like the Google path, but the user picks the file and enters the backup password. If the password is forgotten, the file cannot be opened.

**Not in v1**

- Phone-number/OTP accounts.
- Multi-device merges or family sync.
- End-to-end encrypted Drive backup with a separate password or recovery key.
- Automatic backup to WhatsApp.
- Silent upload or background sync.

**Future:** optional private/end-to-end encrypted Drive backup, multi-device family sync, and account recovery. These must be explicit, consented features, never silent.

### App lock and forgot-PIN recovery

The app PIN is an optional privacy lock for a shared phone. It is not the encryption key for the local database; local data is encrypted at rest with an Android Keystore-backed key. That is what makes safe PIN reset possible.

- PIN setup is optional. If available, the user can enable fingerprint/face unlock with the PIN as fallback.
- On the lock screen, show **“PIN bhool gaye?”**
- **If Google Drive backup is linked:** verify the same Google account, then set a new app PIN. Local data remains intact.
- **If no Google backup is linked:** verify with the phone’s own screen lock (fingerprint, pattern, or phone PIN), then set a new app PIN. This uses Android’s device credential and needs no server.
- **If neither is available:** the user must reinstall. If a Google Drive backup exists, restore it after reinstall; if no backup exists, local data cannot be recovered.
- No security questions, recovery codes, or secret hints in v1.
- The app PIN is separate from the manual backup password. Forgetting the manual backup password is not recoverable; Google Drive backup avoids that problem because it has no separate backup password.

## 9. Money model, data model, and cross-book rules

### Ghar money model

Ghar has its own accounts: Cash, and optionally JazzCash, Easypaisa, or bank accounts. Account balances are tracked from opening balance plus transactions. Each account belongs to one book.

Ghar cash is divided into three conceptual pots:

- **Spendable cash:** money available for household spending.
- **Reserved for bills:** money set aside for specific bills.
- **Reserved for savings:** money set aside in savings goals.

The home card shows **“Kharch ke liye bacha”**:

> `Ghar cash (sum of Ghar account balances) − reserved bill balances − savings goal balances`

Spending envelopes are optional allocations *inside* spendable cash. They are funded pots, not hard caps. The sum of spending-envelope balances plus unallocated spendable cash equals spendable cash. A spending envelope may have an optional **weekly target**; the app shows “spent this week vs target,” but it never blocks spending or auto-resets. Envelope balances carry forward until spent or moved.

Bills and savings are funded pots outside spendable cash. Funding a bill or savings goal moves money from spendable into reserved. Marking a bill paid releases its reserve and creates an expense from the chosen account. If the bill was not fully funded, the remainder comes from spendable. A recurring bill advances its due date by one month (clamped to the last day of a shorter month). Savings contributions remain reserved until the user withdraws them.

Spending-envelope target arithmetic:

- `spent_this_week` = spending from that envelope in the current week.
- `target_left` = weekly target − spent_this_week. This is guidance only; it resets each week.
- No automatic rollover, no automatic funding, no hard block.

### Karobar ledger model

Karobar has its own accounts. Each sale, payment, expense, and transfer is a transaction.

- **Opening udhaar:** when adding a customer, the user may enter a “purana udhaar” opening balance. It increases the amount owed but is **not** counted as today’s sale and does not move cash.
- **Cash sale:** counts in sales and increases cash.
- **Credit sale:** counts in sales once, increases the customer’s outstanding balance, and does not increase cash.
- **Payment received:** increases cash and reduces the customer’s balance; it is **not** counted as a sale.
- **Overpayment:** allowed; the customer balance becomes negative and is shown as an advance/credit. Payments apply to the customer’s overall balance in v1; invoice-level allocation is deferred.
- **Aaj ki sale** = cash sales + credit sales recorded today.
- **Cash received** = cash sales + customer payments recorded today.
- **Udhaar baqi** = sum of positive customer balances. Advances are shown separately.
- **No profit number in v1.** Stock/cost of goods is not tracked, so the app shows sales, cash received, expenses, and outstanding udhaar only.

### Accounts and cross-book transfers

- Every account belongs to exactly one book. Ghar and Karobar each start with their own Cash account and may add their own wallet/bank accounts. Cash can be split logically between the two books by the user.
- A **cross-book transfer** moves money between an account in one book and an account in the other. It creates two linked transaction rows: the source account decreases, the destination account increases.
- **“Karobar se ghar ke liye nikala”** is a transfer, not a business expense and not household income. It increases Ghar spendable cash and is shown separately in reports.
- **“Ghar se karobar mein lagaya”** is a transfer, not household spending and not business income.
- Editing or deleting one side updates the linked side. Normal reports never combine Ghar and Karobar.

### Core entities

- **Book:** Ghar or Karobar.
- **Account:** cash, wallet, or bank; belongs to one book.
- **Transaction:** expense, income, transfer, sale, payment, opening balance; amount, category, contact, note, date, account.
- **Contact:** customer or family member tag.
- **SpendingEnvelope:** funded pot inside spendable cash; optional weekly target.
- **Bill:** name, amount, due date, recurrence (one-time or monthly), reserved balance.
- **SavingsGoal:** name, target, reserved balance.
- **CrossBookTransfer:** links the two transaction rows.

### Cross-book rules

1. Every transaction belongs to exactly one book.
2. Normal reports never combine Ghar and Karobar.
3. Cross-book transfers create linked rows and are excluded from income/expense totals.
4. Ghar spendable cash includes transfers in, but its income report excludes them.
5. Karobar does not show a “profit” figure in v1.
6. Reserved bill and savings balances are excluded from Ghar spendable cash; spending-envelope balances are not, because they are already part of spendable cash.

## 10. Visual and interaction direction

- Warm, trustworthy, local, not corporate-bank blue.
- Distinct mode accents: Ghar in deep teal; Karobar in indigo or amber. Never rely on color alone; always pair with icon and label.
- Large amounts and large touch targets (minimum 48dp).
- One-handed numeric keypad; categories as icon chips, recent first.
- Use Noto Naskh Arabic for Urdu UI text at small sizes for readability. Noto Nastaliq Urdu can be considered for the brand/headings only, after checking performance on low-end devices.
- Use Western digits (`1,234`) and `Rs` because that is how most users read money in Pakistan. Do not use Urdu numerals by default.
- Avoid text-heavy onboarding, stock illustrations of foreign finance, and excessive animation.
- Support RTL layouts and screen readers; test with real users, not only automated checks.

## 11. Technical direction

- Native Android: Kotlin + Jetpack Compose.
- Local-first: Room/SQLite; no app-owned backend required for v1.
- Reminders: WorkManager plus local notifications.
- Preferences: DataStore.
- Security: optional app PIN with fingerprint/face unlock; PIN recovery through the linked Google account or Android device credential; app-private storage; Android Keystore-backed local encryption; manual backup files encrypted with AES-256-GCM.
- Backup: Google Drive app-data folder via Google account authorization; latest 3 backups; daily WorkManager job on Wi-Fi and charging; manual encrypted file fallback.
- Privacy: no third-party analytics, advertising, or crash SDK in the v1 public build. The app makes no network calls until the user turns on Google Drive backup. Play Console aggregate vitals and opt-in pilot follow-ups are the measurement path. If opt-in event analytics is added later, it must be off by default and must never include amounts, names, notes, contacts, or free text.
- Min SDK: Android 7/8 class devices; test on low-RAM and low-storage hardware.
- Performance targets: cold start under roughly 2 seconds on a typical low-end device; app size kept small; 60fps not required for every screen, but no jank in the money-entry path.
- Testing: unit tests for money math and cross-book transfers; Google Drive backup/restore round trip; manual backup/restore round trip; PIN reset paths; RTL and localization checks; offline behavior; low-end device smoke tests.
- No SMS, contacts, location, or bank-linking permissions in v1. Google account permission is requested only when the user turns on backup or uses Google recovery.

## 12. Business model and trust

- Core Ghar and Karobar features are free.
- No ads in the core experience and no sale of user data.
- No account is required to use the app. A Google account is requested only when the user turns on Google Drive backup or uses Google-based PIN recovery.
- Google Drive backup is stored in the user’s own Google Drive app-data folder, protected by their Google account; it is not end-to-end encrypted by the app and is not stored on the app team’s servers.
- v1 has no monetization requirement; grant/CSR/partner funding or optional paid extras are decisions for later.
- If paid extras are introduced later, they should be non-essential conveniences for businesses — for example, branded receipts or multi-device backup — never the household budget, udhaar ledger, reports, or data export.
- No lending, credit, insurance, or investment offers inside the app.

## 13. Success metrics

**North star:** Weekly Active Books — a Ghar or Karobar book with at least three active days of entries in seven days.

Activation:

- First transaction completed within 5 minutes of first open.
- First envelope or customer created within the first session.

Habit:

- D7 and D30 retention.
- Median active days per week.
- Entries per active day.

Value:

- Percentage of Ghar users who view “Kharch ke liye bacha.”
- Percentage of Karobar users with at least one udhaar and one payment recorded.
- Percentage of “Dono” users who make at least one cross-book transfer.

Health:

- Crash-free sessions.
- Backup/restore success rate.
- Support contacts per 100 active users.
- Privacy or trust complaints.

Measurement in v1: because the app has no in-app analytics, pilot metrics come from opt-in weekly check-ins, user-shared anonymous summaries, and Play Console aggregate data. Public-launch D7/D30 retention will be measured only if opt-in event analytics is approved later.

## 14. Validation and rollout

### Before build

- 8–10 interviews with home-business households.
- Prototype test with 5 users: record an expense, add a customer udhaar and payment, and transfer shop money to home.
- Success bar: at least 4 of 5 complete the core tasks without help; expense entry in 15 seconds or less after practice.

### Pilot

- 20–30 households through a community or local partner for four weeks.
- Go/no-go signals: at least one in three pilot users records on three or more days in week four, and at least half say they would be disappointed if the app disappeared.

### Suggested sequence

1. Validation (roughly 2 weeks).
2. MVP build (roughly 8–10 weeks for a small team; confirm in the implementation plan).
3. Pilots and iteration (roughly 4 weeks).
4. Phase 2: multi-device sync, private/end-to-end encrypted Drive backup, invoices, supplier khata, voice entry, kameti.

## 15. Risks and mitigations

| Risk | Mitigation |
|---|---|
| Two modes make the app confusing | Mode choice in onboarding; hide unused mode; separate navigation; plain-language cross-book labels. |
| Users do not understand “owner’s drawing/capital” | Use “Karobar se ghar ke liye nikala” and “Ghar se karobar mein lagaya”; show a short explanation. |
| Feature creep | Freeze v1 scope; inventory, invoices, multi-device sync, voice, and lending are explicitly deferred. |
| Low-literacy users struggle | Large icons, Urdu/Roman Urdu, minimal text, test with real users; voice entry in Phase 2. |
| Data loss on phone loss | Google Drive auto-backup as the primary path; manual encrypted fallback; reminders; restore tested round-trip. If the user declines backup or loses Google account access, data may be unrecoverable. |
| Privacy/trust concerns | No bank linking, no OTP, no ads, no contacts/SMS access, local-only until Google backup is explicitly enabled; plain-language disclosure that Drive backup is protected by the Google account, not app-level end-to-end encryption. |
| Users forget the app PIN | App PIN is optional; use linked Google account or Android device credential for recovery; keep app PIN separate from the database encryption key. |
| Misleading business profit | Do not show “profit” without inventory/cost data; show sales, cash, expenses, and udhaar separately. |
| Weak retention | Habit-anchored reminders, 10-second entry, tiny first win, weekly value card; pilot before scaling. |
| Sustainability | Decide funding source before scale; keep core free; optional business conveniences later. |

## 16. Open decisions for later

- Final brand name and visual identity.
- Funding source for ongoing development and support.
- Pilot city/community and partner.
- Exact reminder wording and notification timing.
- Whether both modes should be usable behind one PIN or separate mode PINs.
- Whether to add opt-in, event-only analytics after the pilot.
- Phase 2 multi-device sync architecture and data-residency approach.

## 17. What is left to the builder

- Choose exact Android libraries and project structure.
- Define database schema, migrations, and backup file format.
- Choose the Google Drive authorization approach and verify that restore works on a fresh install with the same Google account.
- Design the reminder scheduling details within Android battery and notification constraints.
- Write the detailed implementation plan, milestones, and test plan after this design is approved.
