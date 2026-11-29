package app.trackching

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AppLockTest {
    @Test fun neverLeftMeansNoLock() = assertFalse(lockOnReturn(leftAt = 0, now = 10_000_000))

    @Test fun aQuickTripAwayDoesntLock() = assertFalse(lockOnReturn(leftAt = 1_000_000, now = 1_059_999))

    @Test fun aMinuteAwayLocks() {
        assertTrue(lockOnReturn(leftAt = 1_000_000, now = 1_060_000))
        assertTrue(lockOnReturn(leftAt = 1_000_000, now = 9_000_000))
    }
}
