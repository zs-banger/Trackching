package app.trackching

import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf

/** P5-1: the phone's side of the app lock. */
interface AppLock {
    /** Whether the phone has a fingerprint, face or screen lock to ask for. */
    fun available(): Boolean

    /** Shows the phone's prompt. [onResult] gets true once it's unlocked, false if it's cancelled. */
    fun unlock(onResult: (Boolean) -> Unit)
}

@Composable
expect fun rememberAppLock(): AppLock

/**
 * Phase 5 audit #1: true while the lock screen covers the app. The app stays underneath, so what you had open
 * is still there after unlocking, but sheets and dialogs open in their own window, above the lock screen.
 * They check this and stay closed until you unlock, keeping what you typed.
 */
val LocalAppLocked = compositionLocalOf { false }

/**
 * Phase 5 audit #2: with the app lock on, Recents shows a blank card instead of your balances.
 * Android 13 and newer. Older phones keep the preview.
 */
@Composable
expect fun HideFromRecents(hide: Boolean)

/** Away this long or more, and the app asks again. */
const val LockAfterMillis = 60_000L

/** Whether coming back at [now] needs unlocking, after leaving at [leftAt] (0 = never left). */
fun lockOnReturn(leftAt: Long, now: Long, after: Long = LockAfterMillis): Boolean = leftAt > 0 && now - leftAt >= after

const val AppLockTitle = "App lock"
const val AppLockDetail = "Ask for your fingerprint, face or screen lock when Trackching opens, and after 1 minute away"
const val NoScreenLock = "App lock uses your phone's screen lock. Set a PIN, pattern, password or fingerprint in your phone's settings first."
const val LockedTitle = "Trackching is locked"
const val LockedDetail = "Unlock with your fingerprint, face or screen lock."
