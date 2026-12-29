# Project State — Ghar aur Karobar

**Last updated:** 2026-12-28  
**Workspace:** `E:\Khidmat`  
**Current stage:** MVP host-side implementation complete through Task 20; final whole-branch review, fix wave, and residual fixes done (`0ba5a50`). All Critical/Important review findings are resolved; connected/on-device QA is pending (no device/emulator), so not release-ready.

## Status at a glance

| Item | State |
|---|---|
| Product design | Approved |
| Backup design | Approved: Google Drive auto-backup primary, manual encrypted fallback |
| App PIN recovery | Approved: linked Google account or Android device credential |
| Implementation plan | Approved (20 tasks) |
| App code | Tasks 1–19 complete; Task 20 host-side deliverables complete. Final review, fix wave, and residual fixes committed through `0ba5a50`: 349 unit tests passing (0 failures), debug and androidTest builds passing, no open Critical/Important review findings. Device/emulator verification still pending — release not device-verified (R19). |
| Git repository | Initialized on branch `ghar-karobar-mvp` |
| Execution method | Subagent-driven development |

## What we are building

**Ghar aur Karobar** — one free, Urdu-first Android app for Pakistani households that also run a small home business.

- **Ghar:** household cash budgeting, spending envelopes, bills, savings goals.
- **Karobar:** customer udhaar/khata, cash and credit sales, payments, business expenses, simple cash summary.
- **Shared core:** local accounts, transactions, contacts, categories, reports, reminders, optional PIN, backup.
- One shared engine, two separate books. Money moves between them only through linked cross-book transfers.

## Key decisions already locked

1. **One app, two modes**, not a single mixed feature list. Target the home-business household.
2. **Ghar math:**
   - `Kharch ke liye bacha = Ghar cash − reserved bills − savings goals`
   - Spending envelopes are funded pots inside spendable cash, with optional weekly targets. They are not hard caps and do not auto-reset.
   - Bills and savings are reserved outside spendable cash.
   - Recurring bills are one-time or monthly; marking paid advances the next due date one month.
3. **Each book owns its accounts.** Cross-book transfers move money between accounts in the two books, create two linked rows, and are excluded from income/expense reports.
4. **Karobar ledger:**
   - Opening udhaar is not a sale.
   - Credit sale counts once in sales and increases customer balance.
   - Payment received is cash in, not a sale.
   - Overpayment becomes an advance.
   - No profit number in v1.
5. **Backup:**
   - Primary: Google Drive auto-backup in the app's private Drive app-data folder. No separate backup password. Daily on Wi-Fi + charging; latest 3 kept.
   - Fallback: manual password-protected `.gkbackup` file, AES-256-GCM.
   - Drive backup is protected by the Google account, not app-level end-to-end encryption; disclose this.
6. **App PIN:** optional privacy lock, not the database key. Forgot PIN → linked Google account verification or phone screen lock. Manual backup password is separate and unrecoverable if forgotten.
7. **Privacy/trust:** no ads, no analytics/ad/crash SDK, no bank linking, no OTP, no SMS/contacts/location permissions, no app account required. No network until Google Drive backup is enabled.
8. **Business model:** free core for v1; no monetization requirement yet. Future paid extras may only be non-essential business conveniences.

## Artifacts

| Artifact | Path |
|---|---|
| Product design | `docs/superpowers/specs/2026-12-28-ghar-karobar-app-design.md` |
| Implementation plan | `docs/superpowers/plans/2026-12-28-ghar-karobar-mvp.md` (drafted, 20 tasks) |
| Decisions log | `docs/context/DECISIONS.md` |
| Glossary | `docs/context/GLOSSARY.md` |
| Agent guide | `AGENTS.md` |
| Finance app scan | `%TEMP%\pk-finance-apps.xml` (previous research; not in repo) |

## Progress log

- **2026-12-28:** Scanned Pakistan finance apps; confirmed small-shop khata is crowded while household finance is thin for low-literacy, cash-first users.
- **2026-12-28:** Chose Approach A: one app, two modes (Ghar + Karobar), targeted at home-business households.
- **2026-12-28:** Wrote product design. Builder review raised five gaps; resolved them in the design: Ghar arithmetic, account ownership, Karobar ledger rules, telemetry, recurring bills.
- **2026-12-28:** User approved v1 design.
- **2026-12-28:** Reworked backup to Google Drive auto-backup as primary, manual encrypted fallback; added optional PIN and forgot-PIN recovery. User approved both.
- **2026-12-28:** Re-presented the complete design with all changes; user approved.
- **2026-12-28:** Loaded writing-plans skill; started the MVP implementation plan.
- **2026-12-28:** Created memory files (`AGENTS.md`, `PROJECT_STATE.md`, `DECISIONS.md`, `GLOSSARY.md`).
- **2026-12-28:** Finished the MVP plan: Tasks 1–20 cover scaffold, schema, money rules, ledger/Ghar/Karobar repositories, localization/components, settings/security, reports, shell, all screens, cross-book transfer UI, More screens, manual and Drive backup, PIN recovery, bill reminders, and pilot acceptance.
- **2026-12-28:** Self-reviewed the plan against the spec and added missing items: first-backup and stale/failed backup cards, “delete Drive backups”, quick-add Undo, optional post-income allocation prompt, account management, business-expense edit/delete, and receipt photos for business expenses.
- **2026-12-28:** User approved the plan and chose subagent-driven execution. Initialized git on branch `ghar-karobar-mvp`; preflight scan corrected contradictory test arithmetic/interfaces in the plan.
- **2026-12-28:** Task 1 complete: Android scaffold, Gradle 8.11.1 wrapper, app language enum and test.
- **2026-12-28:** Task 2 complete: Room ledger schema, entities, converters, DAOs, database, and database factory.
- **2026-12-28:** Tasks 3–9 complete: money calculators, ledger transfers, Ghar and Karobar repositories, typed trilingual UI strings/components, settings/Keystore secret store, taxonomy/search/monthly reports.
- **2026-12-28:** Task 10 complete: app container, onboarding, two-book shell; fix round corrected action routes, onboarding progress label, and restored existing Urdu copy.
- **2026-12-28:** Task 11 complete: Ghar home/Hisaab/Bachat screens, forms, income allocation, undo, bill confirmation, receipt photo; fix round moved thumbnail decode off main thread with downsampling and added explicit bill-pay completion signal.
- **2026-12-28:** Task 12 complete: Karobar home/customers/Hisaab screens, cash and credit sales, payments with advances, business expenses, reminder share-sheet builder, and search; review approved with 5 minor notes deferred.
- **2026-12-28:** Task 13 complete: cross-book transfer sheet with linked edit/delete, monthly reports screen, and Hisaab transfer affordances; fix round added synchronous in-flight write guard so double-tap cannot duplicate linked transfer pairs.
- **2026-12-28:** Task 14 complete: More screens (language, mode, accounts, categories, family, privacy), live theme/string switching without restart, and shell mode-change routing; aligned Karobar category kind to `BUSINESS_EXPENSE` per brief.
- **2026-12-28:** Task 15 complete: validated backup archive codec (manifest/data SHA-256, deterministic ZIP order, limits/traversal rejection), manual `.gkbackup` AES-256-GCM/PBKDF2 cipher, and atomic restore with encrypted pre-restore safety snapshot and staged receipt photos.
- **2026-12-28:** Task 16 complete: Google Drive backup core (app-data-folder-only API store, scoped Play Services auth, link/backup/prune/restore/deleteAll repository, auto-backup coordinator, WorkManager daily Wi-Fi+charging scheduler), only `INTERNET` permission added; review approved with 6 minor notes deferred.
- **2026-12-28:** Task 17 complete: Drive backup screen (disclosure-confirmed enable, backup-now, list/restore, unlink, delete-all), manual `.gkbackup` export/share and file restore, onboarding restore-only flow, and daily backup nudge card; fix round fixed enabled-list loading/VM retention, onboarding restore-complete recreate handoff, and disclosure gating.
- **2026-12-28:** Task 18 complete: optional app PIN (PBKDF2, lockout, encrypted store), biometric unlock, lock gate and 60s background grace, PIN settings, and Google-account / device-credential recovery; review approved with 8 minor notes deferred and device UI smoke test still pending.
- **2026-12-28:** Task 19 complete: opt-in local bill reminders (09:00 Asia/Karachi schedule, work before due/overdue, WorkManager one-time work), notification channel/worker, Android 13+ permission flow in More, trilingual notification copy, and reschedule triggers; review approved with 5 minor notes deferred, on-device notification flow still pending.
- **2026-12-28:** Task 20 host-side complete: instrumented smoke test, androidTest orchestrator setup, QA checklist, privacy/permission audit (no forbidden permissions or analytics/ads/crash SDKs; only app-added INTERNET + POST_NOTIFICATIONS), adaptive launcher icon, README, 327 unit tests passing, debug + unsigned release builds passing. `connectedDebugAndroidTest` and on-device manual QA are pending because no device/emulator exists; Task 20 is not marked complete and release is not device-verified (Ruling R19).
- **2026-12-28:** Final whole-branch review completed: no Critical; 4 Important findings. Single fix wave committed at `f9c9884` (backup restore semantic validation, create forms staying open until async save completes, quick-add refresh/repository taxonomy validation, Drive enable scheduling). Scoped re-review: I1–I3 addressed; I4 still open and I1's negative-reserve check rejects legitimate overspent spending-envelope backups. 341 unit tests pass, debug/androidTest builds pass; remaining findings surfaced to user per no-second-fix-wave rule.
- **2026-12-28:** User approved fixing the two residual Important findings. Residual fixes committed at `4c25dbc` (overspent-envelope restore validation; fresh restore-list cleanup and `requestBackupNow` scheduling) and `0ba5a50` (in-flight Back race during fresh restore list). Scoped re-reviews closed all findings with 0 Critical/Important open and one Minor edge deferred. Host verification: 349 unit tests pass, `assembleDebug` and `assembleDebugAndroidTest` pass. Device/emulator gate R19 remains open; not release-ready.

## Next steps

1. Run pilot acceptance on a real device/emulator: `.\gradlew.bat connectedDebugAndroidTest` and execute `docs/qa/2026-12-28-pilot-acceptance.md`. Task 20's device gate and release readiness remain open until this passes.
2. Decide branch integration for `ghar-karobar-mvp`: repository has no `main`/base branch yet, so choose merge/create base, push + PR, or keep as-is.
3. Use `docs/superpowers/plans/2026-12-28-ghar-karobar-mvp.md` and the SDD ledger at `.superpowers/sdd/2026-12-28-ghar-karobar-mvp/progress.md` for remaining deferred minors.

## Risks to keep visible

- Two modes can still feel cluttered; keep mode separation and plain-language cross-book labels.
- Users may not turn on Google Drive backup; keep the prompt simple and never silent.
- Google Drive backup is not app-level end-to-end encrypted; disclose clearly.
- Forgot PIN recovery must not create a bypass; use only linked Google account or device credential.
- Manual backup password cannot be recovered.
- Recurring bills and week boundaries must be tested around month-end, leap years, and `Asia/Karachi`.
- Data loss on reinstall if the user declined backup or lost Google account access.

## Session notes for the next agent

- The user wants **small chunks**, not huge single responses.
- Do not re-ask design questions that are already settled; read `DECISIONS.md` first.
- The user uses simple English; keep explanations plain.
- The plan is approved and execution is underway in subagent-driven mode on `ghar-karobar-mvp`.
- Resume from `.superpowers/sdd/2026-12-28-ghar-karobar-mvp/progress.md`; do not re-dispatch completed tasks.
