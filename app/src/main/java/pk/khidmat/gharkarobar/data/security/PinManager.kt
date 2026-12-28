package pk.khidmat.gharkarobar.data.security

import java.security.MessageDigest
import java.security.SecureRandom
import java.time.Clock
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import pk.khidmat.gharkarobar.domain.time.DateRanges

class PinManager(
    private val store: PinStore,
    private val clock: Clock = Clock.system(DateRanges.KARACHI),
    private val iterations: Int = 210_000,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.Default,
) {
    private val secureRandom = SecureRandom()

    suspend fun setPin(pin: CharArray) {
        try {
            if (!isValidPin(pin)) throw InvalidPinException()
            val record = withContext(ioDispatcher) {
                val salt = ByteArray(SALT_BYTES).also { secureRandom.nextBytes(it) }
                val hash = derive(pin, salt, iterations)
                PinRecord(
                    salt = salt,
                    hash = hash,
                    iterations = iterations,
                    failedAttempts = 0,
                    lockedUntilEpochMillis = 0L,
                )
            }
            withContext(ioDispatcher) { store.write(record) }
        } finally {
            pin.fill('\u0000')
        }
    }

    suspend fun verify(pin: CharArray, nowMillis: Long = clock.millis()): PinVerificationResult {
        try {
            val record = withContext(ioDispatcher) { store.read() }
                ?: return PinVerificationResult.NotSet
            if (nowMillis < record.lockedUntilEpochMillis) {
                return PinVerificationResult.Locked(record.lockedUntilEpochMillis)
            }
            if (!isValidPin(pin)) {
                return recordFailure(record, nowMillis)
            }
            val matches = withContext(ioDispatcher) {
                val candidate = derive(pin, record.salt, record.iterations)
                try {
                    MessageDigest.isEqual(candidate, record.hash)
                } finally {
                    candidate.fill(0)
                }
            }
            if (matches) {
                withContext(ioDispatcher) {
                    store.write(record.copy(failedAttempts = 0, lockedUntilEpochMillis = 0L))
                }
                return PinVerificationResult.Success
            }
            return recordFailure(record, nowMillis)
        } finally {
            pin.fill('\u0000')
        }
    }

    suspend fun hasPin(): Boolean = withContext(ioDispatcher) {
        store.read() != null
    }

    suspend fun clearPin() {
        withContext(ioDispatcher) { store.clear() }
    }

    private suspend fun recordFailure(record: PinRecord, nowMillis: Long): PinVerificationResult {
        val nextAttempts = record.failedAttempts + 1
        if (nextAttempts >= MAX_ATTEMPTS) {
            val until = nowMillis + LOCKOUT_MILLIS
            withContext(ioDispatcher) {
                store.write(
                    record.copy(
                        failedAttempts = 0,
                        lockedUntilEpochMillis = until,
                    )
                )
            }
            return PinVerificationResult.Locked(until)
        }
        withContext(ioDispatcher) {
            store.write(
                record.copy(
                    failedAttempts = nextAttempts,
                    lockedUntilEpochMillis = 0L,
                )
            )
        }
        return PinVerificationResult.Wrong(MAX_ATTEMPTS - nextAttempts)
    }

    private fun derive(pin: CharArray, salt: ByteArray, iterationCount: Int): ByteArray {
        val spec = PBEKeySpec(pin, salt, iterationCount, KEY_BITS)
        try {
            return SecretKeyFactory.getInstance(PBKDF2_ALGORITHM).generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    companion object {
        private const val SALT_BYTES = 16
        private const val KEY_BITS = 256
        private const val MAX_ATTEMPTS = 5
        private const val LOCKOUT_MILLIS = 30_000L
        private const val PBKDF2_ALGORITHM = "PBKDF2WithHmacSHA256"

        internal fun isValidPin(pin: CharArray): Boolean =
            pin.size in 4..6 && pin.all { it in '0'..'9' }
    }
}
