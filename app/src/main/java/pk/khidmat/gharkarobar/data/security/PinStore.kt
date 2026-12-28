package pk.khidmat.gharkarobar.data.security

import android.content.Context
import android.content.SharedPreferences
import android.util.Base64

interface PinStore {
    fun read(): PinRecord?
    fun write(record: PinRecord)
    fun clear()
}

class EncryptedPinStore(
    private val prefs: SharedPreferences,
    private val secretStore: SecretStore,
) : PinStore {

    override fun read(): PinRecord? {
        return try {
            val encoded = prefs.getString(KEY_PIN_RECORD, null) ?: return null
            val ciphertext = Base64.decode(encoded, Base64.NO_WRAP)
            val plaintext = secretStore.decryptLocal(ciphertext)
            try {
                parsePlaintext(String(plaintext, Charsets.UTF_8))
            } finally {
                plaintext.fill(0)
            }
        } catch (e: LocalKeyUnavailableException) {
            throw e
        } catch (e: Exception) {
            throw LocalKeyUnavailableException(e)
        }
    }

    override fun write(record: PinRecord) {
        val plaintext = buildString {
            append(FORMAT_VERSION)
            append('|').append(record.iterations)
            append('|').append(record.failedAttempts)
            append('|').append(record.lockedUntilEpochMillis)
            append('|').append(Base64.encodeToString(record.salt, Base64.NO_WRAP))
            append('|').append(Base64.encodeToString(record.hash, Base64.NO_WRAP))
        }.toByteArray(Charsets.UTF_8)
        val encrypted = try {
            secretStore.encryptLocal(plaintext)
        } finally {
            plaintext.fill(0)
        }
        val encoded = try {
            Base64.encodeToString(encrypted, Base64.NO_WRAP)
        } finally {
            encrypted.fill(0)
        }
        if (!prefs.edit().putString(KEY_PIN_RECORD, encoded).commit()) {
            throw IllegalStateException("Failed to store PIN record")
        }
    }

    override fun clear() {
        if (!prefs.edit().remove(KEY_PIN_RECORD).commit()) {
            throw IllegalStateException("Failed to clear PIN record")
        }
    }

    private fun parsePlaintext(plaintext: String): PinRecord {
        val parts = plaintext.split('|')
        require(parts.size == 6 && parts[0] == FORMAT_VERSION) { "Unsupported PIN record format" }
        val iterations = parts[1].toInt()
        val failedAttempts = parts[2].toInt()
        val lockedUntil = parts[3].toLong()
        require(iterations > 0 && failedAttempts >= 0) { "Invalid PIN record values" }
        val salt = Base64.decode(parts[4], Base64.NO_WRAP)
        val hash = Base64.decode(parts[5], Base64.NO_WRAP)
        require(salt.isNotEmpty() && hash.isNotEmpty()) { "Invalid PIN record data" }
        return PinRecord(
            salt = salt,
            hash = hash,
            iterations = iterations,
            failedAttempts = failedAttempts,
            lockedUntilEpochMillis = lockedUntil,
        )
    }

    companion object {
        const val PREFS_NAME = "khidmat_pin"
        const val KEY_PIN_RECORD = "pin_record"
        private const val FORMAT_VERSION = "1"

        fun create(context: Context, secretStore: SecretStore): EncryptedPinStore =
            EncryptedPinStore(
                prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE),
                secretStore = secretStore,
            )
    }
}
