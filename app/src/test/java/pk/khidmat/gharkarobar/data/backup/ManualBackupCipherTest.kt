package pk.khidmat.gharkarobar.data.backup

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ManualBackupCipherTest {
    private val archive = "fake archive bytes".toByteArray()

    @Test fun `round trip works and clears the caller password`() {
        val password = "correct horse".toCharArray()
        val encrypted = ManualBackupCipher.encrypt(archive, password)
        assertTrue(password.all { it == '\u0000' })
        assertArrayEquals(archive, ManualBackupCipher.decrypt(encrypted, "correct horse".toCharArray()))
    }

    @Test fun `short password is rejected`() {
        assertThrows(WeakBackupPasswordException::class.java) {
            ManualBackupCipher.encrypt(archive, "short".toCharArray())
        }
    }

    @Test fun `wrong password fails cleanly`() {
        val encrypted = ManualBackupCipher.encrypt(archive, "correct horse".toCharArray())
        assertThrows(BackupAuthenticationException::class.java) {
            ManualBackupCipher.decrypt(encrypted, "wrong horse".toCharArray())
        }
    }

    @Test fun `tampered ciphertext and header are rejected`() {
        val encrypted = ManualBackupCipher.encrypt(archive, "correct horse".toCharArray())
        val tampered = encrypted.copyOf().also { it[it.lastIndex] = (it.last() + 1).toByte() }
        assertThrows(BackupAuthenticationException::class.java) {
            ManualBackupCipher.decrypt(tampered, "correct horse".toCharArray())
        }
        val badMagic = encrypted.copyOf().also { it[0] = 'X'.code.toByte() }
        assertThrows(InvalidBackupException::class.java) {
            ManualBackupCipher.decrypt(badMagic, "correct horse".toCharArray())
        }
    }

    @Test fun `short decrypt password is rejected and cleared in finally`() {
        val encrypted = ManualBackupCipher.encrypt(archive, "correct horse".toCharArray())
        val password = "short".toCharArray()
        assertThrows(WeakBackupPasswordException::class.java) {
            ManualBackupCipher.decrypt(encrypted, password)
        }
        assertTrue(password.all { it == '\u0000' })
    }

    @Test fun `bad version and truncated file are invalid backups`() {
        val encrypted = ManualBackupCipher.encrypt(archive, "correct horse".toCharArray())

        val badVersion = encrypted.copyOf().also { it[4] = 2 }
        assertThrows(InvalidBackupException::class.java) {
            ManualBackupCipher.decrypt(badVersion, "correct horse".toCharArray())
        }

        val tooShortHeader = encrypted.copyOfRange(0, 20)
        assertThrows(InvalidBackupException::class.java) {
            ManualBackupCipher.decrypt(tooShortHeader, "correct horse".toCharArray())
        }

        val noCiphertext = encrypted.copyOfRange(0, 40)
        assertThrows(InvalidBackupException::class.java) {
            ManualBackupCipher.decrypt(noCiphertext, "correct horse".toCharArray())
        }
    }

    @Test fun `iteration count below and above accepted range is rejected`() {
        val encrypted = ManualBackupCipher.encrypt(archive, "correct horse".toCharArray())

        fun withIterations(value: Int): ByteArray = encrypted.copyOf().also { bytes ->
            bytes[5] = (value ushr 24).toByte()
            bytes[6] = (value ushr 16).toByte()
            bytes[7] = (value ushr 8).toByte()
            bytes[8] = value.toByte()
        }

        val tooFew = withIterations(99_999)
        assertThrows(InvalidBackupException::class.java) {
            ManualBackupCipher.decrypt(tooFew, "correct horse".toCharArray())
        }

        val tooMany = withIterations(1_000_001)
        assertThrows(InvalidBackupException::class.java) {
            ManualBackupCipher.decrypt(tooMany, "correct horse".toCharArray())
        }
    }
}
