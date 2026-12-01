package app.trackching

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.datetime.TimeZone
import kotlinx.datetime.todayIn
import kotlin.time.Clock

/** P4-22: the rate field and the tax switch. Put it in a Column. */
@Composable
fun InterestFields(form: InterestForm) {
    val c = TrackchingTheme.colors
    OutlinedTextField(
        value = form.rate,
        onValueChange = { form.rate = it },
        label = { Text("Daily interest (% a year, optional)") },
        placeholder = { Text("e.g. 3.25") },
        supportingText = { Text(InterestSavesItself) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = Modifier.fillMaxWidth().keepInView(),
    )
    if (form.rate.isNotBlank()) {
        SwitchRow("20% tax withheld", InterestTaxDetail, form.taxed) { form.taxed = it }
    }
    if (form.error != null) Text(form.error ?: "", color = c.expense, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
}

/**
 * P4-22: DAILY INTEREST on a bank's or e-wallet's page. Shows the rate, or that it's off,
 * and opens the sheet to change it. Nothing for cash or credit.
 */
@Composable
fun InterestCard(ledger: Ledger, accountId: Long, modifier: Modifier = Modifier) {
    val c = TrackchingTheme.colors
    val type = remember(accountId) { ledger.accountType(accountId) }
    if (type != AccountType.Bank && type != AccountType.EWallet) return
    var changed by remember { mutableIntStateOf(0) }
    val interest = remember(accountId, changed) { ledger.interestOf(accountId) }
    var editing by remember { mutableStateOf(false) }

    BoxedSection("DAILY INTEREST", modifier) {
        Text(
            interest?.let { interestLine(it.rate_thousandths, it.taxed == 1L) } ?: InterestOff,
            color = if (interest != null) c.ink else c.ink2,
            fontWeight = if (interest != null) FontWeight.Bold else FontWeight.Normal,
        )
        StickerAction(if (interest != null) "CHANGE RATE" else "ADD RATE", primary = interest == null) { editing = true }
    }

    if (editing) {
        InterestSheet(ledger, accountId, onDismiss = { editing = false; changed++ })
    }
}

/** P4-22: set, change or turn off an account's daily interest. */
@Composable
fun InterestSheet(ledger: Ledger, accountId: Long, onDismiss: () -> Unit) {
    val c = TrackchingTheme.colors
    val current = remember(accountId) { ledger.interestOf(accountId) }
    val form = remember(accountId) {
        InterestForm(current?.let { rateText(it.rate_thousandths) } ?: "", current?.taxed != 0L)
    }
    val canSave = form.rate.isNotBlank() && form.error == null

    fun save(rate: Long?) {
        val zone = TimeZone.currentSystemDefault()
        ledger.setInterest(accountId, rate, form.taxed, Clock.System.todayIn(zone), zone)
    }

    TrackchingSheet(title = "Daily interest", onDismiss = onDismiss) { close ->
        Column(
            Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            InterestFields(form)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (current != null) {
                    StickerAction("TURN OFF", primary = false, modifier = Modifier.weight(1f)) {
                        save(null)
                        close()
                    }
                }
                StickerAction("SAVE", primary = canSave, modifier = Modifier.weight(1f)) {
                    if (!canSave) return@StickerAction
                    save(form.rateThousandths)
                    close()
                }
            }
            if (!canSave && form.rate.isBlank()) Text("Type the rate your bank shows, like 3.25.", color = c.ink2, fontSize = 13.sp)
        }
    }
}
