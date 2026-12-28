package pk.khidmat.gharkarobar.domain.model

enum class BookType { GHAR, KAROBAR }

enum class AccountKind { CASH, WALLET, BANK }

enum class ContactKind { CUSTOMER, FAMILY }

enum class CategoryKind { EXPENSE, INCOME, BUSINESS_EXPENSE }

enum class TxnKind {
    EXPENSE,
    INCOME,
    SALE_CASH,
    SALE_CREDIT,
    PAYMENT_RECEIVED,
    CUSTOMER_OPENING_BALANCE,
    TRANSFER_OUT,
    TRANSFER_IN,
    CROSS_BOOK_OUT,
    CROSS_BOOK_IN,
}

enum class ReserveKind { SPENDING_ENVELOPE, BILL, SAVINGS_GOAL }

enum class ReserveMovementKind {
    FUND,
    RELEASE,
    SPEND,
    BILL_PAYMENT,
    SAVINGS_CONTRIBUTION,
    SAVINGS_WITHDRAWAL,
}

enum class BillRecurrence { ONE_TIME, MONTHLY }
