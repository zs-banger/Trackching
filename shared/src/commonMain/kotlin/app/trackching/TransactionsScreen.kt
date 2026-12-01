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
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.ui.text.input.ImeAction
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
                       header: (@Composable () -> Unit)? = null,
                       startCategory: FilterOption? = null,) {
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

    // P6-1: search and the Account, Category and Event filters. Kept while the app is open, like the period.
    var query by rememberSaveable { mutableStateOf("") }
    var filterAccount by rememberSaveable { mutableStateOf<Long?>(null) }
    var filterCategory by rememberSaveable { mutableStateOf(startCategory?.id) } // P6-4: a category's screen sets it
    var filterEvent by rememberSaveable { mutableStateOf<Long?>(null) }
    var picking by remember { mutableStateOf<FilterKind?>(null) }
    // The pickers' choices. Archived accounts can still be picked, marked as archived.
    val accountRows by remember(ledger) { ledger.manageList() }.collectAsState(initial = emptyList())
    val accountOptions = remember(accountRows) {
        accountRows.map { FilterOption(it.id, if (it.archived != 0L) "${it.name} (archived)" else it.name) }
    }
    val categoryOptions = remember(ledger) {
        val mains = (ledger.mainCategories("EXPENSE") + ledger.mainCategories("INCOME")).map { FilterOption(it.id, it.name) }
        // P6-4: a subcategory opened from a category's screen isn't a main, so the chip needs its name too
        if (startCategory != null && mains.none { it.id == startCategory.id }) listOf(startCategory) + mains else mains
    }
    val eventRows by remember(ledger) { ledger.eventsWithTotals() }.collectAsState(initial = emptyList())
    val eventOptions = remember(eventRows) { eventRows.map { FilterOption(it.id, it.name) } }
    val filter = TxnFilter(query, filterAccount, filterCategory, filterEvent)
    val inCategory by remember(ledger, filterCategory) { ledger.categoryTxnIds(filterCategory ?: -1) }.collectAsState(initial = emptyList())
    val inEvent by remember(ledger, filterEvent) { ledger.eventTxnIds(filterEvent ?: -1) }.collectAsState(initial = emptyList())
    val hidden = LocalAmountsHidden.current
    val filtered = remember(rows, filter, inCategory, inEvent, hidden) {
        applyFilter(rows, filter, inCategory.toSet(), inEvent.toSet(), hidden)
    }

    val range = fixed?.let { it.from to it.until } ?: periodRange(period, today, zone)
    val running = fixed?.running ?: period.running
    val inPeriod = remember(filtered, range) { inRange(filtered, range) }
    val moves by remember(ledger) { ledger.paymentMoves() }.collectAsState(initial = emptyList())
    val flow = remember(inPeriod, moves, range, account, event, filter) {
        val f = flowOf(inPeriod)
        if (event != null || !filter.keepsIouMoves) f // IOU payments are never tagged to an event, a category or a note
        else iouMovesIn(moves, range, filter.accountId ?: account).let { f.copy(debtPayments = it.debtPayments, handedBack = it.handedBack) }
    }
    // P6-3: on This month, each tile compares with the same days of last month, with the same filters.
    val compare = fixed == null && period == Period.ThisMonth
    val lastDays = remember(today) { sameDaysLastMonth(today) }
    val before = remember(filtered, today, compare) {
        if (compare) flowOf(inRange(filtered, sameDaysLastMonthRange(today, zone))) else null
    }
    val tabRows = remember(inPeriod, tab) { rowsFor(tab, inPeriod) }
    // P4-7: 20 at first; SEE MORE adds 20. Back to 20 when the tab, the period or a filter changes.
    var showing by remember(tab, range, filter) { mutableStateOf(HistoryPage) }
    val (visible, more) = firstRows(tabRows, showing)
    val days = remember(visible) { groupByDay(visible, zone) }

    if (rows.isEmpty()) {
        if (header == null) {
            EmptyScreen("No transactions yet. Log what you spent or earned today.", "Log a transaction", onLog)
        } else { // P4-22: an account's page keeps its back link and card with nothing logged yet
            Column(Modifier.fillMaxSize()) {
                if (onBack != null) BackLink(backTo, onBack, Modifier.padding(start = 16.dp))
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
        if (onBack != null) item { BackLink(backTo, onBack, Modifier.padding(start = 16.dp)) }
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
                    if (fixed == null) FilterButton(open = filtersOpen, active = filter.any, onClick = { filtersOpen = !filtersOpen })
                }
                if (fixed == null && filtersOpen) {
                    // P6-1: search, then the period and the Account, Category and Event chips.
                    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        SearchField(query, onChange = { query = it })
                        Row(
                            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            PeriodChip(period.label, onClick = { pickingPeriod = true })
                            if (account == null) {
                                FilterChip("Account", accountOptions.nameOf(filterAccount), onClick = { picking = FilterKind.Account })
                            }
                            FilterChip("Category", categoryOptions.nameOf(filterCategory), onClick = { picking = FilterKind.Category })
                            if (event == null) {
                                FilterChip("Event", eventOptions.nameOf(filterEvent), onClick = { picking = FilterKind.Event })
                            }
                            if (filter.any) {
                                ClearChip(onClick = { // everything but the period
                                    query = ""
                                    filterAccount = null
                                    filterCategory = null
                                    filterEvent = null
                                })
                            }
                        }
                    }
                }
            }
        }
        item {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
                FlowCard(
                    flow,
                    running,
                    onPickTab = { tab = it },
                    vsIncome = before?.let { vsLastMonth(flow.income, it.income, AmountKind.Income, lastDays) },
                    vsExpenses = before?.let { vsLastMonth(flow.expenses, it.expenses, AmountKind.Expense, lastDays) },
                ) {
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
                        val what = fixed?.title ?: period.label.lowercase()
                        Text(
                            if (filter.any) "Nothing matches your search and filters for $what." else "Nothing here for $what.",
                            color = c.ink2,
                            fontSize = 15.sp,
                        )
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
    when (picking) {
        FilterKind.Account -> FilterSheet("Account", accountOptions, filterAccount, { filterAccount = it }) { picking = null }
        FilterKind.Category -> FilterSheet("Category", categoryOptions, filterCategory, { filterCategory = it }) { picking = null }
        FilterKind.Event -> FilterSheet("Event", eventOptions, filterEvent, { filterEvent = it }) { picking = null }
        null -> Unit
    }
}

/** P6-1: which filter's picker is open. */
private enum class FilterKind { Account, Category, Event }

private fun List<FilterOption>.nameOf(id: Long?): String? = id?.let { wanted -> firstOrNull { it.id == wanted }?.name }

/** P6-1: the search box. Words or an amount; ✕ clears it. */
@Composable
private fun SearchField(query: String, onChange: (String) -> Unit) {
    val c = TrackchingTheme.colors
    OutlinedTextField(
        value = query,
        onValueChange = onChange,
        placeholder = { Text("Search notes, categories, accounts, amounts") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        trailingIcon = if (query.isEmpty()) null else {
            {
                Text(
                    "✕",
                    Modifier
                        .clickable(role = Role.Button, onClickLabel = "Clear the search") { onChange("") }
                        .minimumInteractiveComponentSize(),
                    color = c.ink2,
                    fontSize = 18.sp,
                )
            }
        },
        modifier = Modifier.fillMaxWidth(),
    )
}

/** P6-1: "ACCOUNT ▾" until one is picked, then its name in blue, like the period chip. */
@Composable
private fun FilterChip(label: String, picked: String?, onClick: () -> Unit) {
    val c = TrackchingTheme.colors
    Text(
        "${(picked ?: label).uppercase()} ▾",
        Modifier
            .clickable(role = Role.Button, onClickLabel = "Filter by ${label.lowercase()}", onClick = onClick)
            .minimumInteractiveComponentSize()
            .padding(end = 4.dp, bottom = 3.dp)
            .background(if (picked != null) c.blue else c.field)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        color = if (picked != null) c.onBlue else c.ink,
        fontSize = 15.sp,
        fontFamily = TrackchingTheme.fonts.condensed,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
    )
}

/** P6-1: clears the search and the three filters, but not the period. */
@Composable
private fun ClearChip(onClick: () -> Unit) {
    val c = TrackchingTheme.colors
    Text(
        "CLEAR",
        Modifier
            .clickable(role = Role.Button, onClickLabel = "Clear the search and filters", onClick = onClick)
            .minimumInteractiveComponentSize()
            .padding(horizontal = 8.dp, vertical = 8.dp),
        color = c.orangeInk,
        fontSize = 15.sp,
        fontFamily = TrackchingTheme.fonts.condensed,
        fontWeight = FontWeight.Bold,
    )
}

/** P6-1: pick one account, main category or event, or All. Like the period sheet. */
@Composable
private fun FilterSheet(title: String, options: List<FilterOption>, selected: Long?, onSelect: (Long?) -> Unit, onDismiss: () -> Unit) {
    val c = TrackchingTheme.colors
    TrackchingSheet(title = title, onDismiss = onDismiss) { close ->
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 12.dp)) {
            (listOf(FilterOption(-1, "All")) + options).forEach { option ->
                val id = option.id.takeIf { it != -1L }
                val on = id == selected
                Row(
                    Modifier
                        .fillMaxWidth()
                        .selectable(selected = on, role = Role.RadioButton) { onSelect(id); close() }
                        .padding(horizontal = 6.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        option.name,
                        Modifier.weight(1f),
                        color = if (on) c.orangeInk else c.ink,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    if (on) Text("✓", color = c.orangeInk, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                }
                HorizontalDivider(color = c.line)
            }
        }
    }
}

/** The funnel at the end of the type tabs (v59). Blue with an orange edge while the filter row is open. */
@Composable
private fun FilterButton(open: Boolean, active: Boolean = false, onClick: () -> Unit) {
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
            contentDescription = if (active) "Filters, some are on" else "Filters",
            tint = if (open) c.onBlue else c.ink,
            modifier = Modifier.size(22.dp),
        )
        // P6-1: a dot while a search or filter is on, so a shorter list never looks like missing data.
        if (active) Box(Modifier.align(Alignment.TopEnd).padding(5.dp).size(9.dp).background(c.orange, CircleShape))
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
