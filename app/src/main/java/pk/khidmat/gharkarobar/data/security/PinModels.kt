package pk.khidmat.gharkarobar.data.security

data class PinRecord(
    val salt: ByteArray,
    val hash: ByteArray,
    val iterations: Int,
    val failedAttempts: Int = 0,
    val lockedUntilEpochMillis: Long = 0,
)

sealed interface PinVerificationResult {
    data object Success : PinVerificationResult
    data object NotSet : PinVerificationResult
    data class Wrong(val attemptsLeft: Int) : PinVerificationResult
    data class Locked(val untilEpochMillis: Long) : PinVerificationResult
}

class InvalidPinException : IllegalArgumentException("PIN must be 4 to 6 digits")

sealed interface RecoveryMethod {
    data object Google : RecoveryMethod
    data object DeviceLock : RecoveryMethod
    data object None : RecoveryMethod
}
