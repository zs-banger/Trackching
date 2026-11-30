package app.trackching

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RemindersBlockedTest {
    @Test fun aSwitchOnWithoutNotificationsWarns() = assertTrue(remindersBlocked(anyOn = true, canPost = false))

    @Test fun allSwitchesOffNeedsNoWarning() = assertFalse(remindersBlocked(anyOn = false, canPost = false))

    @Test fun notificationsAllowedNeedsNoWarning() = assertFalse(remindersBlocked(anyOn = true, canPost = true))
}
