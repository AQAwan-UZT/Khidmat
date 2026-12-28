package pk.khidmat.gharkarobar.testing

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import java.util.concurrent.atomic.AtomicInteger
import javax.crypto.spec.SecretKeySpec
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.rules.TemporaryFolder
import pk.khidmat.gharkarobar.data.prefs.SettingsRepository
import pk.khidmat.gharkarobar.data.security.AesGcmBox
import pk.khidmat.gharkarobar.data.security.SecretStore

/**
 * Deterministic [SecretStore] backed by a fixed AES-256 key, for JVM/Robolectric tests.
 */
class TestSecretStore : SecretStore {
    private val key = SecretKeySpec(ByteArray(32) { (it + 1).toByte() }, "AES")

    override fun databasePassphrase(): CharArray = "test-passphrase".toCharArray()

    override fun encryptLocal(plaintext: ByteArray): ByteArray = AesGcmBox.encrypt(key, plaintext)

    override fun decryptLocal(ciphertext: ByteArray): ByteArray = AesGcmBox.decrypt(key, ciphertext)
}

private val settingsFileCounter = AtomicInteger(0)

/**
 * Builds a [SettingsRepository] over a file inside [tempFolder], using an unconfined dispatcher
 * so DataStore edits are immediately visible to tests.
 */
@OptIn(ExperimentalCoroutinesApi::class)
fun testSettingsRepository(tempFolder: TemporaryFolder): SettingsRepository {
    val scope = CoroutineScope(UnconfinedTestDispatcher() + SupervisorJob())
    val file = if (settingsFileCounter.getAndIncrement() == 0) {
        tempFolder.newFile("settings.preferences_pb")
    } else {
        val name = "settings-${settingsFileCounter.get()}.preferences_pb"
        val folder = tempFolder.root
        java.io.File(folder, name).also { it.createNewFile() }
    }
    val store = PreferenceDataStoreFactory.create(
        scope = scope,
        produceFile = { file },
    )
    return SettingsRepository(store)
}
