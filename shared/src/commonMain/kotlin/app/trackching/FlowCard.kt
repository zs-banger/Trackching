package app.trackching

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Today, This month, Last month, This year, All time, from the period chip under Transactions' filter (v59). */
@Composable
fun PeriodSheet(selected: Period, onSelect: (Period) -> Unit, onDismiss: () -> Unit) {
    val c = TrackchingTheme.colors
    TrackchingSheet(title = "Period", onDismiss = onDismiss) { close ->
        Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp)) {
            Period.entries.forEach { p ->
                val on = p == selected
                Row(
                    Modifier
                        .fillMaxWidth()
                        .selectable(selected = on, role = Role.RadioButton) { onSelect(p); close() }
                        .padding(horizontal = 6.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        p.label.uppercase(),
                        Modifier.weight(1f),
                        color = if (on) c.orangeInk else c.ink,
                        fontSize = 17.sp,
                        fontFamily = TrackchingTheme.fonts.condensed,
                        fontWeight = FontWeight.Bold,
                    )
                    if (on) Text("✓", color = c.orangeInk, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                }
                HorizontalDivider(color = c.line)
            }
        }
    }
}

/**
 * The Flow summary, in a box (P4-7): count and Net in an orange bar, Income and Expenses tiles, then Savings rate and Adjustments.
 * Tapping a tile picks the matching tab. `top` goes first inside the box, like Transactions' period line.
 * `vsIncome` and `vsExpenses` add a "▼ ₱ 420.00 vs Oct" chip to the tiles (P6-3); left out, there's none.
 */
@Composable
fun FlowCard(
    flow: Flow,
    running: Boolean,
    onPickTab: (TypeTab) -> Unit,
    modifier: Modifier = Modifier,
    onOpenAll: (() -> Unit)? = null,
    vsIncome: VsLastMonth? = null,
    vsExpenses: VsLastMonth? = null,
    top: @Composable () -> Unit = {},
) {
    val c = TrackchingTheme.colors
    BoxedSection("Flow summary", modifier) {
        top()
        // N transactions · Net, as a money highlight: an orange block with a blue edge and dark text (v59)
        OffsetBlock(
            Modifier.fillMaxWidth().then(if (onOpenAll != null) Modifier.clickable(role = Role.Button, onClick = onOpenAll) else Modifier),
        ) {
            val counted = "${flow.count} ${if (flow.count == 1) "transaction" else "transactions"}"
            val hidden = LocalAmountsHidden.current
            Row(
                Modifier
                    .fillMaxWidth()
                    // Phase 5 audit #9: v59 dropped the NET label, so TalkBack says it instead.
                    .clearAndSetSemantics { contentDescription = "$counted, net ${spokenAmount(flow.net, kindOfNet(flow.net), hidden)}" }
                    .padding(start = 12.dp, end = 8.dp, top = 8.dp, bottom = 6.dp),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    counted.uppercase() + if (onOpenAll != null) " ›" else "",
                    Modifier.weight(1f),
                    color = c.onOrange,
                    fontSize = 15.sp,
                    fontFamily = TrackchingTheme.fonts.condensed,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
                AmountText(flow.net, kindOfNet(flow.net), color = c.onOrange, fontSize = 24.sp)
            }
        }

        // Income and Expenses tiles
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            FlowTile("Income", flow.income, AmountKind.Income, c.income, vsIncome, Modifier.weight(1f)) { onPickTab(TypeTab.Income) }
            FlowTile("Expenses", flow.expenses, AmountKind.Expense, c.expense, vsExpenses, Modifier.weight(1f)) { onPickTab(TypeTab.Expenses) }
        }

        // Savings rate and Adjustments
        val rate = savingsRate(flow)
        FlowLine(
            "Savings rate" + if (running && rate != null) " so far" else "",
            rate?.let { "$it%" } ?: "—",
        )
        if (flow.adjustments != 0L) {
            FlowLine(
                "Adjustments",
                shown((if (flow.adjustments < 0) "− " else "+ ") + formatAmount(flow.adjustments, AmountKind.Transfer)),
            )
        }

        // P3-9: IOU money leaving, shown but never counted in Net.
        if (flow.debtPayments != 0L) FlowLine("Debt payments", shown("− " + formatAmount(flow.debtPayments, AmountKind.Transfer)))
        if (flow.handedBack != 0L) FlowLine("Handed back", shown("− " + formatAmount(flow.handedBack, AmountKind.Transfer)))

        if (flow.others > 0) {
            Text(
                "The other ${flow.others}, like transfers, are in History but don't change Net.",
                color = c.ink2,
                fontSize = 13.sp,
            )
        }
    }
}

@Composable
private fun FlowTile(
    label: String,
    centavos: Long,
    kind: AmountKind,
    color: Color,
    vs: VsLastMonth?,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val c = TrackchingTheme.colors
    Column(
        modifier
            .background(c.field)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text("${label.uppercase()} ›", color = c.ink2, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        AmountText(centavos, kind, color = color, fontSize = 18.sp)
        if (vs != null) VsLastMonthText(vs, chip = true) // P6-3
    }
}

@Composable
private fun FlowLine(label: String, value: String) {
    val c = TrackchingTheme.colors
    Row(Modifier.fillMaxWidth()) {
        Text(label, Modifier.weight(1f), color = c.ink2, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        Text(value, color = c.ink, fontSize = 15.sp, fontFamily = TrackchingTheme.fonts.condensed, fontWeight = FontWeight.ExtraBold)
    }
}

private fun kindOfNet(net: Long) = when {
    net < 0 -> AmountKind.Expense
    net > 0 -> AmountKind.Income
    else -> AmountKind.Transfer
}
