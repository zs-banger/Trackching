package app.trackching

import androidx.compose.runtime.Composable
import kotlinx.coroutines.flow.StateFlow
import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil

/** P6-10: where downloading and installing an update is up to. The update sheet and its HEADS UP line show each one (P7-12). */
sealed interface InstallState {
    /** Nothing going on: the box offers Download. */
    data object Idle : InstallState

    /** [percent] is null while GitHub hasn't said how big the file is. */
    data class Downloading(val percent: Int?) : InstallState

    /** The checks before installing: the file isn't damaged, it's Trackching, same key, newer version. */
    data object Checking : InstallState

    /** Android needs "Install unknown apps" turned on for Trackching, once. */
    data object NeedsPermission : InstallState

    /** Handed to Android's installer, which asks "Install". */
    data object Installing : InstallState

    data class Failed(val why: String) : InstallState
}

/** The phone's side of P6-10: download, check and hand the APK to Android's installer. */
interface UpdateInstaller {
    val state: StateFlow<InstallState>

    /** Downloads [release]'s APK, checks it, and installs it. Does nothing if a download is already going. */
    fun start(release: Release)

    /** Stops a download, or gives up waiting for the permission. Deletes the file. */
    fun cancel()

    /** Opens the system setting that lets Trackching install apps. */
    fun allow()

    /** Called when the app comes back: carries on if the permission is now on, or shows Android's prompt again. */
    fun resume()

    /** Back to Idle after a failure. */
    fun dismiss()
}

@Composable
expect fun rememberUpdateInstaller(): UpdateInstaller

/** What the update sheet says when something stops an install. Each one says which check failed, in plain words. */
object InstallProblem {
    const val NoFile = "This is a made-up update, so there's nothing to download."
    const val Network = "Couldn't download the update. Check your connection and try again."
    const val Damaged = "The download was damaged, so it wasn't installed. Try again."
    const val NotTrackching = "That file isn't Trackching, so it wasn't installed."
    const val OtherKey = "That file isn't signed with the same key as this app, so Android can't install it over it. Nothing was changed."
    const val NotNewer = "That file isn't newer than the version you have, so it wasn't installed."
    const val Unreadable = "Android couldn't read the downloaded file, so it wasn't installed. Try again."
}

/**
 * True when the file's SHA-256 ([actualHex]) matches GitHub's `digest` ("sha256:ab12…").
 * A release from before GitHub added digests has none; then the key check below still proves the file is ours.
 */
fun digestMatches(expected: String?, actualHex: String): Boolean {
    if (expected.isNullOrBlank()) return true
    val hex = expected.trim().removePrefix("sha256:")
    return hex.equals(actualHex, ignoreCase = true)
}

/**
 * The checks before installing, in order. Null when all pass, otherwise what to tell the person.
 * [apkPackage] is null when Android couldn't read the file as an app.
 */
fun installProblem(
    digestOk: Boolean,
    apkPackage: String?,
    ourPackage: String,
    sameKey: Boolean,
    apkVersionCode: Long,
    installedVersionCode: Long,
): String? = when {
    !digestOk -> InstallProblem.Damaged
    apkPackage == null -> InstallProblem.Unreadable
    apkPackage != ourPackage -> InstallProblem.NotTrackching
    !sameKey -> InstallProblem.OtherKey
    apkVersionCode <= installedVersionCode -> InstallProblem.NotNewer
    else -> null
}

/** P6-10: offer Back up first when the last backup is more than this many days old, or there's none. */
const val BackUpBeforeUpdateDays = 7

/** True when the update sheet should offer Back up first: no backup yet, or the last one is over a week old. */
fun backUpFirst(last: LocalDate?, today: LocalDate): Boolean =
    last == null || last.daysUntil(today) > BackUpBeforeUpdateDays
