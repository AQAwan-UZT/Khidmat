# AGENTS.md — Ghar aur Karobar

Project memory for any AI agent or developer working in `E:\Khidmat`.

## Read these first

1. `docs/context/PROJECT_STATE.md` — where we are and what is next.
2. `docs/context/DECISIONS.md` — locked product decisions.
3. `docs/context/GLOSSARY.md` — product terms and money rules.
4. `docs/superpowers/specs/2026-12-28-ghar-karobar-app-design.md` — approved product design.
5. `docs/superpowers/plans/2026-12-28-ghar-karobar-mvp.md` — implementation plan, once written.

## Project

- **Working title:** Ghar aur Karobar (project: Khidmat)
- **What:** One free, Urdu-first Android app for Pakistani households that run a small home business.
- **Shape:** One shared money engine + two separate workspaces: **Ghar** (household budgeting) and **Karobar** (customer udhaar/khata and business cash tracking).
- **Primary user:** low-to-lower-middle-income home-business household, cash-first, irregular income, entry-level Android, Urdu/Roman Urdu preferred.
- **Platform:** Android first. Kotlin + Jetpack Compose, local-first Room/SQLite.
- **Workspace:** `E:\Khidmat` (Windows, PowerShell).

## Approval state

- Product design: **approved**.
- Google Drive auto-backup as primary v1 backup: **approved**.
- App PIN recovery through linked Google account or phone screen lock: **approved**.
- Implementation plan: **drafted and self-reviewed; awaiting user review**.
- App code: **not started**.
- Implementation method: **not chosen yet**.

Do not start app code until the implementation plan is reviewed, the user chooses an execution method, and the required implementation skill is loaded.

## Working preferences

- Keep replies and tool work in **small chunks**; the user has asked us to avoid single huge output dumps.
- Be direct and concise. Do not recap what is already in memory files unless asked.
- Before changing product behaviour, read the spec and this memory. If a decision changes, update `DECISIONS.md`.
- After any material step, update `PROJECT_STATE.md`.
- Design and plan documents are the source of truth; do not silently diverge from them.
- Use `E:\Khidmat` as the project root.

## Hard constraints

- Core Ghar and Karobar features are free.
- No ads in the core flow; no sale of user data.
- No bank/wallet linking, OTP, SMS, contacts, or location permissions in v1.
- No app account required. A Google account is requested only when the user turns on Google Drive backup or uses Google-based PIN recovery.
- No analytics, advertising, or crash SDK in the v1 public build. The app makes no network call until Google Drive backup is enabled.
- Google Drive backup is protected by the user's Google account, not end-to-end encrypted by the app. Disclose this plainly.
- Manual `.gkbackup` fallback uses a user password, minimum 8 characters, AES-256-GCM, and a salted KDF. Forgotten manual backup password is unrecoverable.
- App PIN is optional and is not the database encryption key. Local data is encrypted at rest with an Android Keystore-backed key.
- Money is stored as integer paisa (`Long`), never floating point.
- Timezone for business logic: `Asia/Karachi`. Week = Monday to Sunday.
- Ghar home number is **“Kharch ke liye bacha”** = Ghar cash − reserved bills − savings goals.
- Karobar does not show a profit number in v1.
- Three app languages: English, Roman Urdu, Urdu. Urdu is RTL. Use Western digits and `Rs`.
- Latest 3 Google Drive backups kept; auto-backup runs once a day on Wi-Fi + charging.

## Current next step

Ask the user to review the completed MVP implementation plan at:

`docs/superpowers/plans/2026-12-28-ghar-karobar-mvp.md`

and choose an execution method: **subagent-driven** (`subagent-driven-development`) or **native** (`executing-plans`). Do not start app code until the plan is approved and the method is chosen.
