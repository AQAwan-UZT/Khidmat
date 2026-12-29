# Khidmat — Ghar aur Karobar

![Platform](https://img.shields.io/badge/Platform-Android-3DDC84?logo=android&logoColor=white)
![Language](https://img.shields.io/badge/Language-Kotlin-7F52FF?logo=kotlin&logoColor=white)
![UI](https://img.shields.io/badge/UI-Jetpack%20Compose-4285F4)
![License](https://img.shields.io/badge/License-MIT-green)

**One free, Urdu-first Android app for Pakistani households that run a small home business.**

Khidmat brings two separate money workspaces into one app:

- **Ghar** — household cash budgeting, spending envelopes, bills, and savings goals.
- **Karobar** — customer udhaar/khata, cash and credit sales, payments, business expenses, and a simple cash summary.

The app is local-first. Google Drive backup is opt-in, with an encrypted manual `.gkbackup` fallback.

## Highlights

- **Two books, one engine** — Ghar and Karobar keep separate accounts while sharing a single money engine.
- **Trilingual** — English, Roman Urdu, and Urdu with RTL support.
- **Privacy by default** — no ads, no analytics SDKs, no bank/wallet linking, and no network calls until backup is enabled.
- **Local encryption** — local data is encrypted at rest with an Android Keystore-backed key.
- **Backup that stays yours** — Google Drive backup is opt-in; manual backups use AES-256-GCM with a user-chosen password.
- **Built for real cash flows** — money is stored as integer paisa, never floating point.

## Tech Stack

- **Language:** Kotlin
- **UI:** Jetpack Compose, Material 3
- **Storage:** Room / SQLite
- **Security:** Android Keystore, AES-256-GCM, optional PIN
- **Backup:** Google Drive API (opt-in), encrypted `.gkbackup` files
- **Build:** Gradle

## Privacy & Security

- Core Ghar and Karobar features are free.
- No ads, user-data sales, analytics, advertising, or crash SDKs in the public build.
- No bank/wallet linking, OTP, SMS, contacts, or location permissions in v1.
- Google Drive backup is protected by the user's Google account, not app-level end-to-end encryption.
- A forgotten manual backup password cannot be recovered.
- Never commit keystores, signing passwords, Google OAuth credentials, `google-services.json`, or real user backups.

## Getting Started

### Prerequisites

- **JDK 17** (for example OpenJDK 17)
- **Android SDK 35** (compileSdk/targetSdk 35, minSdk 26) with build-tools and platform-tools
- Point Gradle at the SDK in `local.properties` (`sdk.dir=...`) or `ANDROID_HOME`; `local.properties` is ignored by git
- A connected Android device or emulator is needed only for connected instrumented tests and manual QA

### Build and test

Run from the repository root on Windows PowerShell:

```powershell
git clone https://github.com/AQAwan-UZT/Khidmat.git
cd Khidmat

# Debug build
.\gradlew.bat assembleDebug

# Unit tests (Robolectric/JUnit)
.\gradlew.bat testDebugUnitTest

# Connected instrumented tests (device/emulator required)
.\gradlew.bat connectedDebugAndroidTest

# Release build (unsigned APK)
.\gradlew.bat assembleRelease
```

`assembleRelease` produces an **unsigned** release APK under `app/build/outputs/apk/release/`. Pilot signing must be configured outside version control.

## Project Structure

```text
app/src/main/java/pk/khidmat/gharkarobar/
├── data/        # Local database, repositories, backup, Drive sync, security
├── domain/      # Money rules and business logic
└── ui/          # Compose screens, components, and navigation
```

## Documentation

- Product design spec: `docs/superpowers/specs/2026-12-28-ghar-karobar-app-design.md`
- MVP implementation plan: `docs/superpowers/plans/2026-12-28-ghar-karobar-mvp.md`
- Pilot acceptance / manual QA checklist: `docs/qa/2026-12-28-pilot-acceptance.md`
- Project context and decisions: `docs/context/PROJECT_STATE.md`, `docs/context/DECISIONS.md`, `docs/context/GLOSSARY.md`

## Status

MVP host-side implementation is complete with unit tests, debug builds, and instrumented-test builds passing. Connected-device QA is still pending, so this is not yet release-verified.

## License

This project is licensed under the [MIT License](LICENSE).
