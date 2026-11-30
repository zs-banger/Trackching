package app.trackching

import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

actual val updatesSupported: Boolean = true

private const val TimeoutMillis = 10_000

/*
 * THIS FILE IS THE ONLY CODE IN TRACKCHING THAT OPENS A NETWORK CONNECTION (P6-8, P6-10).
 * Both functions run only when Check for updates is on.
 */

/**
 * P6-8: the version check.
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

/**
 * P6-10: downloads the APK at [url] into [into], reporting the percent done to [onProgress]
 * (null while the size isn't known). Returns the file's SHA-256 as hex, or null if the download failed.
 * GitHub's download link redirects to its file server; HttpURLConnection follows that (both are https).
 * Cancelling the coroutine stops it between chunks.
 */
suspend fun downloadApk(url: String, into: File, onProgress: (Int?) -> Unit): String? = withContext(Dispatchers.IO) {
    var connection: HttpURLConnection? = null
    try {
        connection = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = TimeoutMillis
            readTimeout = TimeoutMillis
            setRequestProperty("User-Agent", "Trackching")
        }
        if (connection.responseCode != HttpURLConnection.HTTP_OK) return@withContext null
        val total = connection.contentLengthLong.takeIf { it > 0 }
        val sha = MessageDigest.getInstance("SHA-256")
        into.parentFile?.mkdirs()
        connection.inputStream.use { input ->
            into.outputStream().use { output ->
                val buffer = ByteArray(64 * 1024)
                var done = 0L
                var lastPercent = -1
                while (true) {
                    ensureActive()
                    val read = input.read(buffer)
                    if (read < 0) break
                    output.write(buffer, 0, read)
                    sha.update(buffer, 0, read)
                    done += read
                    val percent = total?.let { (done * 100 / it).toInt().coerceIn(0, 100) }
                    if (percent == null || percent != lastPercent) {
                        lastPercent = percent ?: lastPercent
                        onProgress(percent)
                    }
                }
            }
        }
        sha.digest().joinToString("") { "%02x".format(it) }
    } catch (e: CancellationException) {
        into.delete()
        throw e
    } catch (e: Exception) {
        into.delete()
        null
    } finally {
        connection?.disconnect()
    }
}
