package app.trackching

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import app.trackching.db.Balances
import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.todayIn
import org.jetbrains.compose.resources.painterResource
import trackching.shared.generated.resources.Res
import trackching.shared.generated.resources.ic_edit

/**
 * S5 Accounts: the total, each account's share, and Balance over time.
 * Tapping an account opens its transactions.
 */
@OptIn(ExperimentalTime::class)
@Composable
fun AccountsScreen(
    ledger: Ledger,
    onBack: () -> Unit,
    onOpenAccount: (Balances) -> Unit,
    onOpenCredit: (Long) -> Unit = {}, // P4-16
) {
    val c = TrackchingTheme.colors
    val zone = remember { TimeZone.currentSystemDefault() }
    val today = Clock.System.todayIn(zone)

    val loadedBalances by remember(ledger) { ledger.balances() }.collectAsState(initial = null)
    val loadedMoves by remember(ledger) { ledger.movements() }.collectAsState(initial = null)
    // Credit accounts aren't money I have: they get their own group, outside the total and the chart (P3-12).
    val balances = loadedBalances?.filterNot { it.isCredit } ?: return
    val moves = loadedMoves ?: return
    val credit by remember(ledger) { ledger.creditAccounts() }.collectAsState(initial = emptyList())
    val held by remember(ledger) { ledger.held() }.collectAsState(initial = emptyMap())
    val worth by remember(ledger, today) { ledger.netWorth(today) }.collectAsState(initial = null)

    var range by rememberSaveable { mutableStateOf(3) }           // 3, 6 or 12 months
    var focus by rememberSaveable { mutableStateOf<Long?>(null) } // an account's id, or null for "Total only"
    var managing by remember { mutableStateOf(false) }
    var addingAccount by remember { mutableStateOf(false) }
    var adjusting by remember { mutableStateOf<Balances?>(null) } // moved here from Home (P4-5)

    val total = totalBalance(balances)
    val shares = remember(balances) { accountShares(balances.map { it.balance }) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            BackLink("Home", onBack, Modifier.weight(1f))
            // P7-6: the ✎ in the header, as in v59.
            IconButton(onClick = { managing = true }) {
                Icon(painterResource(Res.drawable.ic_edit), contentDescription = "Manage accounts", tint = c.orangeInk)
            }
        }
        StickerTitle("Accounts", start = 0.dp)

        // P7-6: TOTAL BALANCE as in v59, then how much of it is really mine (P3-10). Accounts only, never Home.
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            TotalBalanceBand(total)
            val heldTotal = held.values.sum()
            if (heldTotal > 0) YoursAndHeld(total, heldTotal)
        }

        worth?.let { NetWorthCard(it) }

        // Your accounts: one bar each, sized by its share of the total
        BoxedSection("Your accounts") {
            balances.forEachIndexed { i, account ->
                AccountShareRow(account, shares[i], total, held[account.id] ?: 0, onClick = { onOpenAccount(account) })
            }
            // Moved here from Home (P4-5).
            OffsetBlock(Modifier.fillMaxWidth().clickable(role = Role.Button) { addingAccount = true }) {
                Text("+ ADD ACCOUNT", Modifier.padding(12.dp), color = c.onOrange, fontSize = 20.sp, fontFamily = TrackchingTheme.fonts.condensed, fontWeight = FontWeight.ExtraBold)
            }
            if (held.isNotEmpty()) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(Modifier.size(width = 22.dp, height = 12.dp).heldStripes(c.orange, c.track).border(1.dp, c.blue))
                    Text("Held for others", color = c.ink2, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        if (credit.isNotEmpty()) {
            BoxedSection("Credit") {
                credit.forEach { card ->
                    Row(
                        Modifier.fillMaxWidth().clickable(onClickLabel = "Open") { onOpenCredit(card.id) }.padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(Modifier.size(12.dp).background(Color(card.color)))
                        Text(card.name, Modifier.weight(1f), color = c.ink, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                        Text(
                            "${shown(formatAmount(card.owedNow, AmountKind.Transfer))} owed",
                            color = c.ink, fontSize = 17.sp, fontFamily = TrackchingTheme.fonts.condensed, fontWeight = FontWeight.ExtraBold,
                        )
                    }
                }
            }
        }

        // Balance over time
        val months = remember(today, range) { lastMonths(today, zone, range) }
        val monthStart = remember(today) { monthRange(today, zone).first }
        ChartCard(
            "Balance over time",
            action = {
                Row {
                    listOf(3, 6, 12).forEach { r ->
                        Chip("${r}M", selected = range == r, onClick = { range = r })
                    }
                }
            },
        ) {
            if (!hasHistoryBefore(moves, monthStart)) {
                Text(
                    "Your balance history starts this month. Check back next month to see the trend.",
                    Modifier.padding(12.dp),
                    color = c.ink2,
                    fontSize = 15.sp,
                )
            } else {
                val series = remember(balances, moves, months) {
                    balances.associate { it.id to balanceSeries(it.id, it.balance, moves, months) }
                }
                val lines = buildList {
                    add(ChartLine(c.orange, totalSeries(series.values.toList(), months.size)))
                    val picked = balances.firstOrNull { it.id == focus }
                    if (picked != null) add(ChartLine(Color(picked.color), series.getValue(picked.id), width = 2.5.dp))
                }
                LineChart(xLabels = months.map { it.label }, lines = lines)
            }
        }
        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Chip("Total only", selected = focus == null, onClick = { focus = null }, dot = c.orange)
            balances.forEach { account ->
                Chip(account.name, selected = focus == account.id, onClick = { focus = account.id }, dot = Color(account.color))
            }
        }
        Box(Modifier.padding(bottom = 80.dp)) // room for the + button
    }

    if (managing) {
        ManageAccountsSheet(
            ledger,
            onDismiss = { managing = false },
            onAdjust = { id ->
                managing = false
                adjusting = balances.firstOrNull { it.id == id }
            },
        )
    }
    if (addingAccount) AccountSheet(ledger, onDismiss = { addingAccount = false })
    adjusting?.let { account ->
        AdjustSheet(ledger, account.id, account.name, account.balance, onDismiss = { adjusting = null })
    }
}

/**
 * P7-6: TOTAL BALANCE as in v59: a blue tag over an orange band with a blue edge, the amount on the right.
 */
@Composable
private fun TotalBalanceBand(total: Long) {
    val c = TrackchingTheme.colors
    Box(Modifier.fillMaxWidth()) {
        OffsetBlock(Modifier.fillMaxWidth().padding(top = 14.dp, end = 10.dp)) {
            Box(
                Modifier.fillMaxWidth().padding(start = 12.dp, end = 10.dp, top = 20.dp, bottom = 6.dp),
                contentAlignment = Alignment.CenterEnd,
            ) {
                AmountText(total, if (total < 0) AmountKind.Expense else AmountKind.Transfer, color = c.onOrange, fontSize = 32.sp)
            }
        }
        Text(
            "TOTAL BALANCE",
            Modifier.semantics { heading() }.background(c.blue).padding(horizontal = 14.dp, vertical = 3.dp),
            color = c.onBlue,
            style = StickerText,
        )
    }
}

/**
 * P7-6: one bar for the total: the orange part is mine, the striped part I'm holding for others.
 * A key under it gives both amounts. Only shown when I'm holding something.
 */
@Composable
private fun YoursAndHeld(total: Long, held: Long) {
    val c = TrackchingTheme.colors
    val hidden = LocalAmountsHidden.current
    val yours = total - held
    val mine = if (total <= 0L) 0f else (yours.toFloat() / total).coerceIn(0f, 1f)
    Column(Modifier.padding(end = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            Modifier
                .fillMaxWidth()
                .height(14.dp)
                .barTrack()
                .clearAndSetSemantics { heldLine(total, held) { masked(it, hidden) }?.let { contentDescription = it } },
        ) {
            if (mine > 0f) Box(Modifier.fillMaxHeight().weight(mine).background(c.orange))
            if (mine < 1f) Box(Modifier.fillMaxHeight().weight(1f - mine).heldStripes(c.orange, c.track))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(18.dp), verticalAlignment = Alignment.CenterVertically) {
            KeyItem(Modifier.background(c.orange), "Yours", yours)
            KeyItem(Modifier.heldStripes(c.orange, c.track), "Held for others", held)
        }
    }
}

@Composable
private fun KeyItem(swatch: Modifier, label: String, centavos: Long) {
    val c = TrackchingTheme.colors
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.size(12.dp).then(swatch))
        Text(label, color = c.ink2, fontSize = 15.sp, fontFamily = TrackchingTheme.fonts.condensed, fontWeight = FontWeight.Bold)
        AmountText(centavos, if (centavos < 0) AmountKind.Expense else AmountKind.Transfer, color = c.ink, fontSize = 15.sp)
    }
}

/**
 * P7-6, as in v59: a blue strip with the color square, the name and the type,
 * over a bar showing the balance, then its % of the total.
 */
@Composable
private fun AccountShareRow(account: Balances, percent: Int, total: Long, held: Long, onClick: () -> Unit) {
    val c = TrackchingTheme.colors
    val type = AccountType.entries.firstOrNull { it.dbName == account.type }?.label ?: account.type
    val fraction = if (total <= 0L) 0f else account.balance.coerceAtLeast(0L).toFloat() / total
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick),
        verticalAlignment = Alignment.Bottom,
    ) {
        Column(Modifier.weight(1f)) {
            Row(
                Modifier
                    .fillMaxWidth(0.78f)
                    .zIndex(1f)
                    .background(c.blue)
                    .padding(horizontal = 8.dp, vertical = 1.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(Modifier.size(12.dp).background(Color(account.color)).border(2.dp, Color.White))
                Text(
                    account.name,
                    Modifier.weight(1f),
                    color = c.onBlue,
                    fontSize = 15.sp,
                    fontFamily = TrackchingTheme.fonts.condensed, fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(type, color = c.onBlue, fontSize = 12.sp, fontFamily = TrackchingTheme.fonts.condensed, fontWeight = FontWeight.Bold, maxLines = 1)
            }
            Bar(
                fraction = fraction,
                height = 26.dp,
                held = heldShare(account.balance, held),
            ) {
                AmountText(
                    account.balance,
                    if (account.balance < 0) AmountKind.Expense else AmountKind.Transfer,
                    color = LocalBarInk.current,
                    fontSize = 16.sp,
                )
            }
        }
        Text(
            "$percent%",
            Modifier.width(46.dp).padding(bottom = 8.dp),
            color = c.ink,
            fontSize = 17.sp,
            fontFamily = TrackchingTheme.fonts.condensed, fontWeight = FontWeight.ExtraBold,
            textAlign = TextAlign.End,
        )
    }
}

/** P3-10: what I'm worth after debts, one line for each part, then the total under a blue rule (P7-6, as in v59). */
@Composable
private fun NetWorthCard(worth: NetWorth) {
    val c = TrackchingTheme.colors
    BoxedSection("Net worth") {
        WorthLine("Total balance", worth.total, AmountKind.Transfer)
        WorthLine("Owed to you", worth.owedToMe, AmountKind.Income)
        WorthLine("Owed to people", worth.iOwe, AmountKind.Expense)
        WorthLine("Held for others", worth.holding, AmountKind.Expense)
        WorthLine("Owed on credit", worth.onCredit, AmountKind.Expense)
        Box(Modifier.fillMaxWidth().height(2.dp).background(c.blue))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "NET WORTH",
                Modifier.weight(1f),
                color = c.ink,
                fontSize = 17.sp,
                fontFamily = TrackchingTheme.fonts.condensed, fontWeight = FontWeight.ExtraBold,
            )
            AmountText(worth.worth, if (worth.worth < 0) AmountKind.Expense else AmountKind.Transfer, color = c.ink, fontSize = 24.sp)
        }
    }
}

@Composable
private fun WorthLine(label: String, centavos: Long, kind: AmountKind) {
    val c = TrackchingTheme.colors
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), color = c.ink2, fontSize = 17.sp, fontFamily = TrackchingTheme.fonts.condensed, fontWeight = FontWeight.Bold)
        // + adds to net worth, − takes away. Nothing to add shows no sign; a negative total shows −.
        val sign = when {
            centavos == 0L -> AmountKind.Transfer
            kind == AmountKind.Transfer && centavos < 0 -> AmountKind.Expense
            else -> kind
        }
        val color = when (sign) {
            AmountKind.Income -> c.income
            AmountKind.Expense -> c.expense
            else -> c.ink
        }
        AmountText(centavos, sign, color = color, fontSize = 17.sp)
    }
}
