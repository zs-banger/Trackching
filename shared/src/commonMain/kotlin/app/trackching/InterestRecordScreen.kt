package app.trackching

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.todayIn

/**
 * P6-11 Interest record, from the IOUs Reports sheet: interest earned and paid, this year and all time,
 * then month by month. Tapping a month shows each bit of interest in it, with where it came from.
 */
@OptIn(ExperimentalTime::class)
@Composable
fun InterestRecordScreen(ledger: Ledger, onBack: () -> Unit) {
    val c = TrackchingTheme.colors
    val zone = remember { TimeZone.currentSystemDefault() }
    val today = Clock.System.todayIn(zone)
    val loaded by remember(ledger) { ledger.history() }.collectAsState(initial = null)
    val earnedIds by remember(ledger) { ledger.interestEarnedTxnIds() }.collectAsState(initial = emptyList())
    val paidIds by remember(ledger) { ledger.interestPaidTxnIds() }.collectAsState(initial = emptyList())
    val iouParts by remember(ledger) { ledger.iouInterestParts() }.collectAsState(initial = emptyList())
    val rows = loaded ?: return
    val entries = remember(rows, earnedIds, paidIds, iouParts) {
        interestEntries(rows, earnedIds.toSet(), paidIds.toSet(), iouParts)
    }
    val months = remember(entries) { interestByMonth(entries, zone) }
    var open by rememberSaveable { mutableStateOf<String?>(null) } // the month shown in full, as "2026-10-01"

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        BackLink("IOUs", onBack)
        StickerTitle("Interest record", start = 0.dp)
        if (entries.isEmpty()) {
            Text(
                NoInterestYet,
                Modifier.fillMaxWidth().padding(vertical = 24.dp),
                color = c.ink2,
                fontSize = 15.sp,
                textAlign = TextAlign.Center,
            )
        } else {
            BoxedSection("Totals") {
                SumBlock("This year", interestThisYear(entries, today, zone))
                SumBlock("All time", interestSum(entries))
            }
            BoxedSection("By month") {
                months.forEach { m ->
                    val key = m.month.toString()
                    val expanded = open == key
                    MonthRow(m, expanded, onClick = { open = if (expanded) null else key })
                    if (expanded) m.entries.forEach { EntryRow(it, zone) }
                }
            }
        }
        Box(Modifier.padding(bottom = 80.dp)) // room for the + button
    }
}

/** "This year": Earned, Paid, then earned minus paid. */
@Composable
private fun SumBlock(label: String, sum: InterestSum) {
    val c = TrackchingTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label.uppercase(), color = c.ink2, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        AmountLine("Earned", sum.earned, AmountKind.Income, c.income)
        AmountLine("Paid", sum.paid, AmountKind.Expense, c.expense)
        AmountLine("Earned minus paid", sum.net, if (sum.net < 0) AmountKind.Expense else AmountKind.Income, c.ink, bold = true)
    }
}

/** One month: its name, and what was earned and paid. Tapping it shows or hides its entries. */
@Composable
private fun MonthRow(m: InterestMonth, expanded: Boolean, onClick: () -> Unit) {
    val c = TrackchingTheme.colors
    val hidden = LocalAmountsHidden.current
    val title = monthTitle(m.month)
    val spoken = "$title, earned ${spokenAmount(m.sum.earned, AmountKind.Transfer, hidden)}, " +
        "paid ${spokenAmount(m.sum.paid, AmountKind.Transfer, hidden)}"
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .clearAndSetSemantics {
                contentDescription = spoken
                stateDescription = if (expanded) "Shown" else "Hidden"
            }
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            (if (expanded) "▾ " else "▸ ") + title,
            Modifier.weight(1f),
            color = c.ink,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
        )
        Column(horizontalAlignment = Alignment.End) {
            if (m.sum.earned > 0) AmountText(m.sum.earned, AmountKind.Income, color = c.income, fontSize = 15.sp)
            if (m.sum.paid > 0) AmountText(m.sum.paid, AmountKind.Expense, color = c.expense, fontSize = 15.sp)
        }
    }
}

/** "Oct 12 · BPI", and the amount. */
@Composable
private fun EntryRow(e: InterestEntry, zone: TimeZone) {
    val kind = if (e.earned) AmountKind.Income else AmountKind.Expense
    AmountLine(
        "${monthDay(dayOf(e.occurredAt, zone))} · ${e.source}",
        e.centavos,
        kind,
        if (e.earned) TrackchingTheme.colors.income else TrackchingTheme.colors.expense,
        indent = true,
    )
}

@Composable
private fun AmountLine(
    label: String,
    centavos: Long,
    kind: AmountKind,
    color: androidx.compose.ui.graphics.Color,
    bold: Boolean = false,
    indent: Boolean = false,
) {
    val c = TrackchingTheme.colors
    val hidden = LocalAmountsHidden.current
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = if (indent) 16.dp else 0.dp)
            .clearAndSetSemantics { contentDescription = "$label, ${spokenAmount(centavos, kind, hidden)}" },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            label,
            Modifier.weight(1f),
            color = c.ink2,
            fontSize = if (indent) 13.sp else 15.sp,
            fontWeight = if (bold) FontWeight.ExtraBold else FontWeight.Bold,
        )
        AmountText(centavos, kind, color = color, fontSize = 15.sp)
    }
}
