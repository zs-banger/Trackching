package app.trackching

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.trackching.db.History
import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.datetime.todayIn

/**
 * P6-2, P7-8: Month in review. Each tab has its own (P7-8 to P7-11, as in v59): Transactions, Events,
 * Categories and IOUs share the header and the month, and show only their own part of the month.
 * It opens on this month so far, or on [startBack] months before it. ‹ › move between months,
 * from the first one with anything logged.
 */
@OptIn(ExperimentalTime::class)
@Composable
fun MonthReviewScreen(
    ledger: Ledger,
    tab: ReviewTab,
    from: String,
    startBack: Int,
    onBack: () -> Unit,
    onOpenPeriod: (Bucket, TypeTab) -> Unit,
    onOpenEvent: (Long) -> Unit,
    onOpenCategory: (id: Long, kind: String) -> Unit,
    onOpenIou: (Long) -> Unit,
) {
    val zone = remember { TimeZone.currentSystemDefault() }
    val today = Clock.System.todayIn(zone)
    val thisMonth = firstOfMonth(today)
    val loaded by remember(ledger) { ledger.history() }.collectAsState(initial = null)
    val loadedIous by remember(ledger) { ledger.reviewIous() }.collectAsState(initial = null)
    val rows = loaded ?: return
    val (ious, payments) = loadedIous ?: return

    // How far back ‹ goes: the first month with a transaction or an IOU.
    val oldest = remember(rows, ious) {
        val firstTxn = rows.minOfOrNull { it.occurred_at }?.let { dayOf(it, zone) }
        val firstIou = ious.minOfOrNull { it.terms.openedOn }
        monthsBetween(listOfNotNull(firstTxn, firstIou).minOrNull() ?: thisMonth, thisMonth)
    }
    var back by rememberSaveable { mutableStateOf(startBack) } // months before this one; 0 = this month so far
    val month = thisMonth.minus(back, DateTimeUnit.MONTH)
    val running = back == 0

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        BackLink(from, onBack)
        StickerTitle("Month in review", start = 0.dp)
        MonthPicker(
            month,
            dayOfMonthLabel(month, today),
            onBefore = if (back < oldest) ({ back += 1 }) else null,
            onAfter = if (back > 0) ({ back -= 1 }) else null,
        )
        when (tab) {
            ReviewTab.Transactions -> TransactionsReview(rows, month, today, zone, running, onOpenPeriod)
            ReviewTab.Events -> EventsReview(ledger, rows, month, zone, onOpenEvent)
            ReviewTab.Categories -> CategoriesReview(ledger, month, today, zone, onOpenCategory)
            ReviewTab.Ious -> IousReview(ious, payments, month, zone, onOpenIou)
        }
        Box(Modifier.padding(bottom = 80.dp)) // room for the + button
    }
}

/** ‹ [NOV 2026] › and "Day 3 of 30 so far…" under it for this month. */
@Composable
private fun MonthPicker(month: LocalDate, dayLabel: String?, onBefore: (() -> Unit)?, onAfter: (() -> Unit)?) {
    val c = TrackchingTheme.colors
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(
                onClick = { onBefore?.invoke() },
                enabled = onBefore != null,
                modifier = Modifier.semantics { contentDescription = "Month before" },
            ) { Text("‹", color = if (onBefore != null) c.orangeInk else c.line, fontSize = 32.sp, fontWeight = FontWeight.ExtraBold) }
            Text(
                "${month.month.name.take(3)}\n${month.year}",
                Modifier
                    .semantics { heading(); contentDescription = monthTitle(month) }
                    .padding(end = 4.dp, bottom = 4.dp)
                    .offsetShadow(c.orange, x = 4.dp, y = 4.dp)
                    .background(c.blue)
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                color = c.onBlue,
                fontSize = 17.sp,
                lineHeight = 18.sp,
                fontFamily = TrackchingTheme.fonts.condensed,
                fontWeight = FontWeight.ExtraBold,
                textAlign = TextAlign.Center,
            )
            TextButton(
                onClick = { onAfter?.invoke() },
                enabled = onAfter != null,
                modifier = Modifier.semantics { contentDescription = "Month after" },
            ) { Text("›", color = if (onAfter != null) c.orangeInk else c.line, fontSize = 32.sp, fontWeight = FontWeight.ExtraBold) }
        }
        if (dayLabel != null) {
            Text(
                "$dayLabel so far…",
                color = c.ink,
                fontSize = 17.sp,
                fontFamily = TrackchingTheme.fonts.condensed,
                fontWeight = FontWeight.ExtraBold,
            )
        }
    }
}

/**
 * A stat card, as in v59: a blue tag over a black box with an orange edge, the value on the right,
 * and the change against the month it's compared with under it.
 */
@Composable
internal fun StatCard(
    label: String,
    spoken: String,
    onClick: (() -> Unit)? = null,
    below: (@Composable () -> Unit)? = null,
    value: @Composable () -> Unit,
) {
    val c = TrackchingTheme.colors
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.End) {
        Box(
            Modifier
                .fillMaxWidth()
                .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClickLabel = "See transactions", onClick = onClick) else Modifier)
                .clearAndSetSemantics { contentDescription = spoken },
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(start = 10.dp, top = 14.dp, end = 8.dp, bottom = 6.dp)
                    .offsetShadow(c.orange, x = 8.dp, y = 6.dp)
                    .background(c.band)
                    .border(1.dp, c.blue)
                    .padding(start = 12.dp, end = 12.dp, top = 18.dp, bottom = 6.dp),
                contentAlignment = Alignment.CenterEnd,
            ) { value() }
            Text(
                label.uppercase(),
                Modifier.background(c.blue).padding(horizontal = 14.dp, vertical = 3.dp),
                color = c.onBlue,
                style = StickerText,
            )
        }
        below?.invoke()
    }
}

/** An amount in a stat card: green when it adds, red when it takes away. */
@Composable
internal fun StatAmount(centavos: Long, kind: AmountKind) {
    val c = TrackchingTheme.colors
    val color = when (kind) {
        AmountKind.Income -> c.income
        AmountKind.Expense -> c.expense
        AmountKind.Transfer -> c.ink
    }
    AmountText(centavos, kind, color = color, fontSize = 30.sp)
}

/** + for a gain, − for a loss, nothing for zero: how Net shows. */
internal fun signOf(centavos: Long): AmountKind = when {
    centavos > 0 -> AmountKind.Income
    centavos < 0 -> AmountKind.Expense
    else -> AmountKind.Transfer
}

/** A line of text that says a part of the month is empty. */
@Composable
internal fun EmptyLine(text: String) {
    Text(text, color = TrackchingTheme.colors.ink2, fontSize = 15.sp)
}

// ---------- Transactions (P7-8) ----------

/** NET, EXPENSES, INCOME and SAVINGS %, each against the compared days, then TOP 5 EXPENSES. */
@Composable
private fun TransactionsReview(
    rows: List<History>,
    month: LocalDate,
    today: LocalDate,
    zone: TimeZone,
    running: Boolean,
    onOpenPeriod: (Bucket, TypeTab) -> Unit,
) {
    val c = TrackchingTheme.colors
    val hidden = LocalAmountsHidden.current
    val inMonth = remember(rows, month) { inRange(rows, monthMillis(month, zone)) }
    val cmp = remember(month, today) { comparisonFor(month, today, zone) }
    val flow = remember(inMonth) { flowOf(inMonth) }
    val before = remember(rows, cmp) { flowOf(inRange(rows, cmp.millis)) }
    val bucket = monthBucket(month, zone, running)
    val name = monthTitle(month)

    if (flow.count == 0) {
        EmptyLine("No income or spending logged in $name.")
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        val vsNet = vsLastMonth(flow.net, before.net, AmountKind.Income, cmp.days)
        StatCard(
            "Net", "Net, ${spokenAmount(flow.net, signOf(flow.net), hidden)}",
            onClick = { onOpenPeriod(bucket, TypeTab.All) },
            below = vsNet?.let { vs -> @Composable { VsLastMonthText(vs, chip = false) } },
        ) { StatAmount(flow.net, signOf(flow.net)) }
        val vsOut = vsLastMonth(flow.expenses, before.expenses, AmountKind.Expense, cmp.days)
        StatCard(
            "Expenses", "Expenses, ${spokenAmount(flow.expenses, AmountKind.Expense, hidden)}",
            onClick = { onOpenPeriod(bucket, TypeTab.Expenses) },
            below = vsOut?.let { vs -> @Composable { VsLastMonthText(vs, chip = false) } },
        ) { StatAmount(flow.expenses, AmountKind.Expense) }
        val vsIn = vsLastMonth(flow.income, before.income, AmountKind.Income, cmp.days)
        StatCard(
            "Income", "Income, ${spokenAmount(flow.income, AmountKind.Income, hidden)}",
            onClick = { onOpenPeriod(bucket, TypeTab.Income) },
            below = vsIn?.let { vs -> @Composable { VsLastMonthText(vs, chip = false) } },
        ) { StatAmount(flow.income, AmountKind.Income) }
        val rate = savingsRate(flow)
        val change = savingsChange(rate, savingsRate(before))
        StatCard(
            if (running) "Savings % so far" else "Savings %",
            "Savings rate, ${rate?.let { "$it percent" } ?: "no income"}",
            below = change?.let { pts ->
                @Composable {
                    Text(
                        "${if (pts >= 0) "▲" else "▼"} ${kotlin.math.abs(pts)} pts vs ${sameDaysLabel(cmp.days)}",
                        color = if (pts >= 0) c.income else c.expense,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            },
        ) {
            Text(
                rate?.let { "$it%" } ?: "—",
                color = if ((rate ?: 0) >= 0) c.income else c.expense,
                fontSize = 30.sp,
                fontFamily = TrackchingTheme.fonts.condensed,
                fontWeight = FontWeight.ExtraBold,
            )
        }
    }
    val top = remember(inMonth) { topExpenses(inMonth) }
    if (top.isNotEmpty()) {
        BoxedSection("Top ${top.size} expenses") {
            top.forEachIndexed { i, row -> TopExpenseLine(i + 1, row, zone) }
        }
    }
}

/** 1 · Food & Beverages > Groceries · House bills | Maribank | 5:15 PM · − ₱ 1,240.00 */
@Composable
private fun TopExpenseLine(rank: Int, row: History, zone: TimeZone) {
    val c = TrackchingTheme.colors
    val details = rowDetails(row, zone).replace(" · ", " | ")
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            "$rank",
            Modifier
                .padding(end = 3.dp, bottom = 3.dp)
                .offsetShadow(c.orange, x = 3.dp, y = 3.dp)
                .background(c.blue)
                .size(26.dp)
                .padding(top = 2.dp),
            color = c.onBlue,
            fontSize = 17.sp,
            fontFamily = TrackchingTheme.fonts.condensed,
            fontWeight = FontWeight.ExtraBold,
            textAlign = TextAlign.Center,
        )
        Column(Modifier.weight(1f)) {
            Text(
                rowTitle(row),
                color = c.ink,
                fontSize = 17.sp, fontFamily = TrackchingTheme.fonts.condensed, fontWeight = FontWeight.Bold,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Text(
                details,
                color = c.ink2,
                fontSize = 13.sp, fontFamily = TrackchingTheme.fonts.condensed, fontWeight = FontWeight.Bold,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        AmountText(row.centavos, AmountKind.Expense, color = c.expense, fontSize = 20.sp)
    }
}

/** Two-part split bar, as on Events and Categories: [first] in [firstColor], the rest in [secondColor]. */
@Composable
internal fun SplitBar(first: Float, firstColor: Color, secondColor: Color) {
    val f = first.coerceIn(0f, 1f)
    Row(Modifier.fillMaxWidth().height(18.dp).barTrack()) {
        if (f > 0f) Box(Modifier.weight(f).fillMaxHeight().background(firstColor))
        if (f < 1f) Box(Modifier.weight(1f - f).fillMaxHeight().background(secondColor))
    }
}
