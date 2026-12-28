package pk.khidmat.gharkarobar.domain.model

class InvalidAmountException : IllegalArgumentException()

class InsufficientAccountBalanceException : IllegalStateException()

class InsufficientUnallocatedSpendableException : IllegalStateException()

class DuplicateBillPaymentException : IllegalStateException()

class LinkedEntryEditException : IllegalStateException()

class SystemItemException : IllegalStateException()

class ItemInUseException : IllegalStateException()
