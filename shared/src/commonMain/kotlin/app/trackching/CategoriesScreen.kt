package app.trackching

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.trackching.db.MonthTotals
import androidx.compose.foundation.clickable


/** A category the sheets act on: its id, name, and whether deleting it takes subcategories too. */
private data class Picked(val id: Long, val name: String, val hasSubs: Boolean)

/** P4-14: every category with its share of all spending (or income) since the first transaction. */
@Composable
fun CategoriesScreen(ledger: Ledger, onLog: () -> Unit, onOpenCategory: (id: Long, kind: String) -> Unit) {
    val c = TrackchingTheme.colors
    var kind by rememberSaveable { mutableStateOf("EXPENSE") }
    val rows by remember(ledger, kind) { ledger.monthTotals(kind, Long.MIN_VALUE, Long.MAX_VALUE) }
        .collectAsState(initial = emptyList())
    val groups = remember(rows) { groupCategories(rows) }
    val all = remember(groups) { allTotal(groups) }
    val groupOf by remember(ledger) { ledger.categoryGroups() }.collectAsState(initial = emptyMap())
    val sections = remember(groups, groupOf, kind) {
        if (kind == "EXPENSE") spendSections(groups, groupOf).map { it to it.categories } else null
    }
    var editing by remember { mutableStateOf<Picked?>(null) }
    var deleting by remember { mutableStateOf<Picked?>(null) }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 96.dp), // room for the + button
    ) {
        item { StickerTitle("Categories") }
        item {
            SegmentedTabs(
                options = listOf("EXPENSE", "INCOME"),
                selected = kind,
                onSelect = { kind = it },
                label = { if (it == "EXPENSE") "EXPENSES" else it }, // the value stays the database's kind
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp),
            )
        }
        if (nothingLogged(groups)) {
            item {
                EmptyState(
                    if (kind == "EXPENSE") "No spending yet" else "No income yet",
                    "Log a transaction",
                    onLog,
                    Modifier.padding(horizontal = 16.dp),
                )
            }
        }
        // P6-14: spending sits under its group's header (Variable, Fixed, Non-monthly). Income has no groups.
        val shown = sections ?: listOf(null to groups)
        shown.forEach { (section, list) ->
            if (section != null) item(key = "group-${section.group.dbName}") { GroupHeader(section) }
            items(list, key = { it.main.id }) { group ->
                val main = Picked(group.main.id, group.main.name, hasSubs = group.subs.isNotEmpty())
                Box(Modifier.fillMaxWidth().background(c.band2)) {
                    // P6-4: a main opens its screen, where ✎ edits it. Subcategories are still edited from here.
                    CategoryLine(
                        group.main, group.total, all,
                        onClick = { onOpenCategory(group.main.id, kind) },
                        bold = true, size = 17.sp, mainColor = group.main.color, clickLabel = "Open",
                    )
                }
                // Money logged on a main *before* it got subcategories: show it, so the subs add up.
                if (group.subs.isNotEmpty() && group.main.total != 0L) {
                    CategoryLine(group.main, group.main.total, all, onClick = { editing = main }, indent = true, nameOverride = "${group.main.name} (directly)", mainColor = group.main.color)
                }
                group.subs.forEach { sub ->
                    CategoryLine(sub, sub.total, all, onClick = { editing = Picked(sub.id, sub.name, hasSubs = false) }, indent = true, mainColor = group.main.color)
                }
            }
        }
        if (groups.isNotEmpty()) {
            item {
                Text(
                    SharesExplained,
                    Modifier.padding(horizontal = 16.dp, vertical = 16.dp),
                    color = c.ink2,
                    fontSize = 13.sp,
                )
            }
        }
    }
    editing?.let { p ->
        EditCategorySheet(ledger, p.id, p.name, onDelete = { deleting = p }, onDismiss = { editing = null })
    }
    deleting?.let { p ->
        DeleteCategorySheet(ledger, p.id, p.name, hasSubs = p.hasSubs, onDismiss = { deleting = null })
    }
}

/** P6-14: "VARIABLE", its total and "62% of all spending". Masked when HIDE ₱ is on. */
@Composable
private fun GroupHeader(section: SpendSection) {
    val c = TrackchingTheme.colors
    val hidden = LocalAmountsHidden.current
    val share = shareOfSpending(section.share)
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 6.dp)
            .clearAndSetSemantics {
                heading()
                contentDescription = "${section.group.label}, ${spokenAmount(section.total, AmountKind.Transfer, hidden)}, $share"
            },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Tag(section.group.label)
        Text(share, Modifier.weight(1f), color = c.ink2, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        AmountText(section.total, AmountKind.Transfer, color = c.ink, fontSize = 17.sp)
    }
}

@Composable
private fun CategoryLine(
    row: MonthTotals,
    total: Long,
    all: Long,
    onClick: () -> Unit,
    bold: Boolean = false,
    indent: Boolean = false,
    size: TextUnit = 15.sp,
    nameOverride: String? = null,
    mainColor: Long = row.color, // P4-10: a sub's square takes its main's color
    clickLabel: String = "Edit",
) {
    val c = TrackchingTheme.colors
    val label = shareLabel(total, all)
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick, onClickLabel = clickLabel)) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(start = if (indent) 40.dp else 16.dp, end = 16.dp, top = 10.dp, bottom = 4.dp),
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
                label,
                Modifier.width(52.dp),
                color = if (label == "—") c.ink2 else c.ink,
                fontSize = size,
                fontWeight = if (bold) FontWeight.ExtraBold else FontWeight.Bold,
                textAlign = TextAlign.End,
            )
        }
        Box(
            Modifier
                .fillMaxWidth()
                .padding(start = if (indent) 74.dp else 54.dp, end = 16.dp, bottom = 10.dp)
                .height(6.dp)
                .background(c.track),
        ) {
            Box(Modifier.fillMaxHeight().fillMaxWidth(shareFraction(total, all)).background(if (bold) c.orange else Color(mainColor)))
        }
    }
}
