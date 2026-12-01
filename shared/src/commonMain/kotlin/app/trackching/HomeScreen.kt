package app.trackching

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.datetime.TimeZone
import kotlinx.datetime.todayIn

/**
 * Home, the Nov 4 design (P4-5): the total, what's running, this month's totals, and today.
 * Accounts live on their own page now, so Home only links to it.
 */
@OptIn(ExperimentalTime::class)
@Composable
fun HomeScreen(
    ledger: Ledger,
    onLog: () -> Unit,
    onNewEvent: () -> Unit,
    onOpenAccounts: () -> Unit,
    onOpenEvent: (Long) -> Unit,
    onOpenTxn: (Long) -> Unit,
    version: String = "", // P6-9: the installed version, to tell whether an update is newer
    onOpenSettings: () -> Unit = {}, // P6-10: Back up first
    onHeadsUp: (InsightTarget) -> Unit = {}, // P6-6: a tapped HEADS UP line
    showUndo: (String, () -> Unit) -> Unit = { _, _ -> }, // P6-7: Dismissed, with Undo
) {
    val zone = remember { TimeZone.currentSystemDefault() }
    val today = Clock.System.todayIn(zone)
    val weekStart = remember(ledger) { ledger.weekStart() }

    val loadedBalances by remember(ledger) { ledger.balances() }.collectAsState(initial = null)
    val loadedEvents by remember(ledger) { ledger.eventsWithTotals() }.collectAsState(initial = null)
    val loadedExpenses by remember(ledger) { ledger.eventExpenses() }.collectAsState(initial = null)
    val loadedRuns by remember(ledger) { ledger.allRuns() }.collectAsState(initial = null)
    val loadedHistory by remember(ledger) { ledger.history() }.collectAsState(initial = null)
    // P6-9: re-sent when a check finds something, Later is tapped, or the switch changes.
    val updateSettings by remember(ledger) { ledger.updateSettings() }.collectAsState(initial = emptyMap())
    val update = remember(updateSettings, version) { updateToShow(updateSettings, version) }
    var readingNotes by remember { mutableStateOf(false) }
    // P6-10: the download and install. It carries on while you're on another tab or out of the app.
    val installer = rememberUpdateInstaller()
    val installState by installer.state.collectAsState()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { installer.resume() } // back from "Install unknown apps"
    // P6-6: what Heads up watches, so it updates after a save, a payment, a check-in, a dismiss or a backup.
    val settings by remember(ledger) { ledger.allSettings() }.collectAsState(initial = null)
    val iouRows by remember(ledger, today) { ledger.ious(today) }.collectAsState(initial = null)
    val waiting by remember(ledger, today) { ledger.dueCount(today) }.collectAsState(initial = null)
    val hidden = LocalAmountsHidden.current
    var headsUp by remember { mutableStateOf<List<Insight>>(emptyList()) }
    var seeingAll by remember { mutableStateOf(false) }

    // Wait for everything, so no section flashes "empty" or ₱ 0.00 while loading.
    val balances = loadedBalances ?: return
    val events = loadedEvents ?: return
    val expenses = loadedExpenses ?: return
    val runs = loadedRuns ?: return
    val history = loadedHistory ?: return

    // The same numbers as the Events tab: a repeating event shows its current period, an occasional one its run.
    val active = remember(events, expenses, runs, today, weekStart) {
        withPeriodTotals(splitEvents(events, today, runs).getValue(EventStatus.Active), expenses, today, weekStart, zone)
    }
    // The same numbers as Transactions › This month.
    val month = remember(history, today) { flowOf(inRange(history, monthRange(today, zone))) }
    // P6-3: the same days of last month, to compare with
    val lastDays = remember(today) { sameDaysLastMonth(today) }
    val before = remember(history, today) { flowOf(inRange(history, sameDaysLastMonthRange(today, zone))) }
    val todays = remember(history, today) { todayRows(history, today, zone) }

    // P6-6: worked out off the main thread, so Home opens as fast as before. The box shows once it's ready.
    LaunchedEffect(history, balances, settings, iouRows, waiting, today, hidden) {
        headsUp = withContext(Dispatchers.Default) { ledger.headsUp(today, zone, hidden) }
    }
    // P7-12: a new version is a HEADS UP line, not its own box. Its detail follows the download.
    val updateLine = update?.let { updateInsight(it, installState) }
    val lines = remember(headsUp, updateLine) { withUpdate(headsUp, updateLine) }
    // P6-7: counts a line as shown each time Home shows it in the top 3.
    val topKeys = lines.take(HeadsUpShown).map { it.key }
    LaunchedEffect(topKeys) {
        val top = lines.take(HeadsUpShown)
        withContext(Dispatchers.Default) { top.forEach { ledger.countInsight(it.rule, Counted.Shown) } }
    }
    fun openLine(line: Insight) {
        ledger.countInsight(line.rule, Counted.Tapped)
        seeingAll = false
        if (line.target == InsightTarget.Update) readingNotes = true else onHeadsUp(line.target)
    }
    fun dismissLine(line: Insight) {
        if (line.rule == InsightRule.Update && update != null) {
            // Works like Later: hidden until a newer version is out.
            ledger.updateLater(update.version)
            ledger.countInsight(line.rule, Counted.Dismissed)
            if (lines.size == 1) seeingAll = false
            showUndo("Dismissed") {
                ledger.updateLater("")
                ledger.countInsight(line.rule, Counted.Dismissed, by = -1)
            }
            return
        }
        ledger.dismissInsight(line, today)
        headsUp = headsUp - line // gone right away; the next work-out agrees
        if (lines.size == 1) seeingAll = false
        showUndo("Dismissed") { ledger.undoDismissInsight(line) }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        TotalBalance(totalBalance(balances), onOpenAccounts)

        HeadsUpBox(lines, onOpen = ::openLine, onDismiss = ::dismissLine, onSeeAll = { seeingAll = true })
        if (seeingAll) HeadsUpSheet(lines, onOpen = ::openLine, onDismiss = ::dismissLine, onClose = { seeingAll = false })

        if (update != null && readingNotes) {
            UpdateSheet(
                update,
                installState,
                backUpFirst = remember(today) { backUpFirst(ledger.lastBackup(), today) },
                onLater = { readingNotes = false; ledger.updateLater(update.version) },
                onDownload = { installer.start(update) },
                onBackUp = { readingNotes = false; onOpenSettings() },
                onCancel = { installer.cancel() },
                onAllow = { installer.allow() },
                onOk = { installer.dismiss() },
                onDismiss = { readingNotes = false },
            )
        }

        BoxedSection("What's up!") {
            if (active.isEmpty()) {
                EmptyState("No event running", "New event", onNewEvent)
            }
            active.forEach { event ->
                RunningEvent(
                    event,
                    type = eventType(event).label,
                    ends = endsLabel(endsOn(event, today, weekStart), today),
                    onClick = { onOpenEvent(event.id) },
                )
            }
        }

        BoxedSection("Totals of the month") {
            if (month.income == 0L && month.expenses == 0L) {
                EmptyState("Nothing logged this month yet", "Log one", onLog)
            } else {
                MonthTotals(
                    month.expenses,
                    month.income,
                    monthStamp(today),
                    vsExpenses = vsLastMonth(month.expenses, before.expenses, AmountKind.Expense, lastDays),
                    vsIncome = vsLastMonth(month.income, before.income, AmountKind.Income, lastDays),
                )
            }
        }

        BoxedSection("Today's transactions") {
            if (todays.isEmpty()) {
                EmptyState("Nothing logged today", "Log one", onLog)
            }
            todays.forEach { row ->
                TxnRow(row, onClick = { onOpenTxn(row.id) })
            }
        }
    }
}

/**
 * P6-9, P6-10, P7-12: the update sheet, opened from its HEADS UP line. What's new in the version
 * (its CHANGELOG entry), then Later or Download, and how the download and install are going.
 * Closing it doesn't stop a download: the line keeps showing how far it got.
 */
@Composable
private fun UpdateSheet(
    update: Release,
    state: InstallState,
    backUpFirst: Boolean,
    onLater: () -> Unit,
    onDownload: () -> Unit,
    onBackUp: () -> Unit,
    onCancel: () -> Unit,
    onAllow: () -> Unit,
    onOk: () -> Unit,
    onDismiss: () -> Unit,
) {
    val c = TrackchingTheme.colors
    val lines = remember(update.notes) { noteLines(update.notes) }
    TrackchingSheet(title = "What's new in ${update.version}", onDismiss = onDismiss) { _ ->
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (lines.isEmpty()) {
                Text("No notes for this version. Its GitHub page may have more.", color = c.ink2, fontSize = 15.sp)
            }
            lines.forEach { line ->
                Text(
                    line.text,
                    modifier = if (line.heading) Modifier.padding(top = 6.dp) else Modifier,
                    color = if (line.heading) c.ink else c.ink2,
                    fontSize = 15.sp,
                    fontWeight = if (line.heading) FontWeight.Bold else FontWeight.Normal,
                )
            }
            Column(Modifier.fillMaxWidth().padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                UpdateActions(update, state, backUpFirst, onLater, onDownload, onBackUp, onCancel, onAllow, onOk)
            }
        }
    }
}

/** The bottom of the update sheet: Later and Download, then the download's progress, a question or what went wrong. */
@Composable
private fun UpdateActions(
    update: Release,
    state: InstallState,
    backUpFirst: Boolean,
    onLater: () -> Unit,
    onDownload: () -> Unit,
    onBackUp: () -> Unit,
    onCancel: () -> Unit,
    onAllow: () -> Unit,
    onOk: () -> Unit,
) {
    val c = TrackchingTheme.colors
    when (state) {
        InstallState.Idle -> {
            Text(
                "${downloadSize(update.apkSize ?: 0)} download. Turn off update checks in Settings › About.",
                color = c.ink2,
                fontSize = 13.sp,
            )
            if (backUpFirst) {
                Text("Your last backup is over a week old. Back up first, just in case.", color = c.orangeInk, fontSize = 13.sp)
                StickerAction("Back up first", size = StickerSize.Medium, onClick = onBackUp)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StickerAction("Later", modifier = Modifier.weight(1f), size = StickerSize.Medium, onClick = onLater)
                StickerAction("Download", primary = true, modifier = Modifier.weight(1f), size = StickerSize.Medium, onClick = onDownload)
            }
        }
        is InstallState.Downloading -> {
            Text(state.percent?.let { "Downloading… $it%" } ?: "Downloading…", color = c.ink2, fontSize = 13.sp)
            val percent = state.percent
            if (percent == null) {
                LinearProgressIndicator(Modifier.fillMaxWidth(), color = c.orange, trackColor = c.line)
            } else {
                LinearProgressIndicator(
                    progress = { percent / 100f },
                    modifier = Modifier.fillMaxWidth(),
                    color = c.orange,
                    trackColor = c.line,
                )
            }
            StickerAction("Cancel", size = StickerSize.Medium, onClick = onCancel)
        }
        InstallState.Checking -> Text("Checking the download…", color = c.ink2, fontSize = 13.sp)
        InstallState.NeedsPermission -> {
            Text(
                "To install it, Android needs you to allow Trackching to install apps. You only do this once. " +
                    "Turn on Allow from this source, then come back.",
                color = c.ink2,
                fontSize = 13.sp,
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StickerAction("Cancel", modifier = Modifier.weight(1f), size = StickerSize.Medium, onClick = onCancel)
                StickerAction("Allow", primary = true, modifier = Modifier.weight(1f), size = StickerSize.Medium, onClick = onAllow)
            }
        }
        InstallState.Installing -> Text(
            "Android will ask you to install it. Your data and settings stay as they are.",
            color = c.ink2,
            fontSize = 13.sp,
        )
        is InstallState.Failed -> {
            Text(state.why, color = c.orangeInk, fontSize = 13.sp)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StickerAction("OK", modifier = Modifier.weight(1f), size = StickerSize.Medium, onClick = onOk)
                StickerAction("Try again", primary = true, modifier = Modifier.weight(1f), size = StickerSize.Medium, onClick = onDownload)
            }
        }
    }
}

/** One orange band: TOTAL BALANCE, the total, and › to Accounts. Credit isn't in it (P3-12). */
@Composable
private fun TotalBalance(total: Long, onOpen: () -> Unit) {
    val c = TrackchingTheme.colors
    OffsetBlock(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onOpen)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Text("TOTAL BALANCE", color = c.onOrange, style = StickerText)
                AmountText(
                    total,
                    if (total < 0) AmountKind.Expense else AmountKind.Transfer,
                    color = c.onOrange,
                    fontSize = 36.sp,
                )
            }
            Text("›", color = c.onOrange, fontSize = 36.sp, fontWeight = FontWeight.Bold)
        }
    }
}

/** "Baguio trip / One-time · Ends Fri, 11/06" with its spending on the right. */
@Composable
private fun RunningEvent(event: EventRow, type: String, ends: String, onClick: () -> Unit) {
    val c = TrackchingTheme.colors
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(event.name, color = c.ink, fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("$type · $ends", color = c.ink2, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        AmountText(event.spent, AmountKind.Expense, color = c.expense, fontSize = 20.sp)
    }
}

/** Expenses and Income side by side, with the month in a blue stamp between them, and each one against last month (P6-3). */
@Composable
private fun MonthTotals(expenses: Long, income: Long, month: String, vsExpenses: VsLastMonth?, vsIncome: VsLastMonth?) {
    val c = TrackchingTheme.colors
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        MonthTotal("Expenses", expenses, AmountKind.Expense, c.expense, vsExpenses, Modifier.weight(1f))
        Text(
            month,
            Modifier.padding(horizontal = 8.dp).background(c.blue).padding(horizontal = 8.dp, vertical = 4.dp),
            color = c.onBlue,
            style = StickerText,
        )
        MonthTotal("Income", income, AmountKind.Income, c.income, vsIncome, Modifier.weight(1f))
    }
}

@Composable
private fun MonthTotal(
    label: String,
    centavos: Long,
    kind: AmountKind,
    color: androidx.compose.ui.graphics.Color,
    vs: VsLastMonth?,
    modifier: Modifier,
) {
    val c = TrackchingTheme.colors
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label.uppercase(), color = c.ink2, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        AmountText(centavos, kind, color = color, fontSize = 22.sp)
        if (vs != null) VsLastMonthText(vs, chip = false)
    }
}
