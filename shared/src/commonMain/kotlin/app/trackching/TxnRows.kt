package app.trackching

import app.trackching.db.History
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/** How many History rows show at first, and how many each SEE MORE adds (P4-7). */
const val HistoryPage = 20

/** A row's first line (P4-7): "Food & Beverages > Meals", just "Meals" for a main, or Transfer / Balance adjustment. */
fun rowTitle(row: History): String = when {
    row.kind == ADJUSTMENT -> "Balance adjustment"
    row.category_name == null -> "Transfer"
    row.main_name == null -> row.category_name
    else -> "${row.main_name} > ${row.category_name}"
}

/** "12:10 PM" */
fun clockLabel(time: LocalTime): String {
    val hour = if (time.hour % 12 == 0) 12 else time.hour % 12
    val half = if (time.hour < 12) "AM" else "PM"
    return "$hour:${time.minute.toString().padStart(2, '0')} $half"
}

/**
 * A row's second line (P4-7): account · event · note · time, leaving out what's empty.
 * A transfer names both accounts: "BPI → GCash · 9:00 AM".
 */
@OptIn(ExperimentalTime::class)
fun rowDetails(row: History, zone: TimeZone, fee: String? = null): String {
    val account = if (row.to_account_name != null) "${row.account_name} → ${row.to_account_name}" else row.account_name
    val time = clockLabel(Instant.fromEpochMilliseconds(row.occurred_at).toLocalDateTime(zone).time)
    return listOfNotNull(account, fee?.let(::feeLabel), row.event_name, row.note.ifBlank { null }, time).joinToString(" · ")
}

/** History after [shown] rows, for SEE MORE: the rows to draw and how many are left. */
fun firstRows(rows: List<History>, shown: Int): Pair<List<History>, Int> =
    rows.take(shown) to maxOf(0, rows.size - shown)
