package pk.khidmat.gharkarobar.data.security

import android.content.Context
import android.content.SharedPreferences
import android.util.Base64
import androidx.test.core.app.ApplicationProvider
import javax.crypto.AEADBadTagException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import pk.khidmat.gharkarobar.testing.TestSecretStore

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class PinStoreTest {
    private lateinit var context: Context
    private lateinit var prefs: SharedPreferences
    private lateinit var store: EncryptedPinStore
    private val secretStore = TestSecretStore()

    @Before fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        prefs = context.getSharedPreferences("khidmat_pin", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()
        store = EncryptedPinStore(prefs, secretStore)
    }

    private fun sampleRecord(): PinRecord {
        val salt = ByteArray(16) { (it + 1).toByte() }
        val hash = ByteArray(32) { (it + 33).toByte() }
        return PinRecord(
            salt = salt,
            hash = hash,
            iterations = 210_000,
            failedAttempts = 3,
            lockedUntilEpochMillis = 1_800_000_123_456L,
        )
    }

    @Test fun `empty preferences means no pin`() {
        assertNull(store.read())
    }

    @Test fun `record round trips through encrypted shared preferences`() {
        val record = sampleRecord()
        store.write(record)

        val loaded = EncryptedPinStore(prefs, TestSecretStore()).read()
        assertNotNull(loaded)
        assertTrue(record.salt.contentEquals(loaded!!.salt))
        assertTrue(record.hash.contentEquals(loaded.hash))
        assertEquals(record.iterations, loaded.iterations)
        assertEquals(record.failedAttempts, loaded.failedAttempts)
        assertEquals(record.lockedUntilEpochMillis, loaded.lockedUntilEpochMillis)

        store.clear()
        assertNull(store.read())
        assertTrue(prefs.all.isEmpty())
    }

    @Test fun `raw preferences value does not contain salt hash or plaintext pin`() {
        val record = sampleRecord()
        store.write(record)

        val raw = prefs.getString("pin_record", null)
        assertNotNull(raw)
        raw!!
        assertTrue(raw.isNotBlank())
        assertEquals(setOf("pin_record"), prefs.all.keys)

        val saltBase64 = Base64.encodeToString(record.salt, Base64.NO_WRAP)
        val hashBase64 = Base64.encodeToString(record.hash, Base64.NO_WRAP)
        assertFalse(raw.contains(saltBase64))
        assertFalse(raw.contains(hashBase64))
        assertFalse(raw.contains("1234"))
        assertFalse(raw.contains("123456"))
    }

    @Test fun `raw preferences value never stores plaintext pin after pin manager write`() = runBlocking {
        val manager = PinManager(store, iterations = 1_000, ioDispatcher = UnconfinedTestDispatcher())
        manager.setPin("482913".toCharArray())

        val raw = prefs.getString("pin_record", null)!!
        assertFalse(raw.contains("482913"))
        val record = store.read()!!
        assertFalse(raw.contains(Base64.encodeToString(record.salt, Base64.NO_WRAP)))
        assertFalse(raw.contains(Base64.encodeToString(record.hash, Base64.NO_WRAP)))
    }

    @Test fun `decryption failure throws LocalKeyUnavailableException instead of meaning no pin`() {
        store.write(sampleRecord())
        val failingSecretStore = object : SecretStore {
            override fun databasePassphrase(): CharArray = CharArray(0)
            override fun encryptLocal(plaintext: ByteArray): ByteArray = plaintext
            override fun decryptLocal(ciphertext: ByteArray): ByteArray =
                throw AEADBadTagException("bad tag")
        }
        val failingStore = EncryptedPinStore(prefs, failingSecretStore)
        assertThrows(LocalKeyUnavailableException::class.java) { failingStore.read() }
    }

    @Test fun `tampered preferences value throws LocalKeyUnavailableException`() {
        store.write(sampleRecord())
        val raw = prefs.getString("pin_record", null)!!
        val tampered = raw.dropLast(6) + "AAAAAA"
        prefs.edit().putString("pin_record", tampered).commit()

        assertThrows(LocalKeyUnavailableException::class.java) { store.read() }
    }

    @Test fun `corrupt decrypted format throws LocalKeyUnavailableException`() {
        val blob = secretStore.encryptLocal("not-a-valid-pin-record".toByteArray(Charsets.UTF_8))
        prefs.edit()
            .putString("pin_record", Base64.encodeToString(blob, Base64.NO_WRAP))
            .commit()

        assertThrows(LocalKeyUnavailableException::class.java) { store.read() }
    }

    @Test fun `create uses khidmat_pin preferences`() {
        val created = EncryptedPinStore.create(context, TestSecretStore())
        created.write(sampleRecord())

        assertTrue(prefs.contains("pin_record"))
        assertNotNull(created.read())
    }
}
