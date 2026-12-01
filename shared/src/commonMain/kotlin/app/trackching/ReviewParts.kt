package app.trackching

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.trackching.db.History
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone

/*
 * P7-9 to P7-11: the Events, Categories and IOUs parts of Month in review, as in v59.
 * The header, the month and the stat cards are in MonthReviewScreen.kt.
 */

// ---------- Events (P7-9) ----------

/** SPENT and EARNED on events, EVENTS VS EVERYDAY, then TOP 5 EVENTS. Dailies count as everyday. */
@Composable
internal fun EventsReview(ledger: Ledger, rows: List<History>, month: LocalDate, zone: TimeZone, onOpenEvent: (Long) -> Unit) {
    val c = TrackchingTheme.colors
    val hidden = LocalAmountsHidden.current
    val moves by remember(ledger) { ledger.eventMoves() }.collectAsState(initial = emptyList())
    val events by remember(ledger) { ledger.eventsWithTotals() }.collectAsState(initial = emptyList())
    val range = remember(month) { monthMillis(month, zone) }
    val allSpent = remember(rows, range) { flowOf(inRange(rows, range)).expenses }
    val info = remember(events) { events.associate { it.id to (it.name to eventTypeOf(it)) } }
    val review = remember(moves, info, allSpent, range) { eventsMonth(moves, info, allSpent, range) }
    val name = monthTitle(month)

    StatCard("Spent", "Spent on events, ${spokenAmount(review.spent, AmountKind.Expense, hidden)}") {
        StatAmount(review.spent, AmountKind.Expense)
    }
    StatCard(
        "Earned", "Earned on events, ${spokenAmount(review.earned, AmountKind.Income, hidden)}",
        below = @Composable {
            Text(
                "Dailies count as everyday spending, so they aren't here.",
                Modifier.fillMaxWidth(),
                color = c.ink2, fontSize = 13.sp,
            )
        },
    ) { StatAmount(review.earned, AmountKind.Income) }

    BoxedSection("Events vs everyday") {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "SPENT IN ${month.month.name}",
                Modifier.weight(1f),
                color = c.ink, fontSize = 15.sp, fontFamily = TrackchingTheme.fonts.condensed, fontWeight = FontWeight.ExtraBold,
            )
            AmountText(review.allSpent, AmountKind.Transfer, color = c.ink, fontSize = 17.sp)
        }
        if (review.allSpent == 0L) {
            EmptyLine("No spending in $name.")
        } else {
            SplitBar(review.spent.toFloat() / review.allSpent, c.orange, c.blue)
            KeyLine(c.orange, "Events", review.spent, shareLabel(review.spent, review.allSpent))
            KeyLine(c.blue, "Everyday", review.everyday, shareLabel(review.everyday, review.allSpent))
        }
        Text("Everyday is spending with no event, plus your dailies.", color = c.ink2, fontSize = 13.sp)
    }

    BoxedSection(if (review.top.size > 1) "Top ${review.top.size} events" else "Top events") {
        if (review.top.isEmpty()) EmptyLine("No spending on events in $name.")
        review.top.forEachIndexed { i, e ->
            if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(c.line))
            Row(
                Modifier.fillMaxWidth().clickable(role = Role.Button, onClickLabel = "Open") { onOpenEvent(e.id) }.padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "${i + 1}. ${e.name}",
                        color = c.ink, fontSize = 20.sp, fontFamily = TrackchingTheme.fonts.condensed, fontWeight = FontWeight.ExtraBold,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    Text(e.type.label, color = c.ink2, fontSize = 13.sp, fontFamily = TrackchingTheme.fonts.condensed, fontWeight = FontWeight.Bold)
                }
                Column(horizontalAlignment = Alignment.End) {
                    AmountText(e.spent, AmountKind.Expense, color = c.expense, fontSize = 20.sp)
                    Text("${e.share} of spending", color = c.ink2, fontSize = 13.sp, fontFamily = TrackchingTheme.fonts.condensed, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

/** ■ Events ₱ 3,686.00 · 83% */
@Composable
private fun KeyLine(color: Color, label: String, centavos: Long, share: String) {
    val c = TrackchingTheme.colors
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.size(12.dp).background(color))
        Text(label, color = c.ink, fontSize = 15.sp, fontFamily = TrackchingTheme.fonts.condensed, fontWeight = FontWeight.Bold)
        AmountText(centavos, AmountKind.Transfer, color = c.ink, fontSize = 15.sp)
        Text("· $share", color = c.ink2, fontSize = 15.sp, fontFamily = TrackchingTheme.fonts.condensed, fontWeight = FontWeight.Bold)
    }
}

// ---------- Categories (P7-10) ----------

/**
 * EXPENSES: GROUP SPLIT, then one box per group with its categories, each against the compared days.
 * INCOME: one box with the income categories.
 */
@Composable
internal fun CategoriesReview(
    ledger: Ledger,
    month: LocalDate,
    today: LocalDate,
    zone: TimeZone,
    onOpenCategory: (id: Long, kind: String) -> Unit,
) {
    val c = TrackchingTheme.colors
    var kind by rememberSaveable { mutableStateOf("EXPENSE") }
    val (from, until) = remember(month) { monthMillis(month, zone) }
    val cmp = remember(month, today) { comparisonFor(month, today, zone) }
    val now by remember(ledger, kind, from) { ledger.monthTotals(kind, from, until) }.collectAsState(initial = emptyList())
    val then by remember(ledger, kind, cmp) { ledger.monthTotals(kind, cmp.millis.first, cmp.millis.second) }.collectAsState(initial = emptyList())
    val groupOf by remember(ledger) { ledger.categoryGroups() }.collectAsState(initial = emptyMap())
    val groups = remember(now) { groupCategories(now) }
    val before = remember(then) { groupCategories(then).associate { it.main.id to it.total } }
    val all = remember(groups) { allTotal(groups) }
    val allBefore = remember(before) { before.values.sumOf { maxOf(it, 0L) } }
    val amountKind = if (kind == "EXPENSE") AmountKind.Expense else AmountKind.Income
    val name = monthTitle(month)

    SegmentedTabs(
        options = listOf("EXPENSE", "INCOME"),
        selected = kind,
        onSelect = { kind = it },
        label = { if (it == "EXPENSE") "EXPENSES" else it },
    )
    // Only categories with money this month or on the compared days.
    val shown = groups.filter { it.total != 0L || (before[it.main.id] ?: 0L) != 0L }
    if (shown.isEmpty()) {
        EmptyLine(if (kind == "EXPENSE") "No spending in $name." else "No income in $name.")
        return
    }
    if (kind == "EXPENSE") {
        val sections = spendSections(shown, groupOf)
        BoxedSection("Group split") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "SPENT IN ${month.month.name}",
                    Modifier.weight(1f),
                    color = c.ink, fontSize = 15.sp, fontFamily = TrackchingTheme.fonts.condensed, fontWeight = FontWeight.ExtraBold,
                )
                AmountText(all, AmountKind.Transfer, color = c.ink, fontSize = 17.sp)
            }
            vsLastMonth(all, allBefore, AmountKind.Expense, cmp.days)?.let { VsLastMonthText(it, chip = true) }
            GroupBar(sections, all)
            sections.forEach { s ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.size(12.dp).background(groupColor(s.group)))
                    Text(s.group.label, Modifier.weight(1f), color = c.ink, fontSize = 15.sp, fontFamily = TrackchingTheme.fonts.condensed, fontWeight = FontWeight.Bold)
                    AmountText(s.total, AmountKind.Transfer, color = c.ink, fontSize = 15.sp)
                    Text(s.share, Modifier.width(44.dp), color = c.ink2, fontSize = 15.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.End)
                }
            }
            sections.firstOrNull { it.group == SpendGroup.Fixed }?.let { fixed ->
                Text(
                    "Fixed is ${fixed.share} of what you spent. That part is hard to cut, so savings come from Variable.",
                    color = c.ink2, fontSize = 13.sp,
                )
            }
        }
        sections.forEach { s ->
            BoxedSection("${s.group.label} expenses") {
                val sBefore = s.categories.sumOf { maxOf(before[it.main.id] ?: 0L, 0L) }
                TotalLine(s.total, "${s.share} of spending", vsLastMonth(s.total, sBefore, AmountKind.Expense, cmp.days))
                CategoryRows(s.categories, all, before, amountKind, cmp, onOpen = { onOpenCategory(it, kind) })
            }
        }
    } else {
        BoxedSection("Income") {
            TotalLine(all, null, vsLastMonth(all, allBefore, AmountKind.Income, cmp.days))
            CategoryRows(shown, all, before, amountKind, cmp, onOpen = { onOpenCategory(it, kind) })
        }
    }
}

/** Variable blue, Fixed orange, Non-monthly grey, as in v59's group split. */
@Composable
private fun groupColor(group: SpendGroup): Color {
    val c = TrackchingTheme.colors
    return when (group) {
        SpendGroup.Variable -> c.blue
        SpendGroup.Fixed -> c.orange
        SpendGroup.NonMonthly -> c.ink2
    }
}

/** One bar for the month's spending, a part per group. */
@Composable
private fun GroupBar(sections: List<SpendSection>, all: Long) {
    if (all <= 0L) return
    Row(Modifier.fillMaxWidth().height(18.dp).barTrack()) {
        sections.forEach { s ->
            val f = shareFraction(s.total, all)
            if (f > 0f) Box(Modifier.weight(f).fillMaxHeight().background(groupColor(s.group)))
        }
    }
}

/** "₱ 3,277.00  74% OF SPENDING" with the change under it. */
@Composable
private fun TotalLine(total: Long, share: String?, vs: VsLastMonth?) {
    val c = TrackchingTheme.colors
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        AmountText(total, AmountKind.Transfer, color = c.ink, fontSize = 26.sp)
        if (share != null) {
            Text(share.uppercase(), color = c.ink2, fontSize = 13.sp, fontFamily = TrackchingTheme.fonts.condensed, fontWeight = FontWeight.ExtraBold)
        }
    }
    vs?.let { VsLastMonthText(it, chip = true) }
}

/** Each main: color square, name, amount, change and %; its subcategories with money under it, behind a thin line. */
@Composable
private fun CategoryRows(
    list: List<CategoryGroup>,
    all: Long,
    before: Map<Long, Long>,
    kind: AmountKind,
    cmp: Comparison,
    onOpen: (Long) -> Unit,
) {
    val c = TrackchingTheme.colors
    list.forEachIndexed { i, cat ->
        if (i > 0) Box(Modifier.fillMaxWidth().height(1.5.dp).background(c.line))
        Column(Modifier.fillMaxWidth().clickable(role = Role.Button, onClickLabel = "Open") { onOpen(cat.main.id) }.padding(vertical = 4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.size(12.dp).background(Color(cat.main.color)).border(1.5.dp, c.ink))
                Text(
                    cat.main.name, Modifier.weight(1f),
                    color = c.ink, fontSize = 20.sp, fontFamily = TrackchingTheme.fonts.condensed, fontWeight = FontWeight.ExtraBold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                AmountText(cat.total, AmountKind.Transfer, color = c.ink, fontSize = 20.sp)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) {
                    vsLastMonth(cat.total, before[cat.main.id] ?: 0L, kind, cmp.days)?.let { VsLastMonthText(it, chip = true) }
                }
                Text(shareLabel(cat.total, all), color = c.ink2, fontSize = 13.sp, fontFamily = TrackchingTheme.fonts.condensed, fontWeight = FontWeight.ExtraBold)
            }
        }
        val subs = cat.subs.filter { it.total != 0L }
        if (subs.isNotEmpty()) {
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).padding(start = 18.dp)) {
                Box(Modifier.width(1.5.dp).fillMaxHeight().background(c.ink2))
                Column(Modifier.weight(1f)) {
                    subs.forEach { sub -> SubAmountLine(sub.name, sub.total, 15.sp) }
                }
            }
        }
    }
}

@Composable
private fun SubAmountLine(name: String, total: Long, size: TextUnit) {
    val c = TrackchingTheme.colors
    Row(Modifier.fillMaxWidth().padding(start = 14.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            name, Modifier.weight(1f),
            color = c.ink, fontSize = size, fontFamily = TrackchingTheme.fonts.condensed, fontWeight = FontWeight.Bold,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        AmountText(total, AmountKind.Transfer, color = c.ink2, fontSize = size)
    }
}

// ---------- IOUs (P7-11) ----------

/** PAID BACK and RECEIVED, then each payment and each new IOU in the month. */
@Composable
internal fun IousReview(
    ious: List<ReviewIou>,
    payments: List<ReviewPayment>,
    month: LocalDate,
    zone: TimeZone,
    onOpenIou: (Long) -> Unit,
) {
    val c = TrackchingTheme.colors
    val hidden = LocalAmountsHidden.current
    val totals = remember(ious, payments, month) { iouMonth(ious, payments, month, zone) }
    val lists = remember(ious, payments, month) { iousMonth(ious, payments, month, zone) }
    val name = month.month.name.lowercase().replaceFirstChar { it.uppercase() }

    StatCard("Paid back", "You paid back ${spokenAmount(totals.paidByMe, AmountKind.Expense, hidden)}") {
        AmountText(totals.paidByMe, AmountKind.Transfer, color = c.expense, fontSize = 30.sp)
    }
    StatCard("Received", "You received ${spokenAmount(totals.paidToMe, AmountKind.Income, hidden)}") {
        AmountText(totals.paidToMe, AmountKind.Transfer, color = c.income, fontSize = 30.sp)
    }
    BoxedSection("Payments") {
        if (lists.payments.isEmpty()) EmptyLine("No IOU payments in $name.")
        lists.payments.forEach { p ->
            IouReviewLine(
                p.iou.person,
                paymentLabel(p.iou.kind, p.iou.person),
                monthDay(dayOf(p.at, zone)),
                p.centavos,
                if (p.iou.kind == IouKind.OWED) c.income else c.expense,
                onClick = { onOpenIou(p.iou.id) },
            )
        }
    }
    BoxedSection("New IOUs") {
        if (lists.started.isEmpty()) EmptyLine("No new IOUs in $name.")
        lists.started.forEach { iou ->
            IouReviewLine(
                iou.person,
                newIouLabel(iou.kind, iou.person, iou.whatFor),
                monthDay(iou.terms.openedOn),
                iou.terms.centavos,
                c.ink,
                onClick = { onOpenIou(iou.id) },
            )
        }
    }
}

@Composable
private fun IouReviewLine(person: String, what: String, day: String, centavos: Long, color: Color, onClick: () -> Unit) {
    val c = TrackchingTheme.colors
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClickLabel = "Open", onClick = onClick).padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(person, color = c.ink, fontSize = 20.sp, fontFamily = TrackchingTheme.fonts.condensed, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(what, color = c.ink2, fontSize = 13.sp, fontFamily = TrackchingTheme.fonts.condensed, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(day, color = c.ink2, fontSize = 13.sp, fontFamily = TrackchingTheme.fonts.condensed, fontWeight = FontWeight.Bold)
        }
        AmountText(centavos, AmountKind.Transfer, color = color, fontSize = 20.sp)
    }
}
