package app.trackching

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Badge
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** REPORTS (P4-8), from the chart icon on Transactions: Month in review (P6-2), Income vs Expenses and Pending transactions. */
@Composable
fun ReportsSheet(
    waiting: Int,
    onIncomeVsExpenses: () -> Unit,
    onMonthReview: () -> Unit,
    onPending: () -> Unit,
    onDismiss: () -> Unit,
) {
    TrackchingSheet(title = "Reports", onDismiss = onDismiss) { _ ->
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            ReportCard(MonthReviewTitle, "A review of this month’s transactions so far", onClick = onMonthReview)
            ReportCard("Income vs Expenses", "Month by month, side by side", onClick = onIncomeVsExpenses)
            ReportCard(
                "Pending transactions",
                if (waiting == 0) "Nothing waiting for your OK" else "Repeats, IOU and card payments waiting for your OK",
                badge = waiting,
                onClick = onPending,
            )
        }
    }
}

/**
 * REPORTS from the chart icon on IOUs (v59): Due soon, with the overdue count,
 * Month in review (P6-2) and Interest record (P6-11).
 */
@Composable
fun IouReportsSheet(
    overdue: Int,
    onDueSoon: () -> Unit,
    onMonthReview: () -> Unit,
    onInterestRecord: () -> Unit,
    onDismiss: () -> Unit,
) {
    TrackchingSheet(title = "Reports", onDismiss = onDismiss) { _ ->
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            ReportCard(
                "Due soon",
                "Everything owed with a date, and card bills, soonest first",
                badge = overdue,
                onClick = onDueSoon,
            )
            ReportCard(MonthReviewTitle, "Payments made and received this month, and new IOUs", onClick = onMonthReview)
            ReportCard("Interest record", "Interest earned and paid, month by month", onClick = onInterestRecord)
        }
    }
}

/**
 * REPORTS from the chart icon on Events and on Categories (P7-9, P7-10, v59): that screen's Month in review.
 * [subtitle] says what it reviews.
 */
@Composable
fun ScreenReportsSheet(subtitle: String, onMonthReview: () -> Unit, onDismiss: () -> Unit) {
    TrackchingSheet(title = "Reports", onDismiss = onDismiss) { _ ->
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            ReportCard(MonthReviewTitle, subtitle, onClick = onMonthReview)
        }
    }
}

private const val MonthReviewTitle = "Month in review"

@Composable
private fun ReportCard(title: String, subtitle: String, badge: Int = 0, onClick: () -> Unit) {
    val c = TrackchingTheme.colors
    OffsetBlock(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick), color = c.band) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Tag(title) // v59: a report's name is a header, so it gets the blue tag
                Text(subtitle, Modifier.padding(top = 6.dp), color = c.ink2, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
            if (badge > 0) Badge { Text("$badge") }
            Text("›", color = c.orangeInk, fontSize = 24.sp, fontFamily = TrackchingTheme.fonts.condensed, fontWeight = FontWeight.ExtraBold)
        }
    }
}
