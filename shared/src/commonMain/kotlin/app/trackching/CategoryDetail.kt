package app.trackching

import app.trackching.db.History
import app.trackching.db.MonthTotals
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus

/** The periods a category's screen can show (P6-4). */
val CategoryPeriods = listOf(Period.ThisMonth, Period.LastMonth, Period.ThisYear, Period.AllTime)

/**
 * One row of a category's breakdown: a subcategory, or the main itself for money logged on it directly.
 * `id` is what Transactions filters by.
 */
data class SubShare(val id: Long, val name: String, val centavos: Long, val color: Long)

/**
 * A main category's subcategories with their totals, largest first, from Categories' totals rows.
 * Money logged on the main itself is a row too, "Food (directly)". Rows at ₱0 are left out.
 * Subs take their own color, like the donut on Events. Pure, so it's easy to test.
 */
fun subShares(rows: List<MonthTotals>, mainId: Long): List<SubShare> {
    val main = rows.firstOrNull { it.id == mainId } ?: return emptyList()
    val subs = rows.filter { it.parent_id == mainId }.map { SubShare(it.id, it.name, it.total, it.color) }
    val direct = if (subs.isEmpty()) SubShare(main.id, main.name, main.total, main.color)
    else SubShare(main.id, "${main.name} (directly)", main.total, main.color)
    return (subs + direct).filter { it.centavos > 0 }.sortedByDescending { it.centavos }
}

/** Main and subs together. */
fun categoryTotal(rows: List<MonthTotals>, mainId: Long): Long =
    rows.filter { it.id == mainId || it.parent_id == mainId }.sumOf { it.total }

/** One month of the trend. */
data class TrendBar(val month: LocalDate, val label: String, val centavos: Long, val running: Boolean)

/**
 * The last [count] months of a category, oldest first, this month last and marked running.
 * [rows] are already only that category's transactions. Pure, so it's easy to test.
 */
fun monthlyTrend(rows: List<History>, today: LocalDate, zone: TimeZone, count: Int = 6): List<TrendBar> {
    val thisMonth = firstOfMonth(today)
    return (count - 1 downTo 0).map { back ->
        val first = thisMonth.minus(back, DateTimeUnit.MONTH)
        val total = inRange(rows, monthMillis(first, zone)).sumOf { it.centavos }
        TrendBar(first, first.month.name.take(3).lowercase().replaceFirstChar { it.uppercase() }, total, back == 0)
    }
}

/** The average of the months that are over, rounded to the centavo. Null when none are. This month isn't counted, so it doesn't pull the average down. */
fun trendAverage(bars: List<TrendBar>): Long? {
    val done = bars.filter { !it.running }
    if (done.isEmpty()) return null
    val sum = done.sumOf { it.centavos }
    return (sum * 2 + done.size) / (done.size * 2)
}

/** What TalkBack says for one bar: "October, 2,896 pesos", or "November so far, …". */
fun spokenBar(bar: TrendBar, hidden: Boolean): String {
    val month = bar.month.month.name.lowercase().replaceFirstChar { it.uppercase() }
    return "$month${if (bar.running) " so far" else ""}, ${spokenAmount(bar.centavos, AmountKind.Transfer, hidden)}"
}

/** The chosen period as a Bucket, so Transactions can show it with the category filter. */
fun periodBucket(period: Period, today: LocalDate, zone: TimeZone): Bucket {
    val (from, until) = periodRange(period, today, zone)
    return Bucket(period.label, period.label, from, until, period.running)
}

/** "Spent" for spending, "Earned" for income. */
fun spentWord(kind: String): String = if (kind == "INCOME") "Earned" else "Spent"
