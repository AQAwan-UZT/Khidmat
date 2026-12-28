# Ghar aur Karobar

One free, Urdu-first Android app for Pakistani households that run a small home business. It has one shared money engine and two separate workspaces: **Ghar** (household budgeting) and **Karobar** (customer udhaar/khata and business cash tracking). Data is local-first; Google Drive backup is opt-in, with an encrypted manual `.gkbackup` fallback.

## Prerequisites

- **JDK 17** (for example OpenJDK 17).
- **Android SDK 35** (compileSdk/targetSdk 35, minSdk 26) with build-tools and platform-tools.
- Point Gradle at the SDK in `local.properties` (`sdk.dir=...`) or `ANDROID_HOME`; `local.properties` is ignored by git.
- A connected Android device or emulator is needed only for connected instrumented tests and manual QA.

## Build and test commands (Windows PowerShell)

Run from the repository root:

| Purpose | Command |
| --- | --- |
| Unit tests (Robolectric/JUnit) | `.\gradlew.bat testDebugUnitTest` |
| Connected instrumented tests (device/emulator required) | `.\gradlew.bat connectedDebugAndroidTest` |
| Compile instrumented tests without a device | `.\gradlew.bat assembleDebugAndroidTest` |
| Debug build | `.\gradlew.bat assembleDebug` |
| Release build (unsigned APK) | `.\gradlew.bat assembleRelease` |

`connectedDebugAndroidTest` runs `AppSmokeTest` and the Keystore instrumented test with the AndroidX Test Orchestrator and clears package data before each test. If no device or emulator is available it cannot run; record that status in the QA checklist. `assembleRelease` produces an **unsigned** release APK under `app/build/outputs/apk/release/`. Pilot signing must be configured outside version control.

## Documentation locations

- Product design spec: `docs/superpowers/specs/2026-12-28-ghar-karobar-app-design.md`
- MVP implementation plan: `docs/superpowers/plans/2026-12-28-ghar-karobar-mvp.md`
- Pilot acceptance / manual QA checklist: `docs/qa/2026-12-28-pilot-acceptance.md`
- Project context and decisions: `docs/context/PROJECT_STATE.md`, `docs/context/DECISIONS.md`, `docs/context/GLOSSARY.md`

## No-secrets rule

Never commit keystores, signing passwords, Google client secrets/OAuth credentials, `google-services.json`, or real user backups (`.gkbackup`, `.gkar`, or database exports). Keep signing configuration outside version control. Manual backup files use a user-chosen password and are not recoverable if forgotten.
