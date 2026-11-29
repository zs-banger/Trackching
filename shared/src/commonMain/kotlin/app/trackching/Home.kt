package app.trackching

import app.trackching.db.Balances
import app.trackching.db.History
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.number
import kotlinx.datetime.TimeZone

/** Every active account added up, except credit: what a card holds is owed, not mine (P3-12). */
fun totalBalance(accounts: List<Balances>): Long = accounts.filterNot { it.isCredit }.sumOf { it.balance }

/** The `n` main categories with the most spending this month. Unused ones are left out. */
fun topCategories(groups: List<CategoryGroup>, n: Int = 3): List<CategoryGroup> =
    groups.filter { it.total > 0 }.sortedByDescending { it.total }.take(n)

/** Today's transactions, newest first. Empty if nothing was logged today. */
fun todayRows(rows: List<History>, today: LocalDate, zone: TimeZone): List<History> =
    groupByDay(rows, zone).firstOrNull { it.date == today }?.items.orEmpty()

/** The kinds of event Home and Events name (P4-5, P4-12). A daily repeats every 1 day. */
enum class EventType(val label: String) {
    Dailies("Dailies"),
    Repeating("Repeating"),
    Occasional("Occasional"),
    OneTime("One-time"),
}

fun eventType(event: EventRow): EventType = when {
    event.occasional -> EventType.Occasional
    event.repeat == null -> EventType.OneTime
    event.repeat.every == 1 && event.repeat.unit == RepeatUnit.DAY -> EventType.Dailies
    else -> EventType.Repeating
}

/**
 * The last day of what's running now: a repeating event's current period (never past its own end),
 * an occasional event's run (its dates already are, see showingRun), or a one-time event's end.
 * Null for a one-time event with no end.
 */
fun endsOn(event: EventRow, today: LocalDate, weekStart: DayOfWeek): LocalDate? {
    val repeat = event.repeat
    if (event.occasional || repeat == null) return event.end
    val periods = EventPeriods(event.start, repeat, weekStart)
    val index = currentIndex(periods, event.end, today) ?: return event.end
    val last = periods.period(index).last
    return if (event.end != null && event.end < last) event.end else last
}

/** "Ends Fri, 11/06", "Ends today", or "No end date". */
fun endsLabel(end: LocalDate?, today: LocalDate): String = when (end) {
    null -> "No end date"
    today -> "Ends today"
    else -> "Ends ${shortDate(end)}"
}

/** "Fri, 11/06" */
fun shortDate(date: LocalDate): String {
    val weekday = date.dayOfWeek.name.take(3).lowercase().replaceFirstChar { it.uppercase() }
    return "$weekday, ${date.month.number.toString().padStart(2, '0')}/${date.day.toString().padStart(2, '0')}"
}

/** "NOV" for the month stamp between the totals. */
fun monthStamp(today: LocalDate): String = today.month.name.take(3)
