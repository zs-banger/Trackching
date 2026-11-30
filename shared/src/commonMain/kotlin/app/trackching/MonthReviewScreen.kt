package app.trackching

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
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.datetime.todayIn

/**
 * P6-2 Month in review: one month on one screen. It opens on last month, and ‹ › move between months,
 * from the first one with anything logged up to this one ("so far").
 * The Flow tiles open Transactions for that month, like Income vs Expenses.
 */
@OptIn(ExperimentalTime::class)
@Composable
fun MonthReviewScreen(
    ledger: Ledger,
    from: String,
    onBack: () -> Unit,
    onOpenPeriod: (Bucket, TypeTab) -> Unit,
) {
    val c = TrackchingTheme.colors
    val zone = remember { TimeZone.currentSystemDefault() }
    val today = Clock.System.todayIn(zone)
    val thisMonth = firstOfMonth(today)
    val loaded by remember(ledger) { ledger.history() }.collectAsState(initial = null)
    val loadedIous by remember(ledger) { ledger.reviewIous() }.collectAsState(initial = null)
    val earnedIds by remember(ledger) { ledger.interestEarnedTxnIds() }.collectAsState(initial = emptyList())
    val paidIds by remember(ledger) { ledger.interestPaidTxnIds() }.collectAsState(initial = emptyList())
    val iouInterest by remember(ledger) { ledger.iouInterestParts() }.collectAsState(initial = emptyList())
    val rows = loaded ?: return
    val (ious, payments) = loadedIous ?: return

    // How far back ‹ goes: the first month with a transaction or an IOU, and at least last month.
    val oldest = remember(rows, ious) {
        val firstTxn = rows.minOfOrNull { it.occurred_at }?.let { dayOf(it, zone) }
        val firstIou = ious.minOfOrNull { it.terms.openedOn }
        maxOf(1, monthsBetween(listOfNotNull(firstTxn, firstIou).minOrNull() ?: thisMonth, thisMonth))
    }
    var back by rememberSaveable { mutableStateOf(1) } // months before this one; 1 = last month
    val month = thisMonth.minus(back, DateTimeUnit.MONTH)
    val running = back == 0
    val review = remember(rows, month) { monthReview(rows, month, zone) }
    val interest = remember(rows, earnedIds, paidIds, iouInterest, month) {
        interestIn(interestEntries(rows, earnedIds.toSet(), paidIds.toSet(), iouInterest), month, zone)
    }
    val iouPart = remember(ious, payments, month) { iouMonth(ious, payments, month, zone) }
    val title = monthTitle(month)

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        BackLink(from, onBack)
        StickerTitle("Month in review", start = 0.dp)

        // ‹ October 2026 ›
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            TextButton(
                onClick = { back += 1 },
                enabled = back < oldest,
                modifier = Modifier.semantics { contentDescription = "Month before" },
            ) { Text("‹", fontSize = 24.sp) }
            Text(
                title + if (running) " (so far)" else "",
                Modifier.weight(1f).semantics { heading() },
                color = c.ink,
                fontSize = 18.sp,
                fontFamily = TrackchingTheme.fonts.condensed,
                fontWeight = FontWeight.ExtraBold,
                textAlign = TextAlign.Center,
            )
            TextButton(
                onClick = { back -= 1 },
                enabled = back > 0,
                modifier = Modifier.semantics { contentDescription = "Month after" },
            ) { Text("›", fontSize = 24.sp) }
        }

        if (review.empty && iouPart.empty) {
            Text(
                "Nothing logged in $title.",
                Modifier.fillMaxWidth().padding(vertical = 24.dp),
                color = c.ink2,
                fontSize = 15.sp,
                textAlign = TextAlign.Center,
            )
        } else {
            if (!review.empty) {
                val bucket = monthBucket(month, zone, running)
                FlowCard(
                    review.flow,
                    running = running,
                    onPickTab = { tab -> onOpenPeriod(bucket, tab) },
                    vsIncome = vsMonthBefore(review, AmountKind.Income),
                    vsExpenses = vsMonthBefore(review, AmountKind.Expense),
                )
                WhereItWent(review)
                Highlights(review, interest, zone)
            } else {
                Text("No income or spending logged in $title.", color = c.ink2, fontSize = 15.sp)
            }
            if (!iouPart.empty) IouPart(iouPart)
        }
        Box(Modifier.padding(bottom = 80.dp)) // room for the + button
    }
}

/** The top 5 main categories of spending, with their share. */
@Composable
private fun WhereItWent(review: MonthReview) {
    val c = TrackchingTheme.colors
    BoxedSection("Where it went") {
        if (review.top.isEmpty()) {
            Text("No spending this month.", color = c.ink2, fontSize = 15.sp)
        }
        review.top.forEach { top ->
            ReviewLine(top.name, top.centavos, AmountKind.Expense, extra = top.share)
        }
    }
}

/** The biggest expense, the busiest day, and interest when there was any. */
@Composable
private fun Highlights(review: MonthReview, interest: InterestSum, zone: TimeZone) {
    BoxedSection("Highlights") {
        review.biggest?.let { ReviewLine("Biggest expense", it.centavos, AmountKind.Expense, detail = biggestLabel(it, zone)) }
        review.busiest?.let { ReviewTextLine("Busiest day", busiestLabel(it)) }
        if (interest.earned > 0) ReviewLine("Interest earned", interest.earned, AmountKind.Income)
        if (interest.paid > 0) ReviewLine("Interest paid", interest.paid, AmountKind.Expense)
    }
}

/** Lent, borrowed and paid back that month, and what was still owed at its end. */
@Composable
private fun IouPart(iou: IouMonth) {
    BoxedSection("IOUs") {
        if (iou.lent > 0) ReviewLine("Lent", iou.lent, AmountKind.Transfer)
        if (iou.borrowed > 0) ReviewLine("Borrowed", iou.borrowed, AmountKind.Transfer)
        if (iou.paidToMe > 0) ReviewLine("Paid back to you", iou.paidToMe, AmountKind.Transfer)
        if (iou.paidByMe > 0) ReviewLine("You paid back", iou.paidByMe, AmountKind.Transfer)
        ReviewLine("Owed to you at month end", iou.owedToMe, AmountKind.Transfer)
        ReviewLine("You owed at month end", iou.iOwe, AmountKind.Transfer)
    }
}

/** A label, an optional detail under it, and an amount (with a share after it). TalkBack reads it as one line. */
@Composable
private fun ReviewLine(label: String, centavos: Long, kind: AmountKind, detail: String? = null, extra: String? = null) {
    val c = TrackchingTheme.colors
    val hidden = LocalAmountsHidden.current
    val spoken = listOfNotNull(label, detail, spokenAmount(centavos, kind, hidden), extra).joinToString(", ")
    Row(
        Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = spoken },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, color = c.ink2, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            if (detail != null) Text(detail, color = c.ink2, fontSize = 13.sp)
        }
        AmountText(centavos, kind, color = c.ink, fontSize = 15.sp)
        if (extra != null) Text(extra, color = c.ink2, fontSize = 13.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun ReviewTextLine(label: String, value: String) {
    val c = TrackchingTheme.colors
    Row(
        Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = "$label, $value" },
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(label, Modifier.weight(1f), color = c.ink2, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        Text(value, color = c.ink, fontSize = 15.sp, fontWeight = FontWeight.Bold)
    }
}
