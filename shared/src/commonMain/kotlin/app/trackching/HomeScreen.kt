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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.time.Clock
import kotlin.time.ExperimentalTime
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
    val uri = LocalUriHandler.current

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
    val todays = remember(history, today) { todayRows(history, today, zone) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        TotalBalance(totalBalance(balances), onOpenAccounts)

        if (update != null) {
            UpdateBox(
                update,
                onWhatsNew = { readingNotes = true },
                onLater = { ledger.updateLater(update.version) },
                // Until P6-10 downloads it in the app, the release page has the APK.
                onDownload = { uri.openUri(update.pageUrl) },
            )
            if (readingNotes) WhatsNewSheet(update, onDismiss = { readingNotes = false })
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
                MonthTotals(month.expenses, month.income, monthStamp(today))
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

/** P6-9: a new version is out. What's new, Later (until the next version), or Download. */
@Composable
private fun UpdateBox(update: Release, onWhatsNew: () -> Unit, onLater: () -> Unit, onDownload: () -> Unit) {
    val c = TrackchingTheme.colors
    BoxedSection("Update") {
        Column {
            Text("Trackching ${update.version} is out", color = c.ink, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Text(
                "${downloadSize(update.apkSize ?: 0)} download. Turn off update checks in Settings › About.",
                color = c.ink2,
                fontSize = 13.sp,
            )
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StickerAction("What's new", modifier = Modifier.weight(1f), size = StickerSize.Medium, onClick = onWhatsNew)
            StickerAction("Later", modifier = Modifier.weight(1f), size = StickerSize.Medium, onClick = onLater)
            StickerAction("Download", primary = true, modifier = Modifier.weight(1f), size = StickerSize.Medium, onClick = onDownload)
        }
    }
}

/** P6-9: the release notes, which are the version's CHANGELOG entry. */
@Composable
private fun WhatsNewSheet(update: Release, onDismiss: () -> Unit) {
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

/** Expenses and Income side by side, with the month in a blue stamp between them. */
@Composable
private fun MonthTotals(expenses: Long, income: Long, month: String) {
    val c = TrackchingTheme.colors
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        MonthTotal("Expenses", expenses, AmountKind.Expense, c.expense, Modifier.weight(1f))
        Text(
            month,
            Modifier.padding(horizontal = 8.dp).background(c.blue).padding(horizontal = 8.dp, vertical = 4.dp),
            color = c.onBlue,
            style = StickerText,
        )
        MonthTotal("Income", income, AmountKind.Income, c.income, Modifier.weight(1f))
    }
}

@Composable
private fun MonthTotal(label: String, centavos: Long, kind: AmountKind, color: androidx.compose.ui.graphics.Color, modifier: Modifier) {
    val c = TrackchingTheme.colors
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label.uppercase(), color = c.ink2, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        AmountText(centavos, kind, color = color, fontSize = 22.sp)
    }
}
