package pk.khidmat.gharkarobar.data.security

import java.time.Clock
import java.time.Instant
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import pk.khidmat.gharkarobar.domain.time.DateRanges

@OptIn(ExperimentalCoroutinesApi::class)
class PinManagerTest {
    private val clock = Clock.fixed(Instant.parse("2026-12-28T10:00:00Z"), DateRanges.KARACHI)
    private val at = clock.millis()

    private fun manager(store: PinStore) = PinManager(
        store, clock, iterations = 1_000, ioDispatcher = UnconfinedTestDispatcher()
    )

    @Test fun `correct pin succeeds and clearPin removes it without touching a database`() = runTest {
        val store = InMemoryPinStore()
        val manager = manager(store)
        manager.setPin("1234".toCharArray())
        assertEquals(PinVerificationResult.Success, manager.verify("1234".toCharArray(), at))
        manager.clearPin()
        assertEquals(PinVerificationResult.NotSet, manager.verify("1234".toCharArray(), at))
    }

    @Test fun `five wrong attempts lock for thirty seconds then correct pin works`() = runTest {
        val manager = manager(InMemoryPinStore())
        manager.setPin("1234".toCharArray())
        repeat(4) { i ->
            val wrong = manager.verify("0000".toCharArray(), at + i)
            assertTrue(wrong is PinVerificationResult.Wrong)
        }
        val fifth = manager.verify("0000".toCharArray(), at + 4)
        val lockedUntil = at + 4 + 30_000
        assertEquals(PinVerificationResult.Locked(lockedUntil), fifth)
        assertEquals(PinVerificationResult.Locked(lockedUntil), manager.verify("1234".toCharArray(), lockedUntil - 1))
        assertEquals(PinVerificationResult.Success, manager.verify("1234".toCharArray(), lockedUntil))
    }

    @Test fun `invalid pin format is rejected and two hashes of the same pin differ`() = runTest {
        val store = InMemoryPinStore()
        val manager = manager(store)
        assertThrows(InvalidPinException::class.java) { runBlocking { manager.setPin("12ab".toCharArray()) } }
        manager.setPin("1234".toCharArray())
        val first = store.read()!!
        manager.setPin("1234".toCharArray())
        val second = store.read()!!
        assertFalse(first.salt.contentEquals(second.salt))
        assertFalse(first.hash.contentEquals(second.hash))
    }

    @Test fun `wrong attempts report decreasing tries and success resets the counter`() = runTest {
        val store = InMemoryPinStore()
        val manager = manager(store)
        manager.setPin("1234".toCharArray())

        assertEquals(PinVerificationResult.Wrong(4), manager.verify("0000".toCharArray(), at))
        assertEquals(PinVerificationResult.Wrong(3), manager.verify("1111".toCharArray(), at + 1))
        assertEquals(2, store.read()!!.failedAttempts)

        assertEquals(PinVerificationResult.Success, manager.verify("1234".toCharArray(), at + 2))
        assertEquals(0, store.read()!!.failedAttempts)

        assertEquals(PinVerificationResult.Wrong(4), manager.verify("0000".toCharArray(), at + 3))
    }

    @Test fun `invalid pin format verify is treated as a wrong attempt without pbkdf2`() = runTest {
        val manager = manager(InMemoryPinStore())
        manager.setPin("1234".toCharArray())

        val tooShort = "12".toCharArray()
        assertEquals(PinVerificationResult.Wrong(4), manager.verify(tooShort, at))
        assertTrue(tooShort.all { it == '\u0000' })

        val letters = "12ab".toCharArray()
        assertEquals(PinVerificationResult.Wrong(3), manager.verify(letters, at + 1))
        assertTrue(letters.all { it == '\u0000' })
    }

    @Test fun `caller pin arrays are cleared after set and verify`() = runTest {
        val manager = manager(InMemoryPinStore())

        val setPin = "1234".toCharArray()
        manager.setPin(setPin)
        assertTrue(setPin.all { it == '\u0000' })

        val good = "1234".toCharArray()
        assertEquals(PinVerificationResult.Success, manager.verify(good, at))
        assertTrue(good.all { it == '\u0000' })

        val bad = "0000".toCharArray()
        assertEquals(PinVerificationResult.Wrong(4), manager.verify(bad, at))
        assertTrue(bad.all { it == '\u0000' })
    }

    @Test fun `invalid setPin clears the caller array and leaves an existing pin unchanged`() = runTest {
        val store = InMemoryPinStore()
        val manager = manager(store)
        manager.setPin("1234".toCharArray())
        val before = store.read()!!

        val bad = "1234567".toCharArray()
        assertThrows(InvalidPinException::class.java) { runBlocking { manager.setPin(bad) } }
        assertTrue(bad.all { it == '\u0000' })
        assertEquals(PinVerificationResult.Success, manager.verify("1234".toCharArray(), at))

        val blank = CharArray(4)
        assertThrows(InvalidPinException::class.java) { runBlocking { manager.setPin(blank) } }
        assertTrue(blank.all { it == '\u0000' })
        assertEquals(before.salt.contentToString(), store.read()!!.salt.contentToString())
    }

    @Test fun `hasPin reflects stored record`() = runTest {
        val store = InMemoryPinStore()
        val manager = manager(store)
        assertFalse(manager.hasPin())
        manager.setPin("123456".toCharArray())
        assertTrue(manager.hasPin())
        manager.clearPin()
        assertFalse(manager.hasPin())
    }
}
