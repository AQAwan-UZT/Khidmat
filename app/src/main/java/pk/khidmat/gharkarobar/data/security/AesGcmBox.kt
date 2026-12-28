package pk.khidmat.gharkarobar.data.security

import java.security.SecureRandom
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

object AesGcmBox {
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val IV_LENGTH_BYTES = 12
    private const val TAG_BITS = 128
    private const val MIN_CIPHERTEXT_BYTES = IV_LENGTH_BYTES + TAG_BITS / 8
    private val secureRandom = SecureRandom()

    fun encrypt(key: SecretKey, plaintext: ByteArray, aad: ByteArray? = null): ByteArray {
        val iv = ByteArray(IV_LENGTH_BYTES)
        secureRandom.nextBytes(iv)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(TAG_BITS, iv))
        if (aad != null) cipher.updateAAD(aad)
        val encrypted = cipher.doFinal(plaintext)
        return ByteArray(iv.size + encrypted.size).also { out ->
            System.arraycopy(iv, 0, out, 0, iv.size)
            System.arraycopy(encrypted, 0, out, iv.size, encrypted.size)
        }
    }

    fun decrypt(key: SecretKey, ciphertext: ByteArray, aad: ByteArray? = null): ByteArray {
        if (ciphertext.size < MIN_CIPHERTEXT_BYTES) {
            throw AEADBadTagException("Ciphertext too short")
        }
        val iv = ciphertext.copyOfRange(0, IV_LENGTH_BYTES)
        val encrypted = ciphertext.copyOfRange(IV_LENGTH_BYTES, ciphertext.size)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, iv))
        if (aad != null) cipher.updateAAD(aad)
        return cipher.doFinal(encrypted)
    }
}
