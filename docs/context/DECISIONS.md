# Decisions Log — Ghar aur Karobar

Only locked decisions belong here. If a decision changes, update this file and `PROJECT_STATE.md`.

| ID | Decision | Why | Status |
|---|---|---|---|
| D-001 | Build **one app with two modes**: Ghar + Karobar, targeting households that run a small home business. | Existing apps split household budgeting and business khata; home-business money is mixed. | Locked |
| D-002 | Each book has its own accounts, and money moves between books through **linked cross-book transfers**. | Keeps household and business money separate while matching how cash actually moves. | Locked |
| D-003 | Ghar home number is **“Kharch ke liye bacha”** = Ghar cash − reserved bills − savings goals. | Honest available-to-spend number; avoids pretending a weekly cap is real money. | Locked |
| D-004 | Spending envelopes are **funded pots**, not hard caps. Weekly targets are guidance only; no auto-reset or blocked spending. | Matches envelope budgeting and irregular income. | Locked |
| D-005 | Bills and savings are **reserved pots** outside spendable cash. Funding moves money from spendable to reserved. | Prevents spending money already needed for bills or goals. | Locked |
| D-006 | Recurring bills are **one-time or monthly**. “Mark paid” creates an expense; monthly bills advance one month, clamped to month end. | Covers rent, school fee, utilities without full scheduling complexity. | Locked |
| D-007 | Karobar uses a simple customer ledger: opening udhaar, cash sale, credit sale, payment received. Overpayment becomes an advance. | Matches small-shop reality without invoices or inventory. | Locked |
| D-008 | No profit figure in v1. Show sales, cash received, expenses, outstanding udhaar. | Stock/cost of goods is not tracked; a profit number would mislead. | Locked |
| D-009 | Google Drive auto-backup is the **primary v1 backup**, with no separate backup password. | Manual encrypted files are too technical for most non-technical users. | Locked |
| D-010 | Manual encrypted `.gkbackup` file is the fallback (AES-256-GCM, minimum 8-char password). | Privacy-conscious users and users without a Google account still need backup. | Locked |
| D-011 | Google Drive backup is protected by the user’s Google account and is **not app-level end-to-end encrypted**. Disclose plainly. | No app server, no extra password; honest security model. | Locked |
| D-012 | Keep the latest **3** Google Drive backups. Auto-backup once a day on Wi-Fi + charging. | Limits storage and data use; protects against phone loss. | Locked |
| D-013 | App PIN is **optional** and is not the database encryption key. Local DB uses an Android Keystore-backed key. | Allows safe PIN reset without losing data. | Locked |
| D-014 | Forgot PIN: verify linked Google account, or phone screen lock if no Google backup. No security questions or recovery codes. | Simple recovery for legitimate owner; avoids weak fallback questions. | Locked |
| D-015 | No analytics/ad/crash SDK in v1. No network calls until Google Drive backup is enabled. | Trust is the feature for low-income users handling sensitive money data. | Locked |
| D-016 | Core features are free; no ads; no sale of data; no bank linking; no OTP; no app account required. | Removes barriers and aligns with user trust. | Locked |
| D-017 | Android first; Kotlin + Jetpack Compose; local-first Room/SQLite; `Long` paisa; `Asia/Karachi`; week Monday–Sunday. | Standard, testable, low-end-friendly stack. | Locked in plan direction |
| D-018 | Three UI languages: English, Roman Urdu, Urdu. Urdu is RTL. Western digits and `Rs`. | Matches target users; avoids Urdu numeral confusion. | Locked |

## Open decisions

- Final brand name and visual identity.
- Funding source for ongoing development and support.
- Pilot city/community and partner.
- Exact reminder wording and notification timing.
- Whether both modes use one PIN or separate mode PINs.
- Whether to add opt-in, event-only analytics after the pilot.
- Phase 2 multi-device sync architecture and data residency.
