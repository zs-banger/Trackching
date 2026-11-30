package app.trackching

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.todayIn

/**
 * P6-4: one main category, opened from Categories. SPENT (or EARNED) for the chosen period with
 * "vs last month", its subcategories ranked with a donut, and the last 6 months as bars with the average.
 * A subcategory or a bar opens Transactions filtered to it (P6-1). ✎ edits the category.
 */
@OptIn(ExperimentalTime::class)
@Composable
fun CategoryScreen(
    ledger: Ledger,
    categoryId: Long,
    kind: String,
    onBack: () -> Unit,
    onOpenTransactions: (id: Long, name: String, bucket: Bucket, from: String) -> Unit,
) {
    val c = TrackchingTheme.colors
    val zone = remember { TimeZone.currentSystemDefault() }
    val today = Clock.System.todayIn(zone)
    var period by rememberSaveable { mutableStateOf(Period.ThisMonth) }
    val range = periodRange(period, today, zone)
    val totals by remember(ledger, kind, range) { ledger.monthTotals(kind, range.first, range.second) }
        .collectAsState(initial = null)
    val history by remember(ledger) { ledger.history() }.collectAsState(initial = null)
    val ids by remember(ledger, categoryId) { ledger.categoryTxnIds(categoryId) }.collectAsState(initial = null)
    var editing by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }

    val rows = totals ?: return
    val main = rows.firstOrNull { it.id == categoryId }
    // Deleted from its ✎ sheet: there's nothing left to show, so go back.
    LaunchedEffect(main == null) { if (main == null) onBack() }
    if (main == null) return
    val allRows = history ?: return
    val txnIds = ids ?: return

    val mine = remember(allRows, txnIds) { txnIds.toSet().let { set -> allRows.filter { it.id in set } } }
    val shares = remember(rows, categoryId) { subShares(rows, categoryId) }
    val total = categoryTotal(rows, categoryId)
    val bars = remember(mine, today) { monthlyTrend(mine, today, zone) }
    val average = trendAverage(bars)
    val amountKind = if (kind == "INCOME") AmountKind.Income else AmountKind.Expense
    val barColor = if (kind == "INCOME") c.income else c.expense
    val vs = if (period == Period.ThisMonth) {
        val now = inRange(mine, monthRange(today, zone)).sumOf { it.centavos }
        val before = inRange(mine, sameDaysLastMonthRange(today, zone)).sumOf { it.centavos }
        vsLastMonth(now, before, amountKind, sameDaysLastMonth(today))
    } else null

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        BackLink("Categories", onBack)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                LetterSquare(main.name, Color(main.color))
                StickerTitle(main.name, start = 0.dp)
            }
            TextButton(onClick = { editing = true }) {
                Text("✎ EDIT", color = c.orangeInk, fontWeight = FontWeight.Bold)
            }
        }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            CategoryPeriods.forEach { p -> Chip(p.label, selected = period == p, onClick = { period = p }) }
        }

        BoxedSection(spentWord(kind)) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(period.label.uppercase(), color = c.ink2, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                AmountText(total, amountKind, color = barColor, fontSize = 28.sp)
                if (vs != null) VsLastMonthText(vs, chip = false)
            }
        }

        if (shares.isEmpty()) {
            Text(
                "Nothing ${if (kind == "INCOME") "earned" else "spent"} on ${main.name} in ${period.label.lowercase()}.",
                color = c.ink2,
                fontSize = 15.sp,
            )
        } else {
            BoxedSection(if (shares.size > 1) "Subcategories" else "Where it went") {
                if (shares.size > 1) Donut(shares.map { Share(it.name, it.centavos, it.color) })
                val bucket = periodBucket(period, today, zone)
                RankedBars(
                    shares.map { Share(it.name, it.centavos, it.color) },
                    onClick = { picked ->
                        shares.firstOrNull { it.name == picked.name }?.let { onOpenTransactions(it.id, it.name, bucket, main.name) }
                    },
                )
            }
        }

        val hidden = LocalAmountsHidden.current
        ChartCard(
            "Last 6 months",
            legend = listOfNotNull(
                LegendItem(barColor, spentWord(kind)),
                average?.let { LegendItem(c.orange, "Average ${masked(formatAmount(it, AmountKind.Transfer), hidden)}") },
            ),
            note = "* So far, still running",
        ) {
            TrendChart(bars, average, barColor) { bar ->
                onOpenTransactions(categoryId, main.name, monthBucket(bar.month, zone, bar.running), main.name)
            }
        }
        Box(Modifier.padding(bottom = 80.dp)) // room for the + button
    }

    if (editing) {
        EditCategorySheet(ledger, categoryId, main.name, onDelete = { editing = false; deleting = true }, onDismiss = { editing = false })
    }
    if (deleting) {
        DeleteCategorySheet(
            ledger, categoryId, main.name,
            hasSubs = rows.any { it.parent_id == categoryId },
            onDismiss = { deleting = false },
        )
    }
}

/**
 * One bar per month, with the average as a dashed orange line. Each bar is its own button,
 * so TalkBack reads its month and amount, and tapping it opens that month's transactions.
 */
@Composable
private fun TrendChart(bars: List<TrendBar>, average: Long?, color: Color, onClick: (TrendBar) -> Unit) {
    val c = TrackchingTheme.colors
    val hidden = LocalAmountsHidden.current
    val top = maxOf(bars.maxOfOrNull { it.centavos } ?: 0L, average ?: 0L, 1L)
    Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp)) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(140.dp)
                .drawWithContent {
                    drawContent()
                    if (average != null && average > 0) {
                        val y = size.height * (1f - average.toFloat() / top)
                        drawLine(
                            c.orange,
                            Offset(0f, y),
                            Offset(size.width, y),
                            strokeWidth = 2.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(8.dp.toPx(), 5.dp.toPx())),
                        )
                    }
                },
        ) {
            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Bottom) {
                bars.forEach { bar ->
                    Column(
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clickable(role = Role.Button) { onClick(bar) }
                            .clearAndSetSemantics { contentDescription = spokenBar(bar, hidden) },
                        verticalArrangement = Arrangement.Bottom,
                    ) {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .fillMaxHeight(bar.centavos.toFloat() / top)
                                .background(if (bar.running) color.copy(alpha = 0.6f) else color),
                        )
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            bars.forEach { bar ->
                Text(
                    bar.label + if (bar.running) "*" else "",
                    Modifier.weight(1f).clearAndSetSemantics { },
                    color = c.ink2,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}
