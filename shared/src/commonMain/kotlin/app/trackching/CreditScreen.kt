package app.trackching

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.trackching.db.CreditAccounts
import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import org.jetbrains.compose.resources.painterResource
import trackching.shared.generated.resources.Res
import trackching.shared.generated.resources.ic_edit

/** P4-16: one card's or lender's page. What's owed, its plans, its payments, and every action for it. */
@OptIn(ExperimentalTime::class)
@Composable
fun CreditScreen(
    ledger: Ledger,
    cardId: Long,
    today: LocalDate,
    backTo: String,
    onBack: () -> Unit,
    onBillPaid: (String, BillPaid) -> Unit,
) {
    val c = TrackchingTheme.colors
    val loaded by remember(ledger, cardId) { ledger.creditAccount(cardId) }.collectAsState(initial = null)
    val card = loaded ?: return // loading, or archived
    val allPlans by remember(ledger) { ledger.cardPlanLines() }.collectAsState(initial = emptyList())
    val plans = allPlans.filter { it.accountId == cardId }
    val interest by remember(ledger, cardId) { ledger.waitingInterest(cardId) }.collectAsState(initial = 0L)
    val payments by remember(ledger, cardId) { ledger.paymentsTo(cardId) }.collectAsState(initial = emptyList())
    val other = remember(card.owed, plans) { ledger.otherCharges(cardId) }
    val left = leftToPay(card.owedNow, interest, payments.map { it.centavos })
    val zone = remember { TimeZone.currentSystemDefault() }

    var charging by remember { mutableStateOf(false) }
    var paying by remember { mutableStateOf<Long?>(null) } // a plan's id, or NoPlan for Other charges
    var borrowing by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            BackLink(backTo, onBack)
            IconButton(onClick = { editing = true }) {
                Icon(painterResource(Res.drawable.ic_edit), contentDescription = "Edit ${card.name}", tint = c.ink)
            }
        }

        CreditBanner(card.name)
        Text(
            creditTermsLine(
                creditDueLine(card.due_day, today),
                card.minimum_centavos?.let { shown(formatAmount(it, AmountKind.Transfer)) },
            ),
            Modifier.padding(top = 10.dp),
            color = c.ink2, fontSize = 14.sp, fontWeight = FontWeight.Bold,
        )

        Row(Modifier.fillMaxWidth().padding(vertical = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val canPay = card.owedNow > 0
            ActionBlock("PAY BILL", enabled = canPay, Modifier.weight(1f)) { paying = plans.firstOrNull()?.planId?.takeIf { other == 0L } ?: NoPlan }
            ActionBlock("BORROW", enabled = true, Modifier.weight(1f)) { borrowing = true }
            ActionBlock(if (charging) "CLOSE" else "ADD CHARGE", enabled = true, Modifier.weight(1f)) { charging = !charging }
        }

        if (charging) {
            InlineCharge(ledger, card, onSaved = { charging = false })
        }

        BoxedSection("Left to pay", Modifier.padding(top = 8.dp)) {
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
            if (interest > 0) {
                Text("Includes ${shown(formatAmount(interest, AmountKind.Transfer))} of plan interest still to come.", color = c.ink2, fontSize = 13.sp)
            }
        }

        BoxedSection("What I owe", Modifier.padding(top = 8.dp)) {
            if (plans.isEmpty() && other == 0L) {
                Text("Nothing owed right now.", color = c.ink2, fontSize = 15.sp)
            }
            plans.forEach { plan ->
                Column(Modifier.fillMaxWidth().clickable(onClickLabel = "Pay") { paying = plan.planId }.padding(vertical = 6.dp)) {
                    Text(plan.title, color = c.ink, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val next = plan.next
                    val nextDue = plan.nextDue
                    if (next != null && nextDue != null) {
                        Text(
                            "Next ${shown(formatAmount(next, AmountKind.Transfer))} on ${monthDay(nextDue)} · tap to pay",
                            color = c.orangeInk, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
            if (other > 0) {
                Row(
                    Modifier.fillMaxWidth().clickable(onClickLabel = "Pay") { paying = NoPlan }.padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Other charges", color = c.ink, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        Text("Purchases and fees with no installments", color = c.ink2, fontSize = 13.sp)
                    }
                    Text(shown(formatAmount(other, AmountKind.Transfer)), color = c.ink, fontSize = 17.sp, fontFamily = TrackchingTheme.fonts.condensed, fontWeight = FontWeight.ExtraBold)
                }
            }
        }

        BoxedSection("Settled & paid back", Modifier.padding(top = 8.dp, bottom = 96.dp)) {
            if (payments.isEmpty()) {
                Text("No bill payments yet.", color = c.ink2, fontSize = 15.sp)
            }
            payments.forEach { p ->
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(dateLabel(dayOf(p.occurred_at, zone)), color = c.ink, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        Text("From ${p.from_name}", color = c.ink2, fontSize = 13.sp)
                    }
                    Text(shown(formatAmount(p.centavos, AmountKind.Transfer)), color = c.ink, fontSize = 17.sp, fontFamily = TrackchingTheme.fonts.condensed, fontWeight = FontWeight.ExtraBold)
                }
            }
        }
    }

    paying?.let { start ->
        PayBillSheet(
            ledger, card, plans,
            onDismiss = { paying = null },
            onPaid = onBillPaid,
            startPlanId = start.takeIf { it != NoPlan },
        )
    }
    if (borrowing) BorrowSheet(ledger, card, onDismiss = { borrowing = false })
    if (editing) EditCreditSheet(ledger, card, onDismiss = { editing = false })
}

/** Stands for "Other charges" where a plan's id would go. Ids start at 1. */
private const val NoPlan = -1L

/** The blue banner: the account's name and a "Credit" tag. */
@Composable
private fun CreditBanner(name: String) {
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
            "CREDIT",
            Modifier.background(c.orange).padding(horizontal = 8.dp, vertical = 2.dp),
            color = c.onOrange, fontSize = 13.sp,
            fontFamily = TrackchingTheme.fonts.condensed, fontWeight = FontWeight.ExtraBold,
        )
    }
}

@Composable
private fun ActionBlock(label: String, enabled: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val c = TrackchingTheme.colors
    OffsetBlock(
        modifier.clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        color = if (enabled) c.orange else c.line,
        edge = if (enabled) c.blue else c.line,
    ) {
        Text(
            label,
            Modifier.fillMaxWidth().padding(vertical = 10.dp, horizontal = 4.dp),
            color = if (enabled) c.onOrange else c.ink2,
            fontSize = 15.sp, fontFamily = TrackchingTheme.fonts.condensed, fontWeight = FontWeight.ExtraBold,
            maxLines = 1, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
    }
}

/** ADD CHARGE, opened on the page: Interest, Late fee or Annual fee, the amount, and SAVE CHARGE. */
@OptIn(ExperimentalTime::class)
@Composable
private fun InlineCharge(ledger: Ledger, card: CreditAccounts, onSaved: () -> Unit) {
    val c = TrackchingTheme.colors
    var charge by remember { mutableStateOf(ChargeKind.Interest) }
    var typed by remember { mutableStateOf("") }
    var saved by remember { mutableStateOf(false) }
    val centavos = parseCentavos(typed) ?: 0L
    val bad = typed.isNotBlank() && centavos <= 0L
    val canSave = centavos > 0 && !saved

    Column(
        Modifier.fillMaxWidth().background(c.band).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            ChargeKind.entries.forEach { k -> Chip(k.label, selected = charge == k, onClick = { charge = k }) }
        }
        OutlinedTextField(
            value = typed,
            onValueChange = { typed = it },
            label = { Text("Amount from your statement (₱)") },
            singleLine = true,
            isError = bad,
            supportingText = { Text(if (bad) "The amount must be a number, like 350.00" else chargeNote(card.name)) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.fillMaxWidth(),
        )
        OffsetBlock(
            Modifier.fillMaxWidth().clickable(enabled = canSave, role = Role.Button) {
                if (saved || centavos <= 0) return@clickable
                saved = true
                ledger.addCharge(card.id, charge, centavos, Clock.System.now().toEpochMilliseconds())
                onSaved()
            },
            color = if (canSave) c.orange else c.line,
            edge = if (canSave) c.blue else c.line,
        ) {
            Text(
                "SAVE CHARGE",
                Modifier.padding(12.dp),
                color = if (canSave) c.onOrange else c.ink2,
                fontSize = 20.sp, fontFamily = TrackchingTheme.fonts.condensed, fontWeight = FontWeight.ExtraBold,
            )
        }
    }
}

/** The pencil: a credit account's name, color, due day and minimum. */
@Composable
private fun EditCreditSheet(ledger: Ledger, card: CreditAccounts, onDismiss: () -> Unit) {
    val c = TrackchingTheme.colors
    var name by remember { mutableStateOf(card.name) }
    var color by remember { mutableStateOf(card.color) }
    var dueDay by remember { mutableStateOf(card.due_day?.toString().orEmpty()) }
    var minimum by remember { mutableStateOf(card.minimum_centavos?.let(::typedOf).orEmpty()) }
    var refused by remember { mutableStateOf<String?>(null) }
    val day = typedDueDay(dueDay)
    val min = typedMinimum(minimum)
    val problem = when {
        name.isBlank() -> "An account needs a name"
        day == -1 -> "The due day is a day of the month, 1 to 31"
        min == -1L -> "The minimum due must be a number, like 500.00"
        else -> refused
    }
    val canSave = name.isNotBlank() && day != -1 && min != -1L

    TrackchingSheet(title = "Edit ${card.name}", onDismiss = onDismiss) { close ->
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it; refused = null },
                label = { Text("Name") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                modifier = Modifier.fillMaxWidth(),
            )
            Row(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AccountColors.forEach { option ->
                    val selected = color == option
                    Box(
                        Modifier
                            .weight(1f)
                            .aspectRatio(1f)
                            .drawBehind { if (selected) drawRect(c.ink) }
                            .padding(if (selected) 3.dp else 0.dp)
                            .background(Color(option))
                            .selectable(selected = selected, onClick = { color = option }, role = Role.RadioButton),
                    )
                }
            }
            OutlinedTextField(
                value = dueDay,
                onValueChange = { dueDay = it.filter(Char::isDigit).take(2) },
                label = { Text("Due day (optional)") },
                supportingText = { Text("The day of the month the bill is due, like 15") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = minimum,
                onValueChange = { minimum = it },
                label = { Text("Minimum due (₱, optional)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth(),
            )
            Text(problem ?: "", color = c.expense, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            OffsetBlock(
                Modifier.fillMaxWidth().clickable(enabled = canSave, role = Role.Button) {
                    try {
                        ledger.updateCreditAccount(card.id, name, color, day, min)
                        close()
                    } catch (e: IllegalArgumentException) {
                        refused = e.message ?: "Couldn't save it"
                    }
                },
                color = if (canSave) c.orange else c.line,
                edge = if (canSave) c.blue else c.line,
            ) {
                Text(
                    "SAVE",
                    Modifier.padding(12.dp),
                    color = if (canSave) c.onOrange else c.ink2,
                    fontSize = 20.sp, fontFamily = TrackchingTheme.fonts.condensed, fontWeight = FontWeight.ExtraBold,
                )
            }
        }
    }
}
