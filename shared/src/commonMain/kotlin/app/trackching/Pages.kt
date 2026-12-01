package app.trackching

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** A screen that opens on top of the tabs. The newest one is shown, and Back closes it. */
sealed interface Page {
    /** S5: total, accounts and Balance over time. */
    data object Accounts : Page

    /** Transactions for one account only, opened from Accounts. */
    data class AccountHistory(val accountId: Long, val name: String) : Page

    /** Income vs Expenses, opened from the Reports card on Transactions. */
    data object IncomeVsExpenses : Page

    /** P6-4: one main category's screen, opened from Categories. `kind` is EXPENSE or INCOME. */
    data class CategoryDetail(val id: Long, val kind: String) : Page

    /** P6-4: Transactions for one category (or subcategory) in a period. `from` is the main's name, for Back. */
    data class CategoryHistory(val categoryId: Long, val name: String, val bucket: Bucket, val from: String) : Page

    /** Transactions for one bar's period, opened from its Flow summary tiles. `from` is where Back returns to. */
    data class PeriodHistory(val bucket: Bucket, val tab: TypeTab, val from: String = "Income vs Expenses") : Page

    /** P6-2: Month in review, from either Reports sheet. `from` is where Back returns to ("Transactions" or "IOUs"). */
    data class MonthReview(val from: String, val tab: ReviewTab = ReviewTab.Transactions, val back: Int = 0) : Page

    /** One event's screen. `from` is where Back returns to, for its label ("Events" or "Home"). */
    data class EventDetail(val id: Long, val from: String) : Page

    /** Transactions for one event, opened from its Flow summary. */
    data class EventHistory(val eventId: Long, val bucket: Bucket, val tab: TypeTab) : Page

    /** One person's IOUs of one kind, opened from the IOUs tab. */
    data class PersonIous(val personId: Long, val name: String, val kind: IouKind) : Page

    /** Every IOU with a due date, soonest first, opened from the IOUs tab. */
    data object DueSoon : Page

    /** P6-11: interest earned and paid, from the IOUs Reports sheet. */
    data object InterestRecord : Page

    /** One IOU and its payments (P3-7). `from` is where Back returns to, for its label. */
    data class IouDetail(val id: Long, val from: String) : Page

    /** P4-16: one credit account's page. `from` is where Back returns to ("IOUs" or "Accounts"). */
    data class CreditAccount(val id: Long, val from: String) : Page

    /** Settings, opened from the gear in the header. */
    data object Settings : Page
}

/**
 * "‹ HOME" at the top left of a page. `to` is the screen it goes back to.
 * P7-1: the text always starts at the left edge, in line with the cards under it,
 * even when a screen stretches the link across a row with `Modifier.weight(1f)`.
 */
@Composable
fun BackLink(to: String, onBack: () -> Unit, modifier: Modifier = Modifier) {
    Box(modifier, contentAlignment = Alignment.CenterStart) {
        // No start padding, so the ‹ lines up with the page edge. TextButton still keeps a 48 dp touch target.
        TextButton(onClick = onBack, contentPadding = PaddingValues(start = 0.dp, end = 12.dp, top = 8.dp, bottom = 8.dp)) {
            Text(
                "‹ ${to.uppercase()}",
                color = TrackchingTheme.colors.orangeInk,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

/**
 * Runs `onBack` when the phone's Back gesture or button is used, while `enabled` is true.
 * Each platform does this its own way, so the real code lives in androidMain (and later the web).
 */
@Composable
expect fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit)

/** TRACKCHING, with TRACK in blue and CHING in orange. The left side of the header on every tab. */
@Composable
fun Wordmark(modifier: Modifier = Modifier) {
    val c = TrackchingTheme.colors
    Text(
        buildAnnotatedString {
            withStyle(SpanStyle(color = c.blue)) { append("TRACK") }
            withStyle(SpanStyle(color = c.orange)) { append("CHING") }
        },
        modifier = modifier.semantics { contentDescription = "Trackching" },
        fontSize = 32.sp,
        fontFamily = TrackchingTheme.fonts.condensed,
        fontWeight = FontWeight.ExtraBold,
    )
}
