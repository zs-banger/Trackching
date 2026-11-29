package app.trackching

import androidx.compose.foundation.background
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.heading
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.trackching.db.CreditAccounts
import kotlinx.datetime.LocalDate

/** S14: the IOUs tab. I owe / Owed to me / Holding, each with its total and its people. */
@Composable
fun IousScreen(
    ledger: Ledger,
    today: LocalDate,
    onOpenPerson: (PersonLine, IouKind) -> Unit,
    onOpenDueSoon: () -> Unit,
    onNew: (IouKind) -> Unit,
    onOpenIou: (Long) -> Unit = {},
    onOpenCredit: (Long) -> Unit = {},
) {
    val c = TrackchingTheme.colors
    val loaded by remember(ledger, today) { ledger.ious(today) }.collectAsState(initial = null)
    val rows = loaded ?: return // still loading
    var kind by rememberSaveable { mutableStateOf(IouKind.OWE) }
    var showSettled by rememberSaveable { mutableStateOf(false) }
    val view = remember(rows, kind) { tabOf(rows, kind) }
    val credit by remember(ledger) { ledger.creditAccounts() }.collectAsState(initial = emptyList())
    val plans by remember(ledger) { ledger.cardPlanLines() }.collectAsState(initial = emptyList())

    val totals = remember(rows, credit) { tabTotals(rows, totalOwed(credit)) }
    val showCredit = kind == IouKind.OWE && credit.isNotEmpty()

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 96.dp)) {
        item(key = "title") { StickerTitle("IOUs") }
        // P4-15: three tab cards, each with its total, so all three show at once.
        item(key = "tabs") {
            Row(
                Modifier.fillMaxWidth().selectableGroup().padding(start = 16.dp, end = 16.dp, top = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                IouKind.entries.forEach { k ->
                    TabCard(k.tabLabel(), totals[k] ?: 0L, selected = k == kind, onClick = { kind = k; showSettled = false }, Modifier.weight(1f))
                }
            }
            Box(Modifier.fillMaxWidth().padding(horizontal = 8.dp), contentAlignment = Alignment.CenterEnd) {
                TextButton(onClick = onOpenDueSoon) {
                    Text("DUE SOON ›", color = c.orangeInk, fontWeight = FontWeight.Bold)
                }
            }
        }
        if (view.people.isEmpty() && !showCredit) {
            item(key = "empty") {
                EmptyState(emptyMessage(kind), newLabel(kind), { onNew(kind) }, Modifier.padding(horizontal = 16.dp))
            }
        }
        // P3-12, P4-15: cards and lenders come first under I owe.
        if (showCredit) {
            item(key = "credit") {
                BoxedSection("Credit accounts", Modifier.padding(horizontal = 16.dp)) {
                    credit.forEach { card ->
                        CreditRow(card, today, plans.filter { it.accountId == card.id }, onClick = { onOpenCredit(card.id) })
                    }
                }
            }
        }
        if (view.people.isNotEmpty()) {
            item(key = "people") {
                BoxedSection(peopleBoxTitle(kind), Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    view.people.forEach { line ->
                        PersonRow(line, today, onClick = { onOpenPerson(line, kind) })
                    }
                }
            }
        }
        if (view.settled.isNotEmpty()) {
            item(key = "settled") {
                BoxedSection("Settled", Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    Row(
                        Modifier.fillMaxWidth().clickable(onClickLabel = if (showSettled) "Hide" else "Show") { showSettled = !showSettled }
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            if (view.settled.size == 1) "1 settled IOU" else "${view.settled.size} settled IOUs",
                            color = c.ink2, fontWeight = FontWeight.Bold,
                        )
                        Text(if (showSettled) "▲" else "▼", color = c.ink2)
                    }
                    if (showSettled) {
                        view.settled.forEach { IouLine(it, showPerson = true, onClick = { onOpenIou(it.id) }) }
                    }
                }
            }
        }
    }
}

private fun emptyMessage(kind: IouKind) = when (kind) {
    IouKind.OWE -> "You don't owe anyone right now."
    IouKind.OWED -> "Nobody owes you right now."
    IouKind.HOLDING -> "You're not holding money for anyone."
}

private fun newLabel(kind: IouKind) = when (kind) {
    IouKind.OWE -> "I owe someone"
    IouKind.OWED -> "Someone owes me"
    IouKind.HOLDING -> "I'm holding money"
}

/** P4-15: one of the three tab cards: I OWE, OWED TO ME, HOLDING and its total. */
@Composable
internal fun TabCard(label: String, total: Long, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = TrackchingTheme.colors
    OffsetBlock(
        modifier.selectable(selected = selected, onClick = onClick, role = Role.Tab),
        color = if (selected) c.orange else c.band,
        edge = c.blue,
    ) {
        Column(Modifier.padding(horizontal = 8.dp, vertical = 10.dp)) {
            Text(
                label.uppercase(),
                color = if (selected) c.onOrange else c.ink2,
                fontSize = 13.sp, fontFamily = TrackchingTheme.fonts.condensed, fontWeight = FontWeight.ExtraBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Text(
                shown(formatAmount(total, AmountKind.Transfer)),
                color = if (selected) c.onOrange else c.ink,
                fontSize = 17.sp, fontFamily = TrackchingTheme.fonts.condensed, fontWeight = FontWeight.ExtraBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** A card or lender: its color, name, "Due Nov 15 · in 12 days", the minimum and what's owed. */
@Composable
private fun CreditRow(card: CreditAccounts, today: LocalDate, plans: List<CardPlanLine>, onClick: () -> Unit) {
    val c = TrackchingTheme.colors
    Row(
        Modifier.fillMaxWidth().clickable(onClickLabel = "Open", onClick = onClick).padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(Modifier.size(12.dp).background(Color(card.color), CircleShape))
        Column(Modifier.weight(1f)) {
            Text(card.name, color = c.ink, fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(creditDueLine(card.due_day, today), color = c.ink2, fontSize = 13.sp)
            card.minimum_centavos?.let {
                Text("Minimum ${shown(formatAmount(it, AmountKind.Transfer))}", color = c.ink2, fontSize = 13.sp)
            }
            // P3-15: "Earphones · 3 of 6 payments left", "Next ₱ X on Mar 10 · ₱ Y interest in total"
            plans.forEach { plan ->
                Text(plan.title, Modifier.padding(top = 4.dp), color = c.ink, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                val next = plan.next
                val nextDue = plan.nextDue
                if (next != null && nextDue != null) {
                    Text(
                        "Next ${shown(formatAmount(next, AmountKind.Transfer))} on ${monthDay(nextDue)} · " +
                            "${shown(formatAmount(plan.interest, AmountKind.Transfer))} interest in total",
                        color = c.ink2, fontSize = 13.sp,
                    )
                }
            }
        }
        // P4-16: the buttons moved to the card's own page.
        Text("${shown(formatAmount(card.owedNow, AmountKind.Transfer))} owed", color = c.ink, fontSize = 18.sp, fontFamily = TrackchingTheme.fonts.condensed, fontWeight = FontWeight.ExtraBold)
        Text("›", color = c.ink2, fontSize = 20.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun PersonRow(line: PersonLine, today: LocalDate, onClick: () -> Unit) {
    val c = TrackchingTheme.colors
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(line.person, color = c.ink, fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            // P4-15: "▲ Overdue · was due Oct 31" in red, or the next payment.
            Text(
                personStatus(line, today),
                color = if (line.wasDue != null) c.expense else c.ink2,
                fontSize = 13.sp,
                fontWeight = if (line.wasDue != null) FontWeight.Bold else FontWeight.Normal,
            )
        }
        Text(shown(formatAmount(line.left, AmountKind.Transfer)), color = c.ink, fontSize = 20.sp, fontFamily = TrackchingTheme.fonts.condensed, fontWeight = FontWeight.ExtraBold)
    }
}

/** One IOU: what it's for, its due date, and what's left. */
@Composable
fun IouLine(row: IouRow, showPerson: Boolean, onClick: (() -> Unit)? = null) {
    val c = TrackchingTheme.colors
    Row(
        Modifier.fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .background(c.band).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(Modifier.weight(1f)) {
            val title = listOfNotNull(row.person.takeIf { showPerson }, row.whatFor.ifBlank { null }).joinToString(" · ")
            Text(title.ifBlank { row.kind.tabLabel() }, color = c.ink, fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val due = row.due
            Text(
                when {
                    row.settled -> "Settled"
                    due != null -> "Due ${dateLabel(due)}"
                    else -> "No due date"
                },
                color = c.ink2, fontSize = 13.sp,
            )
        }
        if (row.overdue) OverdueLabel()
        if (!row.settled) {
            Text(shown(formatAmount(row.left, AmountKind.Transfer)), color = c.ink, fontSize = 18.sp, fontFamily = TrackchingTheme.fonts.condensed, fontWeight = FontWeight.ExtraBold)
        }
    }
}

@Composable
private fun OverdueLabel() {
    val c = TrackchingTheme.colors
    Text(
        "OVERDUE",
        Modifier.background(c.alert).padding(horizontal = 8.dp, vertical = 2.dp),
        color = c.onOrange, fontSize = 12.sp, fontFamily = TrackchingTheme.fonts.condensed, fontWeight = FontWeight.ExtraBold,
    )
}

/** P4-17: one person's page. A banner, a tab per kind they have, what's left, and each IOU. */
@Composable
fun PersonIousScreen(
    ledger: Ledger,
    today: LocalDate,
    personId: Long,
    name: String,
    kind: IouKind,
    onBack: () -> Unit,
    onOpenIou: (Long) -> Unit = {},
) {
    val c = TrackchingTheme.colors
    val loaded by remember(ledger, today) { ledger.ious(today) }.collectAsState(initial = null)
    val rows = loaded ?: return
    val kinds = remember(rows) { personKinds(rows, personId) }
    var picked by rememberSaveable { mutableStateOf(kind) }
    val shownKind = picked.takeIf { it in kinds } ?: kinds.keys.firstOrNull() ?: kind
    val left = remember(rows, shownKind) { personLeft(rows, personId, shownKind) }
    val mine = remember(rows, shownKind) {
        rows.filter { it.personId == personId && it.kind == shownKind }
            .sortedWith(compareBy<IouRow> { it.settled }.thenByDescending { it.overdue }.thenBy { it.due }.thenByDescending { it.id })
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp)) {
        item(key = "head") {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                BackLink("IOUs", onBack)
                PersonBanner(name, shownKind.tabLabel())
                if (kinds.size > 1) {
                    Row(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        kinds.forEach { (k, total) ->
                            TabCard(k.personTab(), total, selected = k == shownKind, onClick = { picked = k }, Modifier.weight(1f))
                        }
                    }
                }
            }
        }
        item(key = "left") {
            BoxedSection(leftBoxTitle(shownKind), Modifier.padding(top = 8.dp)) {
                Text(
                    shown(formatAmount(left.left, AmountKind.Transfer)),
                    color = c.ink, fontSize = 32.sp, fontFamily = TrackchingTheme.fonts.condensed, fontWeight = FontWeight.ExtraBold,
                )
                Box(Modifier.fillMaxWidth().height(8.dp).background(c.track)) {
                    Box(Modifier.fillMaxHeight().fillMaxWidth(left.paidShare).background(c.orange))
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Paid ${shown(formatAmount(left.paid, AmountKind.Transfer))}", color = c.ink2, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    Text("Total ${shown(formatAmount(left.total, AmountKind.Transfer))}", color = c.ink2, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        item(key = "what") {
            BoxedSection(whatBoxTitle(shownKind), Modifier.padding(top = 8.dp)) {
                mine.forEach { row ->
                    Row(
                        Modifier.fillMaxWidth().clickable(onClickLabel = "Open") { onOpenIou(row.id) }.padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                row.whatFor.ifBlank { "IOU" },
                                color = if (row.settled) c.ink2 else c.ink, fontSize = 16.sp, fontWeight = FontWeight.Bold,
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                iouDueLine(row, today),
                                color = if (row.overdue) c.expense else c.ink2,
                                fontSize = 13.sp,
                                fontWeight = if (row.overdue) FontWeight.Bold else FontWeight.Normal,
                            )
                        }
                        Text(
                            shown(formatAmount(if (row.settled) row.paid else row.left, AmountKind.Transfer)),
                            color = if (row.settled) c.ink2 else c.ink,
                            fontSize = 18.sp, fontFamily = TrackchingTheme.fonts.condensed, fontWeight = FontWeight.ExtraBold,
                        )
                        Text("›", color = c.ink2, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

/** The blue banner: the person's name and an orange tag for the kind ("I owe"). */
@Composable
private fun PersonBanner(name: String, tag: String) {
    val c = TrackchingTheme.colors
    Column(
        Modifier
            .fillMaxWidth()
            .padding(end = 6.dp, bottom = 5.dp)
            .offsetShadow(c.orange)
            .background(c.blue)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            name.uppercase(),
            Modifier.semantics { heading() },
            color = c.onBlue, fontSize = 28.sp, lineHeight = 30.sp,
            fontFamily = TrackchingTheme.fonts.condensed, fontWeight = FontWeight.ExtraBold,
            maxLines = 2, overflow = TextOverflow.Ellipsis,
        )
        Text(
            tag.uppercase(),
            Modifier.background(c.orange).padding(horizontal = 8.dp, vertical = 2.dp),
            color = c.onOrange, fontSize = 13.sp,
            fontFamily = TrackchingTheme.fonts.condensed, fontWeight = FontWeight.ExtraBold,
        )
    }
}

/** Everything with a due date, soonest first. Holding isn't here: it has no due date. */
@Composable
fun DueSoonScreen(ledger: Ledger, today: LocalDate, onBack: () -> Unit, onOpenIou: (Long) -> Unit = {}) {
    val c = TrackchingTheme.colors
    val loaded by remember(ledger, today) { ledger.ious(today) }.collectAsState(initial = null)
    val rows = loaded ?: return
    val due = remember(rows) { dueSoon(rows) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 96.dp)) {
        item(key = "head") {
            Column(Modifier.padding(horizontal = 8.dp)) {
                BackLink("IOUs", onBack)
                Text("Due soon", Modifier.padding(horizontal = 8.dp), color = c.ink, fontSize = 26.sp, fontFamily = TrackchingTheme.fonts.condensed, fontWeight = FontWeight.ExtraBold)
                Text(
                    "Holding isn't here: it has no due date.",
                    Modifier.padding(start = 8.dp, bottom = 12.dp), color = c.ink2, fontSize = 13.sp,
                )
            }
        }
        if (due.isEmpty()) {
            item(key = "empty") {
                Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                    Text("Nothing has a due date.", color = c.ink2)
                }
            }
        }
        items(due, key = { it.id }) { IouLine(it, showPerson = true, onClick = { onOpenIou(it.id) }) }
    }
}
