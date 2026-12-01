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
import androidx.compose.material3.TextButton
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

/**
 * Events in tabs (Active, Upcoming, Finished), and inside each tab in boxes by type (P4-12).
 * Every box shows, empty or not (P7-4). On Active, an empty Repeating, Occasional or One-time box
 * offers a new event of that kind, which skips the choice (P7-13).
 */
@OptIn(ExperimentalTime::class)
@Composable
fun EventsScreen(
    ledger: Ledger,
    onNewEvent: () -> Unit,
    onOpenEvent: (Long) -> Unit,
    onNewKind: (EventKind) -> Unit = { onNewEvent() },
) {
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
    val boxes = remember(events) { byType(events) }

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
        boxes.forEach { (type, list) ->
            item(key = "${tab.name}-${type.name}") {
                BoxedSection(boxTitle(type), Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                    if (list.isEmpty()) {
                        Text(emptyLine(type, tab), color = c.ink2, fontSize = 15.sp)
                        val kind = newKindFor(type)
                        if (active && kind != null) {
                            TextButton(
                                onClick = { onNewKind(kind) },
                                contentPadding = PaddingValues(start = 0.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
                            ) {
                                Text(
                                    "+ NEW ${kind.label.uppercase()} EVENT",
                                    color = c.orangeInk,
                                    fontSize = 15.sp,
                                    fontFamily = TrackchingTheme.fonts.condensed,
                                    fontWeight = FontWeight.ExtraBold,
                                )
                            }
                        }
                    } else if (active) {
                        Text(boxExplanation(type), color = c.ink2, fontSize = 13.sp)
                    }
                    list.forEach { event ->
                        EventLine(event, today, weekStart, showDaysLeft = active, onClick = { onOpenEvent(event.id) })
                    }
                }
            }
        }
    }
}

/** The kind an empty box offers (P7-13). Dailies offers none, as in the sketch you OK'd. */
private fun newKindFor(type: EventType): EventKind? = when (type) {
    EventType.Dailies -> null
    EventType.Repeating -> EventKind.Repeating
    EventType.Occasional -> EventKind.Occasional
    EventType.OneTime -> EventKind.OneTime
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
