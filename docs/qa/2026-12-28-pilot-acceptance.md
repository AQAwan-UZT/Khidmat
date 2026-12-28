# Ghar aur Karobar — Pilot Acceptance Checklist

**Status: Device/emulator verification: PENDING.** No Android device or emulator is available in the build environment (`adb devices` lists none and `E:\AndroidSdk` has no `emulator` directory). Therefore **connected/instrumented tests (`AppSmokeTest`, `KeystoreSecretStoreTest`) and all on-device manual QA items below are PENDING and must not be marked complete until run on a real device/emulator.** Host-side builds, unit tests, androidTest compilation, and the privacy/permission audit passed as recorded below.

How to use: tick `[x]` only when the check passes on a device/emulator. If a check fails, leave it unticked and record the device, steps, and outcome under notes. Re-run all checks on the pilot build before release sign-off.

## Host-side audit result (passed on the build host)

- **Privacy/permission audit: PASSED (host-side merged-manifest audit).**
  - Debug build: `.\gradlew.bat assembleDebug` succeeded.
  - Merged manifest inspected: `app/build/intermediates/merged_manifests/debug/processDebugManifest/AndroidManifest.xml`.
  - Actual merged permissions:
    - `android.permission.INTERNET` (app-added)
    - `android.permission.POST_NOTIFICATIONS` (app-added)
    - `android.permission.USE_BIOMETRIC` (merged from `androidx.biometric:biometric:1.1.0`)
    - `android.permission.USE_FINGERPRINT` (merged from `androidx.biometric:biometric:1.1.0`)
    - `android.permission.WAKE_LOCK` (merged from WorkManager)
    - `android.permission.ACCESS_NETWORK_STATE` (merged from WorkManager)
    - `android.permission.RECEIVE_BOOT_COMPLETED` (merged from WorkManager)
    - `android.permission.FOREGROUND_SERVICE` (merged from WorkManager)
    - `pk.khidmat.gharkarobar.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` (signature-level permission from AndroidX Core)
  - App-added permissions are only `INTERNET` and `POST_NOTIFICATIONS`.
  - Forbidden-permission search command: `Select-String -Path app/build/intermediates/merged_manifests/debug/processDebugManifest/AndroidManifest.xml -Pattern <term> -SimpleMatch` for each of `READ_CONTACTS`, `WRITE_CONTACTS`, `GET_ACCOUNTS`, `ACCESS_FINE_LOCATION`, `ACCESS_COARSE_LOCATION`, `RECEIVE_SMS`, `READ_SMS`, `SEND_SMS`, `CAMERA`, `READ_EXTERNAL_STORAGE`, `WRITE_EXTERNAL_STORAGE`. Result: **all 11 absent; none present.**
  - Analytics/ads/crash SDK search: searched `app/build.gradle.kts` and `gradle/libs.versions.toml` for `firebase`, `crashlytics`, `sentry`, `bugsnag`, `mixpanel`, `amplitude`, `appsflyer`, `adjust`, `admob`, `play-services-ads`, `analytics`, `facebook`, `unityads`, `vungle`, `ironsource`; no matches. Also searched `.\gradlew.bat :app:dependencies --configuration debugRuntimeClasspath` output for the same terms; no matches. Source search found only the privacy-copy strings in `UiStrings.kt`; no SDK usage.
  - Google auth/network eager-call check: `KhidmatApp` only lazily creates `AppContainer`; `MainActivity` only creates the container and reschedules local bill reminders; `AppContainer` constructs `PlayServicesGoogleDriveAuth(appContext)` (constructor stores only the application context and performs no auth/network call) and schedules Drive backup WorkManager work only when persisted `backupEnabled` is true. `GoogleDriveAuth.silent`/`beginAuthorization`/`completeAuthorization` are called only from user backup/restore actions in `BackupViewModel`/`BackupScreen` and user PIN recovery in `PinRecoveryScreen`; Drive auto-backup calls them only from `DriveBackupWorker` after opt-in. No eager token or Drive API call was found in `Application`, `Activity`, or `AppContainer`.
- **Unit tests:** `.\gradlew.bat testDebugUnitTest` — BUILD SUCCESSFUL (327 tests, 0 failures/errors/skipped).
- **Instrumented test compilation:** `.\gradlew.bat assembleDebugAndroidTest` — BUILD SUCCESSFUL. Execution is PENDING (no device/emulator).
- **Release build:** `.\gradlew.bat assembleRelease` — BUILD SUCCESSFUL in 17m 39s; produced unsigned `app/build/outputs/apk/release/app-release-unsigned.apk` (29,833,486 bytes).
- **Connected tests (`.\gradlew.bat connectedDebugAndroidTest`): PENDING — no device/emulator available.** Includes `AppSmokeTest` (fresh-install six-step smoke path) and `KeystoreSecretStoreTest`.
- **TDD / compile-only proof for `AppSmokeTest`:** compilation proved via `assembleDebugAndroidTest`; no runtime result is claimed until a device/emulator runs it.

## 1. Offline first

- [ ] Turn on airplane mode and open the app; onboarding completes fully offline.
- [ ] All core Ghar actions work offline (expense, income, bill, savings goal, envelope, account, categories, family, ledger edit/delete).
- [ ] All core Karobar actions work offline (customer, cash sale, credit sale/udhaar, payment, business expense, customer ledger, WhatsApp reminder share sheet).
- [ ] Reports open and show correct monthly figures offline.
- [ ] Manual backup creates a `.gkbackup` file offline.
- [ ] Manual restore from a `.gkbackup` file works offline.
- [ ] No Google sign-in, network prompt, or Drive prompt appears during normal use; the only time a Google/Drive prompt appears is after tapping a Drive backup/restore action.

## 2. Ghar math

- [ ] Home card shows `Kharch ke liye bacha = Ghar cash − reserved bills − savings goals`.
- [ ] Funding a bill lowers `Kharch ke liye bacha` by the funded amount.
- [ ] Funding a savings goal lowers `Kharch ke liye bacha` by the funded amount.
- [ ] Paying a fully funded bill leaves `Kharch ke liye bacha` unchanged.
- [ ] Spending from an envelope lowers `Kharch ke liye bacha` by the spend amount.
- [ ] An envelope balance can go negative and the expense is not blocked.
- [ ] Weekly target is shown as guidance only, is never a cap, and resets on Monday in `Asia/Karachi` (test near midnight).
- [ ] An unused envelope balance carries forward to the next week (not auto-reset).
- [ ] Quick expense snackbar offers Undo; tapping Undo restores the previous balance.
- [ ] Saving income shows the optional "Bills/rasoi ke liye alag karein?" prompt.
- [ ] Allocating part of income lowers unallocated spendable without changing Ghar cash.
- [ ] Adding a wallet or bank account with an opening balance includes it in that book's cash and never shows it in the other book.

## 3. Bills

- [ ] A monthly bill due Jan 31 advances to Feb 28 (or Feb 29 in a leap year) when marked paid.
- [ ] Marking a bill paid twice quickly creates only one expense and advances it once.
- [ ] Paying an unfunded bill lowers `Kharch ke liye bacha` by the unfunded shortfall.

## 4. Karobar

- [ ] Opening udhaar on a new customer is not counted as a sale.
- [ ] A credit sale counts once in sales and does not count as cash received.
- [ ] A payment counts as cash received and not as a sale.
- [ ] An overpayment shows as an advance (negative customer balance/advance card).
- [ ] No profit or `munafa` number appears anywhere in Karobar.
- [ ] WhatsApp reminder opens the Android share sheet with the reminder text and does not send by itself.

## 5. Cross-book

- [ ] A transfer from Ghar to Karobar works.
- [ ] A transfer from Karobar to Ghar works.
- [ ] Both account balances and the Ghar home `Kharch ke liye bacha` update after a transfer.
- [ ] Reports do not count cross-book transfers as income or expense.
- [ ] Editing a transfer from either book updates both linked rows.
- [ ] Deleting a transfer from either book removes both linked rows.
- [ ] A transfer above the source account balance is blocked with an error.

## 6. Manual backup

- [ ] Entering an 8+ character password creates a `.gkbackup` file and opens the share sheet.
- [ ] A password shorter than 8 characters is rejected.
- [ ] Restoring with the wrong password fails cleanly.
- [ ] Restoring a truncated file fails cleanly.
- [ ] Restoring a tampered/corrupted file fails cleanly.
- [ ] Live data is unchanged after any failed restore.
- [ ] A valid restore replaces all data and creates a pre-restore safety file first.
- [ ] The warning that a forgotten manual backup password is unrecoverable is shown, and a forgotten password cannot be bypassed.
- [ ] On first launch the restore screen offers both Google Drive restore and restore from a `.gkbackup` file.

## 7. Google Drive backup

- [ ] The disclosure ("protected by your Google account; not end-to-end encrypted by this app") appears before account access.
- [ ] No Google or network activity occurs before the user opts in to Drive backup.
- [ ] The first backup uploads a backup file to the app's Drive app-data folder.
- [ ] Three timed backups leave exactly three remote backup files (latest 3 kept).
- [ ] Choosing a different/wrong Google account is refused.
- [ ] Disconnect and reconnect Google Drive backup works.
- [ ] Wi-Fi + charging constraints are visible when inspecting the scheduled WorkManager work.
- [ ] Restoring on a fresh install replaces data, sets onboarding complete, and reschedules reminders.
- [ ] After the third entry, the "Apna hisaab mehfooz karein" card appears once and stays gone after tapping "Abhi nahi".
- [ ] With backup on, a backup older than 7 days or a failed backup attempt shows "Backup ki yaad" at most once a day and does not block entering the app.
- [ ] "Drive se saare backup delete karein" removes only this app's backup files and leaves backup enabled.
- [ ] Tested on a real device with a test Google account.
- [ ] Inspect the app's private app-data folder: it contains only `khidmat-backup-*.gkar` (no other backup artifacts).

## 8. PIN

- [ ] Enable App PIN and confirm it is optional (can be skipped/left off).
- [ ] Cold start shows the PIN gate and blocks access until the correct PIN is entered.
- [ ] Wrong PIN attempts show remaining tries.
- [ ] 5 wrong attempts lock out entries for the lockout period.
- [ ] Correct PIN unlocks the app.
- [ ] Biometric unlock works when available.
- [ ] Backgrounding for more than 60 seconds locks the app again.
- [ ] Change PIN requires the current PIN.
- [ ] Turn off PIN requires the current PIN.
- [ ] Google recovery clears the PIN only for the linked Google account.
- [ ] Device-lock recovery appears only when no Google backup is linked.
- [ ] Cancelling Google or device-lock recovery leaves the PIN set.
- [ ] After a successful recovery the new-PIN screen appears; skipping it leaves PIN off.

## 9. Notifications

- [ ] Turning on the reminders switch asks for notification permission only at that moment.
- [ ] A bill due today or overdue produces one local notification (at 9:00 local time per scheduled reminder).
- [ ] Paid or archived bills do not produce notifications.
- [ ] Denying notification permission leaves reminders off and the rest of the app fully usable.

## 10. Low-end device

- [ ] Install and run on an Android 8–10 device with 2 GB RAM (or equivalent emulator).
- [ ] Onboarding to first expense takes under 60 seconds.
- [ ] At 1.3x font scale, primary buttons are not clipped.
- [ ] Urdu layout is right-to-left (RTL).
- [ ] Amounts keep `Rs` and Western digits in all three languages.

## Notes / failures

_Record device, steps, and observed behavior for any failed check here._

## Sign-off (one line)

Date: ________  Device model: ________  Android version: ________  Tester initials: ________

Device/emulator run status: PENDING (no device/emulator available in this environment) — do not sign off as device-verified until all above checks are executed.
