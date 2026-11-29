package app.trackching

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.TextButton
import androidx.compose.ui.text.style.TextAlign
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.trackching.db.MonthTotals
import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.todayIn
import androidx.compose.foundation.clickable


/** This month's categories: each main with its total, subs indented under it. */
@OptIn(ExperimentalTime::class)
@Composable
fun CategoriesScreen(ledger: Ledger, onLog: () -> Unit) {
    val c = TrackchingTheme.colors
    var kind by rememberSaveable { mutableStateOf("EXPENSE") }
    val zone = remember { TimeZone.currentSystemDefault() }
    val today = Clock.System.todayIn(zone)
    var back by rememberSaveable { mutableStateOf(0) } // months before this one; 0 = this month
    val month = remember(today, back) { monthBack(today, back) }
    val (from, until) = remember(month) { monthRange(month, zone) }
    val label = if (back == 0) "this month" else "in ${monthTag(month).lowercase().replaceFirstChar { it.uppercase() }}"
    val rows by remember(ledger, kind, from) { ledger.monthTotals(kind, from, until) }
        .collectAsState(initial = emptyList())
    val groups = remember(rows) { groupCategories(rows) }
    val percents = remember(groups) { mainPercents(groups) }
    var deleting by remember { mutableStateOf<CategoryGroup?>(null) }
    var deletingSub by remember { mutableStateOf<MonthTotals?>(null) }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 96.dp), // room for the + button
    ) {
        item { StickerTitle("Categories") }
        item {
            Row(
                Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, top = 16.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = { back += 1 }) {
                    Text("‹", color = c.orangeInk, fontSize = 24.sp, fontFamily = TrackchingTheme.fonts.condensed, fontWeight = FontWeight.ExtraBold)
                }
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { Tag(monthTag(month)) }
                TextButton(onClick = { back -= 1 }, enabled = back > 0) {
                    Text(
                        "›",
                        color = if (back > 0) c.orangeInk else c.line,
                        fontSize = 24.sp,
                        fontFamily = TrackchingTheme.fonts.condensed, fontWeight = FontWeight.ExtraBold,
                    )
                }
            }
            SegmentedTabs(
                options = listOf("EXPENSE", "INCOME"),
                selected = kind,
                onSelect = { kind = it },
                label = { it },
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
            // P3-8: money people lend, borrow or leave with you isn't spending or income.
            Text(
                "Borrowing, lending and holding money aren't categories. They live in IOUs.",
                Modifier.padding(horizontal = 16.dp),
                color = c.ink2,
                fontSize = 13.sp,
            )
        }
        if (nothingLogged(groups)) {
            item {
                EmptyState(
                    if (kind == "EXPENSE") "No spending $label yet" else "No income $label yet",
                    "Log a transaction",
                    onLog,
                    Modifier.padding(horizontal = 16.dp),
                )
            }
        }
        if (!nothingLogged(groups)) {
            item {
                Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                    Donut(categoryShares(groups))
                }
            }
        }
        itemsIndexed(groups, key = { _, g -> g.main.id }) { i, group ->
            Box(Modifier.fillMaxWidth().background(c.band2)) {
                CategoryLine(group.main, group.total, onClick = { deleting = group }, bold = true, size = 17.sp, percent = percents[i], mainColor = group.main.color)
            }
            // Money logged on a main *before* it got subcategories: show it, so the subs add up.
            if (group.subs.isNotEmpty() && group.main.total != 0L) {
                CategoryLine(group.main, group.main.total, onClick = { deleting = group }, indent = true, nameOverride = "${group.main.name} (directly)", mainColor = group.main.color)
            }
            group.subs.forEach { sub ->
                CategoryLine(sub, sub.total, onClick = { deletingSub = sub }, indent = true, mainColor = group.main.color)
            }
        }
    }
    deleting?.let { g ->
        DeleteCategorySheet(ledger, g.main.id, g.main.name, hasSubs = g.subs.isNotEmpty(), onDismiss = { deleting = null })
    }
    deletingSub?.let { s ->
        DeleteCategorySheet(ledger, s.id, s.name, hasSubs = false, onDismiss = { deletingSub = null })
    }
}

@Composable
private fun CategoryLine(
    row: MonthTotals,
    total: Long,
    onClick: () -> Unit,
    bold: Boolean = false,
    indent: Boolean = false,
    size: TextUnit = 15.sp,
    nameOverride: String? = null,
    percent: Int? = null,
    mainColor: Long = row.color, // P4-10: a sub's square takes its main's color
) {
    val c = TrackchingTheme.colors
    Column {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(
                    start = if (indent) 40.dp else 16.dp,
                    end = 16.dp,
                    top = 10.dp,
                    bottom = 10.dp
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            LetterSquare(row.name, Color(mainColor), size = if (bold) 28.dp else 24.dp)
            Text(
                nameOverride ?: row.name,
                Modifier.weight(1f),
                color = c.ink,
                fontSize = size,
                fontWeight = if (bold) FontWeight.ExtraBold else FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                shown(
                    formatAmount(
                        total,
                        AmountKind.Transfer
                    )
                ), // no sign: the tab already says Expense or Income
                color = if (total == 0L) c.ink2 else c.ink,
                fontSize = size,
                fontWeight = if (bold) FontWeight.ExtraBold else FontWeight.Bold,
            )
        }
        if (percent != null) {
            Row(
                Modifier.fillMaxWidth().padding(start = 38.dp, end = 16.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.weight(1f).height(6.dp).background(c.track)) {
                    Box(Modifier.fillMaxHeight().fillMaxWidth(percent / 100f).background(c.orange))
                }
                Text(
                    "$percent%",
                    Modifier.width(48.dp),
                    color = c.ink2,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.End,
                )
            }
        }
    }
}
