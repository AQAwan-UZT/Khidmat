package pk.khidmat.gharkarobar.ui.lock

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppLockPolicyTest {
    @Test fun `not backgrounded does not lock`() {
        assertFalse(AppLockPolicy.shouldLockAfterBackground(nowMillis = 1_000_000L, backgroundedAtMillis = null))
    }

    @Test fun `elapsed 59,999 ms does not lock`() {
        assertFalse(
            AppLockPolicy.shouldLockAfterBackground(
                nowMillis = 1_000_000L + 59_999L,
                backgroundedAtMillis = 1_000_000L,
            )
        )
    }

    @Test fun `elapsed 60,000 ms locks`() {
        assertTrue(
            AppLockPolicy.shouldLockAfterBackground(
                nowMillis = 1_000_000L + 60_000L,
                backgroundedAtMillis = 1_000_000L,
            )
        )
    }

    @Test fun `negative elapsed time does not lock`() {
        assertFalse(
            AppLockPolicy.shouldLockAfterBackground(
                nowMillis = 900_000L,
                backgroundedAtMillis = 1_000_000L,
            )
        )
    }
}
