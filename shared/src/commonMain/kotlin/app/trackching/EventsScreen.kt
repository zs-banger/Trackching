package app.trackching

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.todayIn

/** Events in tabs (Active, Upcoming, Finished), and inside each tab in boxes by type (P4-12). */
@OptIn(ExperimentalTime::class)
@Composable
fun EventsScreen(ledger: Ledger, onNewEvent: () -> Unit, onOpenEvent: (Long) -> Unit) {
    val c = TrackchingTheme.colors
    val loaded by remember(ledger) { ledger.eventsWithTotals() }.collectAsState(initial = null)
    val loadedExpenses by remember(ledger) { ledger.eventExpenses() }.collectAsState(initial = null)
    val loadedRuns by remember(ledger) { ledger.allRuns() }.collectAsState(initial = null)
    val rows = loaded ?: return // still loading
    val expenses = loadedExpenses ?: return
    val runs = loadedRuns ?: return
    val zone = remember { TimeZone.currentSystemDefault() }
    val today = Clock.System.todayIn(zone)
    val weekStart = remember(ledger) { ledger.weekStart() }
    val sections = remember(rows, expenses, runs, today) {
        splitEvents(rows, today, runs).mapValues { (_, events) -> withPeriodTotals(events, expenses, today, weekStart, zone) }
    }
    var tab by rememberSaveable { mutableStateOf(EventStatus.Active) }

    if (rows.isEmpty()) {
        EmptyScreen("No events yet. Group spending for a trip, a birthday or a big purchase.", "New event", onNewEvent)
        return
    }

    val events = sections.getValue(tab)
    val active = tab == EventStatus.Active
    val boxes = remember(events, active) { byType(events, keepOccasional = active) }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 96.dp), // room for the + button
    ) {
        item(key = "title") { StickerTitle("Events") }
        item(key = "tabs") {
            SegmentedTabs(
                options = EventStatus.entries,
                selected = tab,
                onSelect = { tab = it },
                label = { tabLabel(it, sections.getValue(it).size) },
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }
        if (events.isEmpty() && !active) {
            item(key = "empty") {
                Text(
                    if (tab == EventStatus.Upcoming) "Nothing coming up." else "No finished events yet.",
                    Modifier.padding(16.dp),
                    color = c.ink2,
                    fontSize = 15.sp,
                )
            }
        }
        boxes.forEach { (type, list) ->
            item(key = "${tab.name}-${type.name}") {
                BoxedSection(boxTitle(type), Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                    if (active) Text(boxExplanation(type), color = c.ink2, fontSize = 13.sp)
                    if (list.isEmpty()) Text(NoOccasionalOn, color = c.ink2, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    list.forEach { event ->
                        EventLine(event, today, weekStart, showDaysLeft = active, onClick = { onOpenEvent(event.id) })
                    }
                }
            }
        }
    }
}

@Composable
private fun EventLine(event: EventRow, today: LocalDate, weekStart: DayOfWeek, showDaysLeft: Boolean, onClick: () -> Unit) {
    val c = TrackchingTheme.colors
    val left = if (showDaysLeft) daysLeftLabel(endsOn(event, today, weekStart), today) else null
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(event.name, color = c.ink, fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(eventDatesLabel(event, today, weekStart), color = c.ink2, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (left != null) Text(left, color = c.orangeInk, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        }
        Text(
            shown(formatAmount(event.spent, AmountKind.Transfer)),
            color = if (event.spent == 0L) c.ink2 else c.ink,
            fontSize = 20.sp,
            fontFamily = TrackchingTheme.fonts.condensed, fontWeight = FontWeight.ExtraBold,
        )
    }
}
