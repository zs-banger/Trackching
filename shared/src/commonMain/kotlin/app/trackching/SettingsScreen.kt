package app.trackching

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.TimeZone
import kotlinx.datetime.todayIn
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

const val PublicCodeUrl = "https://github.com/zs-banger/Trackching"

@OptIn(ExperimentalTime::class)
@Composable
fun SettingsScreen(
    ledger: Ledger,
    version: String,
    devTools: Boolean = false,
    theme: ThemeChoice,
    onTheme: (ThemeChoice) -> Unit,
    onBack: () -> Unit,
    backTo: String,
    onManageAccounts: () -> Unit,
    onManageCategories: () -> Unit,
    onErased: () -> Unit,
    onRestored: () -> Unit,
) {
    val c = TrackchingTheme.colors
    val uri = LocalUriHandler.current
    var weekStart by remember(ledger) { mutableStateOf(ledger.weekStart()) }
    var confirming by remember { mutableStateOf(false) }
    val accounts = remember(ledger) { ledger.accountCount() }
    val categories = remember(ledger) { ledger.categoryCount() }
    val zone = TimeZone.currentSystemDefault()
    val today = Clock.System.todayIn(zone)
    var last by remember(ledger) { mutableStateOf(ledger.lastBackup()) }
    var message by remember { mutableStateOf<String?>(null) }      // a refused file, or a failed save
    var addingSamples by remember { mutableStateOf(false) } // P5-3
    val scope = rememberCoroutineScope()
    var toRestore by remember { mutableStateOf<BackupFile?>(null) } // a good file, waiting for "Restore"
    var eraseAfter by remember { mutableStateOf(false) }           // "Back up first" was tapped

    val saveBackup = rememberSaveFile("application/json") { saved ->
        if (saved) {
            ledger.markBackedUp(today)
            last = today
        } else if (eraseAfter) {
            message = "The backup wasn't saved, so nothing was erased."
        }
        if (saved && eraseAfter) confirming = true // back to the erase question, now with a backup
        eraseAfter = false
    }
    fun backUp() = saveBackup(backupFileName(today), encodeBackup(ledger.backupFile(today)))

    val saveCsv = rememberSaveFile("text/csv") { saved ->
        if (!saved) message = "The CSV wasn't saved."
    }

    val openFile = rememberOpenFile { text ->
        when (val result = if (text == null) Opened.Refused(DamagedFile) else openBackup(text)) {
            is Opened.Ok -> toRestore = result.file
            is Opened.Refused -> message = result.why
        }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        BackLink(backTo, onBack)
        StickerTitle("Settings")

        // P4-19: grouped cards, each setting with a line under it.
        BoxedSection("Appearance", Modifier.padding(top = 8.dp)) {
            SettingLabel("Theme", "System follows your phone's light or dark mode")
            SegmentedTabs(
                options = ThemeChoice.entries,
                selected = theme,
                onSelect = onTheme,
                label = { it.label },
            )
            SettingLabel("Week starts on", "The first day of each week on Home and in events")
            SegmentedTabs(
                options = listOf(DayOfWeek.MONDAY, DayOfWeek.SUNDAY),
                selected = weekStart,
                onSelect = {
                    weekStart = it
                    ledger.setWeekStart(it)
                },
                label = { if (it == DayOfWeek.SUNDAY) "Sunday" else "Monday" },
            )
        }

        // P5-1
        BoxedSection("Security", Modifier.padding(top = 8.dp)) {
            val lock = rememberAppLock()
            var lockOn by remember(ledger) { mutableStateOf(ledger.appLockOn()) }
            HideFromRecents(lockOn) // audit #2
            SwitchRow(AppLockTitle, AppLockDetail, lockOn) { want ->
                when {
                    !want -> { lockOn = false; ledger.setAppLock(false) }
                    !lock.available() -> message = NoScreenLock
                    else -> lock.unlock { ok -> if (ok) { lockOn = true; ledger.setAppLock(true) } }
                }
            }
        }

        BoxedSection("Backup", Modifier.padding(top = 8.dp)) {
            val lastInfo = lastBackupOf(last, today)
            Text(
                lastInfo.text,
                color = if (lastInfo.overdue) c.orangeInk else c.ink,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StickerAction("BACK UP NOW", primary = true, Modifier.weight(1f)) { backUp() }
                StickerAction("RESTORE", primary = false, Modifier.weight(1f)) { openFile() }
            }
            if (remindersSupported) {
                Reminders(ledger, listOf(ReminderSwitch.Backup), onRefused = { message = NotificationsOff })
            }
            LinkRow("Export CSV", "Every transaction as a spreadsheet file", "Save ›") {
                saveCsv("trackching-transactions-$today.csv", ledger.csv(zone))
            }
            Text(KeepTheFile, color = c.ink2, fontSize = 13.sp)
        }

        BoxedSection("Manage", Modifier.padding(top = 8.dp)) {
            LinkRow("Accounts", "Reorder, archive and restore", "${plural(accounts, "account")} ›", onManageAccounts)
            LinkRow("Categories", "Add, rename and delete", "${plural(categories, "category", "categories")} ›", onManageCategories)
        }

        if (remindersSupported) {
            BoxedSection("Reminders · Android only", Modifier.padding(top = 8.dp)) {
                Reminders(ledger, listOf(ReminderSwitch.Ious, ReminderSwitch.Repeats), onRefused = { message = NotificationsOff })
            }
        }

        BoxedSection("About", Modifier.padding(top = 8.dp)) {
            Text(
                "Your data never leaves this phone.",
                Modifier.fillMaxWidth().background(c.blue).padding(12.dp),
                color = c.onBlue,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
            )
            LinkRow("Version", "The version you're running", version, onClick = null)
            // P6-8: not in the Dev app. It's signed with the debug key, so a release could never install over it.
            if (updatesSupported && !devTools) {
                var updatesOn by remember(ledger) { mutableStateOf(ledger.updatesOn()) }
                var checking by remember { mutableStateOf(false) }
                var found by remember { mutableStateOf<UpdateResult?>(null) }
                SwitchRow("Check for updates", UpdatesDetail, updatesOn) { want ->
                    updatesOn = want
                    ledger.setUpdatesOn(want)
                    if (!want) found = null
                }
                // Off means no network at all, so Check now goes away too.
                if (updatesOn) {
                    val newer = found as? UpdateResult.Newer
                    val checkNow: () -> Unit = {
                        checking = true
                        scope.launch {
                            found = checkForUpdate(ledger, version, Clock.System.now().toEpochMilliseconds())
                            checking = false
                        }
                    }
                    // Until Download is built (P6-10), the new version's GitHub page has the APK.
                    val openRelease: () -> Unit = { newer?.let { uri.openUri(it.release.pageUrl) } }
                    LinkRow(
                        "Check now",
                        found?.let(::updateMessage) ?: "Ask GitHub for the latest version",
                        when {
                            checking -> "Checking…"
                            newer != null -> "GitHub ›"
                            else -> "Check ›"
                        },
                        onClick = when {
                            checking -> null
                            newer != null -> openRelease
                            else -> checkNow
                        },
                    )
                }
            }
            LinkRow("Public code", "Anyone can read how Trackching works", "GitHub ›") { uri.openUri(PublicCodeUrl) }
        }

        // P5-3: only in the Dev app, to see how Trackching copes with years of use.
        if (devTools) {
            BoxedSection("Dev app only", Modifier.padding(top = 8.dp)) {
                Text("Adds about 10,000 made-up transactions over the last 5 years.", color = c.ink2, fontSize = 13.sp)
                StickerAction(if (addingSamples) "Adding…" else "Add sample data", enabled = !addingSamples) {
                    addingSamples = true
                    scope.launch {
                        val added = withContext(Dispatchers.Default) { ledger.addSampleData(today, zone) }
                        addingSamples = false
                        message = "Added ${plural(added, "sample transaction")}."
                    }
                }
                // P6-9: the UPDATE box on Home, with made-up data, without going online.
                Text("Shows the UPDATE box on Home with a made-up version 99.0.0.", color = c.ink2, fontSize = 13.sp)
                StickerAction("Fake an update") {
                    ledger.fakeUpdate(Clock.System.now().toEpochMilliseconds())
                    message = "Home now shows a made-up update. Tap Later to hide it."
                }
            }
        }

        Spacer(Modifier.height(16.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .border(2.dp, c.alert)
                .clickable(role = Role.Button) { confirming = true }
                .padding(vertical = 14.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text("ERASE ALL DATA", color = c.alertInk, fontSize = 18.sp, fontFamily = TrackchingTheme.fonts.condensed, fontWeight = FontWeight.ExtraBold)
        }
        Spacer(Modifier.height(24.dp))
    }

    if (confirming && !LocalAppLocked.current) {
        AlertDialog(
            onDismissRequest = { confirming = false },
            title = { Text("Erase everything on this phone?") },
            text = { Text("Accounts, transactions, events, categories and settings are deleted. This can't be undone.") },
            confirmButton = {
                TextButton(onClick = {
                    confirming = false
                    ledger.eraseAll()
                    onErased()
                }) { Text("Erase", color = c.alertInk, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        confirming = false
                        eraseAfter = true
                        backUp()
                    }) { Text("Back up first") }
                    TextButton(onClick = { confirming = false }) { Text("Cancel") }
                }
            },
        )
    }

    if (!LocalAppLocked.current) toRestore?.let { file ->
        AlertDialog(
            onDismissRequest = { toRestore = null },
            title = { Text("Restore this backup?") },
            text = {
                Text(
                    "Made on ${file.createdOn}. It has ${plural(file.accounts.size.toLong(), "account")} " +
                        "and ${plural(file.txns.size.toLong(), "transaction")}.\n\n" +
                        "This replaces everything on this phone."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    toRestore = null
                    try {
                        ledger.restore(file)
                        onRestored()
                    } catch (e: Exception) {
                        message = DamagedFile
                    }
                }) { Text("Restore", color = c.alertInk, fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton(onClick = { toRestore = null }) { Text("Cancel") } },
        )
    }

    if (!LocalAppLocked.current) message?.let { text ->
        AlertDialog(
            onDismissRequest = { message = null },
            text = { Text(text) },
            confirmButton = { TextButton(onClick = { message = null }) { Text("OK") } },
        )
    }
}

const val NotificationsOff =
    "Reminders need notifications. You can allow them for Trackching in your phone's settings."

/** P3-11: the three switches. Turning one on asks for notification permission the first time. */
@Composable
private fun Reminders(ledger: Ledger, switches: List<ReminderSwitch>, onRefused: () -> Unit) {
    val control = rememberReminderControl()
    val on = remember(ledger) { mutableStateMapOf<ReminderSwitch, Boolean>().apply { ReminderSwitch.entries.forEach { put(it, ledger.reminderOn(it)) } } }
    // P6-13: read again each time Settings comes back, e.g. from the phone's notification settings.
    var canPost by remember(control) { mutableStateOf(control.canPost()) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { canPost = control.canPost() }
    switches.forEach { switch ->
        SwitchRow(switch.title, switch.detail, on[switch] == true) { want ->
            if (!want) {
                on[switch] = false
                ledger.setReminder(switch, false)
                control.schedule(ledger.anyReminderOn())
            } else {
                control.ask { allowed ->
                    if (allowed) {
                        on[switch] = true
                        ledger.setReminder(switch, true)
                        control.schedule(true)
                    } else {
                        onRefused() // the switch stays off
                    }
                }
            }
        }
    }
    if (remindersBlocked(switches.any { on[it] == true }, canPost)) {
        val c = TrackchingTheme.colors
        Text(RemindersCantShow, color = c.orangeInk, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        StickerAction("Turn on", size = StickerSize.Medium) {
            // Asks again where Android still can. Otherwise (asked twice already, or off in the phone's
            // settings) only the phone's settings can turn them back on.
            control.ask { allowed -> if (allowed) canPost = true else control.openSettings() }
        }
    }
}


/** P4-19: where to keep a backup file, under Backup. */
const val KeepTheFile = "Keep the file somewhere safe, like Google Drive or Files. Restore replaces everything on this phone."

/** A setting's name with the line explaining it. */
@Composable
private fun SettingLabel(label: String, detail: String) {
    val c = TrackchingTheme.colors
    Column {
        Text(label, color = c.ink, fontWeight = FontWeight.Bold)
        Text(detail, color = c.ink2, fontSize = 13.sp)
    }
}

@Composable
private fun LinkRow(label: String, detail: String, value: String, onClick: (() -> Unit)?) {
    val c = TrackchingTheme.colors
    Row(
        Modifier.fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(label, color = c.ink, fontWeight = FontWeight.Bold)
            Text(detail, color = c.ink2, fontSize = 13.sp)
        }
        Text(value, color = c.ink2)
    }
}


/** "1 account", "4 accounts". */
fun plural(n: Long, one: String, many: String = one + "s"): String = "$n ${if (n == 1L) one else many}"
