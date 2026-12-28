package pk.khidmat.gharkarobar.data.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.GeneralSecurityException
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

class KeystoreSecretStore(
    context: Context,
    private val random: SecureRandom = SecureRandom(),
) : SecretStore {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    override fun databasePassphrase(): CharArray = synchronized(LOCK) {
        try {
            val key = getOrCreateLocalKey()
            val encoded = prefs.getString(KEY_DB_PASSPHRASE, null)
            val bytes = if (encoded == null) {
                val fresh = generatePassphraseBytes()
                val encrypted = AesGcmBox.encrypt(key, fresh)
                persist(KEY_DB_PASSPHRASE, encrypted)
                fresh
            } else {
                val blob = decodeBlob(encoded)
                AesGcmBox.decrypt(key, blob.payload)
            }
            val chars = Base64.encodeToString(bytes, Base64.NO_WRAP).toCharArray()
            bytes.fill(0)
            chars
        } catch (e: GeneralSecurityException) {
            throw LocalKeyUnavailableException(e)
        } catch (e: IllegalArgumentException) {
            throw LocalKeyUnavailableException(e)
        } catch (e: IllegalStateException) {
            throw LocalKeyUnavailableException(e)
        }
    }

    override fun encryptLocal(plaintext: ByteArray): ByteArray = synchronized(LOCK) {
        try {
            val key = getOrCreateLocalKey()
            val encrypted = AesGcmBox.encrypt(key, plaintext)
            encodeBlob(encrypted).toByteArray(Charsets.UTF_8)
        } catch (e: GeneralSecurityException) {
            throw LocalKeyUnavailableException(e)
        } catch (e: IllegalStateException) {
            throw LocalKeyUnavailableException(e)
        }
    }

    override fun decryptLocal(ciphertext: ByteArray): ByteArray = synchronized(LOCK) {
        try {
            val key = getExistingLocalKey() ?: throw LocalKeyUnavailableException(
                IllegalStateException("Local keystore key is missing")
            )
            val blob = decodeBlob(ciphertext.toString(Charsets.UTF_8))
            AesGcmBox.decrypt(key, blob.payload)
        } catch (e: LocalKeyUnavailableException) {
            throw e
        } catch (e: GeneralSecurityException) {
            throw LocalKeyUnavailableException(e)
        } catch (e: IllegalArgumentException) {
            throw LocalKeyUnavailableException(e)
        } catch (e: IllegalStateException) {
            throw LocalKeyUnavailableException(e)
        }
    }

    private fun generatePassphraseBytes(): ByteArray = ByteArray(PASSPHRASE_BYTES).also { random.nextBytes(it) }

    private fun persist(name: String, payload: ByteArray) {
        val ok = prefs.edit().putString(name, encodeBlob(payload)).commit()
        if (!ok) throw IllegalStateException("Failed to persist local secret")
    }

    private fun encodeBlob(payload: ByteArray): String {
        val versioned = ByteArray(1 + payload.size)
        versioned[0] = FORMAT_VERSION
        System.arraycopy(payload, 0, versioned, 1, payload.size)
        return Base64.encodeToString(versioned, Base64.NO_WRAP)
    }

    private fun decodeBlob(encoded: String): VersionedBlob {
        val bytes = try {
            Base64.decode(encoded, Base64.NO_WRAP)
        } catch (e: IllegalArgumentException) {
            throw IllegalArgumentException("Invalid local secret encoding", e)
        }
        if (bytes.isEmpty() || bytes[0] != FORMAT_VERSION) {
            throw IllegalArgumentException("Unsupported local secret format")
        }
        return VersionedBlob(
            version = bytes[0],
            payload = bytes.copyOfRange(1, bytes.size),
        )
    }

    private fun getOrCreateLocalKey(): SecretKey {
        val existing = getExistingLocalKey()
        if (existing != null) return existing
        if (hasStoredSecrets()) {
            throw LocalKeyUnavailableException(IllegalStateException("Local keystore key is missing"))
        }
        return generateLocalKey()
    }

    private fun hasStoredSecrets(): Boolean = prefs.contains(KEY_DB_PASSPHRASE)

    private fun getExistingLocalKey(): SecretKey? {
        val keyStore = KeyStore.getInstance(ANDROID_KEY_STORE).apply { load(null) }
        val entry = keyStore.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry ?: return null
        return entry.secretKey
    }

    private fun generateLocalKey(): SecretKey {
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEY_STORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(KEY_SIZE_BITS)
            .setRandomizedEncryptionRequired(true)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    private data class VersionedBlob(val version: Byte, val payload: ByteArray)

    companion object {
        private const val ANDROID_KEY_STORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "khidmat.local.v1"
        private const val PREFS_NAME = "khidmat_secrets"
        private const val KEY_DB_PASSPHRASE = "db_passphrase_v1"
        private const val FORMAT_VERSION: Byte = 1
        private const val PASSPHRASE_BYTES = 32
        private const val KEY_SIZE_BITS = 256
        private val LOCK = Any()
    }
}
