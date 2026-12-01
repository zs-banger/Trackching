package app.trackching

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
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
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.trackching.db.MonthTotals
import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.todayIn

/** A category the sheets act on: its id, name, and whether deleting it takes subcategories too. */
private data class Picked(val id: Long, val name: String, val hasSubs: Boolean)

/**
 * P4-14, P7-7: every category with its share of all spending (or income) since the first transaction.
 * As in v59, spending shows one group at a time (Variable, Fixed, Non-monthly), picked from a row of tabs
 * with each group's share. Income has no groups.
 */
@OptIn(ExperimentalTime::class)
@Composable
fun CategoriesScreen(ledger: Ledger, onLog: () -> Unit, onOpenCategory: (id: Long, kind: String) -> Unit) {
    val c = TrackchingTheme.colors
    var kind by rememberSaveable { mutableStateOf("EXPENSE") }
    var groupPicked by rememberSaveable { mutableStateOf(SpendGroup.Variable.dbName) }
    val rows by remember(ledger, kind) { ledger.monthTotals(kind, Long.MIN_VALUE, Long.MAX_VALUE) }
        .collectAsState(initial = emptyList())
    val groups = remember(rows) { groupCategories(rows) }
    val all = remember(groups) { allTotal(groups) }
    val groupOf by remember(ledger) { ledger.categoryGroups() }.collectAsState(initial = emptyMap())
    val sections = remember(groups, groupOf) { spendSections(groups, groupOf) }

    // "SINCE JUNE": the month of the first transaction.
    val zone = remember { TimeZone.currentSystemDefault() }
    val history by remember(ledger) { ledger.history() }.collectAsState(initial = emptyList())
    val since = remember(history) {
        history.minOfOrNull { it.occurred_at }?.let { sinceLabel(dayOf(it, zone), Clock.System.todayIn(zone)) }
    }

    var editing by remember { mutableStateOf<Picked?>(null) }
    var deleting by remember { mutableStateOf<Picked?>(null) }
    val expenses = kind == "EXPENSE"
    val group = SpendGroup.of(groupPicked)
    val section = sections.firstOrNull { it.group == group }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 96.dp), // room for the + button
    ) {
        item(key = "title") { StickerTitle("Categories") }
        item(key = "kinds") {
            SegmentedTabs(
                options = listOf("EXPENSE", "INCOME"),
                selected = kind,
                onSelect = { kind = it },
                label = { if (it == "EXPENSE") "EXPENSES" else it }, // the value stays the database's kind
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 12.dp),
            )
        }
        if (nothingLogged(groups)) {
            item(key = "empty") {
                EmptyState(
                    if (expenses) "No spending yet" else "No income yet",
                    "Log a transaction",
                    onLog,
                    Modifier.padding(horizontal = 16.dp),
                )
            }
            return@LazyColumn
        }
        // P6-14, P7-7: one tab per group, each with its share of all spending.
        if (expenses) {
            item(key = "groups") {
                Row(
                    Modifier.fillMaxWidth().selectableGroup().padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SpendGroup.entries.forEach { g ->
                        GroupTab(
                            g,
                            share = sections.firstOrNull { it.group == g }?.share ?: "—",
                            selected = g == group,
                            onClick = { groupPicked = g.dbName },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
        item(key = "box-$kind-${group.dbName}") {
            val list = if (expenses) section?.categories.orEmpty() else groups
            BoxedSection(
                if (expenses) "${group.label} expenses" else "Income",
                Modifier.padding(horizontal = 16.dp, vertical = 16.dp),
            ) {
                if (expenses) GroupShare(section?.share ?: "—", since, group.hint, section?.total ?: 0L, all)
                if (list.isEmpty()) {
                    Text("No categories in this group yet. Pick a group when you add or edit a category.", color = c.ink2, fontSize = 15.sp)
                }
                list.forEachIndexed { i, cat ->
                    if (i > 0) Box(Modifier.fillMaxWidth().height(1.5.dp).background(c.line))
                    MainLine(cat.main, cat.total, all, onClick = { onOpenCategory(cat.main.id, kind) })
                    // Money logged on a main *before* it got subcategories: show it, so the subs add up.
                    val direct = cat.subs.isNotEmpty() && cat.main.total != 0L
                    if (cat.subs.isNotEmpty()) {
                        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).padding(start = 18.dp)) {
                            Box(Modifier.width(1.5.dp).fillMaxHeight().background(c.ink2))
                            Column(Modifier.weight(1f)) {
                                if (direct) {
                                    val main = Picked(cat.main.id, cat.main.name, hasSubs = true)
                                    SubLine("${cat.main.name} (directly)", cat.main.total, all, onClick = { editing = main })
                                }
                                cat.subs.forEach { sub ->
                                    SubLine(sub.name, sub.total, all, onClick = { editing = Picked(sub.id, sub.name, hasSubs = false) })
                                }
                            }
                        }
                    }
                }
            }
        }
        item(key = "explained") {
            Text(
                SharesExplained,
                Modifier.padding(horizontal = 16.dp),
                color = c.ink2,
                fontSize = 13.sp,
            )
        }
    }
    editing?.let { p ->
        EditCategorySheet(ledger, p.id, p.name, onDelete = { deleting = p }, onDismiss = { editing = null })
    }
    deleting?.let { p ->
        DeleteCategorySheet(ledger, p.id, p.name, hasSubs = p.hasSubs, onDismiss = { deleting = null })
    }
}

/** VARIABLE and its share, blue with an orange edge when picked, like the other tabs. */
@Composable
private fun GroupTab(group: SpendGroup, share: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val c = TrackchingTheme.colors
    OffsetBlock(
        modifier
            .selectable(selected = selected, onClick = onClick, role = Role.Tab)
            .then(if (selected) Modifier else Modifier.border(1.dp, c.line)),
        color = if (selected) c.blue else c.band2,
        edge = if (selected) c.orange else Color.Transparent,
    ) {
        Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                group.label.uppercase(),
                color = if (selected) c.onBlue else c.ink,
                fontSize = 13.sp, fontFamily = TrackchingTheme.fonts.condensed, fontWeight = FontWeight.ExtraBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Text(
                share,
                color = if (selected) c.onBlue else c.ink2,
                fontSize = 13.sp, fontFamily = TrackchingTheme.fonts.condensed, fontWeight = FontWeight.Bold,
            )
        }
    }
}

/** "55% OF ALL SPENDING SINCE JUNE", a bar, and what the group is for. */
@Composable
private fun GroupShare(share: String, since: String?, hint: String, total: Long, all: Long) {
    val c = TrackchingTheme.colors
    val spoken = shareOfSpending(share) + (since?.let { " since ${it.lowercase()}" } ?: "")
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.clearAndSetSemantics { contentDescription = spoken }, verticalAlignment = Alignment.CenterVertically) {
            Text(
                share,
                color = c.ink,
                fontSize = 32.sp, fontFamily = TrackchingTheme.fonts.condensed, fontWeight = FontWeight.ExtraBold,
            )
            Text(
                "OF ALL SPENDING" + (since?.let { " SINCE $it" } ?: ""),
                Modifier.padding(start = 8.dp),
                color = c.ink2,
                fontSize = 13.sp, fontFamily = TrackchingTheme.fonts.condensed, fontWeight = FontWeight.ExtraBold,
            )
        }
        Box(Modifier.fillMaxWidth().height(10.dp).barTrack()) {
            Box(Modifier.fillMaxHeight().fillMaxWidth(shareFraction(total, all)).background(c.blue))
        }
        Text(hint, color = c.ink2, fontSize = 13.sp)
    }
}

/** A main category: its color square, name and share. Opens its screen (P6-4), where ✎ edits it. */
@Composable
private fun MainLine(row: MonthTotals, total: Long, all: Long, onClick: () -> Unit) {
    val c = TrackchingTheme.colors
    Row(
        Modifier.fillMaxWidth().clickable(onClickLabel = "Open", onClick = onClick).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(Modifier.size(12.dp).background(Color(row.color)).border(1.5.dp, c.ink))
        Text(
            row.name,
            Modifier.weight(1f),
            color = c.ink,
            fontSize = 17.sp, fontFamily = TrackchingTheme.fonts.condensed, fontWeight = FontWeight.ExtraBold,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        ShareText(shareLabel(total, all), 17.sp, strong = true)
    }
}

/** A subcategory under its main, behind the thin line. Opens Edit category. */
@Composable
private fun SubLine(name: String, total: Long, all: Long, onClick: () -> Unit) {
    val c = TrackchingTheme.colors
    Row(
        Modifier.fillMaxWidth().clickable(onClickLabel = "Edit", onClick = onClick).padding(start = 14.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            name,
            Modifier.weight(1f),
            color = c.ink,
            fontSize = 15.sp, fontFamily = TrackchingTheme.fonts.condensed, fontWeight = FontWeight.Bold,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        ShareText(shareLabel(total, all), 15.sp, strong = false)
    }
}

@Composable
private fun ShareText(label: String, size: TextUnit, strong: Boolean) {
    val c = TrackchingTheme.colors
    Text(
        label,
        Modifier.width(52.dp),
        color = if (label == "—" || !strong) c.ink2 else c.ink,
        fontSize = size, fontFamily = TrackchingTheme.fonts.condensed,
        fontWeight = if (strong) FontWeight.ExtraBold else FontWeight.Bold,
        textAlign = TextAlign.End,
    )
}
