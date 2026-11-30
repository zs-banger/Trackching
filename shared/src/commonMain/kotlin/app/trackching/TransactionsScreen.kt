package app.trackching

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.trackching.db.History
import kotlinx.datetime.TimeZone
import org.jetbrains.compose.resources.painterResource
import trackching.shared.generated.resources.Res
import trackching.shared.generated.resources.ic_filter
import kotlinx.datetime.todayIn
import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue

@OptIn(ExperimentalFoundationApi::class, ExperimentalTime::class)
@Composable
fun TransactionsScreen(ledger: Ledger, onOpen: (txnId: Long) -> Unit, onLog: () -> Unit,
                       account: Long? = null,
                       onBack: (() -> Unit)? = null,
                       fixed: Bucket? = null,
                       startTab: TypeTab = TypeTab.All,
                       backTo: String = "Accounts",
                       event: Long? = null,
                       title: String? = null,
                       onDelete: ((txnId: Long) -> Boolean)? = null,
                       header: (@Composable () -> Unit)? = null,) {
    val c = TrackchingTheme.colors
    val loaded by remember(ledger) { ledger.history() }.collectAsState(initial = null)
    val allRows = loaded ?: return // still loading: draw nothing for that split second
    val eventIds by remember(ledger, event) { ledger.eventTxnIds(event ?: -1) }.collectAsState(initial = null)
    // P5-3: worked out once per change, not on every redraw. With years of data, a tab tap
    // would otherwise filter (and compare) thousands of rows again.
    val ids = if (event != null) eventIds ?: return else null
    val rows = remember(allRows, account, ids) {
        when {
            account != null -> historyFor(allRows, account)
            ids != null -> rowsOfEvent(allRows, ids.toSet())
            else -> allRows
        }
    }
    val zone = remember { TimeZone.currentSystemDefault() }
    val today = Clock.System.todayIn(zone)
    var period by rememberSaveable { mutableStateOf(Period.ThisMonth) }
    var tab by rememberSaveable { mutableStateOf(startTab) }
    var filtersOpen by rememberSaveable { mutableStateOf(false) } // v59: the funnel shows the period chip
    var pickingPeriod by remember { mutableStateOf(false) }

    val range = fixed?.let { it.from to it.until } ?: periodRange(period, today, zone)
    val running = fixed?.running ?: period.running
    val inPeriod = remember(rows, range) { inRange(rows, range) }
    val moves by remember(ledger) { ledger.paymentMoves() }.collectAsState(initial = emptyList())
    val flow = remember(inPeriod, moves, range, account, event) {
        val f = flowOf(inPeriod)
        if (event != null) f // IOU payments are never tagged to an event
        else iouMovesIn(moves, range, account).let { f.copy(debtPayments = it.debtPayments, handedBack = it.handedBack) }
    }
    val tabRows = remember(inPeriod, tab) { rowsFor(tab, inPeriod) }
    // P4-7: 20 at first; SEE MORE adds 20. Back to 20 when the tab or the period changes.
    var showing by remember(tab, range) { mutableStateOf(HistoryPage) }
    val (visible, more) = firstRows(tabRows, showing)
    val days = remember(visible) { groupByDay(visible, zone) }

    if (rows.isEmpty()) {
        if (header == null) {
            EmptyScreen("No transactions yet. Log what you spent or earned today.", "Log a transaction", onLog)
        } else { // P4-22: an account's page keeps its back link and card with nothing logged yet
            Column(Modifier.fillMaxSize()) {
                if (onBack != null) BackLink(backTo, onBack)
                header()
                Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                    EmptyState("No transactions yet. Log what you spent or earned today.", "Log a transaction", onLog, centered = true)
                }
            }
        }
        return
    }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 96.dp), // room for the + button
    ) {
        if (onBack != null) item { BackLink(backTo, onBack) }
        if (title != null) item { StickerTitle(title) }
        if (header != null) item { header() }
        // P4-7: the type tabs come first, under the title. v59: the filter button ends the row.
        item {
            Column {
                Row(
                    Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SegmentedTabs(
                        options = TypeTab.entries,
                        selected = tab,
                        onSelect = { tab = it },
                        label = { it.label },
                        modifier = Modifier.weight(1f),
                    )
                    if (fixed == null) FilterButton(open = filtersOpen, onClick = { filtersOpen = !filtersOpen })
                }
                if (fixed == null && filtersOpen) {
                    // Account, category and event filters join this row in v1.1 (P6-1).
                    Row(Modifier.padding(horizontal = 16.dp)) {
                        PeriodChip(period.label, onClick = { pickingPeriod = true })
                    }
                }
            }
        }
        item {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
                FlowCard(flow, running, onPickTab = { tab = it }) {
                    Text(
                        fixed?.title ?: period.label,
                        Modifier.fillMaxWidth(),
                        color = c.ink,
                        fontSize = 15.sp,
                        fontFamily = TrackchingTheme.fonts.condensed,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                    )
                }
                BoxedSection("History") {
                    if (days.isEmpty()) {
                        Text("Nothing here for ${fixed?.title ?: period.label.lowercase()}.", color = c.ink2, fontSize = 15.sp)
                    }
                    days.forEach { day ->
                        DayHeader(dayLabel(day.date, today), day.net)
                        day.items.forEach { row ->
                            key(row.id) { // a swiped row's slide never carries over to the next one
                                TxnRow(row, onClick = { onOpen(row.id) }, onDelete = onDelete)
                            }
                        }
                    }
                    if (more > 0) {
                        OffsetBlock(Modifier.fillMaxWidth().clickable(role = Role.Button) { showing += HistoryPage }) {
                            Text(
                                "SEE MORE ($more more)",
                                Modifier.padding(12.dp),
                                color = c.onOrange,
                                fontSize = 18.sp,
                                fontFamily = TrackchingTheme.fonts.condensed,
                                fontWeight = FontWeight.ExtraBold,
                            )
                        }
                    }
                }
            }
        }
    }
    if (pickingPeriod) {
        PeriodSheet(period, onSelect = { period = it }, onDismiss = { pickingPeriod = false })
    }
}

/** The funnel at the end of the type tabs (v59). Blue with an orange edge while the filter row is open. */
@Composable
private fun FilterButton(open: Boolean, onClick: () -> Unit) {
    val c = TrackchingTheme.colors
    Box(
        Modifier
            // Phase 5 audit #8: the tap area is the whole 48 dp, edge included. The drawing stays 44 dp.
            .clickable(role = Role.Button, onClickLabel = if (open) "Hide filters" else "Show filters", onClick = onClick)
            .minimumInteractiveComponentSize()
            .padding(end = 4.dp, bottom = 3.dp)
            .then(if (open) Modifier.offsetShadow(c.orange, x = 4.dp, y = 3.dp) else Modifier)
            .background(if (open) c.blue else c.field)
            .size(44.dp),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painterResource(Res.drawable.ic_filter),
            contentDescription = "Filters",
            tint = if (open) c.onBlue else c.ink,
            modifier = Modifier.size(22.dp),
        )
    }
}

/** "THIS MONTH ▾": the period, picked from a sheet (v59). Always on, so it's always blue. */
@Composable
private fun PeriodChip(label: String, onClick: () -> Unit) {
    val c = TrackchingTheme.colors
    Text(
        "${label.uppercase()} ▾",
        Modifier
            // Phase 5 audit #8: at least 48 dp tall to tap. The chip draws the same, centred in it.
            .clickable(role = Role.Button, onClickLabel = "Change the period", onClick = onClick)
            .minimumInteractiveComponentSize()
            .padding(end = 4.dp, bottom = 3.dp)
            .background(c.blue)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        color = c.onBlue,
        fontSize = 15.sp,
        fontFamily = TrackchingTheme.fonts.condensed,
        fontWeight = FontWeight.Bold,
    )
}

/** A day inside the History box: "TODAY" and the day's net. */
@Composable
private fun DayHeader(label: String, net: Long) {
    val c = TrackchingTheme.colors
    Row(
        Modifier.fillMaxWidth().padding(top = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Bottom,
    ) {
        Text(label.uppercase(), color = c.ink2, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        val kind = if (net < 0) AmountKind.Expense else if (net > 0) AmountKind.Income else AmountKind.Transfer
        Text(shown(formatAmount(net, kind)), color = c.ink2, fontSize = 15.sp, fontFamily = TrackchingTheme.fonts.condensed, fontWeight = FontWeight.ExtraBold)
    }
}

/**
 * One transaction (P4-7): "Food & Beverages > Meals", then the account's color dot and
 * "GCash · Workday · Lunch with Ana · 12:10 PM". Home's Today uses it too.
 */
@Composable
internal fun TxnRow(row: History, onClick: () -> Unit, onDelete: ((Long) -> Boolean)? = null) {
    val c = TrackchingTheme.colors
    val zone = remember { TimeZone.currentSystemDefault() }
    val adjustment = row.kind == ADJUSTMENT
    // An adjustment shows its own sign: − when it took money out, + when it added some.
    val amountKind = when {
        !adjustment -> kindOf(row.kind)
        row.centavos < 0 -> AmountKind.Expense
        else -> AmountKind.Income
    }
    val amountColor = if (adjustment) c.ink2 else when (kindOf(row.kind)) {
        AmountKind.Expense -> c.expense
        AmountKind.Income -> c.income
        AmountKind.Transfer -> c.ink2
    }
    // P4-9: swipe left to delete. Adjustments can't be opened, so they can't be swiped either.
    SwipeToDelete(onDelete = if (adjustment || onDelete == null) null else { { onDelete(row.id) } }) {
        Row(
            Modifier.fillMaxWidth()
                .clickable(enabled = !adjustment, onClick = onClick)
                .padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Text(rowTitle(row), color = c.ink, fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(Modifier.size(8.dp).background(Color(row.account_color), CircleShape))
                    Text(rowDetails(row, zone, row.fee?.let { shown(formatAmount(it, AmountKind.Transfer)) }), color = c.ink2, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            AmountText(row.centavos, amountKind, color = amountColor, fontSize = 20.sp)
        }
    }
}
