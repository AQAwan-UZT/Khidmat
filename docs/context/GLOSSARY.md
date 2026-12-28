# Glossary — Ghar aur Karobar

Plain-language terms used in the product and code.

| Term | Meaning |
|---|---|
| **Ghar** | Household workspace: budgets, expenses, bills, savings. |
| **Karobar** | Business workspace: customer udhaar/khata, sales, payments, business expenses. |
| **Ghar cash** | Sum of account balances in the Ghar book. |
| **Spendable cash** | Ghar cash minus reserved bill money minus savings goal balances. |
| **Kharch ke liye bacha** | The main Ghar home number: spendable cash available now. |
| **Spending envelope** | A funded pot inside spendable cash for a category such as Rasoi or Transport. Optional weekly target is guidance only. |
| **Weekly target** | Optional amount the user aims to spend in a week. Not a cap. Resets as a guidance counter; envelope balance does not auto-reset. |
| **Bill reserve** | Money set aside for a specific bill; excluded from spendable cash until paid. |
| **Savings goal** | A reserved pot for a target; excluded from spendable cash until withdrawn. |
| **Cross-book transfer** | Linked pair of transactions moving money from a Ghar account to a Karobar account or reverse. Not income or expense. |
| **“Karobar se ghar ke liye nikala”** | Plain-language label for owner’s drawing: Karobar → Ghar. |
| **“Ghar se karobar mein lagaya”** | Plain-language label for owner’s capital: Ghar → Karobar. |
| **Purana udhaar** | Opening customer balance entered when adding an existing customer. Not counted as today’s sale. |
| **Credit sale** | Sale on udhaar: counts in sales, increases customer balance, does not increase cash. |
| **Cash sale** | Sale paid in cash: counts in sales and increases cash. |
| **Payment received** | Customer pays part or all of udhaar: increases cash, reduces customer balance, not a sale. |
| **Advance** | Negative customer balance after overpayment; the business owes the customer credit. |
| **Udhaar baqi** | Sum of positive customer balances (money customers owe). |
| **Aaj ki sale** | Cash sales + credit sales recorded today. |
| **Cash received** | Cash sales + customer payments recorded today. |
| **`.gkbackup`** | Manual encrypted backup file; user-chosen password; unrecoverable if forgotten. |
| **Google Drive backup** | App-data-folder backup tied to the user’s Google account; no separate backup password. Not end-to-end encrypted by the app. |
| **App PIN** | Optional privacy lock. Not the database key. |
| **PIN recovery** | Linked Google account verification or Android device credential. No security questions. |
| **Week** | Monday through Sunday in `Asia/Karachi`. |
| **Paisa** | Stored money unit as integer; 1 rupee = 100 paisa. Display uses `Rs`. |
