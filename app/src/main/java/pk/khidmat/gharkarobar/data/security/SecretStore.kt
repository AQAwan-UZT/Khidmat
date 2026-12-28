package pk.khidmat.gharkarobar.data.security

class LocalKeyUnavailableException(cause: Throwable) : Exception(cause.message, cause)

interface SecretStore {
    fun databasePassphrase(): CharArray
    fun encryptLocal(plaintext: ByteArray): ByteArray
    fun decryptLocal(ciphertext: ByteArray): ByteArray
}
