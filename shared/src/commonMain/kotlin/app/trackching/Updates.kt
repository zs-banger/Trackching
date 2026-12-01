package app.trackching

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

/**
 * P6-8: whether this build can check GitHub for a newer version. Android only: the iPhone web
 * version is a web page, so it's always the latest. Settings hides the switch where this is false.
 */
expect val updatesSupported: Boolean

/**
 * Asks GitHub for the latest release and returns the reply's text, or null if GitHub couldn't be reached.
 * The one place in the app that goes online (UpdateCheck.kt on Android).
 */
expect suspend fun fetchLatestRelease(): String?

/** Where the check asks. GitHub returns only the newest release that isn't a draft or a pre-release. */
const val LatestReleaseUrl = "https://api.github.com/repos/zs-banger/Trackching/releases/latest"

/** Checks at most once a day. */
const val UpdateCheckEveryMillis = 24L * 60 * 60 * 1000

/**
 * A release on GitHub: its version without the "v" (1.1.0), its page, its notes (the CHANGELOG entry the
 * release workflow puts there), and the size of its `trackching-X.Y.Z.apk` in bytes. Null size: no APK
 * with that name, so there's nothing to download and no update line (P6-9). The APK's link and digest are for P6-10.
 */
data class Release(
    val version: String,
    val pageUrl: String,
    val notes: String = "",
    val apkSize: Long? = null,
    val apkUrl: String = "",     // P6-10: where to download the APK
    val apkDigest: String? = null, // P6-10: GitHub's "sha256:…" for it, to catch a damaged download
)

/** The APK's name on a release. The release workflow names it this way, and the app finds it by this name. */
fun apkName(version: String): String = "trackching-$version.apk"

/** What a check found. */
sealed interface UpdateResult {
    data class Latest(val installed: String) : UpdateResult
    data class Newer(val release: Release) : UpdateResult
    data object Failed : UpdateResult
}

/** The line under Check now. */
fun updateMessage(result: UpdateResult): String = when (result) {
    is UpdateResult.Latest -> "You have the latest (${result.installed})"
    is UpdateResult.Newer -> "${result.release.version} is out"
    UpdateResult.Failed -> "Couldn't reach GitHub"
}

/** The line under the switch. It says what goes out, so nobody has to guess. */
const val UpdatesDetail = "Asks GitHub for the latest version once a day. Sends nothing from the app. GitHub sees your IP address."

/**
 * "v1.0.3", "1.0.3" or "1.0.3-dev" as numbers ([1, 0, 3]), or null when it isn't a version.
 * The "-dev" and "-qa" endings of the Dev and QA apps are dropped.
 */
fun versionNumbers(text: String): List<Int>? {
    val core = text.trim().removePrefix("v").removePrefix("V").substringBefore('-')
    val parts = core.split('.')
    if (parts.size != 3) return null
    return parts.map { part -> part.toIntOrNull()?.takeIf { it >= 0 } ?: return null }
}

/**
 * True when [latest] is a higher version than [installed]. Compared as numbers, so 1.0.10 is newer than
 * 1.0.9 (as text, "1.0.10" < "1.0.9"). A tag that isn't a version is never newer.
 */
fun isNewer(latest: String, installed: String): Boolean {
    val new = versionNumbers(latest) ?: return false
    val old = versionNumbers(installed) ?: return false
    for (i in 0 until 3) {
        if (new[i] != old[i]) return new[i] > old[i]
    }
    return false
}

/** Whether it's time to check: never checked, a day has passed, or the phone's clock went back. */
fun updateCheckDue(lastCheck: Long?, now: Long): Boolean =
    lastCheck == null || now < lastCheck || now - lastCheck >= UpdateCheckEveryMillis

private val lenient = Json { ignoreUnknownKeys = true }

/** Reads GitHub's reply: the tag and the release page. Null when it isn't what we expect. */
fun parseLatestRelease(body: String): Release? = runCatching { readRelease(body) }.getOrNull()

/** Throws when a field has an unexpected shape (an object where text should be); [parseLatestRelease] turns that into null. */
private fun readRelease(body: String): Release? {
    val json = lenient.parseToJsonElement(body) as? JsonObject ?: return null
    val tag = json["tag_name"]?.jsonPrimitive?.contentOrNull ?: return null
    val page = json["html_url"]?.jsonPrimitive?.contentOrNull ?: return null
    if (versionNumbers(tag) == null) return null
    val version = tag.trim().removePrefix("v").removePrefix("V")
    val notes = json["body"]?.jsonPrimitive?.contentOrNull ?: ""
    val apk = (json["assets"] as? JsonArray)?.firstNotNullOfOrNull { asset ->
        (asset as? JsonObject)?.takeIf { it["name"]?.jsonPrimitive?.contentOrNull == apkName(version) }
    }
    val size = apk?.get("size")?.jsonPrimitive?.longOrNull
    val url = apk?.get("browser_download_url")?.jsonPrimitive?.contentOrNull ?: ""
    val digest = apk?.get("digest")?.jsonPrimitive?.contentOrNull
    return Release(version, page, notes, size, url, digest)
}

/**
 * P6-9: the update Home should show, from what the check saved ([settings], the `updates_` keys), or null.
 * Shows only when Check for updates is on, the version is newer than [installed], it has an APK,
 * and Later wasn't tapped for this version (Later on 1.1.0 still shows 1.2.0).
 */
fun updateToShow(settings: Map<String, String>, installed: String): Release? {
    if (settings["updates_check"] == "false") return null
    val latest = settings["updates_latest"] ?: return null
    if (!isNewer(latest, installed)) return null
    val size = settings["updates_apk_size"]?.toLongOrNull() ?: return null
    val later = settings["updates_later"]?.takeIf { it.isNotBlank() }
    if (later != null && !isNewer(latest, later)) return null
    return Release(
        version = latest,
        pageUrl = settings["updates_page"] ?: return null,
        notes = settings["updates_notes"] ?: "",
        apkSize = size,
        apkUrl = settings["updates_apk_url"] ?: "",
        apkDigest = settings["updates_apk_digest"]?.takeIf { it.isNotBlank() },
    )
}

/**
 * P7-12: the update as a HEADS UP line, first in Soon. It's built from the saved check ([updateToShow]),
 * so it's gone once that version is installed, after Later, or with update checks off.
 * Its detail follows the download, so you can close the sheet and still see how it's going.
 */
fun updateInsight(update: Release, state: InstallState = InstallState.Idle): Insight = Insight(
    key = "${InsightRule.Update.id}:${update.version}",
    rule = InsightRule.Update,
    title = "Trackching ${update.version} is out",
    detail = when (state) {
        InstallState.Idle -> "${downloadSize(update.apkSize ?: 0)} · see what's new"
        is InstallState.Downloading -> state.percent?.let { "Downloading… $it%" } ?: "Downloading…"
        InstallState.Checking -> "Checking the download…"
        InstallState.NeedsPermission -> "Needs your OK to install"
        InstallState.Installing -> "Installing…"
        is InstallState.Failed -> "The download didn't work · try again"
    },
    target = InsightTarget.Update,
    order = Long.MIN_VALUE, // before every other Soon line
)

/** Heads up's lines with the update line in its place, or as they are when there's no update. */
fun withUpdate(lines: List<Insight>, update: Insight?): List<Insight> =
    if (update == null) lines else (lines + update).sortedWith(InsightOrder)

/** "3.1 MB", or "850 KB" under a megabyte. Megabytes of 1,000,000 bytes, like Android's own Files app. */
fun downloadSize(bytes: Long): String {
    if (bytes < 1_000_000) return "${(bytes + 500) / 1_000} KB"
    val tenths = (bytes + 50_000) / 100_000
    return "${tenths / 10}.${tenths % 10} MB"
}

/** One line of release notes: a "### Added" heading, or a "- " item shown with a bullet. */
data class NoteLine(val text: String, val heading: Boolean)

/** P6-9: the CHANGELOG entry as lines for the What's new sheet. Markdown headings and dashes become plain text. */
fun noteLines(notes: String): List<NoteLine> = notes.lines().map { it.trim() }.filter { it.isNotEmpty() }.map { line ->
    when {
        line.startsWith("#") -> NoteLine(line.trimStart('#').trim(), heading = true)
        line.startsWith("- ") || line.startsWith("* ") -> NoteLine("• " + line.drop(2).trim(), heading = false)
        else -> NoteLine(line, heading = false)
    }
}

/** P6-9, Dev app only: a made-up update, so the update line can be tried without going online. */
val FakeRelease = Release(
    version = "99.0.0",
    pageUrl = "$PublicCodeUrl/releases",
    notes = "### Added\n- A made-up feature, to try the update line.\n\n### Fixed\n- A made-up fix.",
    apkSize = 3_145_728,
)

/**
 * Checks GitHub now and remembers what it found. A failed check isn't remembered,
 * so the next open tries again.
 */
suspend fun checkForUpdate(ledger: Ledger, installed: String, now: Long): UpdateResult {
    val release = fetchLatestRelease()?.let(::parseLatestRelease) ?: return UpdateResult.Failed
    ledger.setUpdateChecked(now, release)
    return if (isNewer(release.version, installed)) UpdateResult.Newer(release) else UpdateResult.Latest(installed)
}
