package app.trackching

import app.trackching.db.History
import app.trackching.db.WithTotals
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus

/*
 * P7-8 to P7-11: the numbers behind each tab's Month in review. Pure, so they're easy to test.
 * The screens are in MonthReviewScreen.kt and ReviewParts.kt.
 */

/** Which tab's Month in review: each one shows only its own part of the month, as in v59. */
enum class ReviewTab(val backLabel: String) {
    Transactions("Transactions"),
    Events("Events"),
    Categories("Categories"),
    Ious("IOUs"),
}

/**
 * What a month is compared with. This month so far: the same days of last month (P6-3), so it's fair.
 * An earlier month: the whole month before it.
 */
data class Comparison(val days: Pair<LocalDate, LocalDate>, val millis: Pair<Long, Long>)

fun comparisonFor(month: LocalDate, today: LocalDate, zone: TimeZone): Comparison {
    val first = firstOfMonth(month)
    return if (first == firstOfMonth(today)) {
        Comparison(sameDaysLastMonth(today), sameDaysLastMonthRange(today, zone))
    } else {
        val before = first.minus(1, DateTimeUnit.MONTH)
        Comparison(wholeMonth(before), monthMillis(before, zone))
    }
}

/** "Day 3 of 30" for this month so far, null for a month that's over. */
fun dayOfMonthLabel(month: LocalDate, today: LocalDate): String? {
    if (firstOfMonth(month) != firstOfMonth(today)) return null
    val days = wholeMonth(firstOfMonth(today)).second.day
    return "Day ${today.day} of $days"
}

/** "▲ 18 pts", the savings rate against the month it's compared with. Null when either month had no income. */
fun savingsChange(now: Int?, before: Int?): Int? = if (now == null || before == null) null else now - before

/** The month's biggest expenses, biggest first; the earliest first when two are the same. */
fun topExpenses(rows: List<History>, count: Int = 5): List<History> =
    rows.filter { it.kind == "EXPENSE" }
        .sortedWith(compareByDescending<History> { it.centavos }.thenBy { it.occurred_at })
        .take(count)

// ---------- Events (P7-9) ----------

/** An event's type from its database row, the same way the Events tab works it out. */
fun eventTypeOf(row: WithTotals): EventType = eventType(
    EventRow(
        row.id, row.name, LocalDate.parse(row.start_date), null, 0,
        eventRepeatOf(row.repeat_every, row.repeat_unit),
        occasional = row.occasional == 1L,
    ),
)

/** One income or expense tagged to an event. */
data class EventMove(val eventId: Long, val kind: String, val at: Long, val centavos: Long)

/** An event's spending in the month, for TOP 5 EVENTS. */
data class EventSpend(val id: Long, val name: String, val type: EventType, val spent: Long, val share: String)

/**
 * The events part of a month. Dailies count as everyday spending, not event spending (as on Events).
 * `everyday` is all the month's spending that isn't on a (non-daily) event.
 */
data class EventsMonth(val spent: Long, val earned: Long, val everyday: Long, val top: List<EventSpend>) {
    val allSpent: Long get() = spent + everyday
}

/**
 * [events] are id to (name, type). [allSpent] is every expense in the month, from the flow.
 * [range] is the month in milliseconds.
 */
fun eventsMonth(
    moves: List<EventMove>,
    events: Map<Long, Pair<String, EventType>>,
    allSpent: Long,
    range: Pair<Long, Long>,
): EventsMonth {
    val inMonth = moves.filter { it.at >= range.first && it.at < range.second }
        .filter { m -> events[m.eventId]?.second.let { it != null && it != EventType.Dailies } }
    val spentOn = inMonth.filter { it.kind == "EXPENSE" }.groupBy { it.eventId }.mapValues { (_, list) -> list.sumOf { it.centavos } }
    val spent = spentOn.values.sum()
    val earned = inMonth.filter { it.kind == "INCOME" }.sumOf { it.centavos }
    val top = spentOn.entries
        .sortedWith(compareByDescending<Map.Entry<Long, Long>> { it.value }.thenBy { events.getValue(it.key).first })
        .take(5)
        .map { (id, total) ->
            val (name, type) = events.getValue(id)
            EventSpend(id, name, type, total, shareLabel(total, allSpent))
        }
    return EventsMonth(spent, earned, (allSpent - spent).coerceAtLeast(0L), top)
}

// ---------- IOUs (P7-11) ----------

/** "Paid Ana back", "Ben paid you back". */
fun paymentLabel(kind: IouKind, person: String): String = when (kind) {
    IouKind.OWE -> "Paid $person back"
    IouKind.OWED -> "$person paid you back"
    IouKind.HOLDING -> "Handed back to $person"
}

/** "Lent to Ben · Pizza share", "Borrowed from Ana". */
fun newIouLabel(kind: IouKind, person: String, whatFor: String): String {
    val what = when (kind) {
        IouKind.OWE -> "Borrowed from $person"
        IouKind.OWED -> "Lent to $person"
        IouKind.HOLDING -> "Holding for $person"
    }
    return if (whatFor.isBlank()) what else "$what · $whatFor"
}

/** One payment in the month, for PAYMENTS. */
data class MonthPayment(val iou: ReviewIou, val at: Long, val centavos: Long)

/** The IOUs part of a month: each payment, newest first, and each IOU started in it, newest first. */
data class IousMonth(val payments: List<MonthPayment>, val started: List<ReviewIou>)

fun iousMonth(ious: List<ReviewIou>, payments: List<ReviewPayment>, month: LocalDate, zone: TimeZone): IousMonth {
    val first = firstOfMonth(month)
    val (from, until) = monthMillis(first, zone)
    val last = wholeMonth(first).second
    val byId = ious.associateBy { it.id }
    val paid = payments.filter { it.occurredAt >= from && it.occurredAt < until }
        .mapNotNull { p -> byId[p.iouId]?.let { MonthPayment(it, p.occurredAt, p.paid.principal + p.paid.interest) } }
        .sortedByDescending { it.at }
    val started = ious.filter { it.terms.openedOn >= first && it.terms.openedOn <= last }
        .sortedWith(compareByDescending<ReviewIou> { it.terms.openedOn }.thenByDescending { it.id })
    return IousMonth(paid, started)
}
