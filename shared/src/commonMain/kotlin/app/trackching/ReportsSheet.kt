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

/**
 * REPORTS (P4-8), from the chart icon on Transactions: Income vs Expenses and Pending transactions.
 * Month in review joins it in P6-2 (v1.1).
 */
@Composable
fun ReportsSheet(waiting: Int, onIncomeVsExpenses: () -> Unit, onPending: () -> Unit, onDismiss: () -> Unit) {
    TrackchingSheet(title = "Reports", onDismiss = onDismiss) { _ ->
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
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
 * REPORTS from the chart icon on IOUs (v59): Due soon, with the overdue count.
 * Month in review and Interest record join it in v1.1.
 */
@Composable
fun IouReportsSheet(overdue: Int, onDueSoon: () -> Unit, onDismiss: () -> Unit) {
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
        }
    }
}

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
                Text(title.uppercase(), color = c.ink, fontSize = 20.sp, fontFamily = TrackchingTheme.fonts.condensed, fontWeight = FontWeight.ExtraBold)
                Text(subtitle, color = c.ink2, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
            if (badge > 0) Badge { Text("$badge") }
            Text("›", color = c.orangeInk, fontSize = 24.sp, fontFamily = TrackchingTheme.fonts.condensed, fontWeight = FontWeight.ExtraBold)
        }
    }
}
