package pk.khidmat.gharkarobar.data.security

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.security.KeyStore
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class KeystoreSecretStoreTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Before
    fun setUp() {
        context.getSharedPreferences("khidmat_secrets", Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        if (keyStore.containsAlias("khidmat.local.v1")) {
            keyStore.deleteEntry("khidmat.local.v1")
        }
    }

    @Test
    fun databasePassphraseSurvivesNewInstanceAndIsFreshCharArray() {
        val first = KeystoreSecretStore(context)
        val p1 = first.databasePassphrase()
        val p2 = first.databasePassphrase()
        assertTrue(p1.isNotEmpty())
        assertArrayEquals(p1, p2)
        assertFalse(p1 === p2)

        val second = KeystoreSecretStore(context)
        val p3 = second.databasePassphrase()
        assertArrayEquals(p1, p3)
        assertFalse(p1 === p3)
    }

    @Test
    fun encryptLocalRoundTripsAndUsesFreshIv() {
        val store = KeystoreSecretStore(context)
        val plain = "kharch ke liye bacha".toByteArray()
        val c1 = store.encryptLocal(plain)
        val c2 = store.encryptLocal(plain)
        assertArrayEquals(plain, store.decryptLocal(c1))
        assertArrayEquals(plain, store.decryptLocal(c2))
        assertFalse(c1.contentEquals(c2))
    }
}
