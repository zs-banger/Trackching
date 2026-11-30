package app.trackching

import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

actual val updatesSupported: Boolean = true

private const val TimeoutMillis = 10_000

/**
 * P6-8: THE ONLY CODE IN TRACKCHING THAT OPENS A NETWORK CONNECTION.
 * One plain GET to GitHub's public releases API. No account, no device ID, nothing from the app is sent.
 * It runs only when the Check for updates switch is on (see AppShell and SettingsScreen).
 */
actual suspend fun fetchLatestRelease(): String? = withContext(Dispatchers.IO) {
    var connection: HttpURLConnection? = null
    try {
        connection = (URL(LatestReleaseUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = TimeoutMillis
            readTimeout = TimeoutMillis
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
            setRequestProperty("User-Agent", "Trackching") // GitHub refuses requests without one
        }
        if (connection.responseCode != HttpURLConnection.HTTP_OK) return@withContext null
        connection.inputStream.bufferedReader().use { it.readText() }
    } catch (e: CancellationException) {
        throw e // the app closed mid-check: let the coroutine stop
    } catch (e: Exception) {
        null // no internet, a timeout, GitHub down: the check stays quiet and tries again next open
    } finally {
        connection?.disconnect()
    }
}
