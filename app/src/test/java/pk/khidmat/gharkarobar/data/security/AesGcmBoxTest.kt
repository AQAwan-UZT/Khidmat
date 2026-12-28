package pk.khidmat.gharkarobar.data.security

import javax.crypto.AEADBadTagException
import javax.crypto.spec.SecretKeySpec
import org.junit.Assert.assertEquals
import org.junit.Test

class AesGcmBoxTest {
    private val key = SecretKeySpec(ByteArray(32) { it.toByte() }, "AES")

    @Test fun `encrypt then decrypt round trips`() {
        val plain = "kharch ke liye bacha".toByteArray()
        assertEquals("kharch ke liye bacha", AesGcmBox.decrypt(key, AesGcmBox.encrypt(key, plain)).decodeToString())
    }

    @Test(expected = AEADBadTagException::class)
    fun `tampered ciphertext is rejected`() {
        val encrypted = AesGcmBox.encrypt(key, byteArrayOf(1, 2, 3))
        encrypted[encrypted.lastIndex] = (encrypted.last() + 1).toByte()
        AesGcmBox.decrypt(key, encrypted)
    }

    @Test(expected = AEADBadTagException::class)
    fun `wrong aad is rejected`() {
        val encrypted = AesGcmBox.encrypt(key, byteArrayOf(1), aad = "gkbackup-v1".toByteArray())
        AesGcmBox.decrypt(key, encrypted, aad = "other".toByteArray())
    }
}
