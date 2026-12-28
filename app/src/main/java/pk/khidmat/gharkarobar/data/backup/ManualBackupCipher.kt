package pk.khidmat.gharkarobar.data.backup

import java.security.SecureRandom
import javax.crypto.AEADBadTagException
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import pk.khidmat.gharkarobar.data.security.AesGcmBox

object ManualBackupCipher {
    private val MAGIC = byteArrayOf('G'.code.toByte(), 'K'.code.toByte(), 'B'.code.toByte(), 'K'.code.toByte())
    private const val VERSION = 1
    private const val MIN_PASSWORD_LENGTH = 8
    private const val DEFAULT_ITERATIONS = 210_000
    private const val MIN_ITERATIONS = 100_000
    private const val MAX_ITERATIONS = 1_000_000
    private const val SALT_LENGTH = 16
    private const val HEADER_LENGTH = 4 + 1 + 4 + SALT_LENGTH
    // AesGcmBox prefixes a 12-byte IV and appends a 16-byte GCM tag.
    private const val MIN_CIPHERTEXT_LENGTH = 12 + 16
    private val secureRandom = SecureRandom()

    fun encrypt(archive: ByteArray, password: CharArray): ByteArray {
        try {
            if (password.size < MIN_PASSWORD_LENGTH) throw WeakBackupPasswordException()
            val salt = ByteArray(SALT_LENGTH).also { secureRandom.nextBytes(it) }
            val header = ByteArray(HEADER_LENGTH)
            System.arraycopy(MAGIC, 0, header, 0, MAGIC.size)
            header[4] = VERSION.toByte()
            putIntBigEndian(header, 5, DEFAULT_ITERATIONS)
            System.arraycopy(salt, 0, header, 9, SALT_LENGTH)
            val keyBytes = deriveKey(password, salt, DEFAULT_ITERATIONS)
            try {
                val key = SecretKeySpec(keyBytes, "AES")
                val ciphertext = AesGcmBox.encrypt(key, archive, aad = header)
                return header + ciphertext
            } finally {
                keyBytes.fill(0)
            }
        } finally {
            password.fill('\u0000')
        }
    }

    fun decrypt(file: ByteArray, password: CharArray): ByteArray {
        try {
            if (password.size < MIN_PASSWORD_LENGTH) throw WeakBackupPasswordException()
            if (file.size < HEADER_LENGTH + MIN_CIPHERTEXT_LENGTH) throw InvalidBackupException()
            for (index in MAGIC.indices) {
                if (file[index] != MAGIC[index]) throw InvalidBackupException()
            }
            if ((file[4].toInt() and 0xFF) != VERSION) throw InvalidBackupException()
            val iterations = getIntBigEndian(file, 5)
            if (iterations !in MIN_ITERATIONS..MAX_ITERATIONS) throw InvalidBackupException()
            val salt = file.copyOfRange(9, 9 + SALT_LENGTH)
            val header = file.copyOfRange(0, HEADER_LENGTH)
            val ciphertext = file.copyOfRange(HEADER_LENGTH, file.size)
            val keyBytes = deriveKey(password, salt, iterations)
            try {
                val key = SecretKeySpec(keyBytes, "AES")
                return try {
                    AesGcmBox.decrypt(key, ciphertext, aad = header)
                } catch (e: AEADBadTagException) {
                    throw BackupAuthenticationException(e)
                }
            } finally {
                keyBytes.fill(0)
            }
        } finally {
            password.fill('\u0000')
        }
    }

    private fun deriveKey(password: CharArray, salt: ByteArray, iterations: Int): ByteArray {
        val spec = PBEKeySpec(password, salt, iterations, 256)
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                .generateSecret(spec)
                .encoded
        } finally {
            spec.clearPassword()
        }
    }

    private fun putIntBigEndian(target: ByteArray, offset: Int, value: Int) {
        target[offset] = (value ushr 24).toByte()
        target[offset + 1] = (value ushr 16).toByte()
        target[offset + 2] = (value ushr 8).toByte()
        target[offset + 3] = value.toByte()
    }

    private fun getIntBigEndian(source: ByteArray, offset: Int): Int =
        ((source[offset].toInt() and 0xFF) shl 24) or
            ((source[offset + 1].toInt() and 0xFF) shl 16) or
            ((source[offset + 2].toInt() and 0xFF) shl 8) or
            (source[offset + 3].toInt() and 0xFF)
}
